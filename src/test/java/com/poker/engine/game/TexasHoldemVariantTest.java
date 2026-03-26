package com.poker.engine.game;

import com.poker.engine.card.Deck;
import com.poker.engine.card.Rank;
import com.poker.engine.card.Suit;
import com.poker.engine.card.Card;
import com.poker.engine.eval.HandRank;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.*;

class TexasHoldemVariantTest {

    private TexasHoldemVariant variant;
    private Deck deck;

    @BeforeEach
    void setUp() {
        variant = new TexasHoldemVariant();
        deck = new Deck(0L);
        deck.shuffle();
    }

    // ── Card counts ───────────────────────────────────────────────────────────

    @Test
    void holeCardCountIsTwo() {
        assertThat(variant.holeCardCount()).isEqualTo(2);
    }

    @Test
    void dealHoleCardsReturnsTwoCards() {
        List<Card> hole = variant.dealHoleCards(deck);
        assertThat(hole).hasSize(2);
    }

    @Test
    void flopDealsThreeCommunityCards() {
        int before = deck.remaining();
        List<Card> flop = variant.dealCommunityCards(deck, GameStage.FLOP);
        assertThat(flop).hasSize(3);
        // 1 burn + 3 community = 4 cards consumed
        assertThat(deck.remaining()).isEqualTo(before - 4);
    }

    @Test
    void turnDealsOneCommunityCard() {
        int before = deck.remaining();
        List<Card> turn = variant.dealCommunityCards(deck, GameStage.TURN);
        assertThat(turn).hasSize(1);
        // 1 burn + 1 community = 2 cards consumed
        assertThat(deck.remaining()).isEqualTo(before - 2);
    }

    @Test
    void riverDealsOneCommunityCard() {
        int before = deck.remaining();
        List<Card> river = variant.dealCommunityCards(deck, GameStage.RIVER);
        assertThat(river).hasSize(1);
        assertThat(deck.remaining()).isEqualTo(before - 2);
    }

    @Test
    void preAndShowdownStagesReturnEmptyList() {
        assertThat(variant.dealCommunityCards(deck, GameStage.PRE_FLOP)).isEmpty();
        assertThat(variant.dealCommunityCards(deck, GameStage.SHOWDOWN)).isEmpty();
    }

    // ── Burn cards consumed ───────────────────────────────────────────────────

    @Test
    void burnCardsAreConsumedFromDeck() {
        // Deal hole cards for 2 players first (4 cards)
        variant.dealHoleCards(deck);
        variant.dealHoleCards(deck);
        int afterHole = deck.remaining(); // should be 48

        variant.dealCommunityCards(deck, GameStage.FLOP);
        int afterFlop = deck.remaining();
        assertThat(afterFlop).isEqualTo(afterHole - 4); // 1 burn + 3 flop

        variant.dealCommunityCards(deck, GameStage.TURN);
        assertThat(deck.remaining()).isEqualTo(afterFlop - 2); // 1 burn + 1 turn
    }

    // ── Hand evaluation with 2 hole + 5 community ─────────────────────────────

    @Test
    void evaluateHandWithRoyalFlush() {
        List<Card> hole = List.of(
                new Card(Rank.ACE,  Suit.SPADES),
                new Card(Rank.KING, Suit.SPADES));
        List<Card> community = List.of(
                new Card(Rank.QUEEN, Suit.SPADES),
                new Card(Rank.JACK,  Suit.SPADES),
                new Card(Rank.TEN,   Suit.SPADES),
                new Card(Rank.TWO,   Suit.HEARTS),
                new Card(Rank.THREE, Suit.CLUBS));

        var result = variant.evaluateHand(hole, community);
        assertThat(result.rank()).isEqualTo(HandRank.ROYAL_FLUSH);
    }

    @Test
    void evaluateHandPicksBestFiveFromSeven() {
        // Hole gives pair of aces; community provides a flush — flush should win
        List<Card> hole = List.of(
                new Card(Rank.ACE,  Suit.HEARTS),
                new Card(Rank.ACE,  Suit.DIAMONDS));
        List<Card> community = List.of(
                new Card(Rank.KING,  Suit.HEARTS),
                new Card(Rank.JACK,  Suit.HEARTS),
                new Card(Rank.NINE,  Suit.HEARTS),
                new Card(Rank.SIX,   Suit.HEARTS),
                new Card(Rank.TWO,   Suit.CLUBS));

        var result = variant.evaluateHand(hole, community);
        assertThat(result.rank()).isEqualTo(HandRank.FLUSH);
    }

    // ── Betting rounds ────────────────────────────────────────────────────────

    @Test
    void bettingRoundsArePreFlopFlopTurnRiver() {
        assertThat(variant.bettingRounds())
                .containsExactly(GameStage.PRE_FLOP, GameStage.FLOP,
                                 GameStage.TURN,     GameStage.RIVER);
    }
}
