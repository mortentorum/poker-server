package com.poker.server.auth;

import io.quarkus.security.identity.IdentityProviderManager;
import io.quarkus.security.identity.SecurityIdentity;
import io.quarkus.security.identity.request.AuthenticationRequest;
import io.quarkus.security.runtime.QuarkusPrincipal;
import io.quarkus.security.runtime.QuarkusSecurityIdentity;
import io.quarkus.vertx.http.runtime.security.ChallengeData;
import io.quarkus.vertx.http.runtime.security.HttpAuthenticationMechanism;
import io.smallrye.mutiny.Uni;
import io.vertx.ext.web.RoutingContext;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Alternative;
import jakarta.inject.Inject;

import java.util.Optional;
import java.util.Set;

/**
 * Cookie-based session authentication mechanism.
 *
 * <p>On every request it reads the {@value #COOKIE_NAME} cookie, looks up the
 * session in {@link SessionStore}, and returns a fully populated
 * {@link SecurityIdentity} — without any database round-trip.  Session data
 * was captured once at login time and held in memory.
 *
 * <p>The {@code @Alternative @Priority(2001)} ensures this mechanism is
 * preferred over any built-in mechanisms that Quarkus might register.
 */
@ApplicationScoped
@Alternative
@Priority(2001)
public class PokerAuthMechanism implements HttpAuthenticationMechanism {

    public static final String COOKIE_NAME = "POKER_SESSION";

    @Inject
    SessionStore sessionStore;

    @Override
    public Uni<SecurityIdentity> authenticate(RoutingContext context,
                                               IdentityProviderManager identityProviderManager) {
        String token = extractToken(context);
        if (token == null) {
            return Uni.createFrom().optional(Optional.empty());
        }

        SessionStore.AuthSession session = sessionStore.getSession(token);
        if (session == null) {
            return Uni.createFrom().optional(Optional.empty());
        }

        SecurityIdentity identity = QuarkusSecurityIdentity.builder()
                .setPrincipal(new QuarkusPrincipal(session.username()))
                .addRole(session.role())
                .addAttribute("playerId", session.playerId())
                .addAttribute("displayName", session.displayName())
                .build();

        return Uni.createFrom().item(identity);
    }

    /**
     * Returns a 401 challenge for API paths; a redirect to the login page
     * for everything else (the React app handles routing).
     */
    @Override
    public Uni<ChallengeData> getChallenge(RoutingContext context) {
        return Uni.createFrom().item(
                new ChallengeData(401, "WWW-Authenticate", "Session realm=\"Poker\""));
    }

    @Override
    public Set<Class<? extends AuthenticationRequest>> getCredentialTypes() {
        return Set.of();
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    /** Parses the session token from the {@code Cookie} request header. */
    private String extractToken(RoutingContext context) {
        String cookieHeader = context.request().getHeader("Cookie");
        if (cookieHeader == null) return null;
        for (String part : cookieHeader.split(";")) {
            String trimmed = part.strip();
            int eq = trimmed.indexOf('=');
            if (eq > 0 && COOKIE_NAME.equals(trimmed.substring(0, eq).strip())) {
                return trimmed.substring(eq + 1).strip();
            }
        }
        return null;
    }
}
