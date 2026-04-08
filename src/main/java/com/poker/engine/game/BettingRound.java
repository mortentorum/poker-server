package com.poker.engine.game;

import java.util.*;

/**
 * Manages the flow of a single betting round — whose turn it is, what actions
 * are legal, and when the round is complete.
 *
 * <p><strong>Design notes</strong>
 * <ul>
 *   <li>{@code actedAndMatched} holds IDs of players who have completed their
 *       action and whose current-round contribution equals {@code currentBet}
 *       (or who have gone all-in / folded).</li>
 *   <li>A full raise clears {@code actedAndMatched} so every other active
 *       player must act again.</li>
 *   <li>An <em>incomplete</em> all-in raise (amount &gt; currentBet but less
 *       than a full raise increment) updates the bet level without reopening
 *       action for players already in {@code actedAndMatched}.</li>
 *   <li>For {@link BettingStructure#POT_LIMIT} the maximum raise is computed
 *       from the running pot size (see {@link #getRaiseBounds}).</li>
 * </ul>
 *
 * <p>The {@link #act} method returns the number of chips the player put in so
 * the caller can forward that to the {@link Pot}.
 */
public class BettingRound {

    private final int bigBlind;
    private final List<Player> actionOrder; // immutable snapshot
    private final BettingStructure structure;

    /**
     * Chips in the pot before this betting round began (previous streets +
     * blinds if pre-flop).  Used for the pot-limit max-raise calculation.
     */
    private final int preRoundPot;

    /** Total amount each player has contributed this round (blind postings included). */
    private final Map<String, Integer> roundContributions;

    /**
     * Players who have completed their action and matched {@code currentBet}
     * (or are all-in / folded — those are excluded from the completion check).
     */
    private final Set<String> actedAndMatched;

    private int currentBet;
    private int currentPlayerIndex;

    /**
     * The raise increment from the last full raise.  Used to compute the
     * minimum re-raise.  Initialised to the big-blind amount.
     */
    private int lastRaiseIncrement;

    /** Last action text recorded per player this round (e.g. "Check", "Bet 20", "Call 10"). */
    private final Map<String, String> playerLastActions = new LinkedHashMap<>();

    // ── Constructors ─────────────────────────────────────────────────────────

    /**
     * Creates a post-flop betting round (no prior contributions, no-limit).
     *
     * @param actionOrder players in the order they should act
     * @param bigBlind    big blind amount (sets the minimum open-raise size)
     */
    public BettingRound(List<Player> actionOrder, int bigBlind) {
        this(actionOrder, bigBlind, Map.of(), 0, BettingStructure.NO_LIMIT, 0);
    }

    /**
     * Creates a post-flop betting round with explicit betting structure.
     *
     * @param actionOrder  players in the order they should act
     * @param bigBlind     big blind amount
     * @param structure    NO_LIMIT or POT_LIMIT
     * @param preRoundPot  total chips in the pot before this round started
     */
    public BettingRound(List<Player> actionOrder, int bigBlind,
                        BettingStructure structure, int preRoundPot) {
        this(actionOrder, bigBlind, Map.of(), 0, structure, preRoundPot);
    }

    /**
     * Creates a pre-flop betting round where blind amounts have already been
     * posted (no-limit).
     *
     * @param actionOrder          players in action order (UTG first)
     * @param bigBlind             big blind amount
     * @param initialContributions map of playerID → chips already posted
     * @param initialBet           the current bet level (= big blind for standard pre-flop)
     */
    public BettingRound(List<Player> actionOrder, int bigBlind,
                        Map<String, Integer> initialContributions, int initialBet) {
        this(actionOrder, bigBlind, initialContributions, initialBet,
                BettingStructure.NO_LIMIT, 0);
    }

    /**
     * Full constructor.
     *
     * @param actionOrder          players in action order
     * @param bigBlind             big blind amount
     * @param initialContributions map of playerID → chips already posted this round
     * @param initialBet           current bet level at round start
     * @param structure            betting structure (NO_LIMIT or POT_LIMIT)
     * @param preRoundPot          total chips in pot from previous streets
     *                             (0 for pre-flop; blinds are part of the round)
     */
    public BettingRound(List<Player> actionOrder, int bigBlind,
                        Map<String, Integer> initialContributions, int initialBet,
                        BettingStructure structure, int preRoundPot) {
        this.bigBlind            = bigBlind;
        this.actionOrder         = List.copyOf(actionOrder);
        this.currentBet          = initialBet;
        this.lastRaiseIncrement  = bigBlind;
        this.structure           = structure;
        this.preRoundPot         = preRoundPot;
        this.roundContributions  = new LinkedHashMap<>();
        this.actedAndMatched     = new LinkedHashSet<>();

        for (Player p : actionOrder) {
            roundContributions.put(p.getId(),
                    initialContributions.getOrDefault(p.getId(), 0));
        }

        currentPlayerIndex = 0;
        initCurrentPlayer();
    }

    // ── Public API ───────────────────────────────────────────────────────────

    /** The player whose turn it is, or {@code null} if the round is complete. */
    public Player getCurrentPlayer() {
        if (isComplete()) return null;
        return actionOrder.get(currentPlayerIndex);
    }

    /**
     * Returns the set of legal actions for the given player.
     * Returns an empty set if it is not this player's turn or the round is over.
     */
    public Set<PlayerAction> getValidActions(Player player) {
        Player current = getCurrentPlayer();
        if (current == null || !current.getId().equals(player.getId())) {
            return Set.of();
        }

        Set<PlayerAction> actions = new LinkedHashSet<>();
        actions.add(PlayerAction.FOLD);

        int contribution = roundContributions.getOrDefault(player.getId(), 0);
        int toCall       = currentBet - contribution;

        if (toCall == 0) {
            actions.add(PlayerAction.CHECK);
        } else if (player.getChips() > toCall) {
            // Can afford a full call without going all-in
            actions.add(PlayerAction.CALL);
        }
        // When chips ≤ toCall the player must either fold or go all-in

        // Full raise: player's total contribution after raise ≥ currentBet + lastRaiseIncrement
        int minRaiseTotal = currentBet + lastRaiseIncrement;
        int playerMaxTotal = contribution + player.getChips();
        if (playerMaxTotal >= minRaiseTotal) {
            actions.add(PlayerAction.raise(minRaiseTotal));
        }

        if (player.getChips() > 0) {
            if (structure == BettingStructure.POT_LIMIT) {
                // In pot-limit, ALL_IN is only shown when going all-in wouldn't exceed the
                // pot-limit cap (i.e. the player's stack is ≤ their share of the pot-limit max).
                // If they have more chips, they must use RAISE capped at the pot-limit max.
                int callAmount   = currentBet - contribution;
                int totalPotNow  = preRoundPot
                        + roundContributions.values().stream().mapToInt(Integer::intValue).sum();
                int potAfterCall = totalPotNow + callAmount;
                int potLimitMax  = contribution + callAmount + potAfterCall;
                int allInTotal   = contribution + player.getChips();
                if (allInTotal <= potLimitMax) {
                    actions.add(PlayerAction.ALL_IN);
                }
            } else {
                actions.add(PlayerAction.ALL_IN);
            }
        }

        return Collections.unmodifiableSet(actions);
    }

    /**
     * Returns the raise bounds (min and max total bet level) for the given player,
     * or {@code null} if RAISE is not currently a valid action for them.
     *
     * <p>For {@link BettingStructure#POT_LIMIT} the maximum is capped at the
     * pot-limit formula; for {@link BettingStructure#NO_LIMIT} the maximum is
     * the player's all-in total.  Both are further capped at the player's chip count.
     */
    public RaiseBounds getRaiseBounds(Player player) {
        Player current = getCurrentPlayer();
        if (current == null || !current.getId().equals(player.getId())) {
            return null;
        }

        int contribution  = roundContributions.getOrDefault(player.getId(), 0);
        int minRaiseTotal = currentBet + lastRaiseIncrement;
        int playerMaxAll  = contribution + player.getChips(); // all-in total

        if (playerMaxAll < minRaiseTotal) {
            // Player cannot make a full raise (only all-in sub-raise possible)
            return null;
        }

        int maxRaiseTotal;
        if (structure == BettingStructure.POT_LIMIT) {
            int callAmount   = currentBet - contribution;
            int totalPotNow  = preRoundPot
                    + roundContributions.values().stream().mapToInt(Integer::intValue).sum();
            int potAfterCall = totalPotNow + callAmount;
            // Max total = call + (raise by pot after call)
            int potLimitMax  = contribution + callAmount + potAfterCall;
            maxRaiseTotal = Math.min(playerMaxAll, potLimitMax);
        } else {
            maxRaiseTotal = playerMaxAll;
        }

        // Ensure max >= min (can happen when pot-limit max < min due to small stack)
        maxRaiseTotal = Math.max(minRaiseTotal, maxRaiseTotal);

        return new RaiseBounds(minRaiseTotal, maxRaiseTotal);
    }

    /**
     * Applies the given action for the current player.
     *
     * @return the number of chips the player put in the pot (0 for fold/check)
     * @throws IllegalStateException if it is not this player's turn, or the
     *                               action is invalid
     */
    public int act(Player player, PlayerAction action) {
        Player current = getCurrentPlayer();
        if (current == null || !current.getId().equals(player.getId())) {
            throw new IllegalStateException("It is not " + player.getName() + "'s turn");
        }

        int chipsIn = switch (action) {
            case PlayerAction.Fold _ -> {
                player.fold();
                playerLastActions.put(player.getId(), "Fold");
                yield 0;
            }

            case PlayerAction.Check _ -> {
                int contribution = roundContributions.getOrDefault(player.getId(), 0);
                if (contribution != currentBet) {
                    throw new IllegalStateException(
                            "Cannot check — must call " + (currentBet - contribution));
                }
                actedAndMatched.add(player.getId());
                playerLastActions.put(player.getId(), "Check");
                yield 0;
            }

            case PlayerAction.Call _ -> {
                int contribution = roundContributions.getOrDefault(player.getId(), 0);
                int toCall = currentBet - contribution;
                if (toCall <= 0) {
                    throw new IllegalStateException("Nothing to call");
                }
                if (player.getChips() < toCall) {
                    throw new IllegalStateException(
                            "Not enough chips to call — use ALL_IN instead");
                }
                player.bet(toCall);
                roundContributions.merge(player.getId(), toCall, Integer::sum);
                actedAndMatched.add(player.getId());
                playerLastActions.put(player.getId(), "Call " + toCall);
                yield toCall;
            }

            case PlayerAction.Raise r -> {
                int raiseToTotal = r.amount();
                int contribution = roundContributions.getOrDefault(player.getId(), 0);
                int minRaiseTotal = currentBet + lastRaiseIncrement;
                if (raiseToTotal < minRaiseTotal) {
                    throw new IllegalStateException(
                            "Raise must be at least " + minRaiseTotal
                                    + " (current bet " + currentBet
                                    + " + min increment " + lastRaiseIncrement + ")");
                }
                int amountToBet = raiseToTotal - contribution;
                if (amountToBet > player.getChips()) {
                    throw new IllegalStateException(
                            "Not enough chips to raise to " + raiseToTotal);
                }
                // Validate pot-limit maximum
                if (structure == BettingStructure.POT_LIMIT) {
                    int callAmount   = currentBet - contribution;
                    int totalPotNow  = preRoundPot
                            + roundContributions.values().stream().mapToInt(Integer::intValue).sum();
                    int potAfterCall = totalPotNow + callAmount;
                    int potLimitMax  = contribution + callAmount + potAfterCall;
                    if (raiseToTotal > potLimitMax) {
                        throw new IllegalStateException(
                                "Raise of " + raiseToTotal + " exceeds pot-limit maximum of "
                                        + potLimitMax);
                    }
                }
                // Label depends on whether this is the first bet of the round
                String raiseLabel = (currentBet == 0) ? "Bet " : "Raise ";
                lastRaiseIncrement = raiseToTotal - currentBet;
                currentBet = raiseToTotal;
                player.bet(amountToBet);
                roundContributions.merge(player.getId(), amountToBet, Integer::sum);

                // Full raise: every other active player must act again
                actedAndMatched.clear();
                actedAndMatched.add(player.getId());
                playerLastActions.put(player.getId(), raiseLabel + raiseToTotal);
                yield amountToBet;
            }

            case PlayerAction.AllIn _ -> {
                int chips        = player.getChips();
                int contribution = roundContributions.getOrDefault(player.getId(), 0);
                int newTotal     = contribution + chips;

                player.bet(chips); // sets allIn = true
                roundContributions.merge(player.getId(), chips, Integer::sum);

                if (newTotal > currentBet) {
                    int increment = newTotal - currentBet;
                    if (increment >= lastRaiseIncrement) {
                        // Full raise — reopen betting
                        lastRaiseIncrement = increment;
                        currentBet = newTotal;
                        actedAndMatched.clear();
                        // Raiser is all-in, excluded from completion check anyway
                    } else {
                        // Incomplete raise — update bet level without reopening
                        currentBet = newTotal;
                    }
                }
                // All-in players are excluded from the completion check by isComplete()
                playerLastActions.put(player.getId(), "All-in " + newTotal);
                yield chips;
            }
        };

        advanceCurrentPlayer();
        return chipsIn;
    }

    /**
     * Returns {@code true} when no further action is required:
     * <ul>
     *   <li>Only one player has not folded, OR</li>
     *   <li>Every non-folded, non-all-in player has acted and matched the
     *       current bet.</li>
     * </ul>
     */
    public boolean isComplete() {
        long notFolded = actionOrder.stream().filter(p -> !p.isFolded()).count();
        if (notFolded <= 1) return true;

        return actionOrder.stream()
                .filter(p -> !p.isFolded() && !p.isAllIn())
                .allMatch(p -> actedAndMatched.contains(p.getId()));
    }

    /** The current total bet level that all players must match. */
    public int getCurrentBet() {
        return currentBet;
    }

    /** Each player's total contribution to the pot this round. */
    public Map<String, Integer> getPlayerContributions() {
        return Collections.unmodifiableMap(roundContributions);
    }

    /**
     * Last action text per player this round — e.g. "Check", "Bet 20", "Call 10".
     * Reset at the start of every new betting round.
     */
    public Map<String, String> getPlayerLastActions() {
        return Collections.unmodifiableMap(playerLastActions);
    }

    // ── Internal helpers ─────────────────────────────────────────────────────

    /** Sets {@code currentPlayerIndex} to the first player who needs to act. */
    private void initCurrentPlayer() {
        for (int i = 0; i < actionOrder.size(); i++) {
            Player p = actionOrder.get(i);
            if (needsToAct(p)) {
                currentPlayerIndex = i;
                return;
            }
        }
        currentPlayerIndex = 0; // round already complete
    }

    /**
     * Advances {@code currentPlayerIndex} to the next player in action order
     * who still needs to act, wrapping around if necessary.
     */
    private void advanceCurrentPlayer() {
        int n = actionOrder.size();
        for (int i = 1; i <= n; i++) {
            int idx = (currentPlayerIndex + i) % n;
            if (needsToAct(actionOrder.get(idx))) {
                currentPlayerIndex = idx;
                return;
            }
        }
        // No next player — round is complete; index is left where it is
    }

    private boolean needsToAct(Player p) {
        return !p.isFolded()
                && !p.isAllIn()
                && !actedAndMatched.contains(p.getId());
    }
}
