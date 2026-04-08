package com.poker.engine.game;

import com.poker.engine.card.Card;
import com.poker.engine.card.Deck;
import com.poker.engine.card.Rank;
import com.poker.engine.card.Suit;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.*;

class OmahaVariantTest {

    private static Card c(Rank r, Suit s) { return new Card(r, s); }

    // ── Constructor validation ────────────────────────────────────────────────

    @Test
    void rejectsInvalidHoleCardCount() {
        assertThatThrownBy(() -> new OmahaVariant(3, false))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new OmahaVariant(7, false))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void acceptsValidHoleCardCounts() {
        assertThatCode(() -> new OmahaVariant(4, false)).doesNotThrowAnyException();
        assertThatCode(() -> new OmahaVariant(5, false)).doesNotThrowAnyException();
        assertThatCode(() -> new OmahaVariant(6, false)).doesNotThrowAnyException();
    }

    // ── Hole card dealing ─────────────────────────────────────────────────────

    @Test
    void omaha4_deals4HoleCards() {
        OmahaVariant v = new OmahaVariant(4, false);
        Deck deck = new Deck(42L);
        deck.shuffle();
        List<Card> hole = v.dealHoleCards(deck);
        assertThat(hole).hasSize(4);
    }

    @Test
    void omaha5_deals5HoleCards() {
        OmahaVariant v = new OmahaVariant(5, false);
        Deck deck = new Deck(42L);
        deck.shuffle();
        assertThat(v.dealHoleCards(deck)).hasSize(5);
    }

    @Test
    void omaha6_deals6HoleCards() {
        OmahaVariant v = new OmahaVariant(6, false);
        Deck deck = new Deck(42L);
        deck.shuffle();
        assertThat(v.dealHoleCards(deck)).hasSize(6);
    }

    // ── Community card dealing ─────────────────────────────────────────────────

    @Test
    void communityCardsDeal_burnPattern() {
        OmahaVariant v = new OmahaVariant(4, false);
        Deck deck = new Deck(42L);
        deck.shuffle();

        // Consume some cards first (simulating hole card dealing for 2 players)
        deck.deal(8); // 2 × 4 hole cards

        List<Card> flop = v.dealCommunityCards(deck, GameStage.FLOP);
        assertThat(flop).hasSize(3); // burn + 3

        List<Card> turn = v.dealCommunityCards(deck, GameStage.TURN);
        assertThat(turn).hasSize(1); // burn + 1

        List<Card> river = v.dealCommunityCards(deck, GameStage.RIVER);
        assertThat(river).hasSize(1); // burn + 1
    }

    @Test
    void communityCards_preFlop_returnsEmpty() {
        OmahaVariant v = new OmahaVariant(4, false);
        Deck deck = new Deck(42L);
        deck.shuffle();
        assertThat(v.dealCommunityCards(deck, GameStage.PRE_FLOP)).isEmpty();
    }

    // ── Betting structure ─────────────────────────────────────────────────────

    @Test
    void allOmahaVariantsArePotLimit() {
        for (int n = 4; n <= 6; n++) {
            assertThat(new OmahaVariant(n, false).bettingStructure())
                    .isEqualTo(BettingStructure.POT_LIMIT);
            assertThat(new OmahaVariant(n, true).bettingStructure())
                    .isEqualTo(BettingStructure.POT_LIMIT);
        }
    }

    // ── Hi-Lo flag ────────────────────────────────────────────────────────────

    @Test
    void highOnlyVariant_isHiLoFalse() {
        assertThat(new OmahaVariant(4, false).isHiLo()).isFalse();
    }

    @Test
    void hiLoVariant_isHiLoTrue() {
        assertThat(new OmahaVariant(4, true).isHiLo()).isTrue();
    }

    @Test
    void highOnlyVariant_evaluateLowHandReturnsEmpty() {
        OmahaVariant v = new OmahaVariant(4, false);
        List<Card> hole = List.of(
                c(Rank.ACE, Suit.SPADES), c(Rank.TWO, Suit.HEARTS),
                c(Rank.THREE, Suit.CLUBS), c(Rank.FOUR, Suit.DIAMONDS));
        List<Card> community = List.of(
                c(Rank.FIVE, Suit.SPADES), c(Rank.SIX, Suit.HEARTS),
                c(Rank.SEVEN, Suit.CLUBS), c(Rank.EIGHT, Suit.DIAMONDS),
                c(Rank.NINE, Suit.SPADES));
        assertThat(v.evaluateLowHand(hole, community)).isEmpty();
    }

    @Test
    void hiLoVariant_evaluateLowHandReturnsResult() {
        OmahaVariant v = new OmahaVariant(4, true);
        List<Card> hole = List.of(
                c(Rank.ACE,  Suit.SPADES),
                c(Rank.TWO,  Suit.HEARTS),
                c(Rank.NINE, Suit.CLUBS),
                c(Rank.KING, Suit.DIAMONDS));
        List<Card> community = List.of(
                c(Rank.THREE, Suit.SPADES),
                c(Rank.FOUR,  Suit.HEARTS),
                c(Rank.FIVE,  Suit.CLUBS),
                c(Rank.JACK,  Suit.DIAMONDS),
                c(Rank.QUEEN, Suit.SPADES));
        assertThat(v.evaluateLowHand(hole, community)).isPresent();
    }

    // ── Max players ───────────────────────────────────────────────────────────

    @Test
    void maxPlayers_4HoleCards() {
        assertThat(new OmahaVariant(4, false).maxPlayers()).isEqualTo(10); // capped at 10 by convention
    }

    @Test
    void maxPlayers_5HoleCards() {
        assertThat(new OmahaVariant(5, false).maxPlayers()).isEqualTo(8); // (52-8)/5 = 8
    }

    @Test
    void maxPlayers_6HoleCards() {
        assertThat(new OmahaVariant(6, false).maxPlayers()).isEqualTo(7); // (52-8)/6 = 7
    }

    // ── Names ─────────────────────────────────────────────────────────────────

    @Test
    void names() {
        assertThat(new OmahaVariant(4, false).name()).isEqualTo("Omaha");
        assertThat(new OmahaVariant(5, false).name()).isEqualTo("Omaha 5");
        assertThat(new OmahaVariant(6, false).name()).isEqualTo("Omaha 6");
        assertThat(new OmahaVariant(4, true).name()).isEqualTo("Omaha Hi-Lo");
        assertThat(new OmahaVariant(5, true).name()).isEqualTo("Omaha 5 Hi-Lo");
        assertThat(new OmahaVariant(6, true).name()).isEqualTo("Omaha 6 Hi-Lo");
    }

    // ── Betting rounds ────────────────────────────────────────────────────────

    @Test
    void bettingRoundsMatchHoldem() {
        OmahaVariant v = new OmahaVariant(4, false);
        assertThat(v.bettingRounds())
                .containsExactly(GameStage.PRE_FLOP, GameStage.FLOP, GameStage.TURN, GameStage.RIVER);
    }

    // ── VariantRegistry ────────────────────────────────────────────────────────

    @Test
    void registryContainsAllVariants() {
        assertThat(VariantRegistry.availableKeys()).contains(
                "TEXAS_HOLDEM", "OMAHA", "OMAHA_5", "OMAHA_6",
                "OMAHA_HILO", "OMAHA_5_HILO", "OMAHA_6_HILO");
    }

    @Test
    void registryGetUnknownThrows() {
        assertThatThrownBy(() -> VariantRegistry.get("UNKNOWN"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void registryGetTexasHoldem() {
        GameVariant v = VariantRegistry.get("TEXAS_HOLDEM");
        assertThat(v).isInstanceOf(TexasHoldemVariant.class);
        assertThat(v.bettingStructure()).isEqualTo(BettingStructure.NO_LIMIT);
        assertThat(v.isHiLo()).isFalse();
    }

    @Test
    void texasHoldemVariant_newMethods() {
        TexasHoldemVariant v = new TexasHoldemVariant();
        assertThat(v.bettingStructure()).isEqualTo(BettingStructure.NO_LIMIT);
        assertThat(v.isHiLo()).isFalse();
        assertThat(v.maxPlayers()).isEqualTo(10);
        assertThat(v.evaluateLowHand(List.of(), List.of())).isEmpty();
    }
}
