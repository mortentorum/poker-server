package com.poker.engine.card;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * A standard 52-card deck. Call {@link #shuffle()} before dealing.
 * Pass a seed to the constructor for deterministic behaviour in tests.
 */
public class Deck {

    private final List<Card> cards = new ArrayList<>(52);
    private final Random random;
    private int dealIndex;

    /** Creates a deck with a fixed seed for reproducible shuffles. */
    public Deck(long seed) {
        this.random = new Random(seed);
        init();
    }

    /** Creates a deck with a non-deterministic random source. */
    public Deck() {
        this.random = new Random();
        init();
    }

    // ── Internal helpers ────────────────────────────────────────────────────

    private void init() {
        cards.clear();
        for (Suit suit : Suit.values()) {
            for (Rank rank : Rank.values()) {
                cards.add(new Card(rank, suit));
            }
        }
        dealIndex = 0;
    }

    // ── Public API ───────────────────────────────────────────────────────────

    /**
     * Re-initialises the deck to 52 cards and shuffles using the stored
     * {@link Random} instance, producing a deterministic result for seeded decks.
     */
    public void shuffle() {
        init();
        Collections.shuffle(cards, random);
    }

    /**
     * Deals one card from the top of the deck.
     *
     * @throws IllegalStateException if the deck is empty
     */
    public Card deal() {
        if (dealIndex >= cards.size()) {
            throw new IllegalStateException("Deck is empty");
        }
        return cards.get(dealIndex++);
    }

    /** Deals {@code n} cards and returns them as an unmodifiable list. */
    public List<Card> deal(int n) {
        List<Card> dealt = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            dealt.add(deal());
        }
        return Collections.unmodifiableList(dealt);
    }

    /** Returns the number of cards remaining in the deck. */
    public int remaining() {
        return cards.size() - dealIndex;
    }
}
