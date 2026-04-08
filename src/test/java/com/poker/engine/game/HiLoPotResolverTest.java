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

    // ── User-specified test cases ─────────────────────────────────────────────

    /**
     * Test case 1: Pot=50. Alice wins high, Bob wins low.
     * Each should get 25.
     */
    @Test
    void tc1_basicSplit_pot50() {
        Pot pot = buildPot(Map.of("alice", 25, "bob", 25));
        Map<String, HandResult> high = Map.of(
                "alice", highHand(HandRank.FLUSH,    12, 10, 9, 7, 5),
                "bob",   highHand(HandRank.ONE_PAIR,  5, 10, 9, 7));
        Map<String, LowHandResult> low = Map.of(
                "bob", lowHand(6, 4, 3, 2, 1));

        Map<String, Integer> winnings = HiLoPotResolver.resolve(pot, high, low);
        assertThat(winnings.get("alice")).isEqualTo(25); // high half
        assertThat(winnings.get("bob")).isEqualTo(25);   // low half
    }

    /**
     * Test case 2: Pot=100. Alice wins high; Alice and Bob tie for low.
     * High half (50) → Alice. Low half (50) → 25 each.
     * Alice total: 75. Bob total: 25.
     */
    @Test
    void tc2_highWinnerTiesLow_pot100() {
        Pot pot = buildPot(Map.of("alice", 50, "bob", 50));
        Map<String, HandResult> high = Map.of(
                "alice", highHand(HandRank.FLUSH,    12, 10, 9, 7, 5),
                "bob",   highHand(HandRank.ONE_PAIR,  5, 10, 9, 7));
        Map<String, LowHandResult> low = Map.of(
                "alice", lowHand(7, 4, 3, 2, 1),
                "bob",   lowHand(7, 4, 3, 2, 1)); // exact tie

        Map<String, Integer> winnings = HiLoPotResolver.resolve(pot, high, low);
        assertThat(winnings.get("alice")).isEqualTo(75);
        assertThat(winnings.get("bob")).isEqualTo(25);
    }

    /**
     * Test case 3: Pot=50. Alice wins high; Alice and Bob tie for low.
     * High half = ceil(50/2) = 25 → Alice.
     * Low half  = floor(50/2) = 25 → split between Alice and Bob = 12 each + 1 odd chip.
     * Odd chip goes to first player in position order (alice, since she was added first).
     * Alice total: 25 + 13 = 38. Bob total: 12.
     */
    @Test
    void tc3_highWinnerTiesLow_pot50_oddChip() {
        // Build pot with alice first so she has position advantage on odd chip
        Pot pot = new Pot();
        Player alice = new Player("alice", "alice", 25); alice.bet(25); pot.addBet(alice, 25);
        Player bob   = new Player("bob",   "bob",   25); bob.bet(25);   pot.addBet(bob,   25);

        Map<String, HandResult> high = Map.of(
                "alice", highHand(HandRank.FLUSH,   12, 10, 9, 7, 5),
                "bob",   highHand(HandRank.ONE_PAIR, 5, 10, 9, 7));
        Map<String, LowHandResult> low = Map.of(
                "alice", lowHand(7, 4, 3, 2, 1),
                "bob",   lowHand(7, 4, 3, 2, 1)); // exact tie

        Map<String, Integer> winnings = HiLoPotResolver.resolve(pot, high, low);
        int aliceTotal = winnings.get("alice");
        int bobTotal   = winnings.get("bob");

        assertThat(aliceTotal + bobTotal).isEqualTo(50); // all chips distributed
        // High half (25) → alice. Low half (25) → 12 each, odd chip to alice (first in position).
        assertThat(aliceTotal).isEqualTo(38); // 25 (high) + 13 (low with odd chip)
        assertThat(bobTotal).isEqualTo(12);
    }

    /**
     * Test case 4 (pot=120): Three players. Alice wins high; Bob and Carol tie for low.
     * Equal contributions (40 each) ensure no side pots.
     * High half (60) → Alice. Low half (60) → Bob and Carol 30 each.
     */
    @Test
    void tc4_threePlayer_highWinnerTiedLow_pot120() {
        Pot pot = buildPot(Map.of("alice", 40, "bob", 40, "carol", 40));

        Map<String, HandResult> high = Map.of(
                "alice", highHand(HandRank.FLUSH,    12, 10, 9, 7, 5),
                "bob",   highHand(HandRank.ONE_PAIR,  5, 10, 9, 7),
                "carol", highHand(HandRank.ONE_PAIR,  4, 10, 9, 7));
        Map<String, LowHandResult> low = Map.of(
                "bob",   lowHand(7, 4, 3, 2, 1),
                "carol", lowHand(7, 4, 3, 2, 1)); // exact tie

        Map<String, Integer> winnings = HiLoPotResolver.resolve(pot, high, low);
        assertThat(winnings.values().stream().mapToInt(i -> i).sum()).isEqualTo(120);
        assertThat(winnings.get("alice")).isEqualTo(60); // high half
        assertThat(winnings.get("bob")).isEqualTo(30);   // half of low half
        assertThat(winnings.get("carol")).isEqualTo(30); // half of low half
    }

    /**
     * Test case 4 (pot=50): Three players. Alice wins high; Bob and Carol tie for low.
     * High half = ceil(50/2) = 25 → Alice.
     * Low half  = floor(50/2) = 25 → Bob and Carol: 12 each + 1 odd chip to first in position.
     */
    @Test
    void tc4_threePlayer_highWinnerTiedLow_pot50_oddChip() {
        Pot pot = new Pot();
        Player alice = new Player("alice", "alice", 50); alice.bet(17); pot.addBet(alice, 17);
        Player bob   = new Player("bob",   "bob",   50); bob.bet(17);   pot.addBet(bob,   17);
        Player carol = new Player("carol", "carol", 50); carol.bet(16); pot.addBet(carol, 16);

        Map<String, HandResult> high = Map.of(
                "alice", highHand(HandRank.FLUSH,    12, 10, 9, 7, 5),
                "bob",   highHand(HandRank.ONE_PAIR,  5, 10, 9, 7),
                "carol", highHand(HandRank.ONE_PAIR,  4, 10, 9, 7));
        Map<String, LowHandResult> low = Map.of(
                "bob",   lowHand(7, 4, 3, 2, 1),
                "carol", lowHand(7, 4, 3, 2, 1));

        Map<String, Integer> winnings = HiLoPotResolver.resolve(pot, high, low);
        int total = winnings.values().stream().mapToInt(i -> i).sum();
        assertThat(total).isEqualTo(50); // all chips distributed
        // High half = 25 → alice. Low half = 25 → bob (13) + carol (12), odd chip to bob (first in low position)
        assertThat(winnings.get("alice")).isEqualTo(25);
        int bobShare   = winnings.getOrDefault("bob",   0);
        int carolShare = winnings.getOrDefault("carol", 0);
        assertThat(bobShare + carolShare).isEqualTo(25);
        assertThat(Math.abs(bobShare - carolShare)).isEqualTo(1); // one gets 13, other 12
    }
}
