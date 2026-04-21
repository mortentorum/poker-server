package com.poker.server.room;

import com.poker.engine.game.Player;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class DealerRotationTest {

    private Player p(String id, int chips) {
        return new Player(id, id, chips);
    }

    @Test
    void firstHand_returnsFirstEligiblePlayer() {
        List<Player> players = List.of(p("A", 200), p("B", 200), p("C", 200));
        Set<String> connected = Set.of("A", "B", "C");

        assertThat(DealerRotation.computeNextDealerPlayerId(players, connected, null))
                .isEqualTo("A");
    }

    @Test
    void normalRotation_advancesToNextSeat() {
        List<Player> players = List.of(p("A", 200), p("B", 200), p("C", 200), p("D", 200));
        Set<String> connected = Set.of("A", "B", "C", "D");

        assertThat(DealerRotation.computeNextDealerPlayerId(players, connected, "A"))
                .isEqualTo("B");
        assertThat(DealerRotation.computeNextDealerPlayerId(players, connected, "D"))
                .isEqualTo("A"); // wraps
    }

    @Test
    void bustedPlayerIsSkipped() {
        // B has no chips — rotation from A should skip to C
        List<Player> players = List.of(p("A", 200), p("B", 0), p("C", 200), p("D", 200));
        Set<String> connected = Set.of("A", "B", "C", "D");

        assertThat(DealerRotation.computeNextDealerPlayerId(players, connected, "A"))
                .isEqualTo("C");
    }

    @Test
    void disconnectedPlayerIsSkipped() {
        List<Player> players = List.of(p("A", 200), p("B", 200), p("C", 200), p("D", 200));
        Set<String> connected = Set.of("A", "C", "D"); // B disconnected

        assertThat(DealerRotation.computeNextDealerPlayerId(players, connected, "A"))
                .isEqualTo("C");
    }

    @Test
    void lastDealerNoLongerEligible_resumesFromTheirSeat() {
        // B was last dealer; B then busted/left. Next should be C (the player
        // after B in seat order), not A (which was the old fallback bug).
        List<Player> players = List.of(p("A", 200), p("B", 0), p("C", 200), p("D", 200));
        Set<String> connected = Set.of("A", "B", "C", "D");

        assertThat(DealerRotation.computeNextDealerPlayerId(players, connected, "B"))
                .isEqualTo("C");
    }

    @Test
    void lastDealerLeftAndNextSeatAlsoIneligible_skipsForward() {
        // B was last dealer (now busted); C has also busted. Next should be D.
        List<Player> players = List.of(p("A", 200), p("B", 0), p("C", 0), p("D", 200));
        Set<String> connected = Set.of("A", "B", "C", "D");

        assertThat(DealerRotation.computeNextDealerPlayerId(players, connected, "B"))
                .isEqualTo("D");
    }

    @Test
    void lastDealerLeftAndRotationWrapsAround() {
        // D was last dealer (now busted); only A is still eligible.
        List<Player> players = List.of(p("A", 200), p("B", 0), p("C", 0), p("D", 0));
        Set<String> connected = Set.of("A", "B", "C", "D");

        assertThat(DealerRotation.computeNextDealerPlayerId(players, connected, "D"))
                .isEqualTo("A");
    }

    @Test
    void twoActivePlayersOfFour_rotatesBetweenThem() {
        // Matches the user-reported scenario: 4 seated, 2 still with chips.
        List<Player> players = List.of(p("A", 200), p("B", 0), p("C", 200), p("D", 0));
        Set<String> connected = Set.of("A", "B", "C", "D");

        // A just dealt — next should be C
        assertThat(DealerRotation.computeNextDealerPlayerId(players, connected, "A"))
                .isEqualTo("C");
        // C just dealt — wraps back to A
        assertThat(DealerRotation.computeNextDealerPlayerId(players, connected, "C"))
                .isEqualTo("A");
    }

    @Test
    void noEligiblePlayers_returnsNull() {
        List<Player> players = List.of(p("A", 0), p("B", 0));
        Set<String> connected = Set.of("A", "B");

        assertThat(DealerRotation.computeNextDealerPlayerId(players, connected, "A"))
                .isNull();
        assertThat(DealerRotation.computeNextDealerPlayerId(players, connected, null))
                .isNull();
    }

    @Test
    void lastDealerUnknownId_fallsBackToFirstEligible() {
        List<Player> players = List.of(p("A", 200), p("B", 200));
        Set<String> connected = Set.of("A", "B");

        assertThat(DealerRotation.computeNextDealerPlayerId(players, connected, "UNKNOWN"))
                .isEqualTo("A");
    }
}
