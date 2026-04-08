package com.poker.engine.game;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.*;

class BettingRoundPotLimitTest {

    private static final int BIG_BLIND = 10;

    private Player player(String id, int chips) {
        return new Player(id, id, chips);
    }

    // ── Pot-limit max raise calculation ───────────────────────────────────────

    @Test
    void potLimitMaxRaise_noExistingBet() {
        // Pre-flop with pot = 0, no bets: first player can raise to 2×BB = 20
        // preRoundPot = 0, currentBet = 0, pot = 0
        // callAmount = 0, potAfterCall = 0, maxRaiseTo = 0 + 0 = 0 + BB = bigBlind?
        // Actually: callAmount=0, totalPotNow=0, potAfterCall=0, maxRaiseTotal=contribution+0+0
        // Hmm — when pot is empty and no bet, pot-limit max = 0. That can't be right.
        // Let me think: with initialBet=0, the round starts clean. First action is a "bet" not a raise.
        // Min bet = bigBlind (lastRaiseIncrement). Max bet = potAfterCall = totalPotNow + 0 = preRoundPot.
        // If preRoundPot = 0: maxRaiseTotal = 0 → capped at minRaiseTotal = bigBlind.
        // This is correct because when there's no pot, you can only bet the minimum (big blind).
        // But in practice, post-flop with pot > 0 is more interesting. Let's test that.
        Player alice = player("alice", 200);
        Player bob   = player("bob",   200);
        // Post-flop round, pot = 100 from previous street, no current bets
        BettingRound round = new BettingRound(
                List.of(alice, bob), BIG_BLIND,
                BettingStructure.POT_LIMIT, 100);

        // Alice's turn: callAmount=0, potNow = 100 + 0 = 100, potAfterCall = 100
        // maxRaiseTotal = 0 + 0 + 100 = 100
        RaiseBounds bounds = round.getRaiseBounds(alice);
        assertThat(bounds).isNotNull();
        assertThat(bounds.minRaiseTo()).isEqualTo(BIG_BLIND); // min = bigBlind (first bet)
        assertThat(bounds.maxRaiseTo()).isEqualTo(100);       // pot-limit max = pot size
    }

    @Test
    void potLimitMaxRaise_withExistingBet() {
        // Pot = 100, Bob bets 50. Alice wants to raise.
        // callAmount = 50, totalPotNow = 100 + 50 = 150, potAfterCall = 150 + 50 = 200
        // maxRaiseTotal = alice_contrib(0) + 50 (call) + 200 (pot after call) = 250
        Player alice = player("alice", 300);
        Player bob   = player("bob",   300);
        BettingRound round = new BettingRound(
                List.of(alice, bob), BIG_BLIND,
                BettingStructure.POT_LIMIT, 100);

        // Bob bets 50 first — alice acts second
        // Actually alice is first in actionOrder. Let's swap order so bob acts first.
        Player alice2 = player("alice2", 300);
        Player bob2   = player("bob2",   300);
        BettingRound round2 = new BettingRound(
                List.of(bob2, alice2), BIG_BLIND,
                BettingStructure.POT_LIMIT, 100);

        // Bob bets 50 (raise to 50 total)
        round2.act(bob2, PlayerAction.raise(50));

        // Alice's bounds: callAmount=50, totalPotNow=100+50=150, potAfterCall=150+50=200
        // maxRaiseTotal = 0 + 50 + 200 = 250
        RaiseBounds bounds = round2.getRaiseBounds(alice2);
        assertThat(bounds).isNotNull();
        assertThat(bounds.maxRaiseTo()).isEqualTo(250);
    }

    @Test
    void potLimitCannotExceedMaxInAct() {
        Player alice = player("alice", 500);
        Player bob   = player("bob",   500);
        BettingRound round = new BettingRound(
                List.of(bob, alice), BIG_BLIND,
                BettingStructure.POT_LIMIT, 100);
        round.act(bob, PlayerAction.raise(50)); // bob bets 50

        // potLimitMax = 0 (alice contrib) + 50 (call) + 200 (pot-after-call) = 250
        // Use 300: within alice's chips (500) but above pot-limit max (250)
        assertThatThrownBy(() -> round.act(alice, PlayerAction.raise(300)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("pot-limit");
    }

    @Test
    void potLimitAllInWithinLimitIsValid() {
        // Player with few chips can go all-in even if less than pot-limit max
        Player alice = player("alice", 30); // only 30 chips
        Player bob   = player("bob",   500);
        BettingRound round = new BettingRound(
                List.of(bob, alice), BIG_BLIND,
                BettingStructure.POT_LIMIT, 100);
        round.act(bob, PlayerAction.raise(50)); // bob bets 50

        // Alice goes all-in for 30 (30 < potlimit max)
        assertThatCode(() -> round.act(alice, PlayerAction.ALL_IN)).doesNotThrowAnyException();
    }

    @Test
    void noLimit_maxRaiseIsAllIn() {
        Player alice = player("alice", 500);
        Player bob   = player("bob",   500);
        BettingRound round = new BettingRound(
                List.of(alice, bob), BIG_BLIND,
                BettingStructure.NO_LIMIT, 100);

        RaiseBounds bounds = round.getRaiseBounds(alice);
        assertThat(bounds).isNotNull();
        // NO_LIMIT: max = alice's chips (500 total contrib + chips = 0 + 500 = 500)
        assertThat(bounds.maxRaiseTo()).isEqualTo(500);
    }

    @Test
    void noLimit_existingBehaviourUnchanged() {
        // Existing no-limit tests should still pass with the new constructor
        Player utg = player("UTG", 200);
        Player sb  = player("SB",  200);
        Player bb  = player("BB",  200);

        sb.bet(5);  // post SB
        bb.bet(10); // post BB

        // Use the old 4-arg constructor (no structure = NO_LIMIT, preRoundPot = 0)
        BettingRound round = new BettingRound(
                List.of(utg, sb, bb), BIG_BLIND,
                Map.of("SB", 5, "BB", 10), 10);

        assertThat(round.getCurrentPlayer().getId()).isEqualTo("UTG");
        assertThat(round.getValidActions(utg)).contains(PlayerAction.FOLD, PlayerAction.CALL);
    }

    @Test
    void preFlopPotLimit_blindsIncluded() {
        // Pre-flop: SB=5, BB=10, preRoundPot=0 (blinds are in this round)
        // UTG's first action: callAmount=10, totalPotNow=0+5+10=15, potAfterCall=15+10=25
        // maxRaiseTotal = 0 + 10 + 25 = 35
        Player utg = player("UTG", 200);
        Player sb  = player("SB",  200);
        Player bb  = player("BB",  200);
        sb.bet(5);
        bb.bet(10);

        BettingRound round = new BettingRound(
                List.of(utg, sb, bb), BIG_BLIND,
                Map.of("SB", 5, "BB", 10), 10,
                BettingStructure.POT_LIMIT, 0);

        RaiseBounds bounds = round.getRaiseBounds(utg);
        assertThat(bounds).isNotNull();
        assertThat(bounds.minRaiseTo()).isEqualTo(20); // currentBet(10) + bigBlind(10)
        assertThat(bounds.maxRaiseTo()).isEqualTo(35); // call 10 + pot-after-call 25 = 35
    }

    @Test
    void getRaiseBounds_returnsNullWhenNotTurn() {
        Player alice = player("alice", 200);
        Player bob   = player("bob",   200);
        BettingRound round = new BettingRound(
                List.of(alice, bob), BIG_BLIND,
                BettingStructure.POT_LIMIT, 100);

        // Bob is not the current player
        assertThat(round.getRaiseBounds(bob)).isNull();
    }

    // ── ALL_IN visibility in pot-limit ───────────────────────────────────────

    @Test
    void potLimit_allInHidden_whenChipsExceedPotLimitCap() {
        // Pot = 100, no existing bet. potLimitMax = 0+0+100 = 100.
        // Alice has 200 chips → allInTotal = 200 > potLimitMax (100) → ALL_IN hidden.
        // She must use RAISE capped at 100 instead.
        Player alice = player("alice", 200);
        Player bob   = player("bob",   200);
        BettingRound round = new BettingRound(
                List.of(alice, bob), BIG_BLIND,
                BettingStructure.POT_LIMIT, 100);

        assertThat(round.getValidActions(alice)).doesNotContain(PlayerAction.ALL_IN);
        assertThat(round.getValidActions(alice)).contains(PlayerAction.raise(BIG_BLIND)); // RAISE still available
    }

    @Test
    void potLimit_allInShown_whenChipsWithinPotLimitCap() {
        // Pot = 100, no existing bet. potLimitMax = 100.
        // Alice has 80 chips → allInTotal = 80 ≤ 100 → ALL_IN is shown.
        Player alice = player("alice", 80);
        Player bob   = player("bob",  200);
        BettingRound round = new BettingRound(
                List.of(alice, bob), BIG_BLIND,
                BettingStructure.POT_LIMIT, 100);

        assertThat(round.getValidActions(alice)).contains(PlayerAction.ALL_IN);
    }

    @Test
    void potLimit_allInShown_whenPlayerCannotAffordFullCall() {
        // Bob bets 50 into pot of 100. Alice only has 30 chips — she can't call, must fold or go all-in.
        // allInTotal (0+30=30) < currentBet (50) → potLimitMax is large; allIn ≤ potLimitMax → shown.
        Player alice = player("alice", 30);
        Player bob   = player("bob",  200);
        BettingRound round = new BettingRound(
                List.of(bob, alice), BIG_BLIND,
                BettingStructure.POT_LIMIT, 100);
        round.act(bob, PlayerAction.raise(50));

        Set<PlayerAction> actions = round.getValidActions(alice);
        assertThat(actions).contains(PlayerAction.ALL_IN);
        assertThat(actions).doesNotContain(PlayerAction.CALL); // can't afford full call
    }

    @Test
    void noLimit_allInAlwaysVisible() {
        // In no-limit, ALL_IN is always shown regardless of stack size vs. pot
        Player alice = player("alice", 1000);
        Player bob   = player("bob",    500);
        BettingRound round = new BettingRound(
                List.of(alice, bob), BIG_BLIND,
                BettingStructure.NO_LIMIT, 50);

        assertThat(round.getValidActions(alice)).contains(PlayerAction.ALL_IN);
    }

    // ── maxRaiseTo as pot-limit cap (used for "Pot" button in the UI) ─────────

    @Test
    void maxRaiseTo_equalsPotLimitMax_postFlop() {
        // After call with no bets: potLimitMax = pot = 100.
        // The frontend uses maxRaiseTo as the "Pot" button value in pot-limit games.
        Player alice = player("alice", 300);
        Player bob   = player("bob",   300);
        BettingRound round = new BettingRound(
                List.of(alice, bob), BIG_BLIND,
                BettingStructure.POT_LIMIT, 100);

        RaiseBounds bounds = round.getRaiseBounds(alice);
        assertThat(bounds).isNotNull();
        assertThat(bounds.maxRaiseTo()).isEqualTo(100); // Pot button should show 100
    }

    @Test
    void maxRaiseTo_equalsPotLimitMax_afterBet() {
        // Bob bets 50 into pot 100. Alice raising: potLimitMax = 0+50+(150+50) = 250.
        Player alice = player("alice", 300);
        Player bob   = player("bob",   300);
        BettingRound round = new BettingRound(
                List.of(bob, alice), BIG_BLIND,
                BettingStructure.POT_LIMIT, 100);
        round.act(bob, PlayerAction.raise(50));

        RaiseBounds bounds = round.getRaiseBounds(alice);
        assertThat(bounds).isNotNull();
        assertThat(bounds.maxRaiseTo()).isEqualTo(250); // Pot button should show 250
    }

    @Test
    void potLimitRaiseReopensAction() {
        // A pot-limit raise should still reopen action (same as no-limit)
        Player alice = player("alice", 300);
        Player bob   = player("bob",   300);
        Player carol = player("carol", 300);
        BettingRound round = new BettingRound(
                List.of(alice, bob, carol), BIG_BLIND,
                BettingStructure.POT_LIMIT, 100);

        round.act(alice, PlayerAction.raise(50)); // alice bets 50
        round.act(bob, PlayerAction.raise(100));  // bob re-raises to 100 (pot-limit valid: pot~200)

        // Alice must act again after bob's raise
        assertThat(round.getCurrentPlayer().getId()).isEqualTo("carol");
        round.act(carol, PlayerAction.FOLD);
        // Now alice must act
        assertThat(round.getCurrentPlayer().getId()).isEqualTo("alice");
    }
}
