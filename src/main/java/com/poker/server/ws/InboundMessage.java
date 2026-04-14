package com.poker.server.ws;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Message from client → server.
 *
 * <p>Flat JSON envelope; the {@code type} field dispatches to the correct handler.
 * Optional fields are only meaningful for certain message types.
 *
 * <pre>
 * { "type": "ACTION",        "action": "FOLD" }
 * { "type": "ACTION",        "action": "RAISE", "amount": 20 }
 * { "type": "START_HAND" }
 * { "type": "REBUY" }
 * { "type": "ASSIGN_HOST",   "targetPlayerId": "uuid…" }
 * { "type": "CHAT",          "text": "Nice hand!" }
 * { "type": "SELECT_VARIANT","variantKey": "OMAHA" }
 * </pre>
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record InboundMessage(
        String type,           // "ACTION" | "START_HAND" | "REBUY" | "ASSIGN_HOST" | "CHAT" | "SELECT_VARIANT"
        String action,         // "FOLD" | "CHECK" | "CALL" | "RAISE" | "ALL_IN"
        Integer amount,        // raise amount (total bet level), present only for RAISE
        String targetPlayerId, // target player UUID, present only for ASSIGN_HOST
        String text,           // chat message text, present only for CHAT
        String variantKey      // variant identifier, present only for SELECT_VARIANT
) {}
