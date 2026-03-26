package com.poker.engine.game;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;

class BettingRoundTest {

    private static final int BIG_BLIND = 10;

    // ── Helpers ───────────────────────────────────────────────────────────────

    private Player player(String id, int chips) {
        return new Player(id, id, chips);
    }

    /**
     * Creates a pre-flop betting round with SB = 5 and BB = 10 already posted.
     * Action order: UTG → SB → BB.
     */
    private BettingRound preFlopRound(Player utg, Player sb, Player bb) {
        sb.bet(5);  // post small blind
        bb.bet(10); // post big blind

        Map<String, Integer> contributions = Map.of(sb.getId(), 5, bb.getId(), 10);
        return new BettingRound(List.of(utg, sb, bb), BIG_BLIND, contributions, 10);
    }

    // ── Pre-flop action order ─────────────────────────────────────────────────

    @Test
    void preFlopActionStartsAtUtg() {
        Player utg = player("UTG", 200);
        Player sb  = player("SB",  200);
        Player bb  = player("BB",  200);

        BettingRound round = preFlopRound(utg, sb, bb);
        assertThat(round.getCurrentPlayer().getId()).isEqualTo("UTG");
    }

    @Test
    void bbHasOptionToCheckWhenNoRaise() {
        Player utg = player("UTG", 200);
        Player sb  = player("SB",  200);
        Player bb  = player("BB",  200);

        BettingRound round = preFlopRound(utg, sb, bb);
        round.act(utg, PlayerAction.CALL);  // UTG calls 10
        round.act(sb,  PlayerAction.CALL);  // SB completes to 10
        // Now it's BB's turn — they can check or raise
        assertThat(round.getCurrentPlayer().getId()).isEqualTo("BB");
        assertThat(round.getValidActions(bb)).contains(PlayerAction.CHECK);
        assertThat(round.isComplete()).isFalse();

        round.act(bb, PlayerAction.CHECK);
        assertThat(round.isComplete()).isTrue();
    }

    // ── Check-around ──────────────────────────────────────────────────────────

    @Test
    void checkAroundCompletesRound() {
        Player a = player("A", 500);
        Player b = player("B", 500);
        Player c = player("C", 500);

        BettingRound round = new BettingRound(List.of(a, b, c), BIG_BLIND);
        round.act(a, PlayerAction.CHECK);
        round.act(b, PlayerAction.CHECK);
        assertThat(round.isComplete()).isFalse();
        round.act(c, PlayerAction.CHECK);
        assertThat(round.isComplete()).isTrue();
    }

    // ── Raise and re-raise ────────────────────────────────────────────────────

    @Test
    void raiseAndReraiseFlow() {
        // A bets 10, B raises to 30, C folds, A calls → round complete
        Player a = player("A", 500);
        Player b = player("B", 500);
        Player c = player("C", 500);

        BettingRound round = new BettingRound(List.of(a, b, c), BIG_BLIND);
        // A opens to 10
        int aChips = round.act(a, PlayerAction.raise(10));
        assertThat(aChips).isEqualTo(10);
        assertThat(round.getCurrentBet()).isEqualTo(10);

        // B re-raises to 30
        round.act(b, PlayerAction.raise(30));
        assertThat(round.getCurrentBet()).isEqualTo(30);

        // C folds — A must act again (raise reopened betting)
        round.act(c, PlayerAction.FOLD);
        assertThat(round.getCurrentPlayer().getId()).isEqualTo("A");
        assertThat(round.isComplete()).isFalse();

        // A calls
        round.act(a, PlayerAction.CALL);
        assertThat(round.isComplete()).isTrue();
    }

    // ── Fold leaves pot ───────────────────────────────────────────────────────

    @Test
    void allButOneFoldEndsRound() {
        Player a = player("A", 500);
        Player b = player("B", 500);
        Player c = player("C", 500);

        BettingRound round = new BettingRound(List.of(a, b, c), BIG_BLIND);
        round.act(a, PlayerAction.raise(20));
        round.act(b, PlayerAction.FOLD);
        assertThat(round.isComplete()).isFalse();
        round.act(c, PlayerAction.FOLD);
        assertThat(round.isComplete()).isTrue();
    }

    // ── All-in shorter than current bet ──────────────────────────────────────

    @Test
    void shortAllInDoesNotReopenBettingForAlreadyActed() {
        // A bets 100, B calls 100, then C (50 chips) goes all-in for 50
        // That's a short call (<100), so A and B should NOT be reopened
        Player a = player("A", 500);
        Player b = player("B", 500);
        Player c = player("C", 50);

        BettingRound round = new BettingRound(List.of(a, b, c), BIG_BLIND);
        round.act(a, PlayerAction.raise(100));
        round.act(b, PlayerAction.CALL);
        // C goes all-in for their 50 (short call)
        round.act(c, PlayerAction.ALL_IN);
        // Round should be complete — A and B already called 100, C is all-in
        assertThat(round.isComplete()).isTrue();
    }

    @Test
    void shortAllInRaiseDoesNotReopenForAlreadyActed() {
        // currentBet = 100, lastRaiseIncrement = 100
        // C goes all-in for 130 (increment = 30 < 100 → incomplete raise)
        // Players who already matched 100 (A and B) should NOT be reopened
        Player a = player("A", 1000);
        Player b = player("B", 1000);
        Player c = player("C", 130);

        BettingRound round = new BettingRound(List.of(a, b, c), BIG_BLIND);
        round.act(a, PlayerAction.raise(100));
        round.act(b, PlayerAction.CALL);
        // C all-in for 130 (incomplete raise: 130-100=30 < lastRaiseIncrement=100)
        round.act(c, PlayerAction.ALL_IN);
        // currentBet now 130 but A and B are not reopened — round complete
        assertThat(round.isComplete()).isTrue();
    }

    // ── Head-to-head ──────────────────────────────────────────────────────────

    @Test
    void headsUpPreFlopSbActsFirst() {
        // Heads-up: dealer/button = SB acts first pre-flop
        // SB posts 5, BB posts 10; action starts with SB (UTG)
        Player sb = player("SB", 500);
        Player bb = player("BB", 500);

        sb.bet(5);
        bb.bet(10);

        // In heads-up, SB is both dealer and first to act pre-flop
        Map<String, Integer> contribs = Map.of("SB", 5, "BB", 10);
        BettingRound round = new BettingRound(List.of(sb, bb), BIG_BLIND, contribs, 10);
        assertThat(round.getCurrentPlayer().getId()).isEqualTo("SB");
    }

    @Test
    void headsUpPostFlopBbActsFirst() {
        // Post-flop: BB (out of position) acts first — in BettingRound this is
        // simply whoever is first in the supplied action order
        Player bb = player("BB", 500);
        Player sb = player("SB", 500);

        BettingRound round = new BettingRound(List.of(bb, sb), BIG_BLIND);
        assertThat(round.getCurrentPlayer().getId()).isEqualTo("BB");
    }

    // ── Min-raise validation ──────────────────────────────────────────────────

    @Test
    void minRaiseValidation() {
        // BB = 2, first raise goes to 10 (increment = 8)
        // Min re-raise = 10 + 8 = 18; raising to 3 is invalid
        Player a = player("A", 500);
        Player b = player("B", 500);
        Player c = player("C", 500);

        BettingRound round = new BettingRound(List.of(a, b, c), 2 /*bigBlind*/);
        round.act(a, PlayerAction.raise(10)); // first raise: 0→10, increment=10 (≥ bb=2 ✓)

        // Attempt to raise to 3 from the new bet of 10 — min is 10 + 10 = 20
        assertThatIllegalStateException()
                .isThrownBy(() -> round.act(b, PlayerAction.raise(3)));
    }

    @Test
    void minRaiseSpecificIncrement() {
        // Initial bet 2→10 (increment 8), re-raise min total = 10 + 8 = 18
        Player a = player("A", 500);
        Player b = player("B", 500);
        Player c = player("C", 500);

        BettingRound round = new BettingRound(List.of(a, b, c), 2);
        round.act(a, PlayerAction.raise(2)); // open for 2 (min, equals BB)
        round.act(b, PlayerAction.raise(10)); // raise to 10 — increment is 8

        // Min re-raise = 10 + 8 = 18; raise to 17 should fail
        assertThatIllegalStateException()
                .isThrownBy(() -> round.act(c, PlayerAction.raise(17)));

        // Raise to 18 is valid
        assertThatNoException()
                .isThrownBy(() -> round.act(c, PlayerAction.raise(18)));
    }

    // ── Valid actions ─────────────────────────────────────────────────────────

    @Test
    void validActionsIncludeFoldCallRaiseAllIn() {
        Player a = player("A", 500);
        Player b = player("B", 500);

        BettingRound round = new BettingRound(List.of(a, b), BIG_BLIND);
        round.act(a, PlayerAction.raise(20));

        var actions = round.getValidActions(b);
        assertThat(actions).contains(PlayerAction.FOLD, PlayerAction.CALL, PlayerAction.ALL_IN);
    }

    @Test
    void canCheckWhenNoBetExists() {
        Player a = player("A", 500);
        BettingRound round = new BettingRound(List.of(a, player("B", 500)), BIG_BLIND);
        assertThat(round.getValidActions(a)).contains(PlayerAction.CHECK);
    }

    @Test
    void notPlayersTurnReturnsEmptyActions() {
        Player a = player("A", 500);
        Player b = player("B", 500);

        BettingRound round = new BettingRound(List.of(a, b), BIG_BLIND);
        // It's A's turn — B's valid actions should be empty
        assertThat(round.getValidActions(b)).isEmpty();
    }
}
