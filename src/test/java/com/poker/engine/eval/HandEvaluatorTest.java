package com.poker.engine.eval;

import com.poker.engine.card.Card;
import com.poker.engine.card.Rank;
import com.poker.engine.card.Suit;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.*;

class HandEvaluatorTest {

    // ── Helpers ───────────────────────────────────────────────────────────────

    private static Card c(Rank r, Suit s) { return new Card(r, s); }

    // ── One test per hand rank ─────────────────────────────────────────────────

    @Test
    void detectsHighCard() {
        var result = HandEvaluator.evaluate(List.of(
                c(Rank.ACE,   Suit.SPADES),
                c(Rank.KING,  Suit.HEARTS),
                c(Rank.NINE,  Suit.CLUBS),
                c(Rank.SEVEN, Suit.DIAMONDS),
                c(Rank.TWO,   Suit.SPADES)));
        assertThat(result.rank()).isEqualTo(HandRank.HIGH_CARD);
    }

    @Test
    void detectsOnePair() {
        var result = HandEvaluator.evaluate(List.of(
                c(Rank.ACE,   Suit.SPADES),
                c(Rank.ACE,   Suit.HEARTS),
                c(Rank.KING,  Suit.CLUBS),
                c(Rank.NINE,  Suit.DIAMONDS),
                c(Rank.TWO,   Suit.SPADES)));
        assertThat(result.rank()).isEqualTo(HandRank.ONE_PAIR);
    }

    @Test
    void detectsTwoPair() {
        var result = HandEvaluator.evaluate(List.of(
                c(Rank.ACE,   Suit.SPADES),
                c(Rank.ACE,   Suit.HEARTS),
                c(Rank.KING,  Suit.CLUBS),
                c(Rank.KING,  Suit.DIAMONDS),
                c(Rank.TWO,   Suit.SPADES)));
        assertThat(result.rank()).isEqualTo(HandRank.TWO_PAIR);
    }

    @Test
    void detectsThreeOfAKind() {
        var result = HandEvaluator.evaluate(List.of(
                c(Rank.ACE,   Suit.SPADES),
                c(Rank.ACE,   Suit.HEARTS),
                c(Rank.ACE,   Suit.CLUBS),
                c(Rank.KING,  Suit.DIAMONDS),
                c(Rank.TWO,   Suit.SPADES)));
        assertThat(result.rank()).isEqualTo(HandRank.THREE_OF_A_KIND);
    }

    @Test
    void detectsStraight() {
        var result = HandEvaluator.evaluate(List.of(
                c(Rank.NINE, Suit.SPADES),
                c(Rank.EIGHT, Suit.HEARTS),
                c(Rank.SEVEN, Suit.CLUBS),
                c(Rank.SIX,   Suit.DIAMONDS),
                c(Rank.FIVE,  Suit.SPADES)));
        assertThat(result.rank()).isEqualTo(HandRank.STRAIGHT);
    }

    @Test
    void detectsFlush() {
        var result = HandEvaluator.evaluate(List.of(
                c(Rank.ACE,   Suit.HEARTS),
                c(Rank.JACK,  Suit.HEARTS),
                c(Rank.NINE,  Suit.HEARTS),
                c(Rank.SIX,   Suit.HEARTS),
                c(Rank.TWO,   Suit.HEARTS)));
        assertThat(result.rank()).isEqualTo(HandRank.FLUSH);
    }

    @Test
    void detectsFullHouse() {
        var result = HandEvaluator.evaluate(List.of(
                c(Rank.ACE,  Suit.SPADES),
                c(Rank.ACE,  Suit.HEARTS),
                c(Rank.ACE,  Suit.CLUBS),
                c(Rank.KING, Suit.DIAMONDS),
                c(Rank.KING, Suit.SPADES)));
        assertThat(result.rank()).isEqualTo(HandRank.FULL_HOUSE);
    }

    @Test
    void detectsFourOfAKind() {
        var result = HandEvaluator.evaluate(List.of(
                c(Rank.ACE, Suit.SPADES),
                c(Rank.ACE, Suit.HEARTS),
                c(Rank.ACE, Suit.CLUBS),
                c(Rank.ACE, Suit.DIAMONDS),
                c(Rank.TWO, Suit.SPADES)));
        assertThat(result.rank()).isEqualTo(HandRank.FOUR_OF_A_KIND);
    }

    @Test
    void detectsStraightFlush() {
        var result = HandEvaluator.evaluate(List.of(
                c(Rank.NINE, Suit.CLUBS),
                c(Rank.EIGHT, Suit.CLUBS),
                c(Rank.SEVEN, Suit.CLUBS),
                c(Rank.SIX,   Suit.CLUBS),
                c(Rank.FIVE,  Suit.CLUBS)));
        assertThat(result.rank()).isEqualTo(HandRank.STRAIGHT_FLUSH);
    }

    @Test
    void detectsRoyalFlush() {
        var result = HandEvaluator.evaluate(List.of(
                c(Rank.ACE,   Suit.SPADES),
                c(Rank.KING,  Suit.SPADES),
                c(Rank.QUEEN, Suit.SPADES),
                c(Rank.JACK,  Suit.SPADES),
                c(Rank.TEN,   Suit.SPADES)));
        assertThat(result.rank()).isEqualTo(HandRank.ROYAL_FLUSH);
    }

    // ── Straights ─────────────────────────────────────────────────────────────

    @Test
    void aceLowWheelIsStraight() {
        var result = HandEvaluator.evaluate(List.of(
                c(Rank.ACE,  Suit.SPADES),
                c(Rank.TWO,  Suit.HEARTS),
                c(Rank.THREE, Suit.CLUBS),
                c(Rank.FOUR, Suit.DIAMONDS),
                c(Rank.FIVE, Suit.SPADES)));
        assertThat(result.rank()).isEqualTo(HandRank.STRAIGHT);
        // High card of wheel is FIVE (ordinal 3)
        assertThat(result.tiebreakers()[0]).isEqualTo(Rank.FIVE.ordinal());
    }

    @Test
    void aceHighStraightIsTopStraight() {
        var result = HandEvaluator.evaluate(List.of(
                c(Rank.ACE,   Suit.SPADES),
                c(Rank.KING,  Suit.HEARTS),
                c(Rank.QUEEN, Suit.CLUBS),
                c(Rank.JACK,  Suit.DIAMONDS),
                c(Rank.TEN,   Suit.SPADES)));
        assertThat(result.rank()).isEqualTo(HandRank.STRAIGHT);
        assertThat(result.tiebreakers()[0]).isEqualTo(Rank.ACE.ordinal());
    }

    @Test
    void aceLowStraightBeatsNoPairHighCard() {
        var wheel = HandEvaluator.evaluate(List.of(
                c(Rank.ACE,  Suit.SPADES),
                c(Rank.TWO,  Suit.HEARTS),
                c(Rank.THREE, Suit.CLUBS),
                c(Rank.FOUR, Suit.DIAMONDS),
                c(Rank.FIVE, Suit.SPADES)));
        var highCard = HandEvaluator.evaluate(List.of(
                c(Rank.ACE,   Suit.SPADES),
                c(Rank.KING,  Suit.HEARTS),
                c(Rank.NINE,  Suit.CLUBS),
                c(Rank.SEVEN, Suit.DIAMONDS),
                c(Rank.TWO,   Suit.CLUBS)));
        assertThat(wheel).isGreaterThan(highCard);
    }

    @Test
    void aceHighStraightBeatsAceLowStraight() {
        var aceHigh = HandEvaluator.evaluate(List.of(
                c(Rank.ACE,   Suit.SPADES),
                c(Rank.KING,  Suit.HEARTS),
                c(Rank.QUEEN, Suit.CLUBS),
                c(Rank.JACK,  Suit.DIAMONDS),
                c(Rank.TEN,   Suit.SPADES)));
        var aceLow = HandEvaluator.evaluate(List.of(
                c(Rank.ACE,  Suit.HEARTS),
                c(Rank.TWO,  Suit.CLUBS),
                c(Rank.THREE, Suit.DIAMONDS),
                c(Rank.FOUR, Suit.SPADES),
                c(Rank.FIVE, Suit.HEARTS)));
        assertThat(aceHigh).isGreaterThan(aceLow);
    }

    // ── Kicker comparisons ────────────────────────────────────────────────────

    @Test
    void pairOfAcesKingKickerBeatsPairOfAcesQueenKicker() {
        var acesKing = HandEvaluator.evaluate(List.of(
                c(Rank.ACE,   Suit.SPADES),
                c(Rank.ACE,   Suit.HEARTS),
                c(Rank.KING,  Suit.CLUBS),
                c(Rank.NINE,  Suit.DIAMONDS),
                c(Rank.TWO,   Suit.SPADES)));
        var acesQueen = HandEvaluator.evaluate(List.of(
                c(Rank.ACE,   Suit.CLUBS),
                c(Rank.ACE,   Suit.DIAMONDS),
                c(Rank.QUEEN, Suit.HEARTS),
                c(Rank.NINE,  Suit.SPADES),
                c(Rank.TWO,   Suit.HEARTS)));
        assertThat(acesKing).isGreaterThan(acesQueen);
    }

    // ── Full 7-card evaluation ────────────────────────────────────────────────

    @Test
    void sevenCardEvaluationPicksBestFive() {
        // 7 cards: A♠ K♠ Q♠ J♠ T♠ 9♥ 2♦ — best 5 is the royal flush
        var result = HandEvaluator.evaluate(List.of(
                c(Rank.ACE,   Suit.SPADES),
                c(Rank.KING,  Suit.SPADES),
                c(Rank.QUEEN, Suit.SPADES),
                c(Rank.JACK,  Suit.SPADES),
                c(Rank.TEN,   Suit.SPADES),
                c(Rank.NINE,  Suit.HEARTS),
                c(Rank.TWO,   Suit.DIAMONDS)));
        assertThat(result.rank()).isEqualTo(HandRank.ROYAL_FLUSH);
        assertThat(result.bestFive()).hasSize(5);
    }

    @Test
    void sevenCardPicksBestHandNotJustHighCards() {
        // 2♣ 2♥ 2♦ 7♠ J♥ K♦ 9♣ — best hand is three 2s (no straight or flush possible)
        var result = HandEvaluator.evaluate(List.of(
                c(Rank.TWO,   Suit.CLUBS),
                c(Rank.TWO,   Suit.HEARTS),
                c(Rank.TWO,   Suit.DIAMONDS),
                c(Rank.SEVEN, Suit.SPADES),
                c(Rank.JACK,  Suit.HEARTS),
                c(Rank.KING,  Suit.DIAMONDS),
                c(Rank.NINE,  Suit.CLUBS)));
        assertThat(result.rank()).isEqualTo(HandRank.THREE_OF_A_KIND);
    }

    // ── Flush vs straight ─────────────────────────────────────────────────────

    @Test
    void flushBeatsStraitStraight() {
        var flush = HandEvaluator.evaluate(List.of(
                c(Rank.ACE,  Suit.HEARTS),
                c(Rank.JACK, Suit.HEARTS),
                c(Rank.NINE, Suit.HEARTS),
                c(Rank.SIX,  Suit.HEARTS),
                c(Rank.TWO,  Suit.HEARTS)));
        var straight = HandEvaluator.evaluate(List.of(
                c(Rank.NINE, Suit.SPADES),
                c(Rank.EIGHT, Suit.HEARTS),
                c(Rank.SEVEN, Suit.CLUBS),
                c(Rank.SIX,   Suit.DIAMONDS),
                c(Rank.FIVE,  Suit.SPADES)));
        assertThat(flush).isGreaterThan(straight);
    }

    // ── Tie detection ─────────────────────────────────────────────────────────

    @Test
    void identicalHandsCompareToZero() {
        var h1 = HandEvaluator.evaluate(List.of(
                c(Rank.ACE,   Suit.SPADES),
                c(Rank.ACE,   Suit.HEARTS),
                c(Rank.KING,  Suit.CLUBS),
                c(Rank.NINE,  Suit.DIAMONDS),
                c(Rank.TWO,   Suit.SPADES)));
        var h2 = HandEvaluator.evaluate(List.of(
                c(Rank.ACE,   Suit.CLUBS),
                c(Rank.ACE,   Suit.DIAMONDS),
                c(Rank.KING,  Suit.HEARTS),
                c(Rank.NINE,  Suit.CLUBS),
                c(Rank.TWO,   Suit.HEARTS)));
        assertThat(h1.compareTo(h2)).isZero();
    }

    // ── Full-house tiebreaker ─────────────────────────────────────────────────

    @Test
    void fullHouseHigherTripsWins() {
        var acesFull = HandEvaluator.evaluate(List.of(
                c(Rank.ACE,  Suit.SPADES),
                c(Rank.ACE,  Suit.HEARTS),
                c(Rank.ACE,  Suit.CLUBS),
                c(Rank.KING, Suit.DIAMONDS),
                c(Rank.KING, Suit.SPADES)));
        var kingsFull = HandEvaluator.evaluate(List.of(
                c(Rank.KING,  Suit.CLUBS),
                c(Rank.KING,  Suit.HEARTS),
                c(Rank.KING,  Suit.DIAMONDS),
                c(Rank.QUEEN, Suit.SPADES),
                c(Rank.QUEEN, Suit.HEARTS)));
        assertThat(acesFull).isGreaterThan(kingsFull);
    }

    // ── Royal flush vs straight flush ─────────────────────────────────────────

    @Test
    void royalFlushBeatsStraightFlush() {
        var royal = HandEvaluator.evaluate(List.of(
                c(Rank.ACE,   Suit.SPADES),
                c(Rank.KING,  Suit.SPADES),
                c(Rank.QUEEN, Suit.SPADES),
                c(Rank.JACK,  Suit.SPADES),
                c(Rank.TEN,   Suit.SPADES)));
        var sf = HandEvaluator.evaluate(List.of(
                c(Rank.KING,  Suit.HEARTS),
                c(Rank.QUEEN, Suit.HEARTS),
                c(Rank.JACK,  Suit.HEARTS),
                c(Rank.TEN,   Suit.HEARTS),
                c(Rank.NINE,  Suit.HEARTS)));
        assertThat(royal).isGreaterThan(sf);
    }

    // ── Input validation ──────────────────────────────────────────────────────

    @Test
    void throwsOnFewerthanFiveCards() {
        assertThatIllegalArgumentException().isThrownBy(() ->
                HandEvaluator.evaluate(List.of(
                        c(Rank.ACE,  Suit.SPADES),
                        c(Rank.KING, Suit.HEARTS))));
    }

    @Test
    void throwsOnMoreThanSevenCards() {
        assertThatIllegalArgumentException().isThrownBy(() ->
                HandEvaluator.evaluate(List.of(
                        c(Rank.ACE,   Suit.SPADES),
                        c(Rank.KING,  Suit.HEARTS),
                        c(Rank.QUEEN, Suit.CLUBS),
                        c(Rank.JACK,  Suit.DIAMONDS),
                        c(Rank.TEN,   Suit.SPADES),
                        c(Rank.NINE,  Suit.HEARTS),
                        c(Rank.EIGHT, Suit.CLUBS),
                        c(Rank.SEVEN, Suit.DIAMONDS))));
    }
}
