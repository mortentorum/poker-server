package com.poker.engine.game;

/**
 * Immutable configuration for a game session.
 *
 * @param startingChips        chips each player starts with
 * @param smallBlind           small blind amount
 * @param bigBlind             big blind amount
 * @param actionTimeoutSeconds seconds a player has to act before auto check/fold (0 = disabled)
 */
public record GameConfig(int startingChips, int smallBlind, int bigBlind, int actionTimeoutSeconds) {

    /** Convenience constructor with no action timeout. */
    public GameConfig(int startingChips, int smallBlind, int bigBlind) {
        this(startingChips, smallBlind, bigBlind, 0);
    }

    public GameConfig {
        if (startingChips        <= 0) throw new IllegalArgumentException("startingChips must be > 0");
        if (smallBlind           <= 0) throw new IllegalArgumentException("smallBlind must be > 0");
        if (bigBlind             <= 0) throw new IllegalArgumentException("bigBlind must be > 0");
        if (bigBlind < smallBlind)     throw new IllegalArgumentException("bigBlind must be >= smallBlind");
        if (actionTimeoutSeconds <  0) throw new IllegalArgumentException("actionTimeoutSeconds must be >= 0");
    }
}
