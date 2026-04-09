package com.poker.engine.eval;

import com.poker.engine.card.Card;
import com.poker.engine.game.StarBoard;

import java.util.ArrayList;
import java.util.List;

/**
 * Evaluates the best high hand for a Star variant player.
 *
 * <p>A player's best hand is found by enumerating:
 * <ul>
 *   <li>All complete evaluation lines on the board (up to 8: rows, columns, diagonals)</li>
 *   <li>All C(holeCardCount, 2) combinations of exactly 2 hole cards</li>
 * </ul>
 *
 * <p>Each pair (line × hole combo) forms a 5-card hand (2 hole + 3 line cards),
 * which is evaluated by {@link HandEvaluator}.  The best result is returned.
 *
 * <p>Evaluation counts (4 hole cards): 8 lines × 6 combos = 48 evaluations.
 * With 5 hole cards: 8 × 10 = 80.  With 6 hole cards: 8 × 15 = 120.
 */
public final class StarHandEvaluator {

    private StarHandEvaluator() {}

    /**
     * Returns the best high hand for a Star player.
     *
     * @param holeCards player's hole cards (must have at least 2)
     * @param board     the Star board (must have at least one complete line)
     * @return best {@link HandResult} across all valid line × hole-card combinations
     * @throws IllegalStateException    if the board has no complete lines
     * @throws IllegalArgumentException if fewer than 2 hole cards are supplied
     */
    public static HandResult evaluate(List<Card> holeCards, StarBoard board) {
        if (holeCards.size() < 2) {
            throw new IllegalArgumentException(
                    "Need at least 2 hole cards for Star evaluation; got " + holeCards.size());
        }
        List<List<Card>> lines = board.getLines();
        if (lines.isEmpty()) {
            throw new IllegalStateException(
                    "Cannot evaluate: no complete lines on the Star board");
        }

        HandResult best = null;
        for (List<Card> line : lines) {
            for (List<Card> holeCombo : combinations(holeCards, 2)) {
                List<Card> five = new ArrayList<>(5);
                five.addAll(holeCombo);
                five.addAll(line);
                HandResult result = HandEvaluator.evaluate(five);
                if (best == null || result.compareTo(best) > 0) {
                    best = result;
                }
            }
        }
        // best is guaranteed non-null: lines is non-empty and holeCards.size() >= 2
        return best;
    }

    // ── Combination helper ───────────────────────────────────────────────────

    /**
     * Generates all C(cards, k) combinations.
     * Package-visible for use in tests.
     */
    static List<List<Card>> combinations(List<Card> cards, int k) {
        List<List<Card>> result = new ArrayList<>();
        combineHelper(cards, 0, k, new ArrayList<>(k), result);
        return result;
    }

    private static void combineHelper(List<Card> cards, int start, int k,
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
            combineHelper(cards, i + 1, k, current, result);
            current.removeLast();
        }
    }
}
