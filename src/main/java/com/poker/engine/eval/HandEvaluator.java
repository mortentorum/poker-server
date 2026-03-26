package com.poker.engine.eval;

import com.poker.engine.card.Card;
import com.poker.engine.card.Rank;

import java.util.*;

/**
 * Stateless hand evaluator.
 *
 * <p>Given 5, 6, or 7 cards it returns the best possible 5-card {@link HandResult}.
 * For 6 or 7 cards every C(n,5) combination is evaluated and the highest is returned.
 */
public final class HandEvaluator {

    private HandEvaluator() {}

    // ── Public API ───────────────────────────────────────────────────────────

    /**
     * Evaluates the best 5-card poker hand from the supplied cards.
     *
     * @param cards 5, 6, or 7 cards
     * @return the best possible {@link HandResult}
     * @throws IllegalArgumentException if fewer than 5 or more than 7 cards are supplied
     */
    public static HandResult evaluate(List<Card> cards) {
        int n = cards.size();
        if (n < 5 || n > 7) {
            throw new IllegalArgumentException("Need 5–7 cards, got " + n);
        }
        if (n == 5) {
            return evaluate5(cards);
        }
        // Best of all C(n,5) combinations
        return combinations(cards)
                .stream()
                .map(HandEvaluator::evaluate5)
                .max(Comparator.naturalOrder())
                .orElseThrow();
    }

    // ── Combination generation ───────────────────────────────────────────────

    /** Generates all C(n,5) 5-card subsets from the given card list. */
    private static List<List<Card>> combinations(List<Card> cards) {
        List<List<Card>> result = new ArrayList<>();
        combine(cards, 0, new ArrayList<>(5), result);
        return result;
    }

    private static void combine(List<Card> cards, int start,
                                 List<Card> current, List<List<Card>> result) {
        if (current.size() == 5) {
            result.add(List.copyOf(current));
            return;
        }
        int needed = 5 - current.size();
        int available = cards.size() - start;
        if (available < needed) return;

        for (int i = start; i < cards.size(); i++) {
            current.add(cards.get(i));
            combine(cards, i + 1, current, result);
            current.removeLast();
        }
    }

    // ── 5-card evaluation ────────────────────────────────────────────────────

    private static HandResult evaluate5(List<Card> five) {
        // Sort descending so tiebreaker arrays are naturally highest-card-first
        List<Card> sorted = five.stream()
                .sorted(Comparator.reverseOrder())
                .toList();

        // Rank frequencies, sorted by (count desc, rank desc) so the primary
        // group (quads / trips / pair) always appears first.
        Map<Rank, Integer> freq = new EnumMap<>(Rank.class);
        for (Card c : five) freq.merge(c.rank(), 1, Integer::sum);

        List<Map.Entry<Rank, Integer>> groups = freq.entrySet().stream()
                .sorted(Map.Entry.<Rank, Integer>comparingByValue(Comparator.reverseOrder())
                        .thenComparing(Map.Entry::getKey, Comparator.reverseOrder()))
                .toList();

        boolean isFlush  = five.stream().map(Card::suit).distinct().count() == 1;
        int     strHigh  = straightHighCard(sorted); // -1 when not a straight
        boolean isStraight = strHigh >= 0;

        // ── Flush / straight combos ──────────────────────────────────────────
        if (isFlush && isStraight) {
            HandRank hr = (strHigh == Rank.ACE.ordinal()) ? HandRank.ROYAL_FLUSH
                                                          : HandRank.STRAIGHT_FLUSH;
            return new HandResult(hr, sorted, new int[]{strHigh});
        }

        int top    = groups.get(0).getValue();
        int second = groups.size() > 1 ? groups.get(1).getValue() : 0;

        // ── Four of a kind ───────────────────────────────────────────────────
        if (top == 4) {
            int quad   = groups.get(0).getKey().ordinal();
            int kicker = groups.get(1).getKey().ordinal();
            return new HandResult(HandRank.FOUR_OF_A_KIND, sorted, new int[]{quad, kicker});
        }

        // ── Full house ───────────────────────────────────────────────────────
        if (top == 3 && second == 2) {
            int triple = groups.get(0).getKey().ordinal();
            int pair   = groups.get(1).getKey().ordinal();
            return new HandResult(HandRank.FULL_HOUSE, sorted, new int[]{triple, pair});
        }

        // ── Flush ────────────────────────────────────────────────────────────
        if (isFlush) {
            int[] tb = sorted.stream().mapToInt(c -> c.rank().ordinal()).toArray();
            return new HandResult(HandRank.FLUSH, sorted, tb);
        }

        // ── Straight ─────────────────────────────────────────────────────────
        if (isStraight) {
            return new HandResult(HandRank.STRAIGHT, sorted, new int[]{strHigh});
        }

        // ── Three of a kind ──────────────────────────────────────────────────
        if (top == 3) {
            int triple = groups.get(0).getKey().ordinal();
            int k1     = groups.get(1).getKey().ordinal();
            int k2     = groups.get(2).getKey().ordinal();
            return new HandResult(HandRank.THREE_OF_A_KIND, sorted, new int[]{triple, k1, k2});
        }

        // ── Two pair ─────────────────────────────────────────────────────────
        if (top == 2 && second == 2) {
            int highPair = groups.get(0).getKey().ordinal();
            int lowPair  = groups.get(1).getKey().ordinal();
            int kicker   = groups.get(2).getKey().ordinal();
            return new HandResult(HandRank.TWO_PAIR, sorted, new int[]{highPair, lowPair, kicker});
        }

        // ── One pair ─────────────────────────────────────────────────────────
        if (top == 2) {
            int pair = groups.get(0).getKey().ordinal();
            int k1   = groups.get(1).getKey().ordinal();
            int k2   = groups.get(2).getKey().ordinal();
            int k3   = groups.get(3).getKey().ordinal();
            return new HandResult(HandRank.ONE_PAIR, sorted, new int[]{pair, k1, k2, k3});
        }

        // ── High card ────────────────────────────────────────────────────────
        int[] tb = sorted.stream().mapToInt(c -> c.rank().ordinal()).toArray();
        return new HandResult(HandRank.HIGH_CARD, sorted, tb);
    }

    // ── Straight detection ───────────────────────────────────────────────────

    /**
     * Returns the ordinal of the highest card in a straight, or {@code -1} if the
     * hand is not a straight.  Handles the ace-low wheel (A-2-3-4-5).
     *
     * @param sortedDesc five cards sorted descending by rank
     */
    private static int straightHighCard(List<Card> sortedDesc) {
        // Regular straight: five consecutive ranks
        boolean regular = true;
        for (int i = 0; i < 4; i++) {
            if (sortedDesc.get(i).rank().ordinal() - sortedDesc.get(i + 1).rank().ordinal() != 1) {
                regular = false;
                break;
            }
        }
        if (regular) return sortedDesc.get(0).rank().ordinal();

        // Ace-low wheel: sorted desc is A, 5, 4, 3, 2
        if (sortedDesc.get(0).rank() == Rank.ACE
                && sortedDesc.get(1).rank() == Rank.FIVE
                && sortedDesc.get(2).rank() == Rank.FOUR
                && sortedDesc.get(3).rank() == Rank.THREE
                && sortedDesc.get(4).rank() == Rank.TWO) {
            return Rank.FIVE.ordinal(); // high card of the wheel is 5
        }

        return -1;
    }
}
