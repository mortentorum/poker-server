package com.poker.engine.game;

import com.poker.engine.card.Card;

import java.util.List;
import java.util.Set;

/**
 * A filtered snapshot of the game state as seen by one specific player.
 *
 * <p>This is the security boundary: the requesting player sees their own hole
 * cards in full; other players' hole cards are hidden until showdown.
 *
 * @param playerId        ID of the player this view is for
 * @param myHoleCards     this player's own hole cards
 * @param players         all players (other players' hole cards are hidden unless showdown)
 * @param communityCards  community cards dealt so far
 * @param pot             total chips in the pot
 * @param stage           current game stage
 * @param currentPlayerId whose turn it is ({@code null} when no action is pending)
 * @param validActions    legal actions for this player (empty if not their turn)
 * @param handNumber      hand number within this session
 */
public record GameStateView(
        String playerId,
        List<Card> myHoleCards,
        List<PlayerView> players,
        List<Card> communityCards,
        int pot,
        GameStage stage,
        String currentPlayerId,
        Set<PlayerAction> validActions,
        int handNumber) {}
