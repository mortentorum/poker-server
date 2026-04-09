package com.poker.engine.game;

import com.poker.engine.card.Card;
import com.poker.engine.card.Deck;
import com.poker.engine.eval.HandResult;
import com.poker.engine.eval.LowHandResult;

import java.util.List;
import java.util.Optional;

/** Defines the rules for a specific poker variant. */
public interface GameVariant {

    /** Display name of this variant (e.g. "Texas Hold'em", "Omaha Hi-Lo"). */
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
     * Evaluates the best <em>high</em> hand a player can make from their hole
     * cards and the shared community cards.
     */
    HandResult evaluateHand(List<Card> holeCards, List<Card> communityCards);

    /** The stages at which a betting round is held, in order. */
    List<GameStage> bettingRounds();

    // ── Phase 3 additions ────────────────────────────────────────────────────

    /** The betting structure used by this variant (NO_LIMIT or POT_LIMIT). */
    BettingStructure bettingStructure();

    /**
     * {@code true} for Hi-Lo variants that split the pot between the best high
     * hand and the best qualifying low hand.
     */
    boolean isHiLo();

    /**
     * Maximum number of players allowed at the table for this variant,
     * determined by deck-exhaustion constraints.
     */
    int maxPlayers();

    /**
     * Evaluates the best qualifying low hand for Hi-Lo variants, or returns
     * {@link Optional#empty()} for high-only variants (default implementation).
     *
     * <p>A qualifying low hand requires all 5 cards to be ranked 8 or below,
     * with no pairs.  Aces count as low.
     */
    default Optional<LowHandResult> evaluateLowHand(List<Card> holeCards,
                                                     List<Card> communityCards) {
        return Optional.empty();
    }

    /**
     * Returns a 2-D community card grid for variants that use a grid layout
     * (e.g. Star), or {@code null} for variants with a linear community layout
     * (Texas Hold'em, Omaha).
     *
     * <p>Each inner list represents one row; {@code null} elements indicate
     * positions that have not yet been dealt.
     */
    default List<List<Card>> communityGrid(List<Card> communityCards) {
        return null;
    }
}
