package com.poker.server.service;

import com.poker.engine.game.GameConfig;
import com.poker.server.model.RoomPlayerState;
import com.poker.server.model.RoomState;
import com.poker.server.repo.RoomPlayerStateRepository;
import com.poker.server.repo.RoomStateRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.jboss.logging.Logger;

import java.time.Instant;
import java.util.*;

/**
 * Write-behind persistence for room state.
 *
 * <p>Rooms survive backend restarts: chip counts and configuration are written
 * to {@code room_state} / {@code room_player_state} and reloaded on startup by
 * {@link com.poker.server.room.RoomManager}.
 *
 * <p>All methods are transactional so a DB failure cannot corrupt in-memory
 * game state (the caller swallows exceptions and logs them).
 */
@ApplicationScoped
public class RoomStateService {

    private static final Logger LOG = Logger.getLogger(RoomStateService.class);

    @Inject RoomStateRepository       stateRepo;
    @Inject RoomPlayerStateRepository playerStateRepo;

    // ── Snapshot types (used for startup restore) ─────────────────────────────

    public record PlayerSnapshot(
            String playerId, String playerName,
            int chips, int totalBuyins, int seatOrder) {}

    public record RoomSnapshot(
            String roomId, String roomName,
            String hostPlayerId, GameConfig config,
            String variantKey,
            String lastDealerPlayerId,
            List<PlayerSnapshot> players) {}

    // ── Write operations ──────────────────────────────────────────────────────

    /** Creates the persistent room definition when a room is first opened. */
    @Transactional
    public void saveRoom(String roomId, String roomName,
                         String hostPlayerId, GameConfig config, String variantKey) {
        RoomState rs       = new RoomState();
        rs.roomId          = roomId;
        rs.roomName        = roomName;
        rs.hostPlayerId    = hostPlayerId;
        rs.startingChips   = config.startingChips();
        rs.smallBlind      = config.smallBlind();
        rs.bigBlind        = config.bigBlind();
        rs.actionTimeoutSeconds = config.actionTimeoutSeconds();
        rs.variantKey      = variantKey != null ? variantKey : "TEXAS_HOLDEM";
        rs.createdAt       = Instant.now();
        rs.updatedAt       = rs.createdAt;
        stateRepo.persist(rs);
        LOG.debugf("Saved room state: %s ('%s') [%s]", roomId, roomName, rs.variantKey);
    }

    /**
     * Updates mutable room metadata — called when the host changes or a new
     * dealer is recorded after a hand.
     */
    @Transactional
    public void updateRoomMeta(String roomId, String hostPlayerId,
                               String lastDealerPlayerId) {
        RoomState rs = stateRepo.findById(roomId);
        if (rs == null) return;
        rs.hostPlayerId        = hostPlayerId;
        rs.lastDealerPlayerId  = lastDealerPlayerId;
        rs.updatedAt           = Instant.now();
    }

    /**
     * Inserts or updates the chip state for one player.
     * Called when a player first joins or rebuys.
     */
    @Transactional
    public void upsertPlayer(String roomId, String playerId, String playerName,
                             int chips, int totalBuyins, int seatOrder) {
        RoomPlayerState rps = playerStateRepo
                .find("roomId = ?1 and playerId = ?2", roomId, playerId)
                .firstResult();
        if (rps != null) {
            rps.chips        = chips;
            rps.totalBuyins  = totalBuyins;
        } else {
            rps              = new RoomPlayerState();
            rps.id           = UUID.randomUUID().toString();
            rps.roomId       = roomId;
            rps.playerId     = playerId;
            rps.playerName   = playerName;
            rps.chips        = chips;
            rps.totalBuyins  = totalBuyins;
            rps.seatOrder    = seatOrder;
            playerStateRepo.persist(rps);
        }
        // Touch the room timestamp
        RoomState rs = stateRepo.findById(roomId);
        if (rs != null) rs.updatedAt = Instant.now();
    }

    /**
     * Updates chip counts for all players in a room after a hand completes.
     * Both maps are keyed by player ID.
     */
    @Transactional
    public void updateAllPlayerChips(String roomId,
                                     Map<String, Integer> chips,
                                     Map<String, Integer> totalBuyins) {
        Instant now = Instant.now();
        for (Map.Entry<String, Integer> e : chips.entrySet()) {
            String pid = e.getKey();
            RoomPlayerState rps = playerStateRepo
                    .find("roomId = ?1 and playerId = ?2", roomId, pid)
                    .firstResult();
            if (rps == null) continue;
            rps.chips       = e.getValue();
            rps.totalBuyins = totalBuyins.getOrDefault(pid, rps.totalBuyins);
        }
        RoomState rs = stateRepo.findById(roomId);
        if (rs != null) rs.updatedAt = now;
    }

    /**
     * Removes all player rows for a room.
     * Called when the last player leaves so the next group starts fresh.
     */
    @Transactional
    public void deleteRoomPlayers(String roomId) {
        long deleted = playerStateRepo.delete("roomId", roomId);
        LOG.debugf("Deleted %d player-state rows for room %s", deleted, roomId);
        RoomState rs = stateRepo.findById(roomId);
        if (rs != null) {
            rs.lastDealerPlayerId = null;
            rs.updatedAt          = Instant.now();
        }
    }

    /**
     * Deletes the room and all associated player state.
     * Called only from admin deletion; the DB cascade handles player rows.
     */
    @Transactional
    public void deleteRoom(String roomId) {
        playerStateRepo.delete("roomId", roomId);
        stateRepo.deleteById(roomId);
        LOG.infof("Deleted room state: %s", roomId);
    }

    // ── Read operations ───────────────────────────────────────────────────────

    /**
     * Loads every persisted room with its player states, ordered by seat.
     * Called once on startup to rebuild the in-memory room map.
     */
    @Transactional
    public List<RoomSnapshot> loadAll() {
        List<RoomState> roomStates = stateRepo.listAll();
        if (roomStates.isEmpty()) return List.of();

        List<RoomSnapshot> snapshots = new ArrayList<>(roomStates.size());
        for (RoomState rs : roomStates) {
            List<RoomPlayerState> psList = playerStateRepo
                    .find("roomId = ?1 order by seatOrder asc", rs.roomId)
                    .list();
            List<PlayerSnapshot> players = psList.stream()
                    .map(ps -> new PlayerSnapshot(
                            ps.playerId, ps.playerName,
                            ps.chips, ps.totalBuyins, ps.seatOrder))
                    .toList();
            GameConfig cfg = new GameConfig(
                    rs.startingChips, rs.smallBlind,
                    rs.bigBlind, rs.actionTimeoutSeconds);
            String variantKey = rs.variantKey != null ? rs.variantKey : "TEXAS_HOLDEM";
            snapshots.add(new RoomSnapshot(
                    rs.roomId, rs.roomName, rs.hostPlayerId,
                    cfg, variantKey, rs.lastDealerPlayerId, players));
        }
        LOG.infof("Loaded %d room(s) from persistent state", snapshots.size());
        return snapshots;
    }
}
