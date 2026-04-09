package com.poker.engine.game;

import com.poker.engine.card.Card;
import com.poker.engine.card.Rank;
import com.poker.engine.card.Suit;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.*;

class StarBoardTest {

    private static Card c(Rank r, Suit s) { return new Card(r, s); }

    // ── Helpers ───────────────────────────────────────────────────────────────

    /** 9 distinct cards in canonical dealing order (centre, 4 corners, 4 edges). */
    private static List<Card> nineCards() {
        return List.of(
            c(Rank.ACE,   Suit.SPADES),    // 0 centre
            c(Rank.KING,  Suit.SPADES),    // 1 corner TL
            c(Rank.QUEEN, Suit.SPADES),    // 2 corner TR
            c(Rank.JACK,  Suit.SPADES),    // 3 corner BL
            c(Rank.TEN,   Suit.SPADES),    // 4 corner BR
            c(Rank.NINE,  Suit.HEARTS),    // 5 edge top
            c(Rank.EIGHT, Suit.HEARTS),    // 6 edge left
            c(Rank.SEVEN, Suit.HEARTS),    // 7 edge right
            c(Rank.SIX,   Suit.HEARTS)     // 8 edge bottom
        );
    }

    // ── placeCards ────────────────────────────────────────────────────────────

    @Test
    void flop_placesCentreCard() {
        StarBoard board = new StarBoard();
        Card centre = c(Rank.ACE, Suit.SPADES);
        board.placeCards(GameStage.FLOP, List.of(centre));
        assertThat(board.getCard(1, 1)).isEqualTo(centre);
        // All other cells remain null
        assertThat(board.getCard(0, 0)).isNull();
        assertThat(board.getCard(2, 2)).isNull();
    }

    @Test
    void turn_placesFourCorners() {
        StarBoard board = new StarBoard();
        board.placeCards(GameStage.FLOP, List.of(c(Rank.ACE, Suit.CLUBS)));

        List<Card> corners = List.of(
            c(Rank.TWO, Suit.HEARTS),
            c(Rank.THREE, Suit.HEARTS),
            c(Rank.FOUR, Suit.HEARTS),
            c(Rank.FIVE, Suit.HEARTS)
        );
        board.placeCards(GameStage.TURN, corners);

        assertThat(board.getCard(0, 0)).isEqualTo(corners.get(0)); // TL
        assertThat(board.getCard(0, 2)).isEqualTo(corners.get(1)); // TR
        assertThat(board.getCard(2, 0)).isEqualTo(corners.get(2)); // BL
        assertThat(board.getCard(2, 2)).isEqualTo(corners.get(3)); // BR
        // Edges still null
        assertThat(board.getCard(0, 1)).isNull();
        assertThat(board.getCard(1, 0)).isNull();
    }

    @Test
    void river_placesFourEdges() {
        StarBoard board = new StarBoard();
        board.placeCards(GameStage.FLOP,  List.of(c(Rank.ACE, Suit.CLUBS)));
        board.placeCards(GameStage.TURN,  List.of(
            c(Rank.TWO,   Suit.CLUBS),
            c(Rank.THREE, Suit.CLUBS),
            c(Rank.FOUR,  Suit.CLUBS),
            c(Rank.FIVE,  Suit.CLUBS)
        ));

        List<Card> edges = List.of(
            c(Rank.SIX,   Suit.DIAMONDS),
            c(Rank.SEVEN, Suit.DIAMONDS),
            c(Rank.EIGHT, Suit.DIAMONDS),
            c(Rank.NINE,  Suit.DIAMONDS)
        );
        board.placeCards(GameStage.RIVER, edges);

        assertThat(board.getCard(0, 1)).isEqualTo(edges.get(0)); // top edge
        assertThat(board.getCard(1, 0)).isEqualTo(edges.get(1)); // left edge
        assertThat(board.getCard(1, 2)).isEqualTo(edges.get(2)); // right edge
        assertThat(board.getCard(2, 1)).isEqualTo(edges.get(3)); // bottom edge
    }

    @Test
    void placeCards_wrongCount_throws() {
        StarBoard board = new StarBoard();
        // FLOP expects 1 card, not 3
        assertThatThrownBy(() -> board.placeCards(GameStage.FLOP, List.of(
            c(Rank.ACE, Suit.SPADES), c(Rank.KING, Suit.SPADES), c(Rank.QUEEN, Suit.SPADES)
        ))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void placeCards_preFlop_throws() {
        StarBoard board = new StarBoard();
        assertThatThrownBy(() -> board.placeCards(GameStage.PRE_FLOP, List.of()))
            .isInstanceOf(IllegalArgumentException.class);
    }

    // ── getLines ──────────────────────────────────────────────────────────────

    @Test
    void afterFlop_noCompleteLines() {
        StarBoard board = new StarBoard();
        board.placeCards(GameStage.FLOP, List.of(c(Rank.ACE, Suit.SPADES)));
        assertThat(board.getLines()).isEmpty();
    }

    @Test
    void afterTurn_twoDiagonalLinesComplete() {
        StarBoard board = new StarBoard();
        board.placeCards(GameStage.FLOP, List.of(c(Rank.ACE,   Suit.SPADES)));
        board.placeCards(GameStage.TURN, List.of(
            c(Rank.TWO,   Suit.SPADES),
            c(Rank.THREE, Suit.SPADES),
            c(Rank.FOUR,  Suit.SPADES),
            c(Rank.FIVE,  Suit.SPADES)
        ));
        List<List<Card>> lines = board.getLines();
        assertThat(lines).hasSize(2); // both diagonals
        // Each complete line has exactly 3 cards
        assertThat(lines.get(0)).hasSize(3);
        assertThat(lines.get(1)).hasSize(3);
    }

    @Test
    void afterRiver_eightLinesComplete() {
        StarBoard board = StarBoard.fromOrderedList(nineCards());
        assertThat(board.getLines()).hasSize(8);
        for (List<Card> line : board.getLines()) {
            assertThat(line).hasSize(3);
        }
    }

    @Test
    void emptyBoard_noLines() {
        assertThat(new StarBoard().getLines()).isEmpty();
    }

    // ── getAllDealtCards ──────────────────────────────────────────────────────

    @Test
    void afterFlop_oneDealtCard() {
        StarBoard board = new StarBoard();
        board.placeCards(GameStage.FLOP, List.of(c(Rank.ACE, Suit.SPADES)));
        assertThat(board.getAllDealtCards()).hasSize(1);
    }

    @Test
    void afterTurn_fiveDealtCards() {
        StarBoard board = new StarBoard();
        board.placeCards(GameStage.FLOP, List.of(c(Rank.ACE, Suit.SPADES)));
        board.placeCards(GameStage.TURN, List.of(
            c(Rank.TWO,   Suit.SPADES),
            c(Rank.THREE, Suit.SPADES),
            c(Rank.FOUR,  Suit.SPADES),
            c(Rank.FIVE,  Suit.SPADES)
        ));
        assertThat(board.getAllDealtCards()).hasSize(5);
    }

    @Test
    void afterRiver_nineDealtCards() {
        StarBoard board = StarBoard.fromOrderedList(nineCards());
        assertThat(board.getAllDealtCards()).hasSize(9);
    }

    // ── fromOrderedList ───────────────────────────────────────────────────────

    @Test
    void fromOrderedList_empty_emptyBoard() {
        StarBoard board = StarBoard.fromOrderedList(List.of());
        assertThat(board.getAllDealtCards()).isEmpty();
        assertThat(board.getLines()).isEmpty();
    }

    @Test
    void fromOrderedList_oneCard_placedAtCentre() {
        Card centre = c(Rank.ACE, Suit.SPADES);
        StarBoard board = StarBoard.fromOrderedList(List.of(centre));
        assertThat(board.getCard(1, 1)).isEqualTo(centre);
    }

    @Test
    void fromOrderedList_fiveCards_centreAndCorners() {
        List<Card> five = nineCards().subList(0, 5);
        StarBoard board = StarBoard.fromOrderedList(five);
        assertThat(board.getCard(1, 1)).isEqualTo(five.get(0)); // centre
        assertThat(board.getCard(0, 0)).isEqualTo(five.get(1)); // corner TL
        assertThat(board.getCard(0, 2)).isEqualTo(five.get(2)); // corner TR
        assertThat(board.getCard(2, 0)).isEqualTo(five.get(3)); // corner BL
        assertThat(board.getCard(2, 2)).isEqualTo(five.get(4)); // corner BR
        // Edge cells are null
        assertThat(board.getCard(0, 1)).isNull();
    }

    @Test
    void fromOrderedList_nineCards_fullBoard() {
        List<Card> nine = nineCards();
        StarBoard board = StarBoard.fromOrderedList(nine);
        assertThat(board.getCard(1, 1)).isEqualTo(nine.get(0)); // centre
        assertThat(board.getCard(0, 0)).isEqualTo(nine.get(1)); // TL corner
        assertThat(board.getCard(0, 2)).isEqualTo(nine.get(2)); // TR corner
        assertThat(board.getCard(2, 0)).isEqualTo(nine.get(3)); // BL corner
        assertThat(board.getCard(2, 2)).isEqualTo(nine.get(4)); // BR corner
        assertThat(board.getCard(0, 1)).isEqualTo(nine.get(5)); // top edge
        assertThat(board.getCard(1, 0)).isEqualTo(nine.get(6)); // left edge
        assertThat(board.getCard(1, 2)).isEqualTo(nine.get(7)); // right edge
        assertThat(board.getCard(2, 1)).isEqualTo(nine.get(8)); // bottom edge
    }

    @Test
    void fromOrderedList_tooManyCards_throws() {
        List<Card> tooMany = new ArrayList<>();
        for (int i = 0; i < 10; i++) tooMany.add(c(Rank.TWO, Suit.CLUBS));
        assertThatThrownBy(() -> StarBoard.fromOrderedList(tooMany))
            .isInstanceOf(IllegalArgumentException.class);
    }

    // ── getGrid ───────────────────────────────────────────────────────────────

    @Test
    void getGrid_hasCorrectStructure() {
        StarBoard board = StarBoard.fromOrderedList(nineCards());
        List<List<Card>> grid = board.getGrid();
        assertThat(grid).hasSize(3);
        assertThat(grid.get(0)).hasSize(3);
        assertThat(grid.get(1)).hasSize(3);
        assertThat(grid.get(2)).hasSize(3);
    }

    @Test
    void getGrid_partialBoard_hasNulls() {
        StarBoard board = new StarBoard();
        board.placeCards(GameStage.FLOP, List.of(c(Rank.ACE, Suit.SPADES)));
        List<List<Card>> grid = board.getGrid();
        assertThat(grid.get(1).get(1)).isNotNull();   // centre filled
        assertThat(grid.get(0).get(0)).isNull();       // corner empty
        assertThat(grid.get(0).get(1)).isNull();       // edge empty
    }

    // ── Centre card appears in both diagonals ─────────────────────────────────

    @Test
    void centreCardAppearsInBothDiagonalLines() {
        Card centre = c(Rank.ACE, Suit.SPADES);
        StarBoard board = new StarBoard();
        board.placeCards(GameStage.FLOP, List.of(centre));
        board.placeCards(GameStage.TURN, List.of(
            c(Rank.TWO,   Suit.CLUBS),
            c(Rank.THREE, Suit.CLUBS),
            c(Rank.FOUR,  Suit.CLUBS),
            c(Rank.FIVE,  Suit.CLUBS)
        ));
        long linesContainingCentre = board.getLines().stream()
            .filter(line -> line.contains(centre))
            .count();
        assertThat(linesContainingCentre).isEqualTo(2);
    }

    @Test
    void centreCardAppearsInFourLinesAfterRiver() {
        List<Card> nine = nineCards();
        StarBoard board = StarBoard.fromOrderedList(nine);
        Card centre = nine.get(0); // ACE_SPADES at [1,1]
        long linesContainingCentre = board.getLines().stream()
            .filter(line -> line.contains(centre))
            .count();
        assertThat(linesContainingCentre).isEqualTo(4); // row, col, 2 diagonals
    }
}
