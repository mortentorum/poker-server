package com.poker.server.ws;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.poker.engine.game.PlayerAction;
import com.poker.server.room.GameRoom;
import com.poker.server.room.RoomManager;
import io.quarkus.websockets.next.OnClose;
import io.quarkus.websockets.next.OnError;
import io.quarkus.websockets.next.OnOpen;
import io.quarkus.websockets.next.OnTextMessage;
import io.quarkus.websockets.next.WebSocket;
import io.quarkus.websockets.next.WebSocketConnection;
import io.smallrye.common.annotation.Blocking;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Inject;
import java.util.List;
import org.jboss.logging.Logger;

/**
 * WebSocket endpoint at {@code /ws/game/{roomId}/{playerName}}.
 *
 * <p>Key design note: {@code @OnOpen} returns a {@code Uni<Void>} so that
 * Quarkus sends the initial state <em>after</em> the connection is fully open.
 * All other outbound sends go through {@link com.poker.server.room.GameRoom}
 * which uses {@link io.quarkus.websockets.next.OpenConnections} (actual
 * instances, not CDI proxies) to avoid scope-resolution issues.
 */
@WebSocket(path = "/ws/game/{roomId}/{playerName}")
public class PokerWebSocket {

    private static final Logger LOG = Logger.getLogger(PokerWebSocket.class);

    @Inject RoomManager roomManager;
    @Inject ObjectMapper objectMapper;
    @Inject WebSocketConnection connection;

    // ── Lifecycle ─────────────────────────────────────────────────────────────

    /**
     * Returns {@code Uni<Void>} so Quarkus delivers the initial state message
     * only after the WebSocket handshake is fully complete.
     */
    @OnOpen
    public Uni<Void> onOpen() {
        String roomId      = connection.pathParam("roomId");
        String playerName  = connection.pathParam("playerName");
        String connectionId = connection.id();

        LOG.infof("Player '%s' connecting to room %s (conn %s)",
                playerName, roomId, connectionId);

        GameRoom room;
        try {
            room = roomManager.getRoom(roomId);
        } catch (IllegalArgumentException e) {
            return sendErrorUni("Room not found: " + roomId);
        }

        try {
            room.addPlayer(playerName, playerName, connectionId);
        } catch (Exception e) {
            LOG.errorf("Error adding player %s: %s", playerName, e.getMessage());
            return sendErrorUni("Could not join room: " + e.getMessage());
        }

        // Chain all initial messages (existing-player roster + optional game state)
        // into a single Uni so they are delivered after the handshake completes.
        List<OutboundMessage> initial = room.getInitialMessagesFor(playerName);
        Uni<Void> chain = Uni.createFrom().voidItem();
        for (OutboundMessage msg : initial) {
            final OutboundMessage m = msg;
            chain = chain.chain(() -> sendUni(m));
        }
        return chain;
    }

    @Blocking
    @OnTextMessage
    public void onMessage(String rawMessage) {
        String roomId    = connection.pathParam("roomId");
        String playerId  = connection.pathParam("playerName");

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
            LOG.warnf("Bad message from %s: %s", playerId, rawMessage);
            sendErrorSync("Invalid message format");
            return;
        }

        try {
            dispatch(room, playerId, msg);
        } catch (Exception e) {
            LOG.warnf("Error handling message from %s: %s", playerId, e.getMessage());
            sendErrorSync(e.getMessage());
        }
    }

    @OnClose
    public void onClose() {
        String roomId  = connection.pathParam("roomId");
        String playerId = connection.pathParam("playerName");
        LOG.infof("Player '%s' disconnected from room %s", playerId, roomId);
        try {
            GameRoom room = roomManager.getRoom(roomId);
            room.removePlayer(playerId);
            if (room.isEmpty()) {
                roomManager.removeRoom(roomId);
            }
        } catch (Exception e) {
            LOG.warnf("Error on disconnect for %s: %s", playerId, e.getMessage());
        }
    }

    @OnError
    public void onError(Throwable t) {
        LOG.errorf(t, "WebSocket error for player '%s'",
                connection.pathParam("playerName"));
    }

    // ── Dispatch ──────────────────────────────────────────────────────────────

    private void dispatch(GameRoom room, String playerId, InboundMessage msg) {
        if (msg.type() == null) { sendErrorSync("Missing message type"); return; }
        switch (msg.type()) {
            case "START_HAND" -> room.startHand(playerId);
            case "ACTION"     -> handleAction(room, playerId, msg);
            case "REBUY"      -> room.handleRebuy(playerId);
            default           -> sendErrorSync("Unknown message type: " + msg.type());
        }
    }

    private void handleAction(GameRoom room, String playerId, InboundMessage msg) {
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
        if (action != null) room.handleAction(playerId, action);
    }

    // ── Send helpers ──────────────────────────────────────────────────────────

    /** Returns a Uni that sends {@code message} — used as the @OnOpen return value. */
    private Uni<Void> sendUni(OutboundMessage message) {
        try {
            String json = objectMapper.writeValueAsString(message);
            return connection.sendText(json);
        } catch (Exception e) {
            LOG.warnf("Could not serialise message: %s", e.getMessage());
            return Uni.createFrom().voidItem();
        }
    }

    private Uni<Void> sendErrorUni(String message) {
        return sendUni(new OutboundMessage.Error(message));
    }

    /** Blocking send for use inside @OnTextMessage (already on a worker thread). */
    private void sendErrorSync(String message) {
        try {
            String json = objectMapper.writeValueAsString(new OutboundMessage.Error(message));
            connection.sendText(json).await().indefinitely();
        } catch (Exception e) {
            LOG.warnf("Could not send error: %s", e.getMessage());
        }
    }
}
