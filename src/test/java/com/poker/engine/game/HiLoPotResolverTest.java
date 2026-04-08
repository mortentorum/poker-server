package com.poker.engine.game;

import com.poker.engine.card.Card;
import com.poker.engine.card.Rank;
import com.poker.engine.card.Suit;
import com.poker.engine.eval.HandRank;
import com.poker.engine.eval.HandResult;
import com.poker.engine.eval.LowHandResult;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;

class HiLoPotResolverTest {

    private static Card c(Rank r, Suit s) { return new Card(r, s); }

    private static HandResult highHand(HandRank rank, int... tiebreakers) {
        return new HandResult(rank, List.of(), tiebreakers);
    }

    private static LowHandResult lowHand(int... ranks) {
        return new LowHandResult(List.of(), ranks);
    }

    private Pot buildPot(Map<String, Integer> contributions) {
        Pot pot = new Pot();
        contributions.forEach((id, amount) -> {
            Player p = new Player(id, id, amount);
            p.bet(amount);
            pot.addBet(p, amount);
        });
        return pot;
    }

    // ── Basic split scenarios ─────────────────────────────────────────────────

    @Test
    void splitEvenlyBetweenHighAndLow() {
        // Alice wins high, Bob wins low — pot of 200 splits 100/100
        Pot pot = buildPot(Map.of("alice", 100, "bob", 100));
        Map<String, HandResult> high = Map.of(
                "alice", highHand(HandRank.TWO_PAIR, 10, 8, 5),
                "bob",   highHand(HandRank.ONE_PAIR, 5, 10, 9, 7));
        Map<String, LowHandResult> low = Map.of(
                "bob", lowHand(7, 4, 3, 2, 1));  // alice has no qualifying low

        Map<String, Integer> winnings = HiLoPotResolver.resolve(pot, high, low);
        assertThat(winnings.get("alice")).isEqualTo(100);
        assertThat(winnings.get("bob")).isEqualTo(100);
    }

    @Test
    void noQualifyingLow_allToHighWinner() {
        Pot pot = buildPot(Map.of("alice", 150, "bob", 150));
        Map<String, HandResult> high = Map.of(
                "alice", highHand(HandRank.FULL_HOUSE, 8, 5),
                "bob",   highHand(HandRank.TWO_PAIR,   10, 8, 5));
        Map<String, LowHandResult> low = Map.of(); // nobody qualifies

        Map<String, Integer> winnings = HiLoPotResolver.resolve(pot, high, low);
        assertThat(winnings.get("alice")).isEqualTo(300);
        assertThat(winnings.getOrDefault("bob", 0)).isZero();
    }

    @Test
    void scoop_samePlayerWinsHighAndLow() {
        Pot pot = buildPot(Map.of("alice", 100, "bob", 100, "carol", 100));
        Map<String, HandResult> high = Map.of(
                "alice", highHand(HandRank.FLUSH, 12, 10, 9, 7, 5),
                "bob",   highHand(HandRank.ONE_PAIR, 5, 10, 9, 7),
                "carol", highHand(HandRank.ONE_PAIR, 4, 10, 9, 7));
        Map<String, LowHandResult> low = Map.of(
                "alice", lowHand(5, 4, 3, 2, 1),  // wheel — best low
                "bob",   lowHand(7, 4, 3, 2, 1)); // worse low

        Map<String, Integer> winnings = HiLoPotResolver.resolve(pot, high, low);
        // Alice wins high half (150) and low half (150) = 300
        assertThat(winnings.get("alice")).isEqualTo(300);
        assertThat(winnings.getOrDefault("bob", 0)).isZero();
        assertThat(winnings.getOrDefault("carol", 0)).isZero();
    }

    @Test
    void oddChipGoesToHighWinner() {
        // Pot of 101 — high gets 51, low gets 50
        Player alice = new Player("alice", "alice", 51);
        Player bob   = new Player("bob",   "bob",   50);
        alice.bet(51); bob.bet(50);
        Pot pot = new Pot();
        pot.addBet(alice, 51);
        pot.addBet(bob, 50);

        Map<String, HandResult> high = Map.of(
                "alice", highHand(HandRank.FLUSH, 12, 10, 9, 7, 5),
                "bob",   highHand(HandRank.ONE_PAIR, 5, 10, 9, 7));
        Map<String, LowHandResult> low = Map.of(
                "bob", lowHand(7, 4, 3, 2, 1));

        // pot total = 101
        Map<String, Integer> winnings = HiLoPotResolver.resolve(pot, high, low);
        // High half = ceil(101/2) = 51 → alice
        // Low half  = floor(101/2) = 50 → bob
        assertThat(winnings.get("alice")).isEqualTo(51);
        assertThat(winnings.get("bob")).isEqualTo(50);
    }

    @Test
    void tieOnHigh_splitHighHalf() {
        // Alice and Bob tie for high; Carol wins low
        Pot pot = buildPot(Map.of("alice", 100, "bob", 100, "carol", 100));
        Map<String, HandResult> high = Map.of(
                "alice", highHand(HandRank.ONE_PAIR, 5, 10, 9, 7),
                "bob",   highHand(HandRank.ONE_PAIR, 5, 10, 9, 7), // tie with alice
                "carol", highHand(HandRank.HIGH_CARD, 12, 10, 9, 7, 5));
        Map<String, LowHandResult> low = Map.of(
                "carol", lowHand(7, 4, 3, 2, 1));

        Map<String, Integer> winnings = HiLoPotResolver.resolve(pot, high, low);
        // High half = 150 → split between alice and bob = 75 each
        // Low half = 150 → carol
        assertThat(winnings.get("alice")).isEqualTo(75);
        assertThat(winnings.get("bob")).isEqualTo(75);
        assertThat(winnings.get("carol")).isEqualTo(150);
    }

    @Test
    void tieOnLow_splitLowHalf() {
        // Alice wins high; Bob and Carol tie for low
        Pot pot = buildPot(Map.of("alice", 100, "bob", 100, "carol", 100));
        Map<String, HandResult> high = Map.of(
                "alice", highHand(HandRank.FLUSH, 12, 10, 9, 7, 5),
                "bob",   highHand(HandRank.ONE_PAIR, 5, 10, 9, 7),
                "carol", highHand(HandRank.ONE_PAIR, 4, 10, 9, 7));
        Map<String, LowHandResult> low = Map.of(
                "bob",   lowHand(7, 4, 3, 2, 1), // tie
                "carol", lowHand(7, 4, 3, 2, 1)); // tie

        Map<String, Integer> winnings = HiLoPotResolver.resolve(pot, high, low);
        // High half = 150 → alice
        // Low half = 150 → bob and carol = 75 each
        assertThat(winnings.get("alice")).isEqualTo(150);
        assertThat(winnings.get("bob")).isEqualTo(75);
        assertThat(winnings.get("carol")).isEqualTo(75);
    }

    @Test
    void threeWayPot_onlyHighAndLowWinnersGetChips() {
        // Carol has no qualifying hand of any kind
        Pot pot = buildPot(Map.of("alice", 100, "bob", 100, "carol", 100));
        Map<String, HandResult> high = Map.of(
                "alice", highHand(HandRank.TWO_PAIR, 10, 8, 5),
                "bob",   highHand(HandRank.ONE_PAIR, 5, 10, 9, 7),
                "carol", highHand(HandRank.HIGH_CARD, 8, 7, 5, 4, 2));
        Map<String, LowHandResult> low = Map.of(
                "bob", lowHand(8, 4, 3, 2, 1));

        Map<String, Integer> winnings = HiLoPotResolver.resolve(pot, high, low);
        assertThat(winnings.get("alice")).isEqualTo(150); // high half
        assertThat(winnings.get("bob")).isEqualTo(150);   // low half
        assertThat(winnings.getOrDefault("carol", 0)).isZero();
    }

    @Test
    void sidePot_allInPlayerIneligibleForMainPot() {
        // Carol goes all-in for 50; Alice and Bob each put in 100
        // Main pot (150) = carol + alice + bob eligible; side pot (100) = alice + bob only
        Player alice = new Player("alice", "alice", 100); alice.bet(100);
        Player bob   = new Player("bob",   "bob",   100); bob.bet(100);
        Player carol = new Player("carol", "carol",  50); carol.bet(50);
        Pot pot = new Pot();
        pot.addBet(alice, 100);
        pot.addBet(bob,   100);
        pot.addBet(carol,  50);

        // Carol has best high; Alice has qualifying low
        Map<String, HandResult> high = Map.of(
                "carol", highHand(HandRank.FLUSH, 12, 10, 9, 7, 5),
                "alice", highHand(HandRank.ONE_PAIR, 5, 10, 9, 7),
                "bob",   highHand(HandRank.HIGH_CARD, 12, 10, 9, 7, 5));
        Map<String, LowHandResult> low = Map.of(
                "alice", lowHand(6, 4, 3, 2, 1));

        Map<String, Integer> winnings = HiLoPotResolver.resolve(pot, high, low);
        int total = winnings.values().stream().mapToInt(Integer::intValue).sum();
        assertThat(total).isEqualTo(250); // all chips distributed
    }

    @Test
    void highOnlyVariant_allToHighWinner() {
        // For completeness: empty lowHands → all chips to best high hand
        Pot pot = buildPot(Map.of("alice", 100, "bob", 100));
        Map<String, HandResult> high = Map.of(
                "alice", highHand(HandRank.FULL_HOUSE, 10, 5),
                "bob",   highHand(HandRank.TWO_PAIR, 10, 5, 3));
        Map<String, LowHandResult> low = Map.of();

        Map<String, Integer> winnings = HiLoPotResolver.resolve(pot, high, low);
        assertThat(winnings.get("alice")).isEqualTo(200);
        assertThat(winnings.getOrDefault("bob", 0)).isZero();
    }
}
