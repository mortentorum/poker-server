package com.poker.engine.game;

import com.poker.engine.card.Card;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Models the 3×3 community card grid used in the Star variant.
 *
 * <p>Cards are placed at specific grid positions across three dealing stages:
 * <ul>
 *   <li><b>Flop</b>  — 1 card at the centre [1,1]</li>
 *   <li><b>Turn</b>  — 4 cards at the corners [0,0], [0,2], [2,0], [2,2]</li>
 *   <li><b>River</b> — 4 cards at the edges [0,1], [1,0], [1,2], [2,1]</li>
 * </ul>
 *
 * <p>There are 8 possible evaluation lines: 3 rows, 3 columns, and 2 diagonals.
 * A line is <em>complete</em> only when all three of its cards have been dealt.
 *
 * <p>After the turn, exactly 2 diagonal lines are complete (both pass through the
 * centre card and the four corners).  All 8 lines are complete after the river.
 */
public final class StarBoard {

    // ── Grid position groups ─────────────────────────────────────────────────

    static final int[][] CENTER  = {{1, 1}};
    static final int[][] CORNERS = {{0, 0}, {0, 2}, {2, 0}, {2, 2}};
    static final int[][] EDGES   = {{0, 1}, {1, 0}, {1, 2}, {2, 1}};

    /**
     * Canonical dealing order used by {@link #fromOrderedList}.
     * Index 0 = centre; 1–4 = corners (TL, TR, BL, BR); 5–8 = edges (top, left, right, bottom).
     */
    static final int[][] DEAL_ORDER = {
        {1, 1},  // 0  centre
        {0, 0},  // 1  corner top-left
        {0, 2},  // 2  corner top-right
        {2, 0},  // 3  corner bottom-left
        {2, 2},  // 4  corner bottom-right
        {0, 1},  // 5  edge top
        {1, 0},  // 6  edge left
        {1, 2},  // 7  edge right
        {2, 1},  // 8  edge bottom
    };

    /**
     * The 8 evaluation lines: 3 rows, 3 columns, 2 diagonals.
     * Each entry lists three grid positions [row, col] that form the line.
     */
    static final int[][][] LINES = {
        // Rows
        {{0, 0}, {0, 1}, {0, 2}},
        {{1, 0}, {1, 1}, {1, 2}},
        {{2, 0}, {2, 1}, {2, 2}},
        // Columns
        {{0, 0}, {1, 0}, {2, 0}},
        {{0, 1}, {1, 1}, {2, 1}},
        {{0, 2}, {1, 2}, {2, 2}},
        // Diagonals
        {{0, 0}, {1, 1}, {2, 2}},
        {{0, 2}, {1, 1}, {2, 0}},
    };

    // ── State ────────────────────────────────────────────────────────────────

    /** 3×3 grid; null means that position has not yet been dealt. */
    private final Card[][] grid = new Card[3][3];

    // ── Constructor ──────────────────────────────────────────────────────────

    /** Creates an empty board (no cards placed yet). */
    public StarBoard() {}

    // ── Dealing ──────────────────────────────────────────────────────────────

    /**
     * Places cards onto the grid for the given stage.
     *
     * @param stage the current game stage (FLOP, TURN, or RIVER)
     * @param cards the cards to place; count must match the stage (1, 4, or 4)
     * @throws IllegalArgumentException if the wrong number of cards is supplied or
     *                                  stage is PRE_FLOP/SHOWDOWN
     */
    public void placeCards(GameStage stage, List<Card> cards) {
        int[][] positions = switch (stage) {
            case FLOP  -> CENTER;
            case TURN  -> CORNERS;
            case RIVER -> EDGES;
            default    -> throw new IllegalArgumentException(
                    "No cards are placed at stage " + stage);
        };
        if (cards.size() != positions.length) {
            throw new IllegalArgumentException(
                    "Expected " + positions.length + " card(s) for " + stage
                    + ", got " + cards.size());
        }
        for (int i = 0; i < positions.length; i++) {
            grid[positions[i][0]][positions[i][1]] = cards.get(i);
        }
    }

    // ── Queries ──────────────────────────────────────────────────────────────

    /**
     * Returns all evaluation lines that are fully dealt.
     *
     * <ul>
     *   <li>After flop  (1 card)  — 0 complete lines</li>
     *   <li>After turn  (5 cards) — 2 complete lines (both diagonals)</li>
     *   <li>After river (9 cards) — 8 complete lines</li>
     * </ul>
     *
     * @return unmodifiable list of complete lines; each line is an unmodifiable
     *         list of exactly 3 cards
     */
    public List<List<Card>> getLines() {
        List<List<Card>> result = new ArrayList<>();
        for (int[][] line : LINES) {
            Card c0 = grid[line[0][0]][line[0][1]];
            Card c1 = grid[line[1][0]][line[1][1]];
            Card c2 = grid[line[2][0]][line[2][1]];
            if (c0 != null && c1 != null && c2 != null) {
                result.add(List.of(c0, c1, c2));
            }
        }
        return Collections.unmodifiableList(result);
    }

    /**
     * Returns all dealt cards as a flat list, scanning the grid in row-major order.
     * Null (undealt) positions are excluded.
     */
    public List<Card> getAllDealtCards() {
        List<Card> cards = new ArrayList<>();
        for (Card[] row : grid) {
            for (Card c : row) {
                if (c != null) cards.add(c);
            }
        }
        return Collections.unmodifiableList(cards);
    }

    /**
     * Returns the 3×3 grid as a nested list suitable for JSON serialisation.
     * Undealt positions are represented as {@code null}.
     *
     * <p>The outer list has 3 rows (index 0 = top); each row has 3 columns
     * (index 0 = left).
     */
    public List<List<Card>> getGrid() {
        List<List<Card>> result = new ArrayList<>(3);
        for (int r = 0; r < 3; r++) {
            List<Card> row = new ArrayList<>(3);
            for (int c = 0; c < 3; c++) {
                row.add(grid[r][c]);   // null is intentional here
            }
            result.add(Collections.unmodifiableList(row));
        }
        return Collections.unmodifiableList(result);
    }

    /** Returns the card at the given grid position, or {@code null} if not yet dealt. */
    public Card getCard(int row, int col) {
        return grid[row][col];
    }

    // ── Factory ──────────────────────────────────────────────────────────────

    /**
     * Reconstructs a {@code StarBoard} from a flat list of cards in canonical
     * dealing order.  The list may contain 0–9 cards; unrepresented positions
     * remain {@code null}.
     *
     * <p>Canonical order: index 0 = centre [1,1]; 1–4 = corners
     * ([0,0], [0,2], [2,0], [2,2]); 5–8 = edges ([0,1], [1,0], [1,2], [2,1]).
     *
     * @param orderedCards cards in canonical dealing order
     * @return a reconstructed {@code StarBoard}
     * @throws IllegalArgumentException if more than 9 cards are supplied
     */
    public static StarBoard fromOrderedList(List<Card> orderedCards) {
        if (orderedCards.size() > 9) {
            throw new IllegalArgumentException(
                    "Star board holds at most 9 cards; got " + orderedCards.size());
        }
        StarBoard board = new StarBoard();
        for (int i = 0; i < orderedCards.size(); i++) {
            int[] pos = DEAL_ORDER[i];
            board.grid[pos[0]][pos[1]] = orderedCards.get(i);
        }
        return board;
    }
}
