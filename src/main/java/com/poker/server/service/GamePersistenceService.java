package com.poker.server.service;

import com.poker.engine.card.Card;
import com.poker.engine.game.GameConfig;
import com.poker.server.model.GameRecord;
import com.poker.server.model.HandHistory;
import com.poker.server.model.PlayerGameResult;
import com.poker.server.repo.GameRecordRepository;
import com.poker.server.repo.HandHistoryRepository;
import com.poker.server.repo.PlayerGameResultRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.jboss.logging.Logger;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Write-behind persistence for game events.
 *
 * <p>The game engine is the source of truth during active play — this service
 * is only called <em>after</em> events complete.  All methods run in their own
 * transaction so a DB failure cannot corrupt in-memory game state.
 *
 * <p>This is a plain CDI bean (not a WebSocket endpoint) so it can be called
 * from {@link com.poker.server.room.GameRoom} — a plain Java object that holds
 * a CDI-proxy reference to this service.
 */
@ApplicationScoped
public class GamePersistenceService {

    private static final Logger LOG = Logger.getLogger(GamePersistenceService.class);

    @Inject GameRecordRepository       gameRecordRepo;
    @Inject HandHistoryRepository      handHistoryRepo;
    @Inject PlayerGameResultRepository playerGameResultRepo;

    // ── Public API ────────────────────────────────────────────────────────────

    /**
     * Creates an ACTIVE game record when a room is opened.
     *
     * @return the new game-record UUID that must be passed to all subsequent
     *         persistence calls for this room
     */
    @Transactional
    public String createGameRecord(String roomId, GameConfig config) {
        GameRecord r = new GameRecord();
        r.id           = UUID.randomUUID().toString();
        r.roomId       = roomId;
        r.variantType  = "TEXAS_HOLDEM";
        r.startingChips = config.startingChips();
        r.smallBlind   = config.smallBlind();
        r.bigBlind     = config.bigBlind();
        r.status       = "ACTIVE";
        r.createdAt    = Instant.now();
        gameRecordRepo.persist(r);
        LOG.debugf("Created game record %s for room %s", r.id, roomId);
        return r.id;
    }

    /**
     * Saves a summary of a completed hand (called after every showdown).
     *
     * @param gameRecordId the UUID returned by {@link #createGameRecord}
     * @param handNumber   cumulative hand counter tracked by {@link com.poker.server.room.GameRoom}
     * @param communityCards cards that were dealt to the board
     * @param winnerIds    player-account UUIDs of the hand winner(s)
     * @param potSize      total chips in the pot
     */
    @Transactional
    public void persistHand(String gameRecordId, int handNumber,
                            List<Card> communityCards,
                            List<String> winnerIds,
                            int potSize) {
        HandHistory h = new HandHistory();
        h.id               = UUID.randomUUID().toString();
        h.gameRecordId     = gameRecordId;
        h.handNumber       = handNumber;
        h.communityCardsJson = communityCards.stream()
                .map(c -> c.rank().name() + "_" + c.suit().name())
                .collect(Collectors.joining(","));
        h.winnerIds        = String.join(",", winnerIds);
        h.potSize          = potSize;
        h.playedAt         = Instant.now();
        handHistoryRepo.persist(h);
    }

    /**
     * Marks the game COMPLETED and writes per-player results.
     * Called once when the room empties.
     *
     * @param finalChips    player-UUID → final chip count
     * @param totalBuyins   player-UUID → total chips ever purchased (initial + rebuys)
     * @param handsPlayed   player-UUID → number of hands participated in
     * @param handsWon      player-UUID → number of hands won
     */
    @Transactional
    public void completeGame(String gameRecordId,
                             Map<String, Integer> finalChips,
                             Map<String, Integer> totalBuyins,
                             Map<String, Integer> handsPlayed,
                             Map<String, Integer> handsWon) {
        GameRecord record = gameRecordRepo.findById(gameRecordId);
        if (record == null) {
            LOG.warnf("completeGame called for unknown record %s", gameRecordId);
            return;
        }
        record.status      = "COMPLETED";
        record.completedAt = Instant.now();

        for (Map.Entry<String, Integer> entry : finalChips.entrySet()) {
            String pid   = entry.getKey();
            int chips    = entry.getValue();
            int buyins   = totalBuyins.getOrDefault(pid, record.startingChips);
            int delta    = chips - buyins;

            PlayerGameResult pgr = new PlayerGameResult();
            pgr.id            = UUID.randomUUID().toString();
            pgr.gameRecordId  = gameRecordId;
            pgr.playerId      = pid;
            pgr.finalChips    = chips;
            pgr.chipDelta     = delta;
            pgr.handsPlayed   = handsPlayed.getOrDefault(pid, 0);
            pgr.handsWon      = handsWon.getOrDefault(pid, 0);
            playerGameResultRepo.persist(pgr);
        }

        LOG.infof("Completed game record %s (%d players)", gameRecordId, finalChips.size());
    }
}
