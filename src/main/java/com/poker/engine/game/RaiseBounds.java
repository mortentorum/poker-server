package com.poker.engine.game;

/**
 * The minimum and maximum total bet amounts available to the current player
 * when making a raise or opening bet.
 *
 * <p>Both values are <em>total bet levels</em> — the amount the player wants
 * to set as the new street bet, not incremental chip amounts.  The frontend
 * uses these as the slider bounds for the raise widget.
 *
 * @param minRaiseTo  smallest legal raise (current bet + last raise increment)
 * @param maxRaiseTo  largest legal raise (all-in for NO_LIMIT; pot-limit
 *                    formula for POT_LIMIT, capped at all-in)
 */
public record RaiseBounds(int minRaiseTo, int maxRaiseTo) {}
