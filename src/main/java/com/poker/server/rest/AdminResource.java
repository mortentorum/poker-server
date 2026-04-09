package com.poker.server.rest;

import com.poker.server.model.InviteCode;
import com.poker.server.model.PlayerAccount;
import com.poker.server.repo.InviteCodeRepository;
import com.poker.server.repo.PlayerAccountRepository;
import org.mindrot.jbcrypt.BCrypt;
import io.quarkus.security.identity.SecurityIdentity;
import io.smallrye.common.annotation.Blocking;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Admin-only management endpoints.
 *
 * <pre>
 * POST   /api/admin/invite-codes/generate  — generate N new invite codes
 * GET    /api/admin/invite-codes            — list all codes (with status)
 * DELETE /api/admin/invite-codes/{id}       — delete an unused code
 * GET    /api/admin/players                 — list all registered players
 * </pre>
 */
@Path("/api/admin")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed("ADMIN")
@Blocking  // all methods do JDBC via Hibernate — must not run on the Vert.x event loop
public class AdminResource {

    /**
     * Unambiguous alphabet for human-readable codes.
     * Excludes 0/O, 1/I/L to avoid visual confusion when shared verbally.
     */
    private static final String CODE_ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    private static final int    CODE_LENGTH   = 8;

    @Inject InviteCodeRepository   inviteRepo;
    @Inject PlayerAccountRepository playerRepo;
    @Inject SecurityIdentity        identity;

    // ── DTOs ──────────────────────────────────────────────────────────────────

    public record GenerateCodesRequest(int count) {}

    public record InviteCodeResponse(String id,
                                      String code,
                                      boolean used,
                                      String usedByUsername,
                                      Instant createdAt,
                                      Instant usedAt) {}

    public record PlayerSummary(String id,
                                 String username,
                                 String displayName,
                                 String role,
                                 Instant createdAt,
                                 Instant lastLoginAt) {}

    public record ResetPasswordRequest(String newPassword) {}

    // ── Endpoints ─────────────────────────────────────────────────────────────

    @POST
    @Path("/invite-codes/generate")
    @Transactional
    public List<InviteCodeResponse> generateCodes(GenerateCodesRequest req) {
        int count = (req != null && req.count() > 0) ? Math.min(req.count(), 50) : 1;
        String adminId = identity.getAttribute("playerId");

        List<InviteCodeResponse> results = new ArrayList<>(count);
        SecureRandom rng = new SecureRandom();

        for (int i = 0; i < count; i++) {
            String code = generateUniqueCode(rng);
            InviteCode invite = new InviteCode();
            invite.id                 = UUID.randomUUID().toString();
            invite.code               = code;
            invite.used               = false;
            invite.createdByPlayerId  = adminId;
            invite.createdAt          = Instant.now();
            inviteRepo.persist(invite);
            results.add(toResponse(invite, null));
        }
        return results;
    }

    @GET
    @Path("/invite-codes")
    @Transactional
    public List<InviteCodeResponse> listCodes() {
        String adminId = identity.getAttribute("playerId");
        return inviteRepo.listByCreator(adminId).stream()
                .map(ic -> {
                    String usedByName = null;
                    if (ic.usedByPlayerId != null) {
                        PlayerAccount p = playerRepo.findById(ic.usedByPlayerId);
                        if (p != null) usedByName = p.username;
                    }
                    return toResponse(ic, usedByName);
                })
                .toList();
    }

    @DELETE
    @Path("/invite-codes/{codeId}")
    @Transactional
    public Response deleteCode(@PathParam("codeId") String codeId) {
        InviteCode invite = inviteRepo.findById(codeId);
        if (invite == null) {
            return Response.status(Response.Status.NOT_FOUND)
                    .entity("{\"error\":\"Code not found\"}").build();
        }
        if (invite.used) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("{\"error\":\"Cannot delete a used invite code\"}").build();
        }
        inviteRepo.delete(invite);
        return Response.noContent().build();
    }

    @GET
    @Path("/players")
    @Transactional
    public List<PlayerSummary> listPlayers() {
        return playerRepo.listAll().stream()
                .map(p -> new PlayerSummary(
                        p.id, p.username, p.displayName, p.role,
                        p.createdAt, p.lastLoginAt))
                .toList();
    }

    @POST
    @Path("/players/{id}/reset-password")
    @Transactional
    public Response resetPassword(@PathParam("id") String playerId,
                                  ResetPasswordRequest req) {
        if (req == null || req.newPassword() == null || req.newPassword().isBlank()) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("{\"error\":\"newPassword is required\"}").build();
        }
        if (req.newPassword().length() < 6) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("{\"error\":\"Password must be at least 6 characters\"}").build();
        }

        PlayerAccount account = playerRepo.findById(playerId);
        if (account == null) {
            return Response.status(Response.Status.NOT_FOUND)
                    .entity("{\"error\":\"Player not found\"}").build();
        }

        account.passwordHash = BCrypt.hashpw(req.newPassword(), BCrypt.gensalt());
        return Response.noContent().build();
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private String generateUniqueCode(SecureRandom rng) {
        String code;
        do {
            StringBuilder sb = new StringBuilder(CODE_LENGTH);
            for (int i = 0; i < CODE_LENGTH; i++) {
                sb.append(CODE_ALPHABET.charAt(rng.nextInt(CODE_ALPHABET.length())));
            }
            code = sb.toString();
        } while (inviteRepo.findByCode(code).isPresent());
        return code;
    }

    private static InviteCodeResponse toResponse(InviteCode ic, String usedByUsername) {
        return new InviteCodeResponse(
                ic.id, ic.code, ic.used, usedByUsername, ic.createdAt, ic.usedAt);
    }
}
