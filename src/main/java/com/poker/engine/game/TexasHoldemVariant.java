package com.poker.engine.game;

import com.poker.engine.card.Card;
import com.poker.engine.card.Deck;
import com.poker.engine.eval.HandEvaluator;
import com.poker.engine.eval.HandResult;

import java.util.ArrayList;
import java.util.List;

/** Standard No-Limit Texas Hold'em rules. */
public final class TexasHoldemVariant implements GameVariant {

    @Override
    public String name() {
        return "Texas Hold'em";
    }

    @Override
    public int holeCardCount() {
        return 2;
    }

    /** Deals 2 hole cards directly (no burn card for hole cards). */
    @Override
    public List<Card> dealHoleCards(Deck deck) {
        return deck.deal(2);
    }

    /**
     * Burns one card then deals the correct number of community cards:
     * <ul>
     *   <li>FLOP  → 3 cards</li>
     *   <li>TURN  → 1 card</li>
     *   <li>RIVER → 1 card</li>
     *   <li>other → empty list</li>
     * </ul>
     */
    @Override
    public List<Card> dealCommunityCards(Deck deck, GameStage stage) {
        return switch (stage) {
            case FLOP -> {
                deck.deal(); // burn
                yield deck.deal(3);
            }
            case TURN -> {
                deck.deal(); // burn
                yield deck.deal(1);
            }
            case RIVER -> {
                deck.deal(); // burn
                yield deck.deal(1);
            }
            default -> List.of();
        };
    }

    /**
     * Combines hole cards and community cards (up to 7 total) and returns
     * the best 5-card hand via {@link HandEvaluator}.
     */
    @Override
    public HandResult evaluateHand(List<Card> holeCards, List<Card> communityCards) {
        List<Card> all = new ArrayList<>(holeCards.size() + communityCards.size());
        all.addAll(holeCards);
        all.addAll(communityCards);
        return HandEvaluator.evaluate(all);
    }

    @Override
    public List<GameStage> bettingRounds() {
        return List.of(GameStage.PRE_FLOP, GameStage.FLOP, GameStage.TURN, GameStage.RIVER);
    }

    @Override
    public BettingStructure bettingStructure() {
        return BettingStructure.NO_LIMIT;
    }

    @Override
    public boolean isHiLo() {
        return false;
    }

    /** Standard 10-player max for Texas Hold'em. */
    @Override
    public int maxPlayers() {
        return 10;
    }
}
