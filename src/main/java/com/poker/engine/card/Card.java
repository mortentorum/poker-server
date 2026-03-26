package com.poker.engine.card;

/**
 * An immutable playing card. Natural order is rank-first, then suit.
 */
public record Card(Rank rank, Suit suit) implements Comparable<Card> {

    @Override
    public String toString() {
        return rank.toString() + suit.toString();
    }

    /** Sort by rank first, then by suit (both ascending). */
    @Override
    public int compareTo(Card other) {
        int rankCmp = this.rank.compareTo(other.rank);
        return rankCmp != 0 ? rankCmp : this.suit.compareTo(other.suit);
    }
}
