package com.poker.server.room;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.poker.engine.game.GameConfig;
import com.poker.engine.game.GameVariant;
import com.poker.engine.game.TexasHoldemVariant;
import com.poker.server.service.GamePersistenceService;
import io.quarkus.websockets.next.OpenConnections;
import io.vertx.core.Vertx;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * CDI singleton that owns all active {@link GameRoom} instances.
 */
@ApplicationScoped
public class RoomManager {

    private static final Logger LOG = Logger.getLogger(RoomManager.class);

    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int    ID_LEN   = 6;

    private final ConcurrentHashMap<String, GameRoom> rooms = new ConcurrentHashMap<>();
    private final GameVariant variant = new TexasHoldemVariant();

    @Inject ObjectMapper            objectMapper;
    @Inject OpenConnections         openConnections;
    @Inject Vertx                   vertx;
    @Inject GamePersistenceService  persistenceService;

    // ── Public API ────────────────────────────────────────────────────────────

    public String createRoom(GameConfig config, String hostPlayerId, String roomName) {
        String roomId         = generateRoomId();
        String effectiveName  = (roomName == null || roomName.isBlank()) ? roomId : roomName.strip();

        // Create the persistent game record up-front (write-behind for subsequent events)
        String gameRecordId;
        try {
            gameRecordId = persistenceService.createGameRecord(roomId, config);
        } catch (Exception e) {
            LOG.warnf("Could not create game record for room %s: %s", roomId, e.getMessage());
            gameRecordId = null;
        }

        GameRoom room = new GameRoom(roomId, effectiveName, config, variant, hostPlayerId,
                objectMapper, openConnections, vertx, persistenceService, gameRecordId);
        rooms.put(roomId, room);
        LOG.infof("Room %s ('%s') created by %s (record=%s)",
                roomId, effectiveName, hostPlayerId, gameRecordId);
        return roomId;
    }

    public int joinRoom(String roomId, String playerId, String playerName,
                        String connectionId, boolean isAdmin) {
        return getRoom(roomId).addPlayer(playerId, playerName, connectionId, isAdmin);
    }

    public GameRoom getRoom(String roomId) {
        GameRoom room = rooms.get(roomId);
        if (room == null) throw new IllegalArgumentException("Room not found: " + roomId);
        return room;
    }

    public List<GameRoom> listRooms() {
        return new ArrayList<>(rooms.values());
    }

    /** Removes a room. Called when the last player disconnects. */
    public void removeRoom(String roomId) {
        if (rooms.remove(roomId) != null) {
            LOG.infof("Room %s removed (empty)", roomId);
        }
    }

    // ── Internal ──────────────────────────────────────────────────────────────

    private String generateRoomId() {
        SecureRandom rng = new SecureRandom();
        String id;
        do {
            StringBuilder sb = new StringBuilder(ID_LEN);
            for (int i = 0; i < ID_LEN; i++) {
                sb.append(ALPHABET.charAt(rng.nextInt(ALPHABET.length())));
            }
            id = sb.toString();
        } while (rooms.containsKey(id));
        return id;
    }
}
