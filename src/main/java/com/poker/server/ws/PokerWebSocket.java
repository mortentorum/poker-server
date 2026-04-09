package com.poker.server.ws;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.poker.engine.game.PlayerAction;
import com.poker.server.room.GameRoom;
import com.poker.server.room.RoomManager;
import io.quarkus.security.Authenticated;
import io.quarkus.security.identity.SecurityIdentity;
import io.quarkus.websockets.next.OnClose;
import io.quarkus.websockets.next.OnError;
import io.quarkus.websockets.next.OnOpen;
import io.quarkus.websockets.next.OnTextMessage;
import io.quarkus.websockets.next.WebSocket;
import io.quarkus.websockets.next.WebSocketConnection;
import io.smallrye.common.annotation.Blocking;
import jakarta.inject.Inject;
import java.util.List;
import org.jboss.logging.Logger;

/**
 * WebSocket endpoint at {@code /ws/game/{roomId}}.
 *
 * <p>Player identity is resolved from the session cookie via
 * {@link com.poker.server.auth.PokerAuthMechanism} — there is no
 * {@code playerName} path parameter any more.  The connection is rejected at
 * the HTTP-upgrade stage if the player is not authenticated.
 *
 * <p>All three lifecycle callbacks ({@code @OnOpen}, {@code @OnTextMessage},
 * {@code @OnClose}) are {@code @Blocking} so they run on worker threads and can
 * start JTA transactions for write-behind persistence.
 */
@WebSocket(path = "/ws/game/{roomId}")
@Authenticated
public class PokerWebSocket {

    private static final Logger LOG = Logger.getLogger(PokerWebSocket.class);

    @Inject RoomManager        roomManager;
    @Inject ObjectMapper       objectMapper;
    @Inject WebSocketConnection connection;
    @Inject SecurityIdentity   identity;

    // ── Identity helpers ──────────────────────────────────────────────────────

    /** Account UUID — stable, unique player identifier. */
    private String playerId() {
        return identity.getAttribute("playerId");
    }

    /** Human-readable display name shown at the table. */
    private String displayName() {
        return identity.getAttribute("displayName");
    }

    // ── Lifecycle ─────────────────────────────────────────────────────────────

    /**
     * Runs on a worker thread (@Blocking) so that DB writes triggered by
     * addPlayer() can start a JTA transaction.  Running on the IO thread would
     * cause "Cannot start a JTA transaction from the IO thread" and starve the
     * event loop for all concurrent connections.
     */
    @Blocking
    @OnOpen
    public void onOpen() {
        String roomId       = connection.pathParam("roomId");
        String pid          = playerId();
        String name         = displayName();
        String connectionId = connection.id();

        LOG.infof("Player '%s' (%s) connecting to room %s (conn %s)",
                name, pid, roomId, connectionId);

        GameRoom room;
        try {
            room = roomManager.getRoom(roomId);
        } catch (IllegalArgumentException e) {
            sendErrorSync("Room not found: " + roomId);
            return;
        }

        try {
            room.addPlayer(pid, name, connectionId,
                    identity.hasRole("ADMIN"), identity.hasRole("GUEST"));
        } catch (Exception e) {
            LOG.errorf("Error adding player %s: %s", pid, e.getMessage());
            sendErrorSync("Could not join room: " + e.getMessage());
            return;
        }

        // Send initial messages via the room's fire-and-forget mechanism.
        // This avoids blocking the worker thread on connection.sendText().await()
        // which can hang for seconds when the WebSocket is already closing
        // (e.g. React Strict Mode discards the first mount's connection).
        room.sendInitialState(pid);
    }

    @Blocking
    @OnTextMessage
    public void onMessage(String rawMessage) {
        String roomId = connection.pathParam("roomId");
        String pid    = playerId();

        GameRoom room;
        try {
            room = roomManager.getRoom(roomId);
        } catch (IllegalArgumentException e) {
            sendErrorSync("Room not found: " + roomId);
            return;
        }

        InboundMessage msg;
        try {
            msg = objectMapper.readValue(rawMessage, InboundMessage.class);
        } catch (Exception e) {
            LOG.warnf("Bad message from %s: %s", pid, rawMessage);
            sendErrorSync("Invalid message format");
            return;
        }

        try {
            dispatch(room, pid, msg);
        } catch (Exception e) {
            LOG.warnf("Error handling message from %s: %s", pid, e.getMessage());
            sendErrorSync(e.getMessage());
        }
    }

    @Blocking
    @OnClose
    public void onClose() {
        String roomId       = connection.pathParam("roomId");
        String pid          = playerId();
        String connectionId = connection.id();
        LOG.infof("Player '%s' disconnected from room %s (conn %s)", pid, roomId, connectionId);
        try {
            GameRoom room = roomManager.getRoom(roomId);
            // Pass the closing connection's ID so the room can distinguish a
            // stale close (superseded by a newer connection) from a real one.
            room.removePlayer(pid, connectionId);
            // Rooms persist after all players leave — no removeRoom call here.
            // Admins can delete rooms via DELETE /api/lobby/rooms/{roomId}.
        } catch (Exception e) {
            LOG.warnf("Error on disconnect for %s: %s", pid, e.getMessage());
        }
    }

    @OnError
    public void onError(Throwable t) {
        LOG.errorf(t, "WebSocket error for player '%s'", playerId());
    }

    // ── Dispatch ──────────────────────────────────────────────────────────────

    private void dispatch(GameRoom room, String pid, InboundMessage msg) {
        if (msg.type() == null) { sendErrorSync("Missing message type"); return; }
        switch (msg.type()) {
            case "START_HAND"   -> room.startHand(pid);
            case "ACTION"       -> handleAction(room, pid, msg);
            case "REBUY"        -> room.handleRebuy(pid);
            case "ASSIGN_HOST"  -> {
                if (msg.targetPlayerId() == null) { sendErrorSync("ASSIGN_HOST requires targetPlayerId"); return; }
                room.assignHost(pid, msg.targetPlayerId());
            }
            default -> sendErrorSync("Unknown message type: " + msg.type());
        }
    }

    private void handleAction(GameRoom room, String pid, InboundMessage msg) {
        if (msg.action() == null) { sendErrorSync("Missing action field"); return; }
        PlayerAction action = switch (msg.action()) {
            case "FOLD"   -> PlayerAction.FOLD;
            case "CHECK"  -> PlayerAction.CHECK;
            case "CALL"   -> PlayerAction.CALL;
            case "ALL_IN" -> PlayerAction.ALL_IN;
            case "RAISE"  -> {
                if (msg.amount() == null) { sendErrorSync("RAISE requires amount"); yield null; }
                yield PlayerAction.raise(msg.amount());
            }
            default -> { sendErrorSync("Unknown action: " + msg.action()); yield null; }
        };
        if (action != null) room.handleAction(pid, action);
    }

    // ── Send helpers ──────────────────────────────────────────────────────────

    private void sendSync(OutboundMessage message) {
        try {
            String json = objectMapper.writeValueAsString(message);
            connection.sendText(json).await().atMost(java.time.Duration.ofSeconds(5));
        } catch (Exception e) {
            LOG.warnf("Could not send message: %s", e.getMessage());
        }
    }

    private void sendErrorSync(String message) {
        sendSync(new OutboundMessage.Error(message));
    }
}
