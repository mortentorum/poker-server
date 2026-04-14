package com.poker.server.rest;

import com.poker.engine.game.GameConfig;
import com.poker.engine.game.VariantRegistry;
import com.poker.server.room.GameRoom;
import com.poker.server.room.RoomManager;
import io.quarkus.security.Authenticated;
import io.quarkus.security.identity.SecurityIdentity;
import io.smallrye.common.annotation.Blocking;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.List;

/**
 * REST endpoints for lobby operations — creating and discovering games.
 *
 * <pre>
 * POST /api/lobby/create          — create a new room (authenticated)
 * GET  /api/lobby/rooms           — list all rooms   (authenticated)
 * GET  /api/lobby/rooms/{roomId}  — details for one room (authenticated)
 * </pre>
 */
@Path("/api/lobby")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@Authenticated
@Blocking  // synchronized GameRoom methods must not run on the Vert.x event loop
public class LobbyResource {

    @Inject RoomManager     roomManager;
    @Inject SecurityIdentity identity;

    // ── Request / response records ────────────────────────────────────────────

    /**
     * POST /api/lobby/create — request body.
     *
     * @param config                      game configuration (blinds, chips, timer)
     * @param roomName                    optional display name
     * @param variantKey                  variant identifier; use {@code "DEALERS_CHOICE"} to
     *                                    enable dealer's-choice mode; defaults to "TEXAS_HOLDEM"
     * @param dealerChoiceTimeoutSeconds  seconds the dealer has to pick a variant before
     *                                    Texas Hold'em is auto-selected (null = 30 s default)
     */
    public record CreateRoomRequest(GameConfig config, String roomName, String variantKey,
                                    Integer dealerChoiceTimeoutSeconds) {}

    public record CreateRoomResponse(String roomId, String roomName) {}

    public record RoomSummary(
            String       roomId,
            String       roomName,
            int          connectedPlayerCount,
            int          maxPlayers,
            String       variant,
            String       blinds,
            int          startingChips,
            String       status,
            List<String> connectedPlayers
    ) {}

    public record RoomDetail(
            String       roomId,
            String       roomName,
            List<String> playerNames,
            int          startingChips,
            String       blinds,
            String       status,
            boolean      handInProgress
    ) {}

    // ── Endpoints ─────────────────────────────────────────────────────────────

    /**
     * Creates a new room.  The authenticated player is registered as host.
     * They must then connect via WebSocket to actually join the room.
     */
    @POST
    @Path("/create")
    @RolesAllowed({"PLAYER", "ADMIN"})
    public Response create(CreateRoomRequest req) {
        if (req == null || req.config() == null) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("{\"error\":\"config is required\"}")
                    .build();
        }

        String variantKey = (req.variantKey() == null || req.variantKey().isBlank())
                ? "TEXAS_HOLDEM" : req.variantKey().trim().toUpperCase();

        boolean isDealersChoice = "DEALERS_CHOICE".equals(variantKey);

        if (!isDealersChoice && !VariantRegistry.isValid(variantKey)) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("{\"error\":\"Unknown variant: " + variantKey + "\"}")
                    .build();
        }

        int dcTimeout = (req.dealerChoiceTimeoutSeconds() != null && req.dealerChoiceTimeoutSeconds() > 0)
                ? req.dealerChoiceTimeoutSeconds() : 30;

        String hostPlayerId = identity.getAttribute("playerId");

        try {
            String roomId = roomManager.createRoom(req.config(), variantKey,
                    hostPlayerId, req.roomName(), isDealersChoice, dcTimeout);
            GameRoom room = roomManager.getRoom(roomId);
            return Response.ok(new CreateRoomResponse(roomId, room.getRoomName())).build();
        } catch (IllegalArgumentException e) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("{\"error\":\"" + e.getMessage() + "\"}")
                    .build();
        }
    }

    @GET
    @Path("/rooms")
    public List<RoomSummary> listRooms() {
        return roomManager.listRooms().stream()
                .map(this::toSummary)
                .toList();
    }

    @GET
    @Path("/rooms/{roomId}")
    public Response getRoom(@PathParam("roomId") String roomId) {
        try {
            GameRoom room = roomManager.getRoom(roomId);
            return Response.ok(toDetail(room)).build();
        } catch (IllegalArgumentException e) {
            return Response.status(Response.Status.NOT_FOUND)
                    .entity("{\"error\":\"" + e.getMessage() + "\"}")
                    .build();
        }
    }

    /**
     * Admin-only: permanently deletes a room.
     * Refused if players are currently connected — ask them to leave first.
     */
    @DELETE
    @Path("/rooms/{roomId}")
    @RolesAllowed("ADMIN")
    public Response deleteRoom(@PathParam("roomId") String roomId) {
        GameRoom room;
        try {
            room = roomManager.getRoom(roomId);
        } catch (IllegalArgumentException e) {
            return Response.status(Response.Status.NOT_FOUND)
                    .entity("{\"error\":\"Room not found\"}")
                    .build();
        }
        if (room.getConnectedPlayerCount() > 0) {
            return Response.status(Response.Status.CONFLICT)
                    .entity("{\"error\":\"Room has active players — wait until it is empty\"}")
                    .build();
        }
        roomManager.removeRoom(roomId);
        return Response.noContent().build();
    }

    // ── Mappers ───────────────────────────────────────────────────────────────

    private RoomSummary toSummary(GameRoom room) {
        GameConfig cfg    = room.getConfig();
        int connected     = room.getConnectedPlayerCount();
        String status     = connected == 0 ? "EMPTY"
                          : room.isHandInProgress() ? "PLAYING" : "WAITING";
        return new RoomSummary(
                room.getRoomId(),
                room.getRoomName(),
                connected,
                room.getVariant().maxPlayers(),
                room.getVariantKey(),
                cfg.smallBlind() + "/" + cfg.bigBlind(),
                cfg.startingChips(),
                status,
                room.getConnectedPlayerNames()
        );
    }

    private RoomDetail toDetail(GameRoom room) {
        GameConfig cfg = room.getConfig();
        return new RoomDetail(
                room.getRoomId(),
                room.getRoomName(),
                room.getPlayerNames(),
                cfg.startingChips(),
                cfg.smallBlind() + "/" + cfg.bigBlind(),
                room.isHandInProgress() ? "PLAYING" : "WAITING",
                room.isHandInProgress()
        );
    }
}
