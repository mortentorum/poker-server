package com.poker.engine.game;

import com.poker.engine.card.Card;

import java.util.List;
import java.util.Map;
import java.util.Set;


/**
 * A filtered snapshot of the game state as seen by one specific player.
 *
 * <p>This is the security boundary: the requesting player sees their own hole
 * cards in full; other players' hole cards are hidden until showdown.
 *
 * @param playerId             ID of the player this view is for
 * @param myHoleCards          this player's own hole cards
 * @param players              all players (other players' hole cards are hidden unless showdown)
 * @param communityCards       community cards dealt so far
 * @param pot                  total chips in the pot
 * @param stage                current game stage
 * @param currentPlayerId      whose turn it is ({@code null} when no action is pending)
 * @param validActions         legal actions for this player (empty if not their turn)
 * @param handNumber           hand number within this session
 * @param streetBet            current bet level for this street (0 = no bet yet)
 * @param playerBets           each player's total contribution to the pot this street
 * @param lastActions          last action text per player this street (e.g. "Check", "Bet 20")
 * @param raiseBounds          min/max raise bounds for this player when RAISE is valid;
 *                             {@code null} when RAISE is not a valid action
 * @param myCurrentHighHand    name of this player's current best high hand (e.g. "TWO_PAIR"),
 *                             or {@code null} when not enough community cards are dealt yet
 * @param myCurrentLowHand     description of this player's current best qualifying low hand
 *                             (Hi-Lo games only), or {@code null} when none qualifies or N/A
 * @param starBoard            3×3 community card grid for Star games; {@code null} for all
 *                             other variants.  Inner lists use {@code null} for undealt cells.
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
        int handNumber,
        int streetBet,
        Map<String, Integer> playerBets,
        Map<String, String> lastActions,
        RaiseBounds raiseBounds,
        String myCurrentHighHand,
        String myCurrentLowHand,
        List<List<Card>> starBoard) {}
