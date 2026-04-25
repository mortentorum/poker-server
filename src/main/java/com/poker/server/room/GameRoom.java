package com.poker.server.room;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.poker.engine.eval.HandResult;
import com.poker.engine.eval.LowHandResult;
import com.poker.engine.game.*;
import com.poker.engine.game.BettingStructure;
import com.poker.server.service.GamePersistenceService;
import com.poker.server.service.RoomStateService;
import com.poker.server.ws.GameStateDto;
import com.poker.server.ws.OutboundMessage;
import io.quarkus.websockets.next.OpenConnections;
import io.vertx.core.Vertx;
import org.jboss.logging.Logger;

import java.util.*;

/**
 * A single poker room: wraps a {@link GameSession} and manages WebSocket
 * connections for all players.
 *
 * <p>Connections are tracked by <em>connection ID</em> (a stable string from
 * {@link io.quarkus.websockets.next.WebSocketConnection#id()}) rather than the
 * CDI proxy object.  All outbound sends go through {@link OpenConnections} which
 * holds the actual (non-proxy) connection instances, so messages always reach the
 * right socket regardless of which connection's CDI scope is currently active.
 *
 * <p>All mutations are {@code synchronized} on {@code this}.
 *
 * <p><strong>Persistence</strong>: a {@link GamePersistenceService} reference is
 * held for write-behind operations (hand history, final results).  The engine
 * remains the sole source of truth during active play.
 */
public class GameRoom {

    private static final Logger LOG = Logger.getLogger(GameRoom.class);

    private final String roomId;
    private final String roomName;
    private final GameConfig config;
    private final GameVariant variant;        // original/default variant (immutable)
    private final String variantKey;          // original key ("DEALERS_CHOICE" or a real variant)
    private String hostPlayerId;
    private final ObjectMapper objectMapper;
    private final OpenConnections openConnections;
    private final Vertx vertx;
    private final GamePersistenceService persistenceService; // may be null in tests
    private final RoomStateService roomStateService;         // may be null in tests
    private String gameRecordId;                             // null if no persistence

    // ── Dealer's-choice mode ──────────────────────────────────────────────────

    /** True when this room was created as a dealer's-choice game. */
    private final boolean isDealersChoice;

    /**
     * Seconds the dealer has to pick a variant before Texas Hold'em is auto-selected.
     * Always {@code >= 1} when {@link #isDealersChoice} is true.
     */
    private final int dealerChoiceTimeoutSeconds;

    /**
     * The variant to use for the <em>next</em> hand.  In normal mode this equals
     * {@link #variant}.  In dealer's-choice mode it is updated before each hand.
     */
    private GameVariant activeVariant;

    /** Key matching {@link #activeVariant}. */
    private String activeVariantKey;

    // Dealer's-choice selection state (all null / -1 when not awaiting selection)
    private String pendingDealerId    = null;
    private String pendingDealerName  = null;
    private long   dcTimerId          = -1L;
    private long   dcDeadlineMs       = 0L;

    /** All players who have ever joined this room (join order = seat order). */
    private final List<Player> players = new ArrayList<>();

    /** Maps player ID → WebSocket connection ID. */
    private final Map<String, String> playerToConnId = new LinkedHashMap<>();

    /** Tracks which connected players hold the ADMIN role (for host priority). */
    private final Map<String, Boolean> playerIsAdmin = new LinkedHashMap<>();

    /** Player IDs that belong to guest sessions (no persistence, no hosting). */
    private final Set<String> guestPlayerIds = new HashSet<>();

    /**
     * Total chips ever bought in per player (initial stack + all rebuys).
     * Populated when a player first joins; incremented on each rebuy.
     */
    private final Map<String, Integer> playerTotalBuyins = new LinkedHashMap<>();

    /** Active game session — null until the first hand starts. */
    private GameSession session;

    /** In-memory chat history — kept across reconnects, capped at MAX_CHAT_HISTORY. */
    private static final int MAX_CHAT_HISTORY = 100;
    private final Deque<OutboundMessage.ChatMessage> chatHistory = new ArrayDeque<>();

    /** ID of the dealer from the last completed hand, to preserve rotation across sessions. */
    private String lastDealerPlayerId = null;

    // ── Persistence stats (write-behind, not used by engine) ──────────────────

    /** Cumulative hand counter across all sessions in this room. */
    private int handNumber = 0;

    /** Hands each player participated in (excludes hands before they joined). */
    private final Map<String, Integer> playerHandsPlayed = new LinkedHashMap<>();

    /** Hands each player won. */
    private final Map<String, Integer> playerHandsWon = new LinkedHashMap<>();

    // ── Action timer ──────────────────────────────────────────────────────────

    /** Vert.x timer ID for the pending auto-act callback, or -1 if none. */
    private long pendingTimerId = -1L;

    /** Epoch ms when the current player's turn expires (0 = no timer). */
    private long actionDeadlineMs = 0;

    /** Player ID whose turn the running timer is for (to avoid double-firing). */
    private String timedPlayerId = null;

    // ── Constructors ──────────────────────────────────────────────────────────

    /** Full constructor used in production (with persistence). */
    public GameRoom(String roomId, String roomName, GameConfig config, GameVariant variant,
                    String hostPlayerId, ObjectMapper objectMapper,
                    OpenConnections openConnections, Vertx vertx,
                    GamePersistenceService persistenceService, String gameRecordId,
                    RoomStateService roomStateService) {
        this(roomId, roomName, config, variant, variant.getClass().getSimpleName(),
                hostPlayerId, objectMapper, openConnections, vertx,
                persistenceService, gameRecordId, roomStateService, false, 30);
    }

    /**
     * Full constructor used in production (with persistence) — includes explicit variant key.
     */
    public GameRoom(String roomId, String roomName, GameConfig config,
                    GameVariant variant, String variantKey,
                    String hostPlayerId, ObjectMapper objectMapper,
                    OpenConnections openConnections, Vertx vertx,
                    GamePersistenceService persistenceService, String gameRecordId,
                    RoomStateService roomStateService) {
        this(roomId, roomName, config, variant, variantKey,
                hostPlayerId, objectMapper, openConnections, vertx,
                persistenceService, gameRecordId, roomStateService, false, 30);
    }

    /**
     * Full constructor with dealer's-choice support.
     */
    public GameRoom(String roomId, String roomName, GameConfig config,
                    GameVariant variant, String variantKey,
                    String hostPlayerId, ObjectMapper objectMapper,
                    OpenConnections openConnections, Vertx vertx,
                    GamePersistenceService persistenceService, String gameRecordId,
                    RoomStateService roomStateService,
                    boolean isDealersChoice, int dealerChoiceTimeoutSeconds) {
        this.roomId                    = roomId;
        this.roomName                  = roomName;
        this.config                    = config;
        this.variant                   = variant;
        this.variantKey                = variantKey;
        this.hostPlayerId              = hostPlayerId;
        this.objectMapper              = objectMapper;
        this.openConnections           = openConnections;
        this.vertx                     = vertx;
        this.persistenceService        = persistenceService;
        this.gameRecordId              = gameRecordId;
        this.roomStateService          = roomStateService;
        this.isDealersChoice           = isDealersChoice;
        this.dealerChoiceTimeoutSeconds = Math.max(1, dealerChoiceTimeoutSeconds);
        this.activeVariant             = variant;
        this.activeVariantKey          = variantKey;
    }

    /**
     * Restore constructor: recreates a room from a persisted snapshot.
     * The active session is not restored — any in-progress hand is dropped.
     * Players and chip counts are reconstructed from saved state.
     */
    public GameRoom(RoomStateService.RoomSnapshot snapshot, GameVariant variant,
                    ObjectMapper objectMapper, OpenConnections openConnections, Vertx vertx,
                    GamePersistenceService persistenceService,
                    RoomStateService roomStateService) {
        this.roomId             = snapshot.roomId();
        this.roomName           = snapshot.roomName();
        this.config             = snapshot.config();
        this.variant            = variant;
        this.variantKey         = snapshot.variantKey();
        this.hostPlayerId       = snapshot.hostPlayerId();
        this.objectMapper       = objectMapper;
        this.openConnections    = openConnections;
        this.vertx              = vertx;
        this.persistenceService = persistenceService;
        this.gameRecordId       = null; // created on next startHand
        this.roomStateService   = roomStateService;
        this.lastDealerPlayerId = snapshot.lastDealerPlayerId();
        // Dealer's choice state — restored rooms default to the saved variant key.
        // "DEALERS_CHOICE" is a meta-key; the actual default variant is TEXAS_HOLDEM.
        this.isDealersChoice            = "DEALERS_CHOICE".equals(snapshot.variantKey());
        this.dealerChoiceTimeoutSeconds = 30;
        this.activeVariant              = variant; // TEXAS_HOLDEM for DC rooms
        this.activeVariantKey           = isDealersChoice ? "TEXAS_HOLDEM" : snapshot.variantKey();

        // Restore players in seat order with their saved chip counts
        for (RoomStateService.PlayerSnapshot ps : snapshot.players()) {
            Player p = new Player(ps.playerId(), ps.playerName(), ps.chips());
            players.add(p);
            playerTotalBuyins.put(ps.playerId(), ps.totalBuyins());
        }
    }

    // ── Public API ────────────────────────────────────────────────────────────

    /**
     * Registers a player's connection.  Broadcasts {@code PLAYER_JOINED} to
     * every <em>already-connected</em> player (not to the new player — their
     * connection may not yet be fully open).
     *
     * @param isAdmin whether the joining player holds the ADMIN role
     * @param isGuest whether the joining player is a guest (no persistence, cannot host)
     * @return the player's seat number (0-based)
     */
    public synchronized int addPlayer(String playerId, String playerName,
                                      String connectionId, boolean isAdmin,
                                      boolean isGuest) {
        playerIsAdmin.put(playerId, isAdmin);
        if (isGuest) guestPlayerIds.add(playerId);

        if (findPlayerById(playerId) != null) {
            // Reconnect — update connection ID and re-announce
            playerToConnId.put(playerId, connectionId);
            electHost(playerId, isAdmin);
            int seat = seatOf(playerId);
            broadcastExcluding(
                    new OutboundMessage.PlayerJoined(playerName, seat),
                    playerId);
            broadcastScoreboardExcluding(playerId);
            return seat;
        }

        Player player = new Player(playerId, playerName, config.startingChips());
        players.add(player);
        playerToConnId.put(playerId, connectionId);
        playerTotalBuyins.put(playerId, config.startingChips());
        int seatNumber = players.size() - 1;

        electHost(playerId, isAdmin);

        // Persist the new player's initial chip state
        persistPlayer(playerId, playerName, config.startingChips(), config.startingChips(), seatNumber);

        broadcastExcluding(
                new OutboundMessage.PlayerJoined(playerName, seatNumber),
                playerId);
        broadcastScoreboardExcluding(playerId);

        return seatNumber;
    }

    /**
     * Transfers the host role to {@code targetPlayerId}.
     * Only the current host may call this.
     */
    public synchronized void assignHost(String requesterId, String targetPlayerId) {
        if (!requesterId.equals(hostPlayerId)) {
            sendError(requesterId, "Only the host can transfer the host role");
            return;
        }
        if (!playerToConnId.containsKey(targetPlayerId)) {
            sendError(requesterId, "Target player is not connected");
            return;
        }
        hostPlayerId = targetPlayerId;
        LOG.infof("Room %s: host transferred from %s to %s", roomId, requesterId, targetPlayerId);
        persistRoomMeta();
        broadcastScoreboard();
    }

    /**
     * Removes a player and folds them if a hand is in progress.
     * If the host leaves and others remain, a new host is assigned.
     * If the room is now empty, persists final game results and resets state
     * so the room can host a fresh session when players return.
     */
    public synchronized void removePlayer(String playerId) {
        String connId = playerToConnId.remove(playerId);
        if (connId == null) return;

        Player player = findPlayerById(playerId);
        if (player == null) return;

        String playerName = player.getName();

        // A player may be in the room roster ({@code players}) but not yet in the
        // current session — e.g. a guest who joined mid-hand. Guard the engine
        // lookup; otherwise {@code session.getStateView} throws "Unknown player"
        // and aborts the rest of this method (missing PLAYER_LEFT / scoreboard
        // broadcasts and any pending-dealer cleanup).
        if (session != null && isHandInProgress()) {
            boolean inSession = session.getPlayers().stream()
                    .anyMatch(p -> p.getId().equals(playerId));
            if (inSession) {
                GameStateView view = session.getStateView(playerId);
                if (playerId.equals(view.currentPlayerId())
                        && view.validActions().contains(PlayerAction.FOLD)) {
                    cancelActionTimeout();
                    try {
                        session.handleAction(playerId, PlayerAction.FOLD);
                    } catch (Exception e) {
                        LOG.warnf("Could not fold disconnected player %s: %s",
                                playerId, e.getMessage());
                    }
                }
            }
        }

        // If the host left and others are still connected, reassign
        if (playerId.equals(hostPlayerId) && !playerToConnId.isEmpty()) {
            hostPlayerId = pickNextHost();
            LOG.infof("Room %s: host reassigned to %s", roomId, hostPlayerId);
        }

        // If the player disconnecting was the pending dealer in a DC selection,
        // cancel their pending pick and either promote the next dealer or clear
        // the picker state — otherwise everyone waits out the full auto-timer.
        if (playerId.equals(pendingDealerId)) {
            cancelDcTimer();
            pendingDealerId   = null;
            pendingDealerName = null;
            dcDeadlineMs      = 0L;

            long eligibleCount = players.stream()
                    .filter(p -> p.getChips() > 0 && playerToConnId.containsKey(p.getId()))
                    .count();
            if (eligibleCount >= 2) {
                String nextDealer = computeNextDealerPlayerId();
                if (nextDealer != null) {
                    LOG.infof("Room %s: pending dealer %s disconnected — promoting %s",
                            roomId, playerId, nextDealer);
                    enterDealerChoiceSelection(nextDealer);
                }
            }
        }

        broadcast(new OutboundMessage.PlayerLeft(playerName));
        broadcastScoreboard();
        broadcastStateWithTimer();

        // When the last player leaves, finalise the game record then reset for next session
        if (playerToConnId.isEmpty()) {
            if (persistenceService != null && gameRecordId != null) {
                persistFinalResults();
            }
            resetForNextSession();
        }
    }

    /** Returns true when no players are currently connected. */
    public synchronized boolean isEmpty() {
        return playerToConnId.isEmpty();
    }

    /**
     * Processes a player action and broadcasts the updated state.
     */
    public void handleAction(String playerId, PlayerAction action) {
        PendingPersistence pending;
        synchronized (this) {
            if (session == null || !isHandInProgress()) {
                sendError(playerId, "No hand in progress");
                return;
            }

            cancelActionTimeout();
            Map<String, Integer> chipsBefore = chipSnapshot();

            GameStage stageBefore = session.getCurrentStage();

            try {
                session.handleAction(playerId, action);
            } catch (IllegalStateException | IllegalArgumentException e) {
                sendError(playerId, e.getMessage());
                return;
            }

            broadcastActionEvent(playerId, action, stageBefore);

            pending = (session.getCurrentStage() == GameStage.SHOWDOWN)
                    ? broadcastHandResult(chipsBefore) : null;

            broadcastStateWithTimer();
        }
        // DB writes run outside the lock so REST endpoints are not blocked
        if (pending != null) pending.run(this);
    }

    /**
     * Starts a new hand (or enters dealer-choice selection if this is a
     * dealer's-choice room).
     *
     * <p>Normal mode: only the host may call this.
     * <p>Dealer's-choice mode: the next dealer (or the host before the first hand)
     * must call this; it triggers variant-selection rather than an immediate hand start.
     */
    public synchronized void startHand(String requesterId) {
        if (isHandInProgress()) {
            sendError(requesterId, "A hand is already in progress");
            return;
        }
        if (pendingDealerId != null) {
            sendError(requesterId, "Waiting for variant selection");
            return;
        }

        if (isDealersChoice) {
            // Validate that the requester is the next dealer (or host for the first hand)
            String nextDealer = computeNextDealerPlayerId();
            boolean isNextDealer = requesterId.equals(nextDealer);
            boolean isHost       = requesterId.equals(hostPlayerId);
            if (!isNextDealer && !isHost) {
                sendError(requesterId, "It is not your turn to pick the next game");
                return;
            }
            enterDealerChoiceSelection(requesterId);
            return;
        }

        if (!requesterId.equals(hostPlayerId)) {
            sendError(requesterId, "Only the host can start a hand");
            return;
        }
        doStartHand(requesterId);
    }

    /**
     * Called by the current dealer in a dealer's-choice room to pick the variant
     * for the next hand.  Cancels the auto-select timer and starts the hand.
     */
    public synchronized void selectVariant(String requesterId, String key) {
        if (pendingDealerId == null) {
            sendError(requesterId, "No variant selection in progress");
            return;
        }
        if (!requesterId.equals(pendingDealerId)) {
            sendError(requesterId, "It is not your turn to pick the game");
            return;
        }
        if (!VariantRegistry.isValid(key)) {
            sendError(requesterId, "Unknown variant: " + key);
            return;
        }
        cancelDcTimer();
        applyVariantAndStartHand(key, requesterId);
    }

    // ── Internal — dealer's-choice helpers ────────────────────────────────────

    /** Enters the "awaiting variant selection" state and starts the DC timer. */
    private void enterDealerChoiceSelection(String dealerId) {
        List<Player> active = players.stream()
                .filter(p -> p.getChips() > 0 && playerToConnId.containsKey(p.getId()))
                .toList();
        if (active.size() < 2) {
            sendError(dealerId, "Need at least 2 players with chips to start a hand");
            return;
        }

        pendingDealerId   = dealerId;
        pendingDealerName = players.stream()
                .filter(p -> p.getId().equals(dealerId))
                .map(Player::getName)
                .findFirst()
                .orElse("Dealer");
        dcDeadlineMs = System.currentTimeMillis() + dealerChoiceTimeoutSeconds * 1000L;

        List<OutboundMessage.VariantOption> variants = buildVariantOptions();

        dcTimerId = vertx.setTimer(dealerChoiceTimeoutSeconds * 1000L, _ ->
                vertx.executeBlocking(() -> {
                    try {
                        autoSelectVariant(dealerId);
                    } catch (Exception e) {
                        LOG.errorf(e, "DC auto-select failed for room %s", roomId);
                    }
                    return null;
                }, false));

        broadcast(new OutboundMessage.DealerChoiceRequest(
                dealerId, pendingDealerName, variants, dcDeadlineMs));
    }

    /** Timer callback — auto-selects Texas Hold'em if dealer hasn't picked yet. */
    private void autoSelectVariant(String originalDealerId) {
        synchronized (this) {
            if (!originalDealerId.equals(pendingDealerId)) return; // already handled
            dcTimerId = -1L;
            applyVariantAndStartHand("TEXAS_HOLDEM", originalDealerId);
        }
    }

    /** Sets the active variant and immediately starts the hand. */
    private void applyVariantAndStartHand(String key, String requesterId) {
        activeVariant    = VariantRegistry.get(key);
        activeVariantKey = key;
        pendingDealerId  = null;
        pendingDealerName = null;
        dcDeadlineMs     = 0L;
        doStartHand(requesterId);
    }

    private void cancelDcTimer() {
        if (dcTimerId != -1L) {
            vertx.cancelTimer(dcTimerId);
            dcTimerId = -1L;
        }
    }

    /**
     * Returns the ID of the player who will hold the dealer button next hand,
     * or {@code null} if there are no active players.
     */
    private String computeNextDealerPlayerId() {
        return DealerRotation.computeNextDealerPlayerId(
                players, playerToConnId.keySet(), lastDealerPlayerId);
    }

    private List<OutboundMessage.VariantOption> buildVariantOptions() {
        return VariantRegistry.availableKeys().stream()
                .map(k -> new OutboundMessage.VariantOption(k, VariantRegistry.get(k).name()))
                .toList();
    }

    // ── Internal — hand start ─────────────────────────────────────────────────

    /**
     * The actual hand-start logic shared by normal and dealer's-choice modes.
     */
    private void doStartHand(String requesterId) {
        List<Player> active = players.stream()
                .filter(p -> p.getChips() > 0 && playerToConnId.containsKey(p.getId()))
                .toList();

        if (active.size() < 2) {
            sendError(requesterId, "Need at least 2 players with chips to start a hand");
            return;
        }

        int initialDealerPos = -1;
        if (lastDealerPlayerId != null) {
            for (int i = 0; i < active.size(); i++) {
                if (active.get(i).getId().equals(lastDealerPlayerId)) {
                    initialDealerPos = i;
                    break;
                }
            }
        }
        // Ensure there is an active game record (may be null in a restored room)
        if (persistenceService != null && gameRecordId == null) {
            try {
                gameRecordId = persistenceService.createGameRecord(roomId, config);
            } catch (Exception e) {
                LOG.warnf("Could not create game record for room %s: %s", roomId, e.getMessage());
            }
        }

        session = new GameSession(activeVariant, config, active, initialDealerPos);

        try {
            session.startHand();
        } catch (Exception e) {
            sendError(requesterId, "Failed to start hand: " + e.getMessage());
            session = null;
            return;
        }

        lastDealerPlayerId = session.getPlayers().get(session.getDealerPosition()).getId();
        persistRoomMeta();

        // Scoreboard canRebuy goes false once a hand is in progress
        broadcastScoreboard();
        broadcastStateWithTimer();
    }

    /**
     * Tops up a player's stack to the starting amount.
     * Only allowed between hands when chips are below the starting amount.
     */
    public synchronized void handleRebuy(String playerId) {
        if (isHandInProgress()) {
            sendError(playerId, "Cannot rebuy while a hand is in progress");
            return;
        }
        Player player = findPlayerById(playerId);
        if (player == null || !playerToConnId.containsKey(playerId)) {
            sendError(playerId, "Player not found");
            return;
        }
        if (player.getChips() >= config.startingChips()) {
            sendError(playerId, "Your stack is already at or above the starting amount");
            return;
        }

        int rebuyAmount  = config.startingChips() - player.getChips();
        player.addChips(rebuyAmount);
        playerTotalBuyins.merge(playerId, rebuyAmount, Integer::sum);

        persistPlayer(playerId, player.getName(),
                player.getChips(), playerTotalBuyins.get(playerId),
                seatOf(playerId));
        broadcastScoreboard();
    }

    /**
     * Broadcasts a chat message from the given player to the whole room and
     * stores it in the in-memory history.
     */
    public synchronized void handleChat(String playerId, String text) {
        if (text == null || text.isBlank()) return;
        String trimmed = text.strip();
        if (trimmed.length() > 300) trimmed = trimmed.substring(0, 300);
        String name = players.stream()
                .filter(p -> p.getId().equals(playerId))
                .findFirst()
                .map(Player::getName)
                .orElse("?");
        var msg = new OutboundMessage.ChatMessage(name, trimmed, System.currentTimeMillis());
        chatHistory.addLast(msg);
        if (chatHistory.size() > MAX_CHAT_HISTORY) chatHistory.removeFirst();
        broadcast(msg);
    }

    /**
     * Sends the personalised current game state to every connected player who
     * is part of the active session.
     */
    public synchronized void broadcastState() {
        if (session == null) return;

        Set<String> sessionIds = new HashSet<>();
        for (Player p : session.getPlayers()) sessionIds.add(p.getId());

        boolean isPotLimit = activeVariant.bettingStructure() == BettingStructure.POT_LIMIT;
        for (Map.Entry<String, String> entry : playerToConnId.entrySet()) {
            String pid    = entry.getKey();
            String connId = entry.getValue();
            if (sessionIds.contains(pid)) {
                GameStateView view = session.getStateView(pid);
                sendTo(connId, new OutboundMessage.GameState(
                        GameStateDto.from(view, session.getDealerPosition(), actionDeadlineMs,
                                isPotLimit, activeVariantKey, activeVariant.name(),
                                handNumber + 1)));
            }
        }
    }

    /**
     * Returns the sequence of messages delivered to a player immediately after
     * their connection is established.
     */
    public synchronized List<OutboundMessage> getInitialMessagesFor(String playerId) {
        List<OutboundMessage> msgs = new ArrayList<>();
        for (int i = 0; i < players.size(); i++) {
            msgs.add(new OutboundMessage.PlayerJoined(players.get(i).getName(), i));
        }
        msgs.add(buildScoreboardMessage());
        msgs.addAll(chatHistory);
        if (session != null) {
            boolean inSession = session.getPlayers().stream()
                    .anyMatch(p -> p.getId().equals(playerId));
            if (inSession) {
                boolean isPotLimit = activeVariant.bettingStructure() == BettingStructure.POT_LIMIT;
                msgs.add(new OutboundMessage.GameState(
                        GameStateDto.from(session.getStateView(playerId),
                                session.getDealerPosition(), actionDeadlineMs, isPotLimit,
                                activeVariantKey, activeVariant.name(),
                                handNumber + 1)));
            }
        }
        // Reconnecting player receives the pending DC request so they can still pick
        if (pendingDealerId != null) {
            msgs.add(new OutboundMessage.DealerChoiceRequest(
                    pendingDealerId, pendingDealerName, buildVariantOptions(), dcDeadlineMs));
        }
        return msgs;
    }

    // ── Accessors ─────────────────────────────────────────────────────────────

    public String getRoomId()       { return roomId; }
    public String getRoomName()     { return roomName; }
    public GameConfig getConfig()   { return config; }
    public GameVariant getVariant() { return variant; }
    public String getVariantKey()   { return variantKey; }
    public String getHostPlayerId() { return hostPlayerId; }

    public synchronized int getPlayerCount()       { return players.size(); }
    public synchronized List<String> getPlayerNames() {
        return players.stream().map(Player::getName).toList();
    }

    /** Number of players currently connected (excludes disconnected players). */
    public synchronized int getConnectedPlayerCount() { return playerToConnId.size(); }

    /** Display names of currently connected players, in join order. */
    public synchronized List<String> getConnectedPlayerNames() {
        return players.stream()
                .filter(p -> playerToConnId.containsKey(p.getId()))
                .map(Player::getName)
                .toList();
    }

    /** Returns true if the given player is a guest. */
    public boolean isGuest(String playerId) {
        return guestPlayerIds.contains(playerId);
    }

    public synchronized boolean isHandInProgress() {
        if (session == null) return false;
        GameStage stage = session.getCurrentStage();
        return stage != null && stage != GameStage.SHOWDOWN;
    }

    // ── Internal — persistence ────────────────────────────────────────────────

    /** Persists current room metadata (host, last dealer). */
    private void persistRoomMeta() {
        if (roomStateService == null) return;
        try { roomStateService.updateRoomMeta(roomId, hostPlayerId, lastDealerPlayerId); }
        catch (Exception e) {
            LOG.warnf("Could not persist room meta for %s: %s", roomId, e.getMessage());
        }
    }

    /** Persists a single player's chip state (upsert). */
    private void persistPlayer(String playerId, String playerName,
                               int chips, int totalBuyins, int seatOrder) {
        if (roomStateService == null) return;
        try { roomStateService.upsertPlayer(roomId, playerId, playerName, chips, totalBuyins, seatOrder); }
        catch (Exception e) {
            LOG.warnf("Could not persist player state [%s/%s]: %s", roomId, playerId, e.getMessage());
        }
    }

    /** Persists chip counts for all players in the current session (called after each hand). */
    private void persistAllPlayerChips() {
        if (roomStateService == null || session == null) return;
        Map<String, Integer> chips   = new HashMap<>();
        for (Player p : players) chips.put(p.getId(), p.getChips());
        try { roomStateService.updateAllPlayerChips(roomId, chips, playerTotalBuyins); }
        catch (Exception e) {
            LOG.warnf("Could not persist chip counts for room %s: %s", roomId, e.getMessage());
        }
    }

    /**
     * Called from {@link #broadcastHandResult} to write hand history.
     * Runs on the calling (worker) thread; failure is logged but does not
     * interrupt game flow.
     */
    private void persistHandHistory(List<String> winnerIds, int potSize) {
        if (persistenceService == null || gameRecordId == null) return;
        try {
            persistenceService.persistHand(
                    gameRecordId, handNumber,
                    session.getCommunityCards(),
                    winnerIds, potSize);
        } catch (Exception e) {
            LOG.warnf("Failed to persist hand %d in game %s: %s",
                    handNumber, gameRecordId, e.getMessage());
        }
    }

    /**
     * Clears all per-session state so the room is ready for a fresh game.
     * Called after the last player leaves.  A new game record is created
     * immediately so subsequent hands have a valid record to write to.
     */
    private void resetForNextSession() {
        cancelActionTimeout();
        players.clear();
        playerToConnId.clear();   // should already be empty, but guard against any edge case
        playerIsAdmin.clear();
        guestPlayerIds.clear();
        playerTotalBuyins.clear();
        playerHandsPlayed.clear();
        playerHandsWon.clear();
        session              = null;
        handNumber           = 0;
        lastDealerPlayerId   = null;

        // Clear any in-flight dealer's-choice selection state
        cancelDcTimer();
        pendingDealerId   = null;
        pendingDealerName = null;
        dcDeadlineMs      = 0L;

        // Delete player chip state so the room appears empty after a restart
        if (roomStateService != null) {
            try { roomStateService.deleteRoomPlayers(roomId); }
            catch (Exception e) {
                LOG.warnf("Could not delete room player state for %s: %s", roomId, e.getMessage());
            }
        }

        // Create a fresh game record for the next session
        if (persistenceService != null) {
            try {
                gameRecordId = persistenceService.createGameRecord(roomId, config);
                LOG.debugf("Room %s reset; new game record %s", roomId, gameRecordId);
            } catch (Exception e) {
                LOG.warnf("Could not create game record on reset for room %s: %s",
                        roomId, e.getMessage());
                gameRecordId = null;
            }
        }
    }

    /** Persists final player results when the room empties (guests excluded). */
    private void persistFinalResults() {
        Map<String, Integer> finalChips = new LinkedHashMap<>();
        Map<String, Integer> filteredBuyins = new LinkedHashMap<>();
        Map<String, Integer> filteredHandsPlayed = new LinkedHashMap<>();
        Map<String, Integer> filteredHandsWon = new LinkedHashMap<>();
        for (Player p : players) {
            if (guestPlayerIds.contains(p.getId())) continue;
            finalChips.put(p.getId(), p.getChips());
            filteredBuyins.put(p.getId(), playerTotalBuyins.getOrDefault(p.getId(), config.startingChips()));
            filteredHandsPlayed.put(p.getId(), playerHandsPlayed.getOrDefault(p.getId(), 0));
            filteredHandsWon.put(p.getId(), playerHandsWon.getOrDefault(p.getId(), 0));
        }
        if (finalChips.isEmpty()) return; // all players were guests — nothing to persist
        try {
            persistenceService.completeGame(
                    gameRecordId, finalChips, filteredBuyins,
                    filteredHandsPlayed, filteredHandsWon);
        } catch (Exception e) {
            LOG.warnf("Failed to complete game record %s: %s", gameRecordId, e.getMessage());
        }
    }

    // ── Internal — game flow ──────────────────────────────────────────────────

    /** (Re)schedules the action timer, then broadcasts state. */
    private void broadcastStateWithTimer() {
        if (session != null && isHandInProgress()) {
            String pid = session.getCurrentPlayerId();
            if (pid != null) scheduleActionTimeout(pid);
            else cancelActionTimeout();
        } else {
            cancelActionTimeout();
        }
        broadcastState();
    }

    private void scheduleActionTimeout(String currentPlayerId) {
        if (currentPlayerId.equals(timedPlayerId) && pendingTimerId != -1L) return;
        cancelActionTimeout();

        int timeoutSecs = config.actionTimeoutSeconds();
        if (timeoutSecs <= 0) return;

        timedPlayerId    = currentPlayerId;
        actionDeadlineMs = System.currentTimeMillis() + timeoutSecs * 1000L;

        pendingTimerId = vertx.setTimer(timeoutSecs * 1000L, timerId -> {
            vertx.executeBlocking(() -> {
                // autoAct manages its own synchronized block internally;
                // persistence runs outside the lock.
                try {
                    autoAct(currentPlayerId);
                } catch (Exception e) {
                    LOG.errorf(e, "Auto-act failed for player %s in room %s",
                            currentPlayerId, roomId);
                }
                return null;
            }, false);
        });
    }

    private void cancelActionTimeout() {
        if (pendingTimerId != -1L) {
            vertx.cancelTimer(pendingTimerId);
            pendingTimerId = -1L;
        }
        timedPlayerId    = null;
        actionDeadlineMs = 0;
    }

    private void autoAct(String playerId) {
        PendingPersistence pending;
        synchronized (this) {
            if (session == null || !isHandInProgress()) return;
            if (!playerId.equals(session.getCurrentPlayerId())) return;

            pendingTimerId   = -1L;
            timedPlayerId    = null;
            actionDeadlineMs = 0;

            GameStateView view = session.getStateView(playerId);
            PlayerAction autoAction = view.validActions().contains(PlayerAction.CHECK)
                    ? PlayerAction.CHECK : PlayerAction.FOLD;

            Map<String, Integer> chipsBefore = chipSnapshot();
            try {
                session.handleAction(playerId, autoAction);
            } catch (Exception e) {
                LOG.warnf("Auto-act failed for %s: %s", playerId, e.getMessage());
                return;
            }

            pending = (session.getCurrentStage() == GameStage.SHOWDOWN)
                    ? broadcastHandResult(chipsBefore) : null;

            broadcastStateWithTimer();
        }
        if (pending != null) pending.run(this);
    }

    private PendingPersistence broadcastHandResult(Map<String, Integer> chipsBefore) {
        handNumber++;
        Map<String, Integer> chipsAfter = chipSnapshot();

        List<String> winnerIds = new ArrayList<>();
        List<String> winnerNames = new ArrayList<>();
        int totalPot = 0;

        for (Player p : session.getPlayers()) {
            int before = chipsBefore.getOrDefault(p.getId(), 0);
            int after  = chipsAfter.getOrDefault(p.getId(), 0);
            // Track hands participated in
            playerHandsPlayed.merge(p.getId(), 1, Integer::sum);
            if (after > before) {
                winnerIds.add(p.getId());
                winnerNames.add(p.getName());
                totalPot += (after - before);
                playerHandsWon.merge(p.getId(), 1, Integer::sum);
            }
        }

        // Chip deltas per player (for hi-lo winner info)
        Map<String, Integer> chipDeltas = new LinkedHashMap<>();
        for (Player p : session.getPlayers()) {
            int delta = chipsAfter.getOrDefault(p.getId(), 0)
                    - chipsBefore.getOrDefault(p.getId(), 0);
            if (delta > 0) chipDeltas.put(p.getId(), delta);
        }

        // Build hand descriptions from the engine's already-computed resolution.
        // Re-evaluating here would fail for variants like Star (9 community cards, not 5).
        Map<String, String> hands = new LinkedHashMap<>();
        Map<String, List<com.poker.engine.card.Card>> handCards = new LinkedHashMap<>();
        List<Player> notFolded = session.getPlayers().stream()
                .filter(p -> !p.isFolded()).toList();

        // Build hi-lo winner lists from the session's last resolution
        GameSession.HandResolution resolution = session.getLastHandResolution();

        if (resolution != null && notFolded.size() > 1) {
            for (Player p : notFolded) {
                HandResult hr = resolution.highHands().get(p.getId());
                if (hr != null) {
                    hands.put(p.getName(), hr.rank().name());
                    handCards.put(p.getName(), hr.bestFive());
                }
            }
        }
        List<OutboundMessage.WinnerInfo> highWinners = new ArrayList<>();
        List<OutboundMessage.WinnerInfo> lowWinners  = new ArrayList<>();
        boolean noLowQualified = false;

        if (resolution != null && resolution.isHiLo() && notFolded.size() > 1) {
            Map<String, HandResult>    highHands   = resolution.highHands();
            Map<String, LowHandResult> lowHands    = resolution.lowHands();
            Map<String, Integer>       highWins    = resolution.highWinnings();
            Map<String, Integer>       lowWins     = resolution.lowWinnings();

            // High winners: only players who actually received chips from the high half
            for (Player p : notFolded) {
                Integer won = highWins.get(p.getId());
                if (won != null && won > 0 && highHands.containsKey(p.getId())) {
                    String desc = highHands.get(p.getId()).rank().name();
                    highWinners.add(new OutboundMessage.WinnerInfo(p.getName(), desc, won));
                }
            }
            // Low winners: only players who actually received chips from the low half
            if (lowHands.isEmpty()) {
                noLowQualified = true;
            } else {
                for (Player p : notFolded) {
                    Integer won = lowWins.get(p.getId());
                    if (won != null && won > 0 && lowHands.containsKey(p.getId())) {
                        String desc = lowHands.get(p.getId()).description();
                        lowWinners.add(new OutboundMessage.WinnerInfo(p.getName(), desc, won));
                    }
                }
            }
        } else {
            // High-only: all winners go into highWinners
            for (Player p : session.getPlayers()) {
                if (chipDeltas.containsKey(p.getId())) {
                    String desc = hands.getOrDefault(p.getName(), "");
                    highWinners.add(new OutboundMessage.WinnerInfo(
                            p.getName(), desc, chipDeltas.get(p.getId())));
                }
            }
        }

        broadcast(new OutboundMessage.HandResult(
                winnerNames, hands, totalPot, highWinners, lowWinners, noLowQualified, handCards));

        // Build per-winner log entries for the action log. Fold wins and high-only
        // games use a single "POT"/"FOLD" entry per winner; Hi-Lo split pots emit
        // one "HIGH" + one "LOW" entry so a scooping player appears twice.
        List<OutboundMessage.WinEntry> winEntries = new ArrayList<>();
        boolean isFoldWin = notFolded.size() == 1;
        boolean isHiLoSplit = resolution != null && resolution.isHiLo()
                && !lowWinners.isEmpty() && !highWinners.isEmpty();

        if (isFoldWin) {
            Player winner = notFolded.get(0);
            Integer won = chipDeltas.get(winner.getId());
            if (won != null && won > 0) {
                winEntries.add(new OutboundMessage.WinEntry(
                        winner.getId(), winner.getName(), won, "", "FOLD"));
            }
        } else if (isHiLoSplit) {
            for (Player p : notFolded) {
                HandResult hr = resolution.highHands().get(p.getId());
                Integer hw = resolution.highWinnings().get(p.getId());
                if (hw != null && hw > 0 && hr != null) {
                    winEntries.add(new OutboundMessage.WinEntry(
                            p.getId(), p.getName(), hw, hr.rank().name(), "HIGH"));
                }
                LowHandResult lr = resolution.lowHands().get(p.getId());
                Integer lw = resolution.lowWinnings().get(p.getId());
                if (lw != null && lw > 0 && lr != null) {
                    winEntries.add(new OutboundMessage.WinEntry(
                            p.getId(), p.getName(), lw, lr.description(), "LOW"));
                }
            }
        } else {
            for (Player p : session.getPlayers()) {
                Integer delta = chipDeltas.get(p.getId());
                if (delta != null && delta > 0) {
                    String desc = hands.getOrDefault(p.getName(), "");
                    winEntries.add(new OutboundMessage.WinEntry(
                            p.getId(), p.getName(), delta, desc, "POT"));
                }
            }
        }
        broadcast(new OutboundMessage.HandWinEvent(
                handNumber, winEntries, System.currentTimeMillis()));

        // Hand is over — canRebuy may now be true for some players
        broadcastScoreboard();

        // Return deferred persistence data — caller runs it outside the synchronized block
        return new PendingPersistence(winnerIds, totalPot);
    }

    /**
     * Data captured inside the synchronized block for deferred DB writes.
     * The {@link #run} method executes the actual persistence calls outside the lock
     * so that REST endpoints are not blocked by slow JDBC/SQLite operations.
     */
    private record PendingPersistence(List<String> winnerIds, int totalPot) {
        void run(GameRoom room) {
            room.persistAllPlayerChips();
            room.persistHandHistory(winnerIds, totalPot);
        }
    }

    private OutboundMessage.Scoreboard buildScoreboardMessage() {
        boolean inProgress = isHandInProgress();
        List<OutboundMessage.ScoreEntry> entries = players.stream()
                .map(p -> new OutboundMessage.ScoreEntry(
                        p.getId(),
                        p.getName(),
                        p.getChips(),
                        playerTotalBuyins.getOrDefault(p.getId(), config.startingChips()),
                        playerToConnId.containsKey(p.getId()),
                        !inProgress && p.getChips() < config.startingChips()
                ))
                .toList();
        // In dealer's-choice mode, publish who will pick the next game so the
        // frontend can show the "Next Hand" button to the right player.
        String nextDealer = (isDealersChoice && !inProgress)
                ? computeNextDealerPlayerId() : null;
        return new OutboundMessage.Scoreboard(roomName, hostPlayerId, nextDealer, entries);
    }

    private void broadcastScoreboard() {
        broadcast(buildScoreboardMessage());
    }

    /**
     * Broadcasts a per-action event so clients can render a round ticker and
     * action log. Called after {@code session.handleAction} accepts the action.
     *
     * <p>{@code stageBefore} is the stage at the moment the action was taken —
     * the session may have advanced to a new street (or showdown) by the time
     * this runs, but the action logically belongs to the stage the actor
     * acted in.
     */
    private void broadcastActionEvent(String playerId, PlayerAction action, GameStage stageBefore) {
        String actionName = switch (action) {
            case PlayerAction.Fold  _ -> "FOLD";
            case PlayerAction.Check _ -> "CHECK";
            case PlayerAction.Call  _ -> "CALL";
            case PlayerAction.AllIn _ -> "ALL_IN";
            case PlayerAction.Raise _ -> "RAISE";
        };
        int amount = action instanceof PlayerAction.Raise r ? r.amount() : 0;
        Player actor = findPlayerById(playerId);
        // handNumber++ happens in broadcastHandResult, so during an in-progress
        // hand the field lags by one — add 1 to get the current hand index.
        broadcast(new OutboundMessage.ActionEvent(
                handNumber + 1,
                stageBefore.name(),
                playerId,
                actor != null ? actor.getName() : "",
                actionName,
                amount,
                session.getPotTotal(),
                session.getStreetBet(),
                System.currentTimeMillis()
        ));
    }

    /** Broadcast scoreboard to all players except one (used when a new player joins). */
    private void broadcastScoreboardExcluding(String excludePlayerId) {
        String json = toJson(buildScoreboardMessage());
        if (json == null) return;
        for (Map.Entry<String, String> entry : playerToConnId.entrySet()) {
            if (!entry.getKey().equals(excludePlayerId)) {
                sendRaw(entry.getValue(), json);
            }
        }
    }

    private void broadcast(OutboundMessage message) {
        String json = toJson(message);
        if (json == null) return;
        for (String connId : playerToConnId.values()) {
            sendRaw(connId, json);
        }
    }

    private void broadcastExcluding(OutboundMessage message, String excludePlayerId) {
        String json = toJson(message);
        if (json == null) return;
        for (Map.Entry<String, String> entry : playerToConnId.entrySet()) {
            if (!entry.getKey().equals(excludePlayerId)) {
                sendRaw(entry.getValue(), json);
            }
        }
    }

    private void sendTo(String connId, OutboundMessage message) {
        String json = toJson(message);
        if (json == null) return;
        sendRaw(connId, json);
    }

    private void sendError(String playerId, String message) {
        String connId = playerToConnId.get(playerId);
        if (connId != null) {
            sendTo(connId, new OutboundMessage.Error(message));
        }
    }

    /** Fire-and-forget send using the actual connection from {@link OpenConnections}. */
    private void sendRaw(String connId, String json) {
        openConnections.stream()
                .filter(c -> c.id().equals(connId))
                .findFirst()
                .ifPresent(c -> c.sendText(json)
                        .subscribe().with(
                                _ -> {},
                                err -> LOG.warnf("Send failed [%s]: %s",
                                        connId, err.getMessage())));
    }

    private String toJson(OutboundMessage message) {
        try {
            return objectMapper.writeValueAsString(message);
        } catch (JsonProcessingException e) {
            LOG.errorf("Serialisation error: %s", e.getMessage());
            return null;
        }
    }

    private Map<String, Integer> chipSnapshot() {
        Map<String, Integer> snap = new HashMap<>();
        for (Player p : session.getPlayers()) snap.put(p.getId(), p.getChips());
        return snap;
    }

    /**
     * Assigns {@code candidateId} as host if:
     * <ul>
     *   <li>the room has no connected players yet (first join), or
     *   <li>the candidate is an admin and the current host is not, or
     *   <li>the current host is a guest and the candidate is a registered player.
     * </ul>
     * Guests can become host only if they are the first player in an empty room.
     */
    private void electHost(String candidateId, boolean isAdmin) {
        boolean roomWasEmpty = playerToConnId.size() == 1; // called after the put
        if (roomWasEmpty) {
            hostPlayerId = candidateId;
        } else if (isAdmin && !playerIsAdmin.getOrDefault(hostPlayerId, false)) {
            hostPlayerId = candidateId;
        } else if (!guestPlayerIds.contains(candidateId) && guestPlayerIds.contains(hostPlayerId)) {
            // Registered player takes host from a guest
            hostPlayerId = candidateId;
        }
    }

    /**
     * Picks a replacement host from currently connected players.
     * Prefers admins first, then registered players, then guests as last resort.
     */
    private String pickNextHost() {
        // First pass: prefer an admin
        for (String pid : playerToConnId.keySet()) {
            if (playerIsAdmin.getOrDefault(pid, false)) return pid;
        }
        // Second pass: prefer a registered (non-guest) player
        for (String pid : playerToConnId.keySet()) {
            if (!guestPlayerIds.contains(pid)) return pid;
        }
        // Last resort: first connected player (even if guest)
        return playerToConnId.keySet().iterator().next();
    }

    private Player findPlayerById(String id) {
        return players.stream().filter(p -> p.getId().equals(id)).findFirst().orElse(null);
    }

    private int seatOf(String playerId) {
        for (int i = 0; i < players.size(); i++) {
            if (players.get(i).getId().equals(playerId)) return i;
        }
        return -1;
    }

    @SafeVarargs
    private static <T> List<T> concat(List<T>... lists) {
        List<T> result = new ArrayList<>();
        for (List<T> l : lists) result.addAll(l);
        return result;
    }
}
