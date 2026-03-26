package com.poker.engine.game;

import com.poker.engine.card.Card;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A player in the game. Mutable — chip stack, fold and all-in state change
 * as the hand progresses.
 */
public class Player {

    private final String id;
    private final String name;
    private int chips;
    private boolean folded;
    private boolean allIn;
    private List<Card> holeCards;

    public Player(String id, String name, int chips) {
        this.id = id;
        this.name = name;
        this.chips = chips;
        this.folded = false;
        this.allIn = false;
        this.holeCards = new ArrayList<>();
    }

    // ── Actions ──────────────────────────────────────────────────────────────

    /**
     * Deducts {@code amount} from the chip stack.  Sets {@link #allIn} when
     * chips reach zero.
     *
     * @throws IllegalStateException if the player has already folded, or if
     *                               {@code amount} exceeds the current chip count
     */
    public void bet(int amount) {
        if (folded) {
            throw new IllegalStateException("Player " + name + " has already folded");
        }
        if (amount > chips) {
            throw new IllegalStateException(
                    "Player " + name + " cannot bet " + amount + " (has " + chips + ")");
        }
        chips -= amount;
        if (chips == 0) {
            allIn = true;
        }
    }

    /** Marks this player as folded. */
    public void fold() {
        this.folded = true;
    }

    /**
     * Resets fold / all-in flags and clears hole cards ready for a new hand.
     * Does NOT restore chips — call {@link #addChips} for that.
     */
    public void resetForNewHand() {
        this.folded = false;
        this.allIn = false;
        this.holeCards = new ArrayList<>();
    }

    /** Adds chips to the player's stack (used to award pot winnings). */
    public void addChips(int amount) {
        if (amount < 0) throw new IllegalArgumentException("Amount must be non-negative");
        this.chips += amount;
    }

    /** Sets the player's hole cards for this hand. */
    public void setHoleCards(List<Card> cards) {
        this.holeCards = new ArrayList<>(cards);
    }

    // ── Getters ──────────────────────────────────────────────────────────────

    public String getId()             { return id; }
    public String getName()           { return name; }
    public int getChips()             { return chips; }
    public boolean isFolded()         { return folded; }
    public boolean isAllIn()          { return allIn; }

    public List<Card> getHoleCards() {
        return Collections.unmodifiableList(holeCards);
    }

    @Override
    public String toString() {
        return name + "(" + chips + ")";
    }
}
