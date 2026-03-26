package com.poker.engine.game;

/**
 * A sealed hierarchy of actions a player may take during a betting round.
 *
 * <p>Singleton instances are provided for the parameter-less actions.
 * Use {@link #raise(int)} to construct a raise with a specific total-bet amount.
 *
 * <p>The {@code amount} in {@link Raise} represents the <em>total</em> bet that
 * the player wants the round to reach — not the incremental raise size.
 */
public sealed interface PlayerAction
        permits PlayerAction.Fold,
                PlayerAction.Check,
                PlayerAction.Call,
                PlayerAction.Raise,
                PlayerAction.AllIn {

    record Fold()         implements PlayerAction {}
    record Check()        implements PlayerAction {}
    record Call()         implements PlayerAction {}
    record AllIn()        implements PlayerAction {}

    /**
     * Raise the bet to {@code amount} (total, not incremental).
     *
     * @param amount the total bet level this player wants to set
     */
    record Raise(int amount) implements PlayerAction {}

    // ── Singleton constants for parameter-less actions ───────────────────────

    Fold  FOLD    = new Fold();
    Check CHECK   = new Check();
    Call  CALL    = new Call();
    AllIn ALL_IN  = new AllIn();

    /** Factory for raises — use instead of {@code new Raise(amount)}. */
    static Raise raise(int amount) {
        return new Raise(amount);
    }
}
