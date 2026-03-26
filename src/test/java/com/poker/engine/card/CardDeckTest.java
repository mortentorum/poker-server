package com.poker.engine.card;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;

import static org.assertj.core.api.Assertions.*;

class CardDeckTest {

    // ── Card ─────────────────────────────────────────────────────────────────

    @Test
    void cardToStringFormatsCorrectly() {
        assertThat(new Card(Rank.ACE,   Suit.SPADES).toString()).isEqualTo("A♠");
        assertThat(new Card(Rank.TEN,   Suit.HEARTS).toString()).isEqualTo("10♥");
        assertThat(new Card(Rank.TWO,   Suit.CLUBS).toString()).isEqualTo("2♣");
        assertThat(new Card(Rank.KING,  Suit.DIAMONDS).toString()).isEqualTo("K♦");
    }

    @Test
    void cardCompareByRankThenSuit() {
        Card aceSpades    = new Card(Rank.ACE, Suit.SPADES);
        Card aceHearts    = new Card(Rank.ACE, Suit.HEARTS);
        Card kingSpades   = new Card(Rank.KING, Suit.SPADES);

        assertThat(aceSpades).isGreaterThan(kingSpades);   // higher rank wins
        assertThat(aceSpades).isGreaterThan(aceHearts);    // same rank, SPADES > HEARTS
        assertThat(aceHearts).isLessThan(aceSpades);
        assertThat(aceSpades.compareTo(aceSpades)).isZero();
    }

    // ── Deck ─────────────────────────────────────────────────────────────────

    @Test
    void freshDeckHas52UniqueCards() {
        Deck deck = new Deck(42L);
        deck.shuffle();

        List<Card> all = deck.deal(52);
        assertThat(all).hasSize(52);
        assertThat(new HashSet<>(all)).hasSize(52); // all unique
    }

    @Test
    void dealReducesRemainingCount() {
        Deck deck = new Deck(1L);
        deck.shuffle();

        assertThat(deck.remaining()).isEqualTo(52);
        deck.deal(5);
        assertThat(deck.remaining()).isEqualTo(47);
        deck.deal();
        assertThat(deck.remaining()).isEqualTo(46);
    }

    @Test
    void seededDeckProducesDeterministicOrder() {
        Deck d1 = new Deck(999L);
        d1.shuffle();
        List<Card> order1 = d1.deal(52);

        Deck d2 = new Deck(999L);
        d2.shuffle();
        List<Card> order2 = d2.deal(52);

        assertThat(order1).isEqualTo(order2);
    }

    @Test
    void differentSeedsProduceDifferentOrders() {
        Deck d1 = new Deck(1L);
        d1.shuffle();
        List<Card> order1 = d1.deal(52);

        Deck d2 = new Deck(2L);
        d2.shuffle();
        List<Card> order2 = d2.deal(52);

        assertThat(order1).isNotEqualTo(order2);
    }

    @Test
    void dealThrowsWhenDeckIsEmpty() {
        Deck deck = new Deck(7L);
        deck.shuffle();
        deck.deal(52);

        assertThatIllegalStateException().isThrownBy(deck::deal);
    }

    @Test
    void shuffleResetsDeck() {
        Deck deck = new Deck(5L);
        deck.shuffle();
        deck.deal(10);
        assertThat(deck.remaining()).isEqualTo(42);

        deck.shuffle(); // re-initialises to 52
        assertThat(deck.remaining()).isEqualTo(52);
    }
}
