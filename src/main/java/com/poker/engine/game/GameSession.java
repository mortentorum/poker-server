package com.poker.engine.game;

import com.poker.engine.card.Card;
import com.poker.engine.card.Deck;
import com.poker.engine.eval.HandResult;
import com.poker.engine.eval.LowHandResult;
import org.jboss.logging.Logger;

import java.util.*;

/**
 * Orchestrates a full poker session: dealing, betting, and resolving hands.
 *
 * <p>Maintains state across multiple hands (chip stacks, dealer position, hand
 * counter).  All randomness is routed through the supplied {@link Random} so
 * that tests can produce deterministic results.
 */
public class GameSession {

    private static final Logger LOG = Logger.getLogger(GameSession.class);

    private final GameVariant variant;
    private final GameConfig  config;
    private final List<Player> players;
    private final Random random;

    private int         dealerPosition; // index into players list
    private GameStage   currentStage;
    private List<Card>  communityCards;
    private int         handNumber;
    private BettingRound currentBettingRound;
    private Pot         pot;
    private Deck        deck;

    /** Populated after each showdown resolution; {@code null} until first hand. */
    private HandResolution lastHandResolution;

    // ── Hand resolution result ────────────────────────────────────────────────

    /**
     * Details of the most recently resolved hand, available for display in
     * the hand-result message.
     *
     * @param highHands     playerID → best high hand for non-folded players
     * @param lowHands      playerID → best low hand (only players with qualifying lows)
     * @param highWinnings  playerID → chips won from the high half (hi-lo only)
     * @param lowWinnings   playerID → chips won from the low half (hi-lo only)
     * @param isHiLo        {@code true} when the variant is Hi-Lo
     */
    public record HandResolution(
            Map<String, HandResult> highHands,
            Map<String, LowHandResult> lowHands,
            Map<String, Integer> highWinnings,
            Map<String, Integer> lowWinnings,
            boolean isHiLo) {}

    // ── Constructors ─────────────────────────────────────────────────────────

    public GameSession(GameVariant variant, GameConfig config, List<Player> players, long seed) {
        this(variant, config, players, new Random(seed), -1);
    }

    public GameSession(GameVariant variant, GameConfig config, List<Player> players) {
        this(variant, config, players, new Random(), -1);
    }

    public GameSession(GameVariant variant, GameConfig config,
                       List<Player> players, Random random) {
        this(variant, config, players, random, -1);
    }

    /**
     * Creates a session where the dealer button starts at {@code initialDealerPosition}
     * so that the first {@link #startHand()} advances correctly from a prior hand's
     * dealer seat (preserving rotation across game-room hand cycles).
     */
    public GameSession(GameVariant variant, GameConfig config,
                       List<Player> players, int initialDealerPosition) {
        this(variant, config, players, new Random(), initialDealerPosition);
    }

    public GameSession(GameVariant variant, GameConfig config,
                       List<Player> players, Random random, int initialDealerPosition) {
        if (players.size() < 2) throw new IllegalArgumentException("Need at least 2 players");
        int maxP = variant.maxPlayers();
        if (players.size() > maxP) {
            throw new IllegalArgumentException(
                    variant.name() + " supports at most " + maxP + " players; got " + players.size());
        }
        this.variant  = variant;
        this.config   = config;
        this.players  = new ArrayList<>(players);
        this.random   = random;
        this.dealerPosition = initialDealerPosition;
        this.communityCards = new ArrayList<>();
    }

    // ── Hand lifecycle ───────────────────────────────────────────────────────

    /**
     * Starts a new hand:
     * <ol>
     *   <li>Reset all players (cards, fold / all-in flags).</li>
     *   <li>Advance the dealer button (skipping broke players).</li>
     *   <li>Post small blind and big blind.</li>
     *   <li>Deal hole cards.</li>
     *   <li>Set stage to PRE_FLOP and create the first betting round.</li>
     * </ol>
     */
    public void startHand() {
        handNumber++;
        communityCards = new ArrayList<>();
        lastHandResolution = null;
        pot = new Pot();

        // Shuffle a fresh deck using the session's Random for reproducibility
        deck = new Deck(random.nextLong());
        deck.shuffle();

        // Reset all players
        for (Player p : players) {
            p.resetForNewHand();
        }

        // Advance dealer button — skip players with no chips
        dealerPosition = nextSeatWithChips(dealerPosition);

        // Determine SB and BB positions
        int sbPos = nextSeatWithChips(dealerPosition);
        int bbPos = nextSeatWithChips(sbPos);

        Player sb = players.get(sbPos);
        Player bb = players.get(bbPos);

        // Post blinds
        int sbAmount = Math.min(config.smallBlind(), sb.getChips());
        int bbAmount = Math.min(config.bigBlind(),   bb.getChips());

        sb.bet(sbAmount);
        pot.addBet(sb, sbAmount);

        bb.bet(bbAmount);
        pot.addBet(bb, bbAmount);

        // Deal hole cards in seat order starting left of dealer
        List<Player> dealOrder = activeSeatOrder(nextSeatWithChips(dealerPosition));
        for (Player p : dealOrder) {
            p.setHoleCards(variant.dealHoleCards(deck));
        }

        // Pre-flop betting: action starts at UTG (seat after BB)
        int utgPos = nextSeatWithChips(bbPos);
        List<Player> preFlopOrder = activeSeatOrder(utgPos);

        Map<String, Integer> initialContributions = new HashMap<>();
        initialContributions.put(sb.getId(), sbAmount);
        initialContributions.put(bb.getId(), bbAmount);

        currentStage = GameStage.PRE_FLOP;
        // For pre-flop, blinds are part of this round's contributions; preRoundPot = 0
        currentBettingRound = new BettingRound(
                preFlopOrder, config.bigBlind(), initialContributions, bbAmount,
                variant.bettingStructure(), 0);
    }

    /**
     * Processes an action from the specified player.
     *
     * @throws IllegalStateException if it is not this player's turn
     */
    public void handleAction(String playerId, PlayerAction action) {
        Player player = findPlayer(playerId);

        // BettingRound validates it is this player's turn
        int chipsIn = currentBettingRound.act(player, action);
        if (chipsIn > 0) {
            pot.addBet(player, chipsIn);
        }

        if (currentBettingRound.isComplete()) {
            advanceStage();
        }
    }

    /**
     * Returns a state view filtered for the given player.
     * Other players' hole cards are hidden unless we are at SHOWDOWN.
     */
    public GameStateView getStateView(String playerId) {
        Player requestingPlayer = findPlayer(playerId);

        boolean isShowdown = (currentStage == GameStage.SHOWDOWN);

        List<PlayerView> playerViews = players.stream()
                .map(p -> new PlayerView(
                        p.getId(),
                        p.getName(),
                        p.getChips(),
                        p.isFolded(),
                        p.isAllIn(),
                        p.getHoleCards().size(),
                        isShowdown ? p.getHoleCards() : List.of()))
                .toList();

        Player current = (currentBettingRound != null)
                ? currentBettingRound.getCurrentPlayer()
                : null;

        Set<PlayerAction> validActions = (currentBettingRound != null)
                ? currentBettingRound.getValidActions(requestingPlayer)
                : Set.of();

        RaiseBounds raiseBounds = (currentBettingRound != null)
                ? currentBettingRound.getRaiseBounds(requestingPlayer)
                : null;

        int streetBet = (currentBettingRound != null) ? currentBettingRound.getCurrentBet() : 0;
        Map<String, Integer> playerBets = (currentBettingRound != null)
                ? currentBettingRound.getPlayerContributions() : Map.of();
        Map<String, String> lastActions = (currentBettingRound != null)
                ? currentBettingRound.getPlayerLastActions() : Map.of();

        // Compute best current hand for this player when enough community cards are dealt.
        // Both Hold'em and Omaha variants need at least 3 community cards (the flop).
        // The Omaha evaluator uses C(community, 3) so it works correctly with 3, 4, or 5 cards.
        String myCurrentHighHand = null;
        String myCurrentLowHand  = null;
        List<Card> myCards = requestingPlayer.getHoleCards();
        if (!myCards.isEmpty() && currentStage != null && currentStage != GameStage.PRE_FLOP) {
            boolean canEval = communityCards.size() >= 3;
            if (canEval) {
                try {
                    HandResult hr = variant.evaluateHand(myCards, communityCards);
                    myCurrentHighHand = hr.rank().name();
                } catch (Exception e) {
                    LOG.debugf("Could not evaluate current high hand for %s: %s", playerId, e.getMessage());
                }
                if (variant.isHiLo()) {
                    try {
                        // Empty string = hi-lo game but no qualifying low (distinguishes from
                        // null = not a hi-lo game at all)
                        myCurrentLowHand = variant.evaluateLowHand(myCards, communityCards)
                                .map(com.poker.engine.eval.LowHandResult::description)
                                .orElse("");
                    } catch (Exception e) {
                        LOG.debugf("Could not evaluate current low hand for %s: %s", playerId, e.getMessage());
                    }
                }
            }
        }

        List<List<Card>> starBoard = variant.communityGrid(communityCards);

        return new GameStateView(
                playerId,
                requestingPlayer.getHoleCards(),
                playerViews,
                List.copyOf(communityCards),
                pot != null ? pot.getTotalAmount() : 0,
                currentStage,
                current != null ? current.getId() : null,
                validActions,
                handNumber,
                streetBet,
                playerBets,
                lastActions,
                raiseBounds,
                myCurrentHighHand,
                myCurrentLowHand,
                starBoard);
    }

    // ── Accessors ────────────────────────────────────────────────────────────

    public GameStage getCurrentStage()       { return currentStage; }
    public List<Card> getCommunityCards()    { return Collections.unmodifiableList(communityCards); }
    public int        getHandNumber()        { return handNumber; }
    public int        getDealerPosition()    { return dealerPosition; }
    public List<Player> getPlayers()         { return Collections.unmodifiableList(players); }
    public HandResolution getLastHandResolution() { return lastHandResolution; }

    /** Total chips in the pot across all side pots; 0 if no hand is active. */
    public int getPotTotal() {
        return pot != null ? pot.getTotalAmount() : 0;
    }

    /** Current bet level on this street; 0 if no betting round is active. */
    public int getStreetBet() {
        return currentBettingRound != null ? currentBettingRound.getCurrentBet() : 0;
    }

    /** The ID of the player whose turn it is, or {@code null} if no action is pending. */
    public String getCurrentPlayerId() {
        if (currentBettingRound == null) return null;
        Player p = currentBettingRound.getCurrentPlayer();
        return p != null ? p.getId() : null;
    }

    // ── Internal — stage management ──────────────────────────────────────────

    private void advanceStage() {
        // If only one player hasn't folded, they win immediately
        long notFolded = players.stream().filter(p -> !p.isFolded()).count();
        if (notFolded <= 1) {
            resolveHand();
            return;
        }

        List<GameStage> rounds = variant.bettingRounds();
        int idx = rounds.indexOf(currentStage);

        if (idx >= rounds.size() - 1) {
            // Last betting round done — showdown
            currentStage = GameStage.SHOWDOWN;
            resolveHand();
            return;
        }

        // Move to the next stage and deal community cards
        currentStage = rounds.get(idx + 1);
        List<Card> newCards =
                variant.dealCommunityCards(deck, currentStage);
        communityCards.addAll(newCards);

        // Build post-flop action order: first non-folded player left of dealer
        // (includes all-in players since they may still need to be tracked)
        int sbPos = nextNonFoldedSeat(dealerPosition);
        List<Player> postFlopOrder = activeSeatOrder(sbPos);

        // preRoundPot = all chips in the pot at the start of this street
        int preRoundPot = pot.getTotalAmount();
        currentBettingRound = new BettingRound(
                postFlopOrder, config.bigBlind(),
                variant.bettingStructure(), preRoundPot);

        // If every remaining player is all-in, skip to the next stage automatically
        boolean allAllIn = postFlopOrder.stream()
                .filter(p -> !p.isFolded())
                .allMatch(Player::isAllIn);
        if (allAllIn || currentBettingRound.isComplete()) {
            advanceStage();
        }
    }

    /** Awards the pot and transitions to SHOWDOWN stage. */
    private void resolveHand() {
        currentStage = GameStage.SHOWDOWN;

        List<Player> notFolded = players.stream()
                .filter(p -> !p.isFolded())
                .toList();

        Map<String, Integer> winnings;

        if (notFolded.size() == 1) {
            // Uncontested — sole survivor takes the pot
            winnings = Map.of(notFolded.get(0).getId(), pot.getTotalAmount());
            lastHandResolution = new HandResolution(Map.of(), Map.of(), Map.of(), Map.of(), variant.isHiLo());
        } else if (variant.isHiLo()) {
            // Hi-Lo: split pot between best high and best qualifying low
            Map<String, HandResult> highHands = new LinkedHashMap<>();
            Map<String, LowHandResult> lowHands = new LinkedHashMap<>();

            for (Player p : notFolded) {
                highHands.put(p.getId(),
                        variant.evaluateHand(p.getHoleCards(), communityCards));
                variant.evaluateLowHand(p.getHoleCards(), communityCards)
                        .ifPresent(low -> lowHands.put(p.getId(), low));
            }

            HiLoPotResolver.HiLoResolution result =
                    HiLoPotResolver.resolveDetailed(pot, highHands, lowHands);
            winnings = result.totalWinnings();
            lastHandResolution = new HandResolution(
                    highHands, lowHands,
                    result.highWinnings(), result.lowWinnings(),
                    true);
        } else {
            // High-only: standard resolution
            Map<String, HandResult> hands = new LinkedHashMap<>();
            for (Player p : notFolded) {
                hands.put(p.getId(),
                        variant.evaluateHand(p.getHoleCards(), communityCards));
            }
            winnings = pot.resolve(hands);
            lastHandResolution = new HandResolution(hands, Map.of(), Map.of(), Map.of(), false);
        }

        for (Map.Entry<String, Integer> entry : winnings.entrySet()) {
            if (entry.getValue() > 0) {
                findPlayer(entry.getKey()).addChips(entry.getValue());
            }
        }

        currentBettingRound = null;
    }

    // ── Internal — seating helpers ───────────────────────────────────────────

    /**
     * Returns the next seat index (after {@code fromIndex}) whose player has
     * at least one chip.  Wraps around.  Used for blind posting.
     */
    private int nextSeatWithChips(int fromIndex) {
        int n = players.size();
        for (int i = 1; i <= n; i++) {
            int idx = (fromIndex + i) % n;
            if (players.get(idx).getChips() > 0) return idx;
        }
        throw new IllegalStateException("No players with chips remaining");
    }

    /**
     * Returns the next seat index (after {@code fromIndex}) whose player has
     * not folded (includes all-in players).  Used for post-flop action order.
     */
    private int nextNonFoldedSeat(int fromIndex) {
        int n = players.size();
        for (int i = 1; i <= n; i++) {
            int idx = (fromIndex + i) % n;
            if (!players.get(idx).isFolded()) return idx;
        }
        throw new IllegalStateException("No active players remaining");
    }

    /**
     * Returns all players with chips (active) in seat order starting from
     * {@code startIndex}, wrapping around.
     */
    private List<Player> activeSeatOrder(int startIndex) {
        List<Player> result = new ArrayList<>();
        int n = players.size();
        for (int i = 0; i < n; i++) {
            Player p = players.get((startIndex + i) % n);
            if (p.getChips() > 0 || p.isAllIn()) result.add(p);
        }
        return result;
    }

    private Player findPlayer(String id) {
        return players.stream()
                .filter(p -> p.getId().equals(id))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown player: " + id));
    }
}
