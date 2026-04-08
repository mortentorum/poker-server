package com.poker.engine.game;

/** The betting structure that governs maximum raise sizes. */
public enum BettingStructure {
    /** No upper bound on raises — a player may bet any amount up to their stack. */
    NO_LIMIT,

    /**
     * Maximum raise is limited to the current pot size after calling.
     * Formula: {@code maxRaiseTo = callAmount + (totalPot + callAmount)},
     * where {@code totalPot} includes all bets placed in the current and
     * previous streets.
     */
    POT_LIMIT
}
