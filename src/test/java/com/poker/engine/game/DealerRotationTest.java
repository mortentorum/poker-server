package com.poker.engine.game;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.*;

/**
 * Verifies that the dealer button rotates correctly:
 * <ul>
 *   <li>Clockwise (one seat forward each hand) within a single {@link GameSession}.</li>
 *   <li>Correctly resumed when a new {@link GameSession} is created with
 *       {@code initialDealerPosition} — simulating what {@code GameRoom} does when it
 *       starts a fresh session per hand while preserving rotation.</li>
 *   <li>Skips players with no chips.</li>
 * </ul>
 */
class DealerRotationTest {

    private GameVariant variant;
    private GameConfig  config;
    private Player      alice, bob, carol;

    @BeforeEach
    void setUp() {
        variant = new TexasHoldemVariant();
        config  = new GameConfig(200, 1, 2);
        alice   = new Player("alice", "Alice", 200);
        bob     = new Player("bob",   "Bob",   200);
        carol   = new Player("carol", "Carol", 200);
    }

    // ── Single-session rotation ───────────────────────────────────────────────

    @Test
    void dealerAdvancesOnePositionEachHand() {
        GameSession session = new GameSession(variant, config, List.of(alice, bob, carol), 1L);

        session.startHand();
        int d1 = session.getDealerPosition(); // first dealer
        foldEveryone(session);

        session.startHand();
        int d2 = session.getDealerPosition();
        assertThat(d2).isEqualTo((d1 + 1) % 3);

        session.startHand();
        int d3 = session.getDealerPosition();
        assertThat(d3).isEqualTo((d2 + 1) % 3);
    }

    @Test
    void dealerWrapsAroundAfterLastSeat() {
        GameSession session = new GameSession(variant, config, List.of(alice, bob, carol), 1L);

        // Play 3 hands — dealer must cycle back to d1 on the 4th hand
        session.startHand();
        int d1 = session.getDealerPosition();
        foldEveryone(session);

        for (int i = 1; i <= 2; i++) {
            session.startHand();
            foldEveryone(session);
        }

        session.startHand();
        int d4 = session.getDealerPosition();
        assertThat(d4).isEqualTo(d1); // full rotation back to start
    }

    // ── Cross-session rotation (simulates GameRoom behaviour) ─────────────────

    @Test
    void dealerContinuesFromPreviousSessionWhenInitialPositionProvided() {
        // Hand 1 in session A
        GameSession sessionA = new GameSession(variant, config, List.of(alice, bob, carol), 1L);
        sessionA.startHand();
        int dealerAfterHand1 = sessionA.getDealerPosition();
        foldEveryone(sessionA);

        // Hand 2 in session B — resume from session A's dealer
        GameSession sessionB = new GameSession(variant, config, List.of(alice, bob, carol),
                dealerAfterHand1);
        sessionB.startHand();
        int dealerAfterHand2 = sessionB.getDealerPosition();

        assertThat(dealerAfterHand2).isEqualTo((dealerAfterHand1 + 1) % 3);
    }

    @Test
    void threeCrossSessionHandsCycleThroughAllSeats() {
        List<Player> players = List.of(alice, bob, carol);
        int dealerPos = -1; // initial: no previous hand

        int[] dealerSeats = new int[3];
        for (int hand = 0; hand < 3; hand++) {
            GameSession s = new GameSession(variant, config, players, dealerPos);
            s.startHand();
            dealerPos = s.getDealerPosition();
            dealerSeats[hand] = dealerPos;
            foldEveryone(s);
        }

        // All three seats should have been dealer exactly once
        assertThat(dealerSeats).containsExactlyInAnyOrder(0, 1, 2);
    }

    // ── Skip-busted-player rotation ───────────────────────────────────────────

    @Test
    void dealerSkipsZeroChipPlayer() {
        // Bob has no chips
        Player broke = new Player("bob", "Bob", 0);
        GameSession session = new GameSession(variant, config,
                List.of(alice, broke, carol), 0 /* initialDealerPos = Alice */);

        session.startHand(); // should advance past broke Bob to Carol (index 2)
        int dealer = session.getDealerPosition();
        assertThat(session.getPlayers().get(dealer).getId()).isNotEqualTo("bob");
    }

    @Test
    void minRaiseIsEnforcedByServer() {
        // Raise must be at least currentBet + lastRaiseIncrement
        GameSession session = new GameSession(variant, config, List.of(alice, bob, carol), 1L);
        session.startHand();

        Player utg = findCurrentPlayer(session);
        // Minimum raise pre-flop = BB (2) + BB (2) = 4 total
        assertThatThrownBy(() -> session.handleAction(utg.getId(), PlayerAction.raise(3)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Raise must be at least");
    }

    @Test
    void raiseAboveMinimumIsAccepted() {
        GameSession session = new GameSession(variant, config, List.of(alice, bob, carol), 1L);
        session.startHand();

        Player utg = findCurrentPlayer(session);
        assertThatCode(() -> session.handleAction(utg.getId(), PlayerAction.raise(6)))
                .doesNotThrowAnyException();
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private void foldEveryone(GameSession s) {
        Player first = findCurrentPlayer(s);
        if (first == null) return;
        s.handleAction(first.getId(), PlayerAction.FOLD);
        Player second = findCurrentPlayer(s);
        if (second == null) return;
        s.handleAction(second.getId(), PlayerAction.FOLD);
    }

    private Player findCurrentPlayer(GameSession s) {
        return s.getPlayers().stream()
                .filter(p -> p.getId().equals(s.getCurrentPlayerId()))
                .findFirst()
                .orElse(null);
    }
}
