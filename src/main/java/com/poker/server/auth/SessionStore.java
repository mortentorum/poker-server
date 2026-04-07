package com.poker.server.auth;

import jakarta.enterprise.context.ApplicationScoped;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory session registry.  Maps a random session token (stored in a
 * browser cookie) to a {@link AuthSession} containing everything needed to
 * rebuild a {@link io.quarkus.security.identity.SecurityIdentity} without a
 * database round-trip on every request.
 *
 * <p>Sessions are lost on server restart — players simply log in again.
 * This is acceptable for a private friends-game server.
 */
@ApplicationScoped
public class SessionStore {

    /** What we remember about an authenticated session. */
    public record AuthSession(String playerId,
                              String username,
                              String displayName,
                              String role) {}

    private static final int TOKEN_BYTES = 32;

    private final SecureRandom rng = new SecureRandom();
    private final ConcurrentHashMap<String, AuthSession> sessions = new ConcurrentHashMap<>();

    // ── API ───────────────────────────────────────────────────────────────────

    /**
     * Creates and stores a new session, returning the opaque token that the
     * caller should put in a cookie.
     */
    public String createSession(AuthSession session) {
        byte[] raw = new byte[TOKEN_BYTES];
        rng.nextBytes(raw);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        sessions.put(token, session);
        return token;
    }

    /**
     * Returns the session associated with {@code token}, or {@code null} if
     * the token is unknown or has been invalidated.
     */
    public AuthSession getSession(String token) {
        return sessions.get(token);
    }

    /** Removes the session (called on logout). */
    public void removeSession(String token) {
        sessions.remove(token);
    }
}
