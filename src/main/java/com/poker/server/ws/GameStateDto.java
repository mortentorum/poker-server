package com.poker.server.ws;

import com.poker.engine.card.Card;
import com.poker.engine.game.GameStateView;
import com.poker.engine.game.PlayerAction;
import com.poker.engine.game.PlayerView;

import java.util.List;

/**
 * Wire representation of {@link GameStateView} sent over WebSocket.
 *
 * <p>Converts engine types that don't serialise cleanly to JSON:
 * <ul>
 *   <li>{@code validActions} — {@code Set<PlayerAction>} → {@code List<String>}</li>
 *   <li>{@code stage}        — {@code GameStage} enum    → plain {@code String}</li>
 *   <li>{@code players}      — adds {@code seatNumber} and {@code currentBet}</li>
 * </ul>
 */
public record GameStateDto(
        String playerId,
        List<Card> myHoleCards,
        List<PlayerViewDto> players,
        List<Card> communityCards,
        int pot,
        String stage,
        String currentPlayerId,
        List<String> validActions,
        int handNumber,
        int dealerSeatIndex
) {
    public static GameStateDto from(GameStateView view, int dealerSeatIndex) {
        List<PlayerView> pvs = view.players();
        List<PlayerViewDto> playerDtos = new java.util.ArrayList<>(pvs.size());
        for (int i = 0; i < pvs.size(); i++) {
            playerDtos.add(PlayerViewDto.from(pvs.get(i), i));
        }

        List<String> actions = view.validActions().stream()
                .map(GameStateDto::actionName)
                .toList();

        return new GameStateDto(
                view.playerId(),
                view.myHoleCards(),
                playerDtos,
                view.communityCards(),
                view.pot(),
                view.stage().name(),
                view.currentPlayerId(),
                actions,
                view.handNumber(),
                dealerSeatIndex
        );
    }

    private static String actionName(PlayerAction action) {
        return switch (action) {
            case PlayerAction.Fold _  -> "FOLD";
            case PlayerAction.Check _ -> "CHECK";
            case PlayerAction.Call _  -> "CALL";
            case PlayerAction.Raise _ -> "RAISE";
            case PlayerAction.AllIn _  -> "ALL_IN";
        };
    }
}
