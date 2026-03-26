package com.poker.server.ws;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Message from client → server.
 *
 * <p>Flat JSON envelope; the {@code type} field dispatches to the correct handler.
 * Optional fields ({@code action}, {@code amount}) are only meaningful for
 * certain message types.
 *
 * <pre>
 * { "type": "ACTION", "action": "FOLD" }
 * { "type": "ACTION", "action": "RAISE", "amount": 20 }
 * { "type": "START_HAND" }
 * </pre>
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record InboundMessage(
        String type,    // "ACTION" | "START_HAND"
        String action,  // "FOLD" | "CHECK" | "CALL" | "RAISE" | "ALL_IN"
        Integer amount  // raise amount (total bet level), present only for RAISE
) {}
