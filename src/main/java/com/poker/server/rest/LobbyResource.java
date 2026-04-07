package com.poker.server.rest;

import com.poker.engine.game.GameConfig;
import com.poker.server.room.GameRoom;
import com.poker.server.room.RoomManager;
import io.quarkus.security.Authenticated;
import io.quarkus.security.identity.SecurityIdentity;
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
public class LobbyResource {

    @Inject RoomManager     roomManager;
    @Inject SecurityIdentity identity;

    // ── Request / response records ────────────────────────────────────────────

    /**
     * POST /api/lobby/create — request body.
     * {@code hostName} is no longer required; the authenticated display-name is used.
     */
    public record CreateRoomRequest(GameConfig config, String roomName) {}

    public record CreateRoomResponse(String roomId, String roomName) {}

    public record RoomSummary(
            String roomId,
            String roomName,
            int    playerCount,
            int    maxPlayers,
            String variant,
            String blinds,
            String status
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
    public Response create(CreateRoomRequest req) {
        if (req == null || req.config() == null) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("{\"error\":\"config is required\"}")
                    .build();
        }

        String hostPlayerId = identity.getAttribute("playerId");

        try {
            String roomId = roomManager.createRoom(req.config(), hostPlayerId, req.roomName());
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

    // ── Mappers ───────────────────────────────────────────────────────────────

    private RoomSummary toSummary(GameRoom room) {
        GameConfig cfg = room.getConfig();
        return new RoomSummary(
                room.getRoomId(),
                room.getRoomName(),
                room.getPlayerCount(),
                8,
                "TEXAS_HOLDEM",
                cfg.smallBlind() + "/" + cfg.bigBlind(),
                room.isHandInProgress() ? "PLAYING" : "WAITING"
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
