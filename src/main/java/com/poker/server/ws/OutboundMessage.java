package com.poker.server.ws;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

import java.util.List;
import java.util.Map;

/**
 * Messages from server → client.
 *
 * <p>Jackson {@code @JsonTypeInfo} injects the {@code "type"} field into the
 * serialised JSON so the browser can distinguish message variants.
 *
 * <pre>
 * { "type": "GAME_STATE",          "state":  { … } }
 * { "type": "ERROR",               "message": "Not your turn" }
 * { "type": "HAND_RESULT",         "winners": […], "hands": {…}, "pot": 150 }
 * { "type": "PLAYER_JOINED",       "playerName": "Bob", "seatNumber": 2 }
 * { "type": "PLAYER_LEFT",         "playerName": "Bob" }
 * { "type": "SCOREBOARD",          "roomName": "…", "entries": […] }
 * { "type": "DEALER_CHOICE_REQUEST","dealerPlayerId": "…", "variants": […] }
 * </pre>
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type",
        include = JsonTypeInfo.As.PROPERTY)
@JsonSubTypes({
        @JsonSubTypes.Type(value = OutboundMessage.GameState.class,          name = "GAME_STATE"),
        @JsonSubTypes.Type(value = OutboundMessage.Error.class,              name = "ERROR"),
        @JsonSubTypes.Type(value = OutboundMessage.HandResult.class,         name = "HAND_RESULT"),
        @JsonSubTypes.Type(value = OutboundMessage.PlayerJoined.class,       name = "PLAYER_JOINED"),
        @JsonSubTypes.Type(value = OutboundMessage.PlayerLeft.class,         name = "PLAYER_LEFT"),
        @JsonSubTypes.Type(value = OutboundMessage.Scoreboard.class,         name = "SCOREBOARD"),
        @JsonSubTypes.Type(value = OutboundMessage.ChatMessage.class,        name = "CHAT_MESSAGE"),
        @JsonSubTypes.Type(value = OutboundMessage.DealerChoiceRequest.class,name = "DEALER_CHOICE_REQUEST"),
        @JsonSubTypes.Type(value = OutboundMessage.ActionEvent.class,        name = "ACTION_EVENT"),
        @JsonSubTypes.Type(value = OutboundMessage.HandWinEvent.class,       name = "HAND_WIN_EVENT"),
})
public sealed interface OutboundMessage
        permits OutboundMessage.GameState,
                OutboundMessage.Error,
                OutboundMessage.HandResult,
                OutboundMessage.PlayerJoined,
                OutboundMessage.PlayerLeft,
                OutboundMessage.Scoreboard,
                OutboundMessage.ChatMessage,
                OutboundMessage.DealerChoiceRequest,
                OutboundMessage.ActionEvent,
                OutboundMessage.HandWinEvent {

    /** Full game state personalised for one player. */
    record GameState(GameStateDto state) implements OutboundMessage {}

    /** An error message directed at one player. */
    record Error(String message) implements OutboundMessage {}

    /**
     * Sent at the end of a hand.
     *
     * <p>For high-only games {@code highWinners} lists the winner(s) and
     * {@code lowWinners} is empty.  For Hi-Lo games both lists are populated
     * (a player who scoops appears in both).
     *
     * @param winners      display names of all players who gained chips (for
     *                     backwards-compatible winner banner)
     * @param hands        playerName → hand description (e.g. "FULL_HOUSE");
     *                     empty on fold wins
     * @param pot          total chips that changed hands
     * @param highWinners  winner entries for the high half
     * @param lowWinners   winner entries for the low half (empty if no
     *                     qualifying low existed)
     * @param noLowQualified {@code true} when the variant is Hi-Lo but no
     *                       player held a qualifying low hand
     */
    record HandResult(
            List<String> winners,
            Map<String, String> hands,
            int pot,
            List<WinnerInfo> highWinners,
            List<WinnerInfo> lowWinners,
            boolean noLowQualified,
            Map<String, List<com.poker.engine.card.Card>> handCards
    ) implements OutboundMessage {

        /** Convenience constructor for high-only games. */
        public static HandResult highOnly(List<String> winners,
                                          Map<String, String> hands,
                                          int pot,
                                          List<WinnerInfo> highWinners,
                                          Map<String, List<com.poker.engine.card.Card>> handCards) {
            return new HandResult(winners, hands, pot, highWinners, List.of(), false, handCards);
        }
    }

    /**
     * Information about a single winner in a hand result.
     *
     * @param playerName display name
     * @param hand       hand description (e.g. "FULL_HOUSE", "A-2-3-4-7")
     * @param chips      chips won from this particular half/pot
     */
    record WinnerInfo(String playerName, String hand, int chips) {}

    /** Broadcast when a player connects to the room. */
    record PlayerJoined(String playerName, int seatNumber) implements OutboundMessage {}

    /** Broadcast when a player disconnects from the room. */
    record PlayerLeft(String playerName) implements OutboundMessage {}

    /**
     * One row in the room scoreboard.
     *
     * @param playerId     stable player identifier
     * @param name         display name
     * @param chips        current chip count
     * @param totalBuyins  total chips ever bought in (initial stack + all rebuys)
     * @param connected    whether the player is currently connected
     * @param canRebuy     true when player may rebuy right now (no hand running, chips below starting stack)
     */
    record ScoreEntry(String playerId, String name, int chips, int totalBuyins,
                      boolean connected, boolean canRebuy) {}

    /**
     * Broadcast whenever the scoreboard changes — player join/leave, hand end, rebuy.
     *
     * @param roomName           human-readable room name (may equal roomId if none was set)
     * @param hostPlayerId       UUID of the player who currently holds the host role
     * @param nextDealerPlayerId in dealer's-choice mode: UUID of the player who will
     *                           pick the next game; {@code null} in normal mode or when
     *                           a hand is in progress
     * @param entries            one entry per player who has ever joined the room
     */
    record Scoreboard(String roomName, String hostPlayerId, String nextDealerPlayerId,
                      List<ScoreEntry> entries)
            implements OutboundMessage {}

    /**
     * A chat message broadcast to all players in the room.
     *
     * @param playerName display name of the sender
     * @param text       message body (trimmed, max 300 chars)
     * @param timestamp  epoch milliseconds when the message was received
     */
    record ChatMessage(String playerName, String text, long timestamp)
            implements OutboundMessage {}

    /**
     * Broadcast when a dealer's-choice room enters variant-selection state.
     * The dealer (identified by {@code dealerPlayerId}) must send a
     * {@code SELECT_VARIANT} message within {@code deadlineMs} epoch-ms,
     * otherwise the server auto-selects Texas Hold'em.
     *
     * @param dealerPlayerId UUID of the player picking the variant
     * @param dealerName     display name of that player
     * @param variants       selectable variants for this room
     * @param deadlineMs     epoch-ms when the auto-select timer fires
     */
    record DealerChoiceRequest(
            String dealerPlayerId,
            String dealerName,
            List<VariantOption> variants,
            long deadlineMs
    ) implements OutboundMessage {}

    /**
     * A selectable game variant in a dealer's-choice room.
     *
     * @param key  stable variant identifier (e.g. "TEXAS_HOLDEM")
     * @param name human-readable name (e.g. "Texas Hold'em")
     */
    record VariantOption(String key, String name) {}

    /**
     * Broadcast after every accepted player action during a hand.
     * Drives the round ticker and the full action-log sidebar on the client.
     *
     * @param handNumber     hand number within the room (1-based)
     * @param stage          stage the action happened in (PRE_FLOP / FLOP / TURN / RIVER)
     * @param playerId       UUID of the acting player
     * @param playerName     display name of the acting player
     * @param action         FOLD / CHECK / CALL / RAISE / ALL_IN
     * @param amount         for RAISE: total bet level the action set; 0 otherwise
     * @param potAfter       total pot size immediately after the action
     * @param streetBetAfter street bet level immediately after the action
     * @param timestamp      epoch milliseconds when the server processed the action
     */
    record ActionEvent(
            int handNumber,
            String stage,
            String playerId,
            String playerName,
            String action,
            int amount,
            int potAfter,
            int streetBetAfter,
            long timestamp
    ) implements OutboundMessage {}

    /**
     * A single winner slice inside a {@link HandWinEvent}.
     *
     * @param playerId         UUID of the winning player
     * @param playerName       display name
     * @param amount           chips won from this slice
     * @param handDescription  hand rank label (e.g. "FULL_HOUSE", "A-2-3-4-7");
     *                         empty string on fold wins
     * @param half             {@code "HIGH"} / {@code "LOW"} for Hi-Lo split pots,
     *                         {@code "POT"} for high-only games, {@code "FOLD"}
     *                         when everyone else folded
     */
    record WinEntry(
            String playerId,
            String playerName,
            int amount,
            String handDescription,
            String half
    ) {}

    /**
     * Broadcast at hand end alongside HAND_RESULT. Drives the action-log
     * "X wins N" entries for each winner slice.
     *
     * @param handNumber 1-based hand number within the room
     * @param winners    one entry per winner slice; for Hi-Lo split pots a
     *                   scooping player appears twice (once per half)
     * @param timestamp  epoch ms when the hand resolved
     */
    record HandWinEvent(
            int handNumber,
            List<WinEntry> winners,
            long timestamp
    ) implements OutboundMessage {}
}
