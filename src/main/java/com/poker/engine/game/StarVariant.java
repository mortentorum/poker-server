package com.poker.engine.game;

import com.poker.engine.card.Card;
import com.poker.engine.card.Deck;
import com.poker.engine.eval.HandResult;
import com.poker.engine.eval.StarHandEvaluator;

import java.util.List;

/**
 * The Star poker variant.
 *
 * <p>Nine community cards are arranged in a 3×3 grid and revealed across three
 * stages:
 * <ul>
 *   <li><b>Flop</b>  — 1 card: the centre [1,1]</li>
 *   <li><b>Turn</b>  — 4 cards: the four corners</li>
 *   <li><b>River</b> — 4 cards: the four edges (completing the grid)</li>
 * </ul>
 *
 * <p>Players hold {@code holeCardCount} hole cards and form a 5-card hand using
 * <em>exactly 2</em> hole cards and all 3 cards from one of the 8 grid lines
 * (rows, columns, or diagonals).  The best hand across all valid combinations
 * is used.
 *
 * <p>Betting is pot-limit across four rounds (pre-flop, flop, turn, river).
 *
 * <h3>Community card ordering</h3>
 * The flat {@code communityCards} list accumulated by {@code GameSession} follows
 * the canonical dealing order used by {@link StarBoard#fromOrderedList}:
 * index 0 = centre, 1–4 = corners, 5–8 = edges.  Both
 * {@link #evaluateHand} and {@link #communityGrid} rely on this invariant.
 */
public final class StarVariant implements GameVariant {

    private final int holeCardCount;

    /**
     * @param holeCardCount number of hole cards per player (4 for the base variant)
     * @throws IllegalArgumentException if {@code holeCardCount} is less than 4
     */
    public StarVariant(int holeCardCount) {
        if (holeCardCount < 4) {
            throw new IllegalArgumentException(
                    "Star requires at least 4 hole cards; got " + holeCardCount);
        }
        this.holeCardCount = holeCardCount;
    }

    @Override
    public String name() {
        return holeCardCount > 4 ? "Star " + holeCardCount : "Star";
    }

    @Override
    public int holeCardCount() {
        return holeCardCount;
    }

    @Override
    public List<Card> dealHoleCards(Deck deck) {
        return deck.deal(holeCardCount);
    }

    /**
     * Deals community cards for the given stage, burning one card first.
     *
     * <ul>
     *   <li>FLOP  → 1 card  (centre)</li>
     *   <li>TURN  → 4 cards (corners: TL, TR, BL, BR)</li>
     *   <li>RIVER → 4 cards (edges: top, left, right, bottom)</li>
     * </ul>
     *
     * <p>The returned cards are in the same fixed sub-order that
     * {@link StarBoard#fromOrderedList} expects, so concatenating the results
     * of successive calls produces the full canonical list.
     */
    @Override
    public List<Card> dealCommunityCards(Deck deck, GameStage stage) {
        return switch (stage) {
            case FLOP  -> { deck.deal(); yield deck.deal(1); }
            case TURN  -> { deck.deal(); yield deck.deal(4); }
            case RIVER -> { deck.deal(); yield deck.deal(4); }
            default    -> List.of();
        };
    }

    /**
     * Evaluates the best high hand using exactly 2 hole cards and all 3 cards
     * from one of the available grid lines.
     *
     * @throws IllegalStateException if the board has no complete lines yet
     *                               (only centre dealt — no evaluation possible)
     */
    @Override
    public HandResult evaluateHand(List<Card> holeCards, List<Card> communityCards) {
        StarBoard board = StarBoard.fromOrderedList(communityCards);
        return StarHandEvaluator.evaluate(holeCards, board);
    }

    @Override
    public List<GameStage> bettingRounds() {
        return List.of(GameStage.PRE_FLOP, GameStage.FLOP, GameStage.TURN, GameStage.RIVER);
    }

    @Override
    public BettingStructure bettingStructure() {
        return BettingStructure.POT_LIMIT;
    }

    @Override
    public boolean isHiLo() {
        return false;
    }

    /**
     * Maximum players: deck size minus board cards (9) and burns (3) divided by
     * hole card count.  With 4 hole cards this gives 10.
     */
    @Override
    public int maxPlayers() {
        return (52 - 9 - 3) / holeCardCount;
    }

    /**
     * Returns the 3×3 community card grid reconstructed from the flat community
     * card list in canonical dealing order.
     *
     * <p>Undealt positions are represented as {@code null} in the inner lists,
     * allowing the frontend to render an in-progress grid.
     */
    @Override
    public List<List<Card>> communityGrid(List<Card> communityCards) {
        return StarBoard.fromOrderedList(communityCards).getGrid();
    }
}
