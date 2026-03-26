package com.poker.engine.card;

/** The four card suits. */
public enum Suit {
    CLUBS, DIAMONDS, HEARTS, SPADES;

    @Override
    public String toString() {
        return switch (this) {
            case CLUBS    -> "♣";
            case DIAMONDS -> "♦";
            case HEARTS   -> "♥";
            case SPADES   -> "♠";
        };
    }
}
