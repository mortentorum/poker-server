package com.poker.server.model;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.*;
import java.time.Instant;

/**
 * Persisted record for one game-room session.
 * Created when a room is opened; updated to COMPLETED when it empties.
 */
@Entity
@Table(name = "game_record")
public class GameRecord extends PanacheEntityBase {

    @Id
    public String id;

    /** The short room code shown to players (e.g. {@code "AB3X7Q"}). */
    public String roomId;

    /** e.g. {@code "TEXAS_HOLDEM"}. */
    @Column(nullable = false)
    public String variantType;

    public int startingChips;
    public int smallBlind;
    public int bigBlind;

    /** {@code "ACTIVE"} or {@code "COMPLETED"}. */
    @Column(nullable = false)
    public String status;

    @Column(nullable = false)
    public Instant createdAt;

    public Instant completedAt;
}
