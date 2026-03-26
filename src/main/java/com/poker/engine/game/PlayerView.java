package com.poker.engine.game;

import com.poker.engine.card.Card;

import java.util.List;

/**
 * A read-only snapshot of another player as seen from a particular player's
 * perspective.
 *
 * <p>Hole cards are only included at showdown; otherwise {@code holeCards} is
 * an empty list (information hiding).
 *
 * @param id        player ID
 * @param name      display name
 * @param chips     current chip count
 * @param folded    whether the player has folded this hand
 * @param allIn     whether the player is all-in
 * @param cardCount number of hole cards held (visible at all stages)
 * @param holeCards actual hole cards — non-empty only at showdown
 */
public record PlayerView(
        String id,
        String name,
        int chips,
        boolean folded,
        boolean allIn,
        int cardCount,
        List<Card> holeCards) {}
