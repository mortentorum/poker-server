package com.poker.server.ws;

import com.poker.engine.card.Card;
import com.poker.engine.game.GameStateView;
import com.poker.engine.game.PlayerAction;
import com.poker.engine.game.RaiseBounds;
import com.poker.engine.game.PlayerView;

import java.util.List;
import java.util.Map;

/**
 * Wire representation of {@link GameStateView} sent over WebSocket.
 *
 * <p>Converts engine types that don't serialise cleanly to JSON:
 * <ul>
 *   <li>{@code validActions} — {@code Set<PlayerAction>} → {@code List<String>}</li>
 *   <li>{@code stage}        — {@code GameStage} enum    → plain {@code String}</li>
 *   <li>{@code players}      — adds {@code seatNumber} and {@code currentBet}</li>
 *   <li>{@code raiseBounds}  — expanded into {@code minRaiseTo} / {@code maxRaiseTo}</li>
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
        int dealerSeatIndex,
        int streetBet,
        int minRaiseTo,
        int maxRaiseTo,
        Map<String, String> lastActions,
        long actionDeadlineMs,
        String myCurrentHighHand,
        String myCurrentLowHand,
        boolean potLimit,
        List<List<Card>> starBoard,
        /** Stable variant key for the current hand (e.g. "TEXAS_HOLDEM", "STAR"). */
        String variantKey,
        /** Human-readable variant name (e.g. "Texas Hold'em", "Star"). */
        String variantName
) {
    public static GameStateDto from(GameStateView view, int dealerSeatIndex,
                                    long actionDeadlineMs, boolean potLimit,
                                    String variantKey, String variantName,
                                    int handNumberOverride) {
        List<PlayerView> pvs = view.players();
        List<PlayerViewDto> playerDtos = new java.util.ArrayList<>(pvs.size());
        for (int i = 0; i < pvs.size(); i++) {
            PlayerView pv = pvs.get(i);
            int bet = view.playerBets().getOrDefault(pv.id(), 0);
            playerDtos.add(PlayerViewDto.from(pv, i, bet));
        }

        List<String> actions = view.validActions().stream()
                .map(GameStateDto::actionName)
                .toList();

        // Extract raise bounds (min and max total bet level)
        int minRaiseTo = 0;
        int maxRaiseTo = 0;
        RaiseBounds rb = view.raiseBounds();
        if (rb != null) {
            minRaiseTo = rb.minRaiseTo();
            maxRaiseTo = rb.maxRaiseTo();
        } else {
            // Fallback: extract minRaiseTo from the RAISE action if raiseBounds is null
            minRaiseTo = view.validActions().stream()
                    .filter(a -> a instanceof PlayerAction.Raise)
                    .mapToInt(a -> ((PlayerAction.Raise) a).amount())
                    .findFirst()
                    .orElse(0);
        }

        return new GameStateDto(
                view.playerId(),
                view.myHoleCards(),
                playerDtos,
                view.communityCards(),
                view.pot(),
                view.stage().name(),
                view.currentPlayerId(),
                actions,
                handNumberOverride,
                dealerSeatIndex,
                view.streetBet(),
                minRaiseTo,
                maxRaiseTo,
                view.lastActions(),
                actionDeadlineMs,
                view.myCurrentHighHand(),
                view.myCurrentLowHand(),
                potLimit,
                view.starBoard(),
                variantKey,
                variantName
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
