package com.poker.server.rest;

import com.poker.server.auth.SessionStore;
import com.poker.server.model.InviteCode;
import com.poker.server.model.PlayerAccount;
import com.poker.server.repo.InviteCodeRepository;
import com.poker.server.repo.PlayerAccountRepository;
import io.quarkus.security.Authenticated;
import io.smallrye.common.annotation.Blocking;
import io.vertx.ext.web.RoutingContext;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.jboss.logging.Logger;
import org.mindrot.jbcrypt.BCrypt;

import java.time.Instant;
import java.util.UUID;

/**
 * Authentication REST API.
 *
 * <pre>
 * POST /api/auth/login     — validate credentials, issue session cookie
 * POST /api/auth/register  — redeem invite code, create account, auto-login
 * POST /api/auth/logout    — invalidate session, clear cookie
 * GET  /api/auth/me        — current player info (requires auth)
 * </pre>
 */
@Path("/api/auth")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@Blocking  // DB queries + BCrypt hashing are blocking — must not run on the Vert.x event loop
public class AuthResource {

    private static final Logger LOG = Logger.getLogger(AuthResource.class);

    // Cookie max-age: 7 days for registered players
    private static final int COOKIE_MAX_AGE = 60 * 60 * 24 * 7;

    // Cookie max-age: 4 hours for guests
    private static final int GUEST_COOKIE_MAX_AGE = 60 * 60 * 4;

    /** Regex: 2–20 chars, alphanumeric + spaces, no leading/trailing space. */
    private static final java.util.regex.Pattern GUEST_NAME_PATTERN =
            java.util.regex.Pattern.compile("^[a-zA-Z0-9][a-zA-Z0-9 ]{0,18}[a-zA-Z0-9]$");

    @Inject PlayerAccountRepository playerRepo;
    @Inject InviteCodeRepository    inviteRepo;
    @Inject SessionStore            sessionStore;

    // ── DTOs ──────────────────────────────────────────────────────────────────

    public record LoginRequest(String username, String password) {}

    public record RegisterRequest(String inviteCode,
                                   String username,
                                   String displayName,
                                   String password) {}

    public record GuestRequest(String displayName) {}

    public record ChangePasswordRequest(String currentPassword, String newPassword) {}

    public record PlayerInfo(String id,
                              String username,
                              String displayName,
                              String role) {}

    // ── Endpoints ─────────────────────────────────────────────────────────────

    @POST
    @Path("/login")
    @PermitAll
    @Transactional
    public Response login(LoginRequest req, @Context RoutingContext rc) {
        if (req == null || req.username() == null || req.password() == null) {
            return badRequest("username and password are required");
        }

        PlayerAccount account = playerRepo.findByUsername(req.username())
                .orElse(null);

        if (account == null || !BCrypt.checkpw(req.password(), account.passwordHash)) {
            return Response.status(Response.Status.UNAUTHORIZED)
                    .entity(new ErrorBody("Bad credentials"))
                    .build();
        }

        account.lastLoginAt = Instant.now();
        // persist() is implicit in a Panache managed entity inside @Transactional

        String token = issueSession(account);
        setSessionCookie(rc, token);

        LOG.infof("Login: %s (%s)", account.username, account.role);
        return Response.ok(toPlayerInfo(account)).build();
    }

    @POST
    @Path("/register")
    @PermitAll
    @Transactional
    public Response register(RegisterRequest req, @Context RoutingContext rc) {
        if (req == null || req.inviteCode() == null || req.username() == null
                || req.displayName() == null || req.password() == null) {
            return badRequest("inviteCode, username, displayName and password are required");
        }
        if (req.username().isBlank() || req.displayName().isBlank() || req.password().isBlank()) {
            return badRequest("Fields must not be blank");
        }
        if (req.password().length() < 6) {
            return badRequest("Password must be at least 6 characters");
        }

        // Validate invite code
        InviteCode invite = inviteRepo.findByCode(req.inviteCode().strip().toUpperCase())
                .orElse(null);
        if (invite == null || invite.used) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity(new ErrorBody("Invalid or already-used invite code"))
                    .build();
        }

        // Username uniqueness check
        if (playerRepo.findByUsername(req.username().strip()).isPresent()) {
            return badRequest("Username already taken");
        }

        // Create account
        PlayerAccount account = new PlayerAccount();
        account.id           = UUID.randomUUID().toString();
        account.username     = req.username().strip();
        account.displayName  = req.displayName().strip();
        account.passwordHash = BCrypt.hashpw(req.password(), BCrypt.gensalt());
        account.role         = "PLAYER";
        account.createdAt    = Instant.now();
        account.lastLoginAt  = Instant.now();
        playerRepo.persist(account);

        // Mark invite code used
        invite.used           = true;
        invite.usedByPlayerId = account.id;
        invite.usedAt         = Instant.now();

        // Auto-login
        String token = issueSession(account);
        setSessionCookie(rc, token);

        LOG.infof("Registered new player: %s", account.username);
        return Response.status(Response.Status.CREATED).entity(toPlayerInfo(account)).build();
    }

    @POST
    @Path("/change-password")
    @Authenticated
    @Transactional
    public Response changePassword(ChangePasswordRequest req,
                                   @Context io.quarkus.security.identity.SecurityIdentity identity) {
        if (req == null || req.currentPassword() == null || req.newPassword() == null) {
            return badRequest("currentPassword and newPassword are required");
        }
        if (req.newPassword().length() < 6) {
            return badRequest("New password must be at least 6 characters");
        }

        String username = identity.getPrincipal().getName();
        PlayerAccount account = playerRepo.findByUsername(username).orElse(null);
        if (account == null) {
            return Response.status(Response.Status.UNAUTHORIZED)
                    .entity(new ErrorBody("Account not found")).build();
        }
        if (!BCrypt.checkpw(req.currentPassword(), account.passwordHash)) {
            return Response.status(Response.Status.UNAUTHORIZED)
                    .entity(new ErrorBody("Current password is incorrect")).build();
        }

        account.passwordHash = BCrypt.hashpw(req.newPassword(), BCrypt.gensalt());
        LOG.infof("Password changed for %s", username);
        return Response.noContent().build();
    }

    @POST
    @Path("/guest")
    @PermitAll
    public Response guest(GuestRequest req, @Context RoutingContext rc) {
        if (req == null || req.displayName() == null || req.displayName().isBlank()) {
            return badRequest("displayName is required");
        }
        String name = req.displayName().strip();

        // Single-character names: allow them (min 2 chars enforced by pattern)
        if (!GUEST_NAME_PATTERN.matcher(name).matches()) {
            return badRequest("Display name must be 2–20 characters (letters, numbers, spaces)");
        }

        // Reject if name matches a registered player's username (case-insensitive)
        if (playerRepo.findByUsername(name).isPresent()) {
            return badRequest("This name is taken by a registered player. Please choose a different name.");
        }

        String guestId = "guest_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        SessionStore.AuthSession session = new SessionStore.AuthSession(
                guestId, guestId, name, "GUEST");
        String token = sessionStore.createSession(session);

        rc.response().headers().add("Set-Cookie",
                cookieString(com.poker.server.auth.PokerAuthMechanism.COOKIE_NAME,
                        token, GUEST_COOKIE_MAX_AGE));

        LOG.infof("Guest session: %s (%s)", name, guestId);
        return Response.ok(new PlayerInfo(guestId, guestId, name, "GUEST")).build();
    }

    @POST
    @Path("/logout")
    @PermitAll
    public Response logout(@Context RoutingContext rc) {
        String token = extractToken(rc);
        if (token != null) sessionStore.removeSession(token);
        clearSessionCookie(rc);
        return Response.noContent().build();
    }

    @GET
    @Path("/me")
    @Authenticated
    public Response me(@Context io.quarkus.security.identity.SecurityIdentity identity) {
        String playerId    = identity.getAttribute("playerId");
        String displayName = identity.getAttribute("displayName");
        String role        = identity.hasRole("ADMIN") ? "ADMIN"
                           : identity.hasRole("GUEST") ? "GUEST" : "PLAYER";
        String username    = identity.getPrincipal().getName();
        return Response.ok(new PlayerInfo(playerId, username, displayName, role)).build();
    }

    // ── Internal helpers ──────────────────────────────────────────────────────

    private String issueSession(PlayerAccount account) {
        SessionStore.AuthSession s = new SessionStore.AuthSession(
                account.id, account.username, account.displayName, account.role);
        return sessionStore.createSession(s);
    }

    private static void setSessionCookie(RoutingContext rc, String token) {
        rc.response().headers().add("Set-Cookie",
                cookieString(com.poker.server.auth.PokerAuthMechanism.COOKIE_NAME, token, COOKIE_MAX_AGE));
    }

    private static void clearSessionCookie(RoutingContext rc) {
        rc.response().headers().add("Set-Cookie",
                cookieString(com.poker.server.auth.PokerAuthMechanism.COOKIE_NAME, "", 0));
    }

    private static String cookieString(String name, String value, int maxAge) {
        return name + "=" + value + "; Path=/; HttpOnly; SameSite=Lax; Max-Age=" + maxAge;
    }

    private String extractToken(RoutingContext rc) {
        String header = rc.request().getHeader("Cookie");
        if (header == null) return null;
        for (String part : header.split(";")) {
            String t = part.strip();
            int eq = t.indexOf('=');
            if (eq > 0 && com.poker.server.auth.PokerAuthMechanism.COOKIE_NAME
                    .equals(t.substring(0, eq).strip())) {
                return t.substring(eq + 1).strip();
            }
        }
        return null;
    }

    private static PlayerInfo toPlayerInfo(PlayerAccount a) {
        return new PlayerInfo(a.id, a.username, a.displayName, a.role);
    }

    private static Response badRequest(String message) {
        return Response.status(Response.Status.BAD_REQUEST)
                .entity(new ErrorBody(message)).build();
    }

    private record ErrorBody(String error) {}
}
