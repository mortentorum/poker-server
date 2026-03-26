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
})
public sealed interface OutboundMessage
        permits OutboundMessage.GameState,
                OutboundMessage.Error,
                OutboundMessage.HandResult,
                OutboundMessage.PlayerJoined,
                OutboundMessage.PlayerLeft {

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
}
