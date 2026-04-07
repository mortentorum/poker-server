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
 * { "type": "GAME_STATE",   "state":  { … } }
 * { "type": "ERROR",        "message": "Not your turn" }
 * { "type": "HAND_RESULT",  "winners": […], "hands": {…} }
 * { "type": "PLAYER_JOINED","playerName": "Bob", "seatNumber": 2 }
 * { "type": "PLAYER_LEFT",  "playerName": "Bob" }
 * { "type": "SCOREBOARD",   "roomName": "…", "entries": […] }
 * </pre>
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type",
        include = JsonTypeInfo.As.PROPERTY)
@JsonSubTypes({
        @JsonSubTypes.Type(value = OutboundMessage.GameState.class,    name = "GAME_STATE"),
        @JsonSubTypes.Type(value = OutboundMessage.Error.class,        name = "ERROR"),
        @JsonSubTypes.Type(value = OutboundMessage.HandResult.class,   name = "HAND_RESULT"),
        @JsonSubTypes.Type(value = OutboundMessage.PlayerJoined.class, name = "PLAYER_JOINED"),
        @JsonSubTypes.Type(value = OutboundMessage.PlayerLeft.class,   name = "PLAYER_LEFT"),
        @JsonSubTypes.Type(value = OutboundMessage.Scoreboard.class,   name = "SCOREBOARD"),
})
public sealed interface OutboundMessage
        permits OutboundMessage.GameState,
                OutboundMessage.Error,
                OutboundMessage.HandResult,
                OutboundMessage.PlayerJoined,
                OutboundMessage.PlayerLeft,
                OutboundMessage.Scoreboard {

    /** Full game state personalised for one player. */
    record GameState(GameStateDto state) implements OutboundMessage {}

    /** An error message directed at one player. */
    record Error(String message) implements OutboundMessage {}

    /**
     * Sent at the end of a hand with winner names and optional hand descriptions.
     *
     * @param winners   names of players who won chips
     * @param hands     playerName → hand description (e.g. "FULL_HOUSE"); empty on
     *                  fold wins
     */
    record HandResult(List<String> winners, Map<String, String> hands, int pot)
            implements OutboundMessage {}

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
     * @param roomName     human-readable room name (may equal roomId if none was set)
     * @param hostPlayerId UUID of the player who currently holds the host role
     * @param entries      one entry per player who has ever joined the room
     */
    record Scoreboard(String roomName, String hostPlayerId, List<ScoreEntry> entries)
            implements OutboundMessage {}
}
