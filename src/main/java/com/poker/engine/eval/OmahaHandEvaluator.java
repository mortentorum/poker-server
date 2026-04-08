package com.poker.engine.eval;

import com.poker.engine.card.Card;
import com.poker.engine.card.Rank;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Hand evaluator for all Omaha variants.
 *
 * <p><strong>Critical Omaha rule</strong>: players MUST use <em>exactly 2</em>
 * of their hole cards and <em>exactly 3</em> of the community cards to form a
 * 5-card hand.  This is enforced by generating all C(n,2) hole-card combinations
 * and all C(5,3)=10 community-card combinations, then evaluating the 5-card hand
 * formed by each pair.
 *
 * <p>Combination counts per player:
 * <ul>
 *   <li>4 hole cards → C(4,2) = 6  two-card combos × 10 = 60 evaluations</li>
 *   <li>5 hole cards → C(5,2) = 10 two-card combos × 10 = 100 evaluations</li>
 *   <li>6 hole cards → C(6,2) = 15 two-card combos × 10 = 150 evaluations</li>
 * </ul>
 */
public final class OmahaHandEvaluator {

    private OmahaHandEvaluator() {}

    // ── Public API ───────────────────────────────────────────────────────────

    /**
     * Returns the best possible high hand using exactly 2 hole cards and
     * exactly 3 community cards.
     *
     * @param holeCards  player's hole cards (4, 5, or 6)
     * @param community  exactly 5 community cards
     * @return best {@link HandResult} across all valid 2+3 combinations
     */
    public static HandResult evaluateHigh(List<Card> holeCards, List<Card> community) {
        requireCommunity(community);

        HandResult best = null;
        for (List<Card> twoHole : choose(holeCards, 2)) {
            for (List<Card> threeBoard : choose(community, 3)) {
                List<Card> five = concat5(twoHole, threeBoard);
                HandResult result = HandEvaluator.evaluate(five);
                if (best == null || result.compareTo(best) > 0) {
                    best = result;
                }
            }
        }
        if (best == null) {
            throw new IllegalStateException("No valid hand combinations");
        }
        return best;
    }

    /**
     * Returns the best qualifying low hand using exactly 2 hole cards and
     * exactly 3 community cards, or {@code Optional.empty()} if no combination
     * qualifies.
     *
     * <p>A low hand qualifies when all 5 ranks are ≤ 8 (ace = 1) with no pairs.
     * Straights and flushes are ignored for low evaluation.
     *
     * @param holeCards  player's hole cards (4, 5, or 6)
     * @param community  exactly 5 community cards
     * @return best (lowest) qualifying {@link LowHandResult}, or empty
     */
    public static Optional<LowHandResult> evaluateLow(List<Card> holeCards, List<Card> community) {
        requireCommunity(community);

        LowHandResult best = null;
        for (List<Card> twoHole : choose(holeCards, 2)) {
            for (List<Card> threeBoard : choose(community, 3)) {
                List<Card> five = concat5(twoHole, threeBoard);
                Optional<LowHandResult> low = evaluateLow5(five);
                if (low.isPresent()) {
                    if (best == null || low.get().compareTo(best) > 0) {
                        best = low.get();
                    }
                }
            }
        }
        return Optional.ofNullable(best);
    }

    // ── Internal — combination helpers ───────────────────────────────────────

    /**
     * Evaluates a single 5-card low hand.  Returns empty if any card ranks
     * above 8 or if there is a pair among the five cards.
     */
    private static Optional<LowHandResult> evaluateLow5(List<Card> five) {
        int[] ranks = new int[5];
        for (int i = 0; i < 5; i++) {
            Rank r = five.get(i).rank();
            // Ace counts as 1; TWO=ordinal(0)+2=2, ..., EIGHT=ordinal(6)+2=8
            int lowRank = (r == Rank.ACE) ? 1 : (r.ordinal() + 2);
            if (lowRank > 8) return Optional.empty();
            ranks[i] = lowRank;
        }

        // Disqualify if any two cards share the same rank (pair, trips, etc.)
        Arrays.sort(ranks);
        for (int i = 0; i < 4; i++) {
            if (ranks[i] == ranks[i + 1]) return Optional.empty();
        }

        // Produce descending array for comparison (highest rank first)
        int[] desc = new int[5];
        for (int i = 0; i < 5; i++) {
            desc[i] = ranks[4 - i];
        }

        return Optional.of(new LowHandResult(List.copyOf(five), desc));
    }

    /**
     * Generates all C(cards, k) combinations.
     * Package-visible for use in tests.
     */
    static List<List<Card>> choose(List<Card> cards, int k) {
        List<List<Card>> result = new ArrayList<>();
        chooseHelper(cards, 0, k, new ArrayList<>(k), result);
        return result;
    }

    private static void chooseHelper(List<Card> cards, int start, int k,
                                     List<Card> current, List<List<Card>> result) {
        if (current.size() == k) {
            result.add(List.copyOf(current));
            return;
        }
        int needed    = k - current.size();
        int available = cards.size() - start;
        if (available < needed) return;

        for (int i = start; i < cards.size(); i++) {
            current.add(cards.get(i));
            chooseHelper(cards, i + 1, k, current, result);
            current.removeLast();
        }
    }

    private static List<Card> concat5(List<Card> a, List<Card> b) {
        List<Card> result = new ArrayList<>(5);
        result.addAll(a);
        result.addAll(b);
        return result;
    }

    private static void requireCommunity(List<Card> community) {
        if (community.size() < 3) {
            throw new IllegalArgumentException(
                    "Need at least 3 community cards for Omaha evaluation, got " + community.size());
        }
    }
}
