package com.poker.engine.game;

/**
 * Immutable configuration for a game session.
 *
 * @param startingChips chips each player starts with
 * @param smallBlind    small blind amount
 * @param bigBlind      big blind amount
 */
public record GameConfig(int startingChips, int smallBlind, int bigBlind) {

    public GameConfig {
        if (startingChips <= 0) throw new IllegalArgumentException("startingChips must be > 0");
        if (smallBlind  <= 0)  throw new IllegalArgumentException("smallBlind must be > 0");
        if (bigBlind    <= 0)  throw new IllegalArgumentException("bigBlind must be > 0");
        if (bigBlind < smallBlind) throw new IllegalArgumentException("bigBlind must be >= smallBlind");
    }
}
