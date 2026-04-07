package com.poker.server.model;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.*;

/**
 * Persisted chip state for one player within a room.
 *
 * <p>Rows exist only while a player is actively participating in the room's
 * current session.  They are deleted when the room resets (last player leaves)
 * so that the next group starts fresh.  This allows chip counts to be restored
 * after a mid-session backend restart.
 */
@Entity
@Table(name = "room_player_state",
        uniqueConstraints = @UniqueConstraint(columnNames = {"room_id", "player_id"}))
public class RoomPlayerState extends PanacheEntityBase {

    @Id
    public String id;

    @Column(name = "room_id", nullable = false)
    public String roomId;

    @Column(name = "player_id", nullable = false)
    public String playerId;

    @Column(name = "player_name", nullable = false)
    public String playerName;

    /** Current chip count (updated after each hand and each rebuy). */
    public int chips;

    /** Total chips ever bought in: initial stack + all rebuy amounts. */
    public int totalBuyins;

    /** 0-based join order — used to restore seats in the correct order. */
    public int seatOrder;
}
