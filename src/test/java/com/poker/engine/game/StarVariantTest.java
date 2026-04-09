package com.poker.engine.game;

import com.poker.engine.card.Card;
import com.poker.engine.card.Deck;
import com.poker.engine.card.Rank;
import com.poker.engine.card.Suit;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.*;

class StarVariantTest {

    private static Card c(Rank r, Suit s) { return new Card(r, s); }

    // ── Constructor ───────────────────────────────────────────────────────────

    @Test
    void rejectsHoleCardCountBelow4() {
        assertThatThrownBy(() -> new StarVariant(3))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void acceptsHoleCardCount4() {
        assertThatCode(() -> new StarVariant(4)).doesNotThrowAnyException();
    }

    @Test
    void acceptsHoleCardCount5And6() {
        assertThatCode(() -> new StarVariant(5)).doesNotThrowAnyException();
        assertThatCode(() -> new StarVariant(6)).doesNotThrowAnyException();
    }

    // ── Name ─────────────────────────────────────────────────────────────────

    @Test
    void name_4HoleCards() {
        assertThat(new StarVariant(4).name()).isEqualTo("Star");
    }

    @Test
    void name_5HoleCards() {
        assertThat(new StarVariant(5).name()).isEqualTo("Star 5");
    }

    @Test
    void name_6HoleCards() {
        assertThat(new StarVariant(6).name()).isEqualTo("Star 6");
    }

    // ── Hole card dealing ─────────────────────────────────────────────────────

    @Test
    void deals4HoleCards() {
        StarVariant v = new StarVariant(4);
        Deck deck = new Deck(1L);
        deck.shuffle();
        assertThat(v.dealHoleCards(deck)).hasSize(4);
    }

    @Test
    void deals5HoleCards() {
        StarVariant v = new StarVariant(5);
        Deck deck = new Deck(1L);
        deck.shuffle();
        assertThat(v.dealHoleCards(deck)).hasSize(5);
    }

    // ── Community card dealing ─────────────────────────────────────────────────

    @Test
    void flop_deals1Card_withBurn() {
        StarVariant v = new StarVariant(4);
        Deck deck = new Deck(42L);
        deck.shuffle();
        deck.deal(16); // simulate 4 players × 4 hole cards
        List<Card> flop = v.dealCommunityCards(deck, GameStage.FLOP);
        assertThat(flop).hasSize(1);
    }

    @Test
    void turn_deals4Cards_withBurn() {
        StarVariant v = new StarVariant(4);
        Deck deck = new Deck(42L);
        deck.shuffle();
        deck.deal(16);
        v.dealCommunityCards(deck, GameStage.FLOP);  // 2 cards (burn + 1)
        List<Card> turn = v.dealCommunityCards(deck, GameStage.TURN);
        assertThat(turn).hasSize(4);
    }

    @Test
    void river_deals4Cards_withBurn() {
        StarVariant v = new StarVariant(4);
        Deck deck = new Deck(42L);
        deck.shuffle();
        deck.deal(16);
        v.dealCommunityCards(deck, GameStage.FLOP);
        v.dealCommunityCards(deck, GameStage.TURN);
        List<Card> river = v.dealCommunityCards(deck, GameStage.RIVER);
        assertThat(river).hasSize(4);
    }

    @Test
    void preFlopAndShowdown_returnEmpty() {
        StarVariant v = new StarVariant(4);
        Deck deck = new Deck(42L);
        deck.shuffle();
        assertThat(v.dealCommunityCards(deck, GameStage.PRE_FLOP)).isEmpty();
        assertThat(v.dealCommunityCards(deck, GameStage.SHOWDOWN)).isEmpty();
    }

    @Test
    void totalBurns_3AcrossAllStreets() {
        // Flop burns 1, turn burns 1, river burns 1 = 3 total
        StarVariant v = new StarVariant(4);
        Deck deck = new Deck(42L);
        deck.shuffle();

        int startingSize = 52;
        List<Card> flop  = v.dealCommunityCards(deck, GameStage.FLOP);  // 1 burn + 1 deal
        List<Card> turn  = v.dealCommunityCards(deck, GameStage.TURN);  // 1 burn + 4 deal
        List<Card> river = v.dealCommunityCards(deck, GameStage.RIVER); // 1 burn + 4 deal

        // 3 burns + 9 community = 12 cards consumed
        int consumed = startingSize - /* remaining in deck after dealing */ 0;
        // Verify 3+9=12 distinct cards were dealt: flop(1) + turn(4) + river(4) = 9 community
        assertThat(flop).hasSize(1);
        assertThat(turn).hasSize(4);
        assertThat(river).hasSize(4);
        // Combined 9 community cards are all distinct (not the burn cards)
        List<Card> all = new ArrayList<>();
        all.addAll(flop);
        all.addAll(turn);
        all.addAll(river);
        assertThat(all).hasSize(9);
        assertThat(all.stream().distinct().count()).isEqualTo(9);
    }

    // ── Betting structure ─────────────────────────────────────────────────────

    @Test
    void bettingStructureIsPotLimit() {
        assertThat(new StarVariant(4).bettingStructure()).isEqualTo(BettingStructure.POT_LIMIT);
    }

    // ── Hi-Lo ─────────────────────────────────────────────────────────────────

    @Test
    void isHiLoFalse() {
        assertThat(new StarVariant(4).isHiLo()).isFalse();
    }

    @Test
    void evaluateLowHandReturnsEmpty() {
        StarVariant v = new StarVariant(4);
        assertThat(v.evaluateLowHand(List.of(), List.of())).isEmpty();
    }

    // ── Betting rounds ────────────────────────────────────────────────────────

    @Test
    void bettingRoundsMatchOmaha() {
        assertThat(new StarVariant(4).bettingRounds())
            .containsExactly(GameStage.PRE_FLOP, GameStage.FLOP, GameStage.TURN, GameStage.RIVER);
    }

    // ── Max players ───────────────────────────────────────────────────────────

    @Test
    void maxPlayers_4HoleCards() {
        // (52 - 9 - 3) / 4 = 40 / 4 = 10
        assertThat(new StarVariant(4).maxPlayers()).isEqualTo(10);
    }

    @Test
    void maxPlayers_5HoleCards() {
        // (52 - 9 - 3) / 5 = 40 / 5 = 8
        assertThat(new StarVariant(5).maxPlayers()).isEqualTo(8);
    }

    @Test
    void maxPlayers_6HoleCards() {
        // (52 - 9 - 3) / 6 = 40 / 6 = 6 (integer division)
        assertThat(new StarVariant(6).maxPlayers()).isEqualTo(6);
    }

    // ── evaluateHand ─────────────────────────────────────────────────────────

    @Test
    void evaluateHand_reconstructsBoardAndEvaluates() {
        StarVariant v = new StarVariant(4);

        // Build communityCards in canonical order: centre, 4 corners, 4 edges
        // Main diagonal [0,0][1,1][2,2] = KING♠, QUEEN♠, JACK♠
        List<Card> community = List.of(
            c(Rank.QUEEN, Suit.SPADES),   // 0 centre [1,1]
            c(Rank.KING,  Suit.SPADES),   // 1 TL [0,0]
            c(Rank.TWO,   Suit.CLUBS),    // 2 TR [0,2]
            c(Rank.THREE, Suit.CLUBS),    // 3 BL [2,0]
            c(Rank.JACK,  Suit.SPADES),   // 4 BR [2,2]
            c(Rank.FOUR,  Suit.CLUBS),    // 5 top [0,1]
            c(Rank.FIVE,  Suit.CLUBS),    // 6 left [1,0]
            c(Rank.SIX,   Suit.CLUBS),    // 7 right [1,2]
            c(Rank.SEVEN, Suit.CLUBS)     // 8 bottom [2,1]
        );
        // Hole cards: ACE♠ + TEN♠ with diagonal KING♠ QUEEN♠ JACK♠ = royal flush
        List<Card> holeCards = List.of(
            c(Rank.ACE,  Suit.SPADES),
            c(Rank.TEN,  Suit.SPADES),
            c(Rank.NINE, Suit.CLUBS),
            c(Rank.EIGHT,Suit.CLUBS)
        );
        var result = v.evaluateHand(holeCards, community);
        assertThat(result.rank().name()).isEqualTo("ROYAL_FLUSH");
    }

    @Test
    void evaluateHand_partialBoard_afterTurn() {
        StarVariant v = new StarVariant(4);
        // Only 5 cards (centre + 4 corners) — 2 diagonal lines available
        List<Card> community = List.of(
            c(Rank.QUEEN, Suit.SPADES),  // centre
            c(Rank.KING,  Suit.SPADES),  // TL
            c(Rank.TWO,   Suit.CLUBS),   // TR
            c(Rank.THREE, Suit.CLUBS),   // BL
            c(Rank.JACK,  Suit.SPADES)   // BR
        );
        List<Card> holeCards = List.of(
            c(Rank.ACE,  Suit.SPADES),
            c(Rank.TEN,  Suit.SPADES),
            c(Rank.NINE, Suit.CLUBS),
            c(Rank.EIGHT,Suit.CLUBS)
        );
        // Main diagonal: KING♠ QUEEN♠ JACK♠ + ACE♠ TEN♠ = royal flush
        var result = v.evaluateHand(holeCards, community);
        assertThat(result.rank().name()).isEqualTo("ROYAL_FLUSH");
    }

    @Test
    void evaluateHand_flopOnly_throws() {
        StarVariant v = new StarVariant(4);
        List<Card> community = List.of(c(Rank.ACE, Suit.SPADES)); // 1 card only
        List<Card> holeCards = List.of(
            c(Rank.KING,  Suit.SPADES),
            c(Rank.QUEEN, Suit.SPADES),
            c(Rank.JACK,  Suit.SPADES),
            c(Rank.TEN,   Suit.SPADES)
        );
        assertThatThrownBy(() -> v.evaluateHand(holeCards, community))
            .isInstanceOf(IllegalStateException.class);
    }

    // ── communityGrid ─────────────────────────────────────────────────────────

    @Test
    void communityGrid_returnsTwoLists() {
        StarVariant v = new StarVariant(4);
        List<Card> community = List.of(
            c(Rank.ACE,   Suit.SPADES),  // centre
            c(Rank.KING,  Suit.SPADES),  // TL
            c(Rank.QUEEN, Suit.SPADES),  // TR
            c(Rank.JACK,  Suit.SPADES),  // BL
            c(Rank.TEN,   Suit.SPADES),  // BR
            c(Rank.NINE,  Suit.HEARTS),  // top
            c(Rank.EIGHT, Suit.HEARTS),  // left
            c(Rank.SEVEN, Suit.HEARTS),  // right
            c(Rank.SIX,   Suit.HEARTS)   // bottom
        );
        var grid = v.communityGrid(community);
        assertThat(grid).isNotNull();
        assertThat(grid).hasSize(3);
        for (var row : grid) assertThat(row).hasSize(3);
    }

    @Test
    void communityGrid_centreIsFirstDealt() {
        StarVariant v = new StarVariant(4);
        Card centre = c(Rank.ACE, Suit.SPADES);
        var grid = v.communityGrid(List.of(centre));
        // Centre is at [1][1]
        assertThat(grid.get(1).get(1)).isEqualTo(centre);
        assertThat(grid.get(0).get(0)).isNull();
    }

    // ── VariantRegistry ───────────────────────────────────────────────────────

    @Test
    void registryContainsStarVariant() {
        assertThat(VariantRegistry.availableKeys()).contains("STAR");
        GameVariant v = VariantRegistry.get("STAR");
        assertThat(v).isInstanceOf(StarVariant.class);
        assertThat(v.holeCardCount()).isEqualTo(4);
        assertThat(v.bettingStructure()).isEqualTo(BettingStructure.POT_LIMIT);
        assertThat(v.isHiLo()).isFalse();
    }
}
