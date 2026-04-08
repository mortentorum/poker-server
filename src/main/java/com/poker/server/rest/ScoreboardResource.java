package com.poker.server.rest;

import com.poker.server.model.GameRecord;
import com.poker.server.model.HandHistory;
import com.poker.server.model.PlayerAccount;
import com.poker.server.model.PlayerGameResult;
import com.poker.server.repo.GameRecordRepository;
import com.poker.server.repo.HandHistoryRepository;
import com.poker.server.repo.PlayerAccountRepository;
import com.poker.server.repo.PlayerGameResultRepository;
import io.quarkus.security.Authenticated;
import io.smallrye.common.annotation.Blocking;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Scoreboard and game-history endpoints, all requiring authentication.
 *
 * <pre>
 * GET /api/scoreboard              — leaderboard (all players, all time)
 * GET /api/scoreboard/games        — completed game sessions
 * GET /api/scoreboard/games/{id}/hands — hand-by-hand history for one game
 * </pre>
 */
@Path("/api/scoreboard")
@Produces(MediaType.APPLICATION_JSON)
@Authenticated
@Blocking  // all methods do multiple JDBC queries — must not run on the Vert.x event loop
public class ScoreboardResource {

    @Inject PlayerGameResultRepository resultRepo;
    @Inject PlayerAccountRepository    playerRepo;
    @Inject GameRecordRepository       gameRecordRepo;
    @Inject HandHistoryRepository      handHistoryRepo;

    // ── DTOs ──────────────────────────────────────────────────────────────────

    public record ScoreboardEntry(String playerId,
                                   String displayName,
                                   long totalChipDelta,
                                   long gamesPlayed,
                                   long gamesWon,
                                   long totalHandsPlayed,
                                   long totalHandsWon) {}

    public record GameSummary(String id,
                               String roomId,
                               String blinds,
                               int    startingChips,
                               String status,
                               Instant createdAt,
                               Instant completedAt,
                               List<GamePlayerResult> players) {}

    public record GamePlayerResult(String playerId,
                                    String displayName,
                                    int finalChips,
                                    int chipDelta) {}

    public record HandSummary(int handNumber,
                               String communityCards,
                               String winnerIds,
                               int potSize,
                               Instant playedAt) {}

    // ── Endpoints ─────────────────────────────────────────────────────────────

    @GET
    @Transactional
    public List<ScoreboardEntry> getScoreboard() {
        List<PlayerGameResult> allResults = resultRepo.getAllResults();

        // Aggregate per player
        Map<String, long[]> stats = new LinkedHashMap<>();
        // stats[playerId] = [chipDelta, gamesPlayed, gamesWon, handsPlayed, handsWon]
        for (PlayerGameResult r : allResults) {
            long[] s = stats.computeIfAbsent(r.playerId, _ -> new long[5]);
            s[0] += r.chipDelta;
            s[1]++;
            if (r.chipDelta > 0) s[2]++;
            s[3] += r.handsPlayed;
            s[4] += r.handsWon;
        }

        // Build display names
        Map<String, String> names = new HashMap<>();
        for (String pid : stats.keySet()) {
            PlayerAccount acc = playerRepo.findById(pid);
            names.put(pid, acc != null ? acc.displayName : pid);
        }

        return stats.entrySet().stream()
                .sorted(Map.Entry.<String, long[]>comparingByValue(
                        (a, b) -> Long.compare(b[0], a[0])))
                .map(e -> {
                    long[] s = e.getValue();
                    return new ScoreboardEntry(e.getKey(), names.get(e.getKey()),
                            s[0], s[1], s[2], s[3], s[4]);
                })
                .toList();
    }

    @GET
    @Path("/games")
    @Transactional
    public List<GameSummary> getGameHistory() {
        List<GameRecord> records = gameRecordRepo.listCompleted();
        return records.stream().map(this::toGameSummary).toList();
    }

    @GET
    @Path("/games/{gameId}/hands")
    @Transactional
    public List<HandSummary> getHandHistory(@PathParam("gameId") String gameId) {
        return handHistoryRepo.findByGame(gameId).stream()
                .map(h -> new HandSummary(
                        h.handNumber,
                        h.communityCardsJson,
                        h.winnerIds,
                        h.potSize,
                        h.playedAt))
                .toList();
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private GameSummary toGameSummary(GameRecord r) {
        List<PlayerGameResult> results = resultRepo.findByGame(r.id);
        List<GamePlayerResult> players = results.stream()
                .map(pgr -> {
                    PlayerAccount acc = playerRepo.findById(pgr.playerId);
                    String name = acc != null ? acc.displayName : pgr.playerId;
                    return new GamePlayerResult(pgr.playerId, name, pgr.finalChips, pgr.chipDelta);
                })
                .sorted(Comparator.comparingInt(GamePlayerResult::chipDelta).reversed())
                .toList();

        return new GameSummary(
                r.id, r.roomId,
                r.smallBlind + "/" + r.bigBlind,
                r.startingChips, r.status,
                r.createdAt, r.completedAt,
                players);
    }
}
