package com.poker.engine.game;

import com.poker.engine.card.Card;
import com.poker.engine.card.Deck;
import com.poker.engine.eval.HandResult;
import com.poker.engine.eval.LowHandResult;
import com.poker.engine.eval.OmahaHandEvaluator;

import java.util.List;
import java.util.Optional;

/**
 * Covers all six Omaha variants (Omaha 4/5/6, high-only and Hi-Lo).
 *
 * <p>Community card dealing is identical to Texas Hold'em: burn + 3 on the
 * flop, burn + 1 on turn and river.  The key difference is hand evaluation:
 * players must use <em>exactly 2</em> hole cards and <em>exactly 3</em>
 * community cards.
 *
 * <p>All Omaha variants use pot-limit betting.
 *
 * <p>Maximum players are deck-constrained:
 * <ul>
 *   <li>Omaha (4 cards) → 10 players</li>
 *   <li>Omaha 5          →  8 players</li>
 *   <li>Omaha 6          →  7 players</li>
 * </ul>
 * Formula: {@code (52 - 8 burns/community) / holeCardCount}.
 */
public final class OmahaVariant implements GameVariant {

    private final int     holeCardCount;
    private final boolean hiLo;

    /**
     * @param holeCardCount number of hole cards (4, 5, or 6)
     * @param hiLo          {@code true} for Hi-Lo variants
     */
    public OmahaVariant(int holeCardCount, boolean hiLo) {
        if (holeCardCount < 4 || holeCardCount > 6) {
            throw new IllegalArgumentException(
                    "Omaha requires 4, 5, or 6 hole cards; got " + holeCardCount);
        }
        this.holeCardCount = holeCardCount;
        this.hiLo          = hiLo;
    }

    @Override
    public String name() {
        String base = "Omaha" + (holeCardCount > 4 ? " " + holeCardCount : "");
        return hiLo ? base + " Hi-Lo" : base;
    }

    @Override
    public int holeCardCount() {
        return holeCardCount;
    }

    @Override
    public List<Card> dealHoleCards(Deck deck) {
        return deck.deal(holeCardCount);
    }

    /** Same burn-then-deal pattern as Texas Hold'em. */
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

    /** Best high hand using exactly 2 hole cards + 3 community cards. */
    @Override
    public HandResult evaluateHand(List<Card> holeCards, List<Card> communityCards) {
        return OmahaHandEvaluator.evaluateHigh(holeCards, communityCards);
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
        return hiLo;
    }

    /**
     * Deck-constrained max players: {@code (52 - 8) / holeCardCount}.
     * The 8 non-hole cards are 5 community cards + 3 burn cards.
     */
    @Override
    public int maxPlayers() {
        // Formula: (52 - 5 board - 3 burns) / holeCardCount, capped at 10 for 4-card Omaha
        // by convention (matches standard table sizes).
        return Math.min(10, (52 - 8) / holeCardCount);
    }

    /**
     * For Hi-Lo variants: evaluates the best qualifying low hand.
     * Returns empty for high-only variants.
     */
    @Override
    public Optional<LowHandResult> evaluateLowHand(List<Card> holeCards,
                                                    List<Card> communityCards) {
        if (!hiLo) return Optional.empty();
        return OmahaHandEvaluator.evaluateLow(holeCards, communityCards);
    }
}
