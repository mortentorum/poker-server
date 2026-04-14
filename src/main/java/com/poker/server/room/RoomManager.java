package com.poker.server.room;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.poker.engine.game.GameConfig;
import com.poker.engine.game.GameVariant;
import com.poker.engine.game.VariantRegistry;
import com.poker.server.service.GamePersistenceService;
import com.poker.server.service.RoomStateService;
import io.quarkus.runtime.StartupEvent;
import io.quarkus.websockets.next.OpenConnections;
import io.vertx.core.Vertx;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * CDI singleton that owns all active {@link GameRoom} instances.
 *
 * <p>On startup, rooms are restored from the {@code room_state} table so they
 * survive backend restarts.  Rooms are only destroyed when an admin explicitly
 * deletes them via the REST API — they are <em>not</em> removed when the last
 * player disconnects.
 */
@ApplicationScoped
public class RoomManager {

    private static final Logger LOG = Logger.getLogger(RoomManager.class);

    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int    ID_LEN   = 6;

    private final ConcurrentHashMap<String, GameRoom> rooms = new ConcurrentHashMap<>();

    @Inject ObjectMapper            objectMapper;
    @Inject OpenConnections         openConnections;
    @Inject Vertx                   vertx;
    @Inject GamePersistenceService  persistenceService;
    @Inject RoomStateService        roomStateService;

    // ── Startup restore ───────────────────────────────────────────────────────

    /**
     * Loads all persisted rooms on startup and rebuilds the in-memory room map.
     * Any room whose players had chips saved will restore those stacks;
     * rooms that had fully reset (all players left) will be empty but still
     * exist so players can reconnect using the same room code.
     */
    void onStart(@Observes StartupEvent ev) {
        try {
            List<RoomStateService.RoomSnapshot> snapshots = roomStateService.loadAll();
            for (RoomStateService.RoomSnapshot snap : snapshots) {
                if (rooms.containsKey(snap.roomId())) continue; // shouldn't happen
                GameVariant variant = resolveVariant(snap.variantKey());
                GameRoom room = new GameRoom(snap, variant, objectMapper,
                        openConnections, vertx, persistenceService, roomStateService);
                rooms.put(snap.roomId(), room);
                LOG.infof("Restored room %s ('%s') [%s] with %d player(s)",
                        snap.roomId(), snap.roomName(), snap.variantKey(), snap.players().size());
            }
        } catch (Exception e) {
            LOG.errorf("Failed to restore rooms from persistent state: %s", e.getMessage());
        }
    }

    // ── Public API ────────────────────────────────────────────────────────────

    /**
     * Creates a new room with the specified variant.
     *
     * @param config      game configuration (blinds, chips, timer)
     * @param variantKey  variant identifier from {@link VariantRegistry}, or
     *                    {@code "DEALERS_CHOICE"} for dealer's-choice mode
     * @param hostPlayerId the creating player's ID
     * @param roomName    optional display name; falls back to the room ID
     * @return the newly created room's ID
     */
    public String createRoom(GameConfig config, String variantKey,
                             String hostPlayerId, String roomName) {
        return createRoom(config, variantKey, hostPlayerId, roomName, false, 30);
    }

    /**
     * Creates a new room, optionally in dealer's-choice mode.
     *
     * @param isDealersChoice          {@code true} to enable dealer's-choice mode
     * @param dealerChoiceTimeoutSecs  seconds before Texas Hold'em auto-starts
     */
    public String createRoom(GameConfig config, String variantKey,
                             String hostPlayerId, String roomName,
                             boolean isDealersChoice, int dealerChoiceTimeoutSecs) {
        String effectiveVariant = (variantKey == null || variantKey.isBlank())
                ? "TEXAS_HOLDEM" : variantKey.trim().toUpperCase();

        // In DC mode the stored key is "DEALERS_CHOICE"; the actual initial variant is TEXAS_HOLDEM
        String resolveKey = isDealersChoice ? "TEXAS_HOLDEM" : effectiveVariant;
        GameVariant variant = resolveVariant(resolveKey);

        String roomId        = generateRoomId();
        String effectiveName = (roomName == null || roomName.isBlank()) ? roomId : roomName.strip();

        // Persist room definition immediately (before any player connects)
        try {
            roomStateService.saveRoom(roomId, effectiveName, hostPlayerId, config, effectiveVariant);
        } catch (Exception e) {
            LOG.warnf("Could not persist room state for %s: %s", roomId, e.getMessage());
        }

        // Create the initial game record for hand history
        String gameRecordId;
        try {
            gameRecordId = persistenceService.createGameRecord(roomId, config);
        } catch (Exception e) {
            LOG.warnf("Could not create game record for room %s: %s", roomId, e.getMessage());
            gameRecordId = null;
        }

        GameRoom room = new GameRoom(roomId, effectiveName, config, variant, effectiveVariant,
                hostPlayerId, objectMapper, openConnections, vertx,
                persistenceService, gameRecordId, roomStateService,
                isDealersChoice, dealerChoiceTimeoutSecs);
        rooms.put(roomId, room);
        LOG.infof("Room %s ('%s') [%s%s] created by %s",
                roomId, effectiveName, effectiveVariant,
                isDealersChoice ? " (DC)" : "", hostPlayerId);
        return roomId;
    }

    public int joinRoom(String roomId, String playerId, String playerName,
                        String connectionId, boolean isAdmin, boolean isGuest) {
        return getRoom(roomId).addPlayer(playerId, playerName, connectionId, isAdmin, isGuest);
    }

    public GameRoom getRoom(String roomId) {
        GameRoom room = rooms.get(roomId);
        if (room == null) throw new IllegalArgumentException("Room not found: " + roomId);
        return room;
    }

    public List<GameRoom> listRooms() {
        return new ArrayList<>(rooms.values());
    }

    /**
     * Permanently removes a room from memory and the database.
     * Only called from admin REST endpoint — rooms are never auto-removed.
     */
    public void removeRoom(String roomId) {
        if (rooms.remove(roomId) != null) {
            try { roomStateService.deleteRoom(roomId); }
            catch (Exception e) {
                LOG.warnf("Could not delete room state for %s: %s", roomId, e.getMessage());
            }
            LOG.infof("Room %s deleted", roomId);
        }
    }

    // ── Internal ──────────────────────────────────────────────────────────────

    private static GameVariant resolveVariant(String key) {
        try {
            return VariantRegistry.get(key);
        } catch (IllegalArgumentException e) {
            LOG.warnf("Unknown variant key '%s', falling back to TEXAS_HOLDEM", key);
            return VariantRegistry.get("TEXAS_HOLDEM");
        }
    }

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
