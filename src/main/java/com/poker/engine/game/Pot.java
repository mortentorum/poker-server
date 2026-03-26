package com.poker.engine.game;

import com.poker.engine.eval.HandResult;

import java.util.*;

/**
 * Tracks chips bet by each player and computes side pots when players go
 * all-in for different amounts.
 *
 * <p>Players are registered via {@link #addBet}; the pot accumulates bets
 * across all betting rounds.  At showdown call {@link #resolve} to distribute
 * winnings.
 *
 * <p>The order in which players are first added determines position order,
 * which is used to award the odd chip in split-pot scenarios.
 */
public class Pot {

    /** Total contributions per player, keyed by player ID (insertion-ordered). */
    private final Map<String, Integer> contributions = new LinkedHashMap<>();

    // ── Public API ───────────────────────────────────────────────────────────

    /**
     * Records a bet (or partial bet) made by a player.
     * May be called multiple times per player across betting rounds.
     */
    public void addBet(Player player, int amount) {
        contributions.merge(player.getId(), amount, Integer::sum);
    }

    /** Returns the total chips currently in the pot. */
    public int getTotalAmount() {
        return contributions.values().stream().mapToInt(Integer::intValue).sum();
    }

    /**
     * Computes the list of pots (main + side pots) based on cumulative
     * contributions.  Each {@link PotShare} holds the amount and the set of
     * players eligible to win it.
     *
     * <p>The algorithm works in "layers":
     * <ul>
     *   <li>Layer [0 → level₁]: every player who contributed at least level₁
     *       chips pays equally; all of them are eligible.</li>
     *   <li>Subsequent layers cover players whose contribution exceeded the
     *       previous level.</li>
     * </ul>
     */
    public List<PotShare> getPots() {
        if (contributions.isEmpty()) return List.of();

        // Unique contribution levels in ascending order
        List<Integer> levels = contributions.values().stream()
                .distinct()
                .sorted()
                .toList();

        List<PotShare> pots = new ArrayList<>();
        int prevLevel = 0;

        for (int level : levels) {
            int perPlayer = level - prevLevel;
            int potAmount = 0;
            // Maintain position order by iterating over insertion-ordered map
            Set<String> eligible = new LinkedHashSet<>();

            for (Map.Entry<String, Integer> entry : contributions.entrySet()) {
                int contrib = entry.getValue();
                if (contrib >= level) {
                    potAmount += perPlayer;
                    eligible.add(entry.getKey());
                } else if (contrib > prevLevel) {
                    // Contributed something in this layer but not the full amount
                    potAmount += contrib - prevLevel;
                    eligible.add(entry.getKey());
                }
            }

            if (potAmount > 0) {
                pots.add(new PotShare(potAmount, Collections.unmodifiableSet(eligible)));
            }
            prevLevel = level;
        }

        return pots;
    }

    /**
     * Resolves winnings for each pot.
     *
     * @param hands map of playerID → HandResult for every <em>non-folded</em>
     *              player at showdown.  Folded players are not included; their
     *              contribution stays in the pot as dead money.
     * @return map of playerID → chips won (only players with positive winnings
     *         are included)
     */
    public Map<String, Integer> resolve(Map<String, HandResult> hands) {
        Map<String, Integer> winnings = new LinkedHashMap<>();

        for (PotShare pot : getPots()) {
            // Only non-folded players who are eligible for this pot
            List<String> eligible = pot.eligiblePlayerIds().stream()
                    .filter(hands::containsKey)
                    .toList();

            if (eligible.isEmpty()) continue;

            // Find the best hand among eligible players
            HandResult bestHand = eligible.stream()
                    .map(hands::get)
                    .max(Comparator.naturalOrder())
                    .orElseThrow();

            List<String> winners = eligible.stream()
                    .filter(id -> hands.get(id).compareTo(bestHand) == 0)
                    .toList();

            int share     = pot.amount() / winners.size();
            int remainder = pot.amount() % winners.size();

            for (String winner : winners) {
                winnings.merge(winner, share, Integer::sum);
            }

            // Odd chip goes to the first winner in position order
            if (remainder > 0) {
                String firstWinner = pot.eligiblePlayerIds().stream()
                        .filter(winners::contains)
                        .findFirst()
                        .orElse(winners.get(0));
                winnings.merge(firstWinner, remainder, Integer::sum);
            }
        }

        return winnings;
    }
}
