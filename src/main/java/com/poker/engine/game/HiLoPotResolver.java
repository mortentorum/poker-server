package com.poker.engine.game;

import com.poker.engine.eval.HandResult;
import com.poker.engine.eval.LowHandResult;

import java.util.*;

/**
 * Resolves Hi-Lo pots, splitting each pot 50/50 between the best high hand
 * and the best qualifying low hand.
 *
 * <p>Rules applied per pot (main + each side pot):
 * <ul>
 *   <li>Each pot is split independently.</li>
 *   <li>High half: best high hand among eligible players for this pot.</li>
 *   <li>Low half: best qualifying low among eligible players.  If no player
 *       qualifies, the entire pot goes to the high winner.</li>
 *   <li>Odd chip always goes to the high winner(s).</li>
 *   <li>Ties on high or low: that half is split equally among tied players;
 *       any odd chip from the sub-split goes to the first player in
 *       position order.</li>
 *   <li>A player can win both halves ("scoop").</li>
 * </ul>
 */
public final class HiLoPotResolver {

    private HiLoPotResolver() {}

    /**
     * Full resolution result: total chips won plus per-half breakdowns.
     *
     * @param totalWinnings total chips awarded per player
     * @param highWinnings  chips won from the high half per player
     * @param lowWinnings   chips won from the low half per player
     */
    public record HiLoResolution(
            Map<String, Integer> totalWinnings,
            Map<String, Integer> highWinnings,
            Map<String, Integer> lowWinnings) {}

    /**
     * Resolves a Hi-Lo pot, distributing winnings across all pots.
     *
     * @param pot       main and side pots computed from contributions
     * @param highHands map of playerID → best high {@link HandResult} for
     *                  every non-folded player at showdown
     * @param lowHands  map of playerID → best qualifying {@link LowHandResult};
     *                  only players with a qualifying low are included
     * @return map of playerID → total chips won (only positive entries)
     */
    public static Map<String, Integer> resolve(
            Pot pot,
            Map<String, HandResult> highHands,
            Map<String, LowHandResult> lowHands) {
        return resolveDetailed(pot, highHands, lowHands).totalWinnings();
    }

    /**
     * Resolves a Hi-Lo pot and returns per-half chip awards in addition to
     * the total.  Use this when the caller needs to distinguish which chips
     * came from the high half vs. the low half (e.g. for display purposes).
     */
    public static HiLoResolution resolveDetailed(
            Pot pot,
            Map<String, HandResult> highHands,
            Map<String, LowHandResult> lowHands) {

        Map<String, Integer> total = new LinkedHashMap<>();
        Map<String, Integer> high  = new LinkedHashMap<>();
        Map<String, Integer> low   = new LinkedHashMap<>();

        for (PotShare potShare : pot.getPots()) {
            int amount = potShare.amount();
            Set<String> eligible = potShare.eligiblePlayerIds();

            // Non-folded players eligible for this pot
            List<String> eligibleHigh = eligible.stream()
                    .filter(highHands::containsKey)
                    .toList();

            if (eligibleHigh.isEmpty()) continue;

            List<String> eligibleLow = eligible.stream()
                    .filter(lowHands::containsKey)
                    .toList();

            if (eligibleLow.isEmpty()) {
                // No qualifying low — entire pot to high winner(s)
                distributeHigh(total, high, eligibleHigh, highHands, eligible, amount);
            } else {
                // Split: odd chip goes to high (high gets ceiling, low gets floor)
                int highHalf = amount - (amount / 2); // ceiling
                int lowHalf  = amount / 2;            // floor

                distributeHigh(total, high, eligibleHigh, highHands, eligible, highHalf);
                distributeLow(total, low, eligibleLow, lowHands, eligible, lowHalf);
            }
        }

        return new HiLoResolution(
                Collections.unmodifiableMap(total),
                Collections.unmodifiableMap(high),
                Collections.unmodifiableMap(low));
    }

    // ── Internal helpers ─────────────────────────────────────────────────────

    private static void distributeHigh(Map<String, Integer> total,
                                       Map<String, Integer> halfMap,
                                       List<String> eligible,
                                       Map<String, HandResult> hands,
                                       Set<String> positionOrder,
                                       int amount) {
        HandResult best = eligible.stream()
                .map(hands::get)
                .max(Comparator.naturalOrder())
                .orElseThrow();

        List<String> winners = eligible.stream()
                .filter(id -> hands.get(id).compareTo(best) == 0)
                .toList();

        distribute(total, halfMap, winners, positionOrder, amount);
    }

    private static void distributeLow(Map<String, Integer> total,
                                      Map<String, Integer> halfMap,
                                      List<String> eligible,
                                      Map<String, LowHandResult> lowHands,
                                      Set<String> positionOrder,
                                      int amount) {
        // Higher compareTo = better low hand
        LowHandResult best = eligible.stream()
                .map(lowHands::get)
                .max(Comparator.naturalOrder())
                .orElseThrow();

        List<String> winners = eligible.stream()
                .filter(id -> lowHands.get(id).compareTo(best) == 0)
                .toList();

        distribute(total, halfMap, winners, positionOrder, amount);
    }

    /**
     * Splits {@code amount} equally among {@code winners}; the odd chip (if
     * any) goes to the first winner in {@code positionOrder}.
     * Writes to both the running {@code total} map and the per-half {@code halfMap}.
     */
    private static void distribute(Map<String, Integer> total,
                                   Map<String, Integer> halfMap,
                                   List<String> winners,
                                   Set<String> positionOrder,
                                   int amount) {
        int share     = amount / winners.size();
        int remainder = amount % winners.size();

        for (String w : winners) {
            total.merge(w, share, Integer::sum);
            halfMap.merge(w, share, Integer::sum);
        }

        if (remainder > 0) {
            // Odd chip to the first winner in position order
            String firstWinner = positionOrder.stream()
                    .filter(winners::contains)
                    .findFirst()
                    .orElse(winners.get(0));
            total.merge(firstWinner, remainder, Integer::sum);
            halfMap.merge(firstWinner, remainder, Integer::sum);
        }
    }
}
