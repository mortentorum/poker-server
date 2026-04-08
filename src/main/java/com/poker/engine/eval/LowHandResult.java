package com.poker.engine.eval;

import com.poker.engine.card.Card;

import java.util.Arrays;
import java.util.List;

/**
 * The result of evaluating a low hand in Omaha Hi-Lo.
 *
 * <p>A qualifying low hand has 5 cards all ranked 8 or below with no pairs.
 * Aces count as low (rank 1).  Straights and flushes do <em>not</em>
 * disqualify a low hand.
 *
 * <p><strong>Comparison</strong>: lower is better.  Compare from
 * {@code lowRanks[0]} (the highest of the five low-card ranks) downward.
 * The hand with the smaller value at the first differing position wins.
 * A-2-3-4-5 ("the wheel") gives {@code lowRanks = [5,4,3,2,1]} and is the
 * best possible low.
 *
 * @param bestFive  the 5 cards forming this low hand
 * @param lowRanks  5 card ranks sorted <em>descending</em>, with ace = 1
 *                  (e.g. A-2-3-4-8 → [8,4,3,2,1])
 */
public record LowHandResult(List<Card> bestFive, int[] lowRanks)
        implements Comparable<LowHandResult> {

    /**
     * Lower is better: compare from index 0 (highest of the low-card ranks)
     * downward.  Returns a positive number if {@code this} is a better (lower)
     * hand than {@code other}.
     */
    @Override
    public int compareTo(LowHandResult other) {
        int len = Math.min(this.lowRanks.length, other.lowRanks.length);
        for (int i = 0; i < len; i++) {
            // Lower rank value wins — so a smaller value here is "greater" in the
            // Comparable sense (better hand).
            int cmp = Integer.compare(other.lowRanks[i], this.lowRanks[i]);
            if (cmp != 0) return cmp;
        }
        return Integer.compare(other.lowRanks.length, this.lowRanks.length);
    }

    /**
     * Human-readable description from low card to high card,
     * e.g. "A-2-3-4-7".
     */
    public String description() {
        StringBuilder sb = new StringBuilder();
        for (int i = lowRanks.length - 1; i >= 0; i--) {
            if (!sb.isEmpty()) sb.append('-');
            sb.append(rankName(lowRanks[i]));
        }
        return sb.toString();
    }

    private static String rankName(int r) {
        return switch (r) {
            case 1  -> "A";
            case 2  -> "2";
            case 3  -> "3";
            case 4  -> "4";
            case 5  -> "5";
            case 6  -> "6";
            case 7  -> "7";
            case 8  -> "8";
            default -> String.valueOf(r);
        };
    }

    // Records use reference equality for arrays by default; override for value equality.

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof LowHandResult other)) return false;
        return bestFive.equals(other.bestFive) && Arrays.equals(lowRanks, other.lowRanks);
    }

    @Override
    public int hashCode() {
        int result = bestFive.hashCode();
        result = 31 * result + Arrays.hashCode(lowRanks);
        return result;
    }

    @Override
    public String toString() {
        return "LowHand(" + description() + ")";
    }
}
