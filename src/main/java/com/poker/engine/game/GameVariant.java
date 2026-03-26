package com.poker.engine.game;

import com.poker.engine.card.Card;
import com.poker.engine.card.Deck;
import com.poker.engine.eval.HandResult;

import java.util.List;

/** Defines the rules for a specific poker variant. */
public interface GameVariant {

    /** Display name of this variant. */
    String name();

    /** Number of hole cards dealt to each player. */
    int holeCardCount();

    /** Deals one player's hole cards from the deck. */
    List<Card> dealHoleCards(Deck deck);

    /**
     * Deals community cards for the given stage.
     * Implementations should burn one card before dealing where appropriate.
     * Returns an empty list for stages that have no community cards.
     */
    List<Card> dealCommunityCards(Deck deck, GameStage stage);

    /**
     * Evaluates the best hand a player can make from their hole cards and the
     * shared community cards.
     */
    HandResult evaluateHand(List<Card> holeCards, List<Card> communityCards);

    /** The stages at which a betting round is held, in order. */
    List<GameStage> bettingRounds();
}
