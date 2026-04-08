package com.poker.server.model;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.*;
import java.time.Instant;

/**
 * Persistent definition of a game room.
 *
 * <p>Rooms survive backend restarts — this row is written when a room is
 * created and deleted only when an admin explicitly removes the room.
 * Player chip state is tracked in {@link RoomPlayerState}.
 */
@Entity
@Table(name = "room_state")
public class RoomState extends PanacheEntityBase {

    @Id
    public String roomId;

    @Column(nullable = false)
    public String roomName;

    @Column(nullable = false)
    public String hostPlayerId;

    public int startingChips;
    public int smallBlind;
    public int bigBlind;
    public int actionTimeoutSeconds;

    /** Variant key (e.g. "TEXAS_HOLDEM", "OMAHA_HILO"). */
    @Column(nullable = false)
    public String variantKey = "TEXAS_HOLDEM";

    /** Player ID of the dealer from the last completed hand; null if no hand has been played. */
    public String lastDealerPlayerId;

    @Column(nullable = false)
    public Instant createdAt;

    @Column(nullable = false)
    public Instant updatedAt;
}
