package com.poker.engine.eval;

import com.poker.engine.card.Card;

import java.util.Arrays;
import java.util.List;

/**
 * The result of evaluating a poker hand.
 *
 * @param rank        the hand category
 * @param bestFive    the five cards that form this hand (sorted descending)
 * @param tiebreakers rank ordinals used to break ties within the same category
 */
public record HandResult(HandRank rank, List<Card> bestFive, int[] tiebreakers)
        implements Comparable<HandResult> {

    /**
     * Compares by hand rank first; if equal, compares tiebreaker arrays
     * element-by-element.
     */
    @Override
    public int compareTo(HandResult other) {
        int rankCmp = this.rank.compareTo(other.rank);
        if (rankCmp != 0) return rankCmp;

        int len = Math.min(this.tiebreakers.length, other.tiebreakers.length);
        for (int i = 0; i < len; i++) {
            int cmp = Integer.compare(this.tiebreakers[i], other.tiebreakers[i]);
            if (cmp != 0) return cmp;
        }
        return Integer.compare(this.tiebreakers.length, other.tiebreakers.length);
    }

    // Records use reference equality for arrays by default; override to compare by value.

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof HandResult other)) return false;
        return rank == other.rank
                && bestFive.equals(other.bestFive)
                && Arrays.equals(tiebreakers, other.tiebreakers);
    }

    @Override
    public int hashCode() {
        int result = rank.hashCode();
        result = 31 * result + bestFive.hashCode();
        result = 31 * result + Arrays.hashCode(tiebreakers);
        return result;
    }

    @Override
    public String toString() {
        return rank + " " + bestFive + " tb=" + Arrays.toString(tiebreakers);
    }
}
