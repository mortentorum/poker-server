package com.poker.server.ws;

import com.poker.engine.card.Card;
import com.poker.engine.game.PlayerView;

import java.util.List;

/**
 * Wire representation of a player sent to the browser.
 *
 * <p>Adds {@code seatNumber} (the player's index in the seat order) and
 * {@code currentBet} (always 0 for now — the engine does not expose per-player
 * round contributions in the view layer) to the base {@link PlayerView}.
 */
public record PlayerViewDto(
        String id,
        String name,
        int chips,
        boolean folded,
        boolean allIn,
        int cardCount,
        List<Card> holeCards,
        int currentBet,
        int seatNumber
) {
    public static PlayerViewDto from(PlayerView view, int seatNumber, int currentBet) {
        return new PlayerViewDto(
                view.id(),
                view.name(),
                view.chips(),
                view.folded(),
                view.allIn(),
                view.cardCount(),
                view.holeCards(),
                currentBet,
                seatNumber
        );
    }
}
