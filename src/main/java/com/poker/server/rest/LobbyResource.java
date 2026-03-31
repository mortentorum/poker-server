package com.poker.server.rest;

import com.poker.engine.game.GameConfig;
import com.poker.server.room.GameRoom;
import com.poker.server.room.RoomManager;
import jakarta.inject.Inject;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.List;

/**
 * REST endpoints for lobby operations — creating and discovering games.
 *
 * <pre>
 * POST /api/lobby/create         — create a new room
 * GET  /api/lobby/rooms          — list all rooms
 * GET  /api/lobby/rooms/{roomId} — details for one room
 * </pre>
 */
@Path("/api/lobby")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class LobbyResource {

    @Inject
    RoomManager roomManager;

    // ── Request / response records ────────────────────────────────────────────

    /** POST /api/lobby/create — request body */
    public record CreateRoomRequest(String hostName, GameConfig config, String roomName) {}

    /** POST /api/lobby/create — response body */
    public record CreateRoomResponse(String roomId, String roomName) {}

    /** GET /api/lobby/rooms — one entry per room */
    public record RoomSummary(
            String roomId,
            String roomName,
            int playerCount,
            int maxPlayers,
            String variant,
            String blinds,
            String status
    ) {}

    /** GET /api/lobby/rooms/{roomId} — detailed view */
    public record RoomDetail(
            String roomId,
            String roomName,
            List<String> playerNames,
            int startingChips,
            String blinds,
            String status,
            boolean handInProgress
    ) {}

    // ── Endpoints ─────────────────────────────────────────────────────────────

    /**
     * Creates a new room.  The host must then connect via WebSocket to actually
     * join; this endpoint only reserves the room and returns its ID.
     */
    @POST
    @Path("/create")
    public Response create(CreateRoomRequest req) {
        if (req == null || req.hostName() == null || req.hostName().isBlank()) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("{\"error\":\"hostName is required\"}")
                    .build();
        }
        if (req.config() == null) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("{\"error\":\"config is required\"}")
                    .build();
        }

        try {
            String roomId = roomManager.createRoom(req.config(), req.hostName(), req.roomName());
            GameRoom room = roomManager.getRoom(roomId);
            return Response.ok(new CreateRoomResponse(roomId, room.getRoomName())).build();
        } catch (IllegalArgumentException e) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("{\"error\":\"" + e.getMessage() + "\"}")
                    .build();
        }
    }

    /** Lists all active rooms. */
    @GET
    @Path("/rooms")
    public List<RoomSummary> listRooms() {
        return roomManager.listRooms().stream()
                .map(this::toSummary)
                .toList();
    }

    /** Returns details for a single room. */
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
