package com.poker.server.model;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.*;

/**
 * Per-player result for one completed game session.
 * Written once when the room empties (write-behind).
 */
@Entity
@Table(name = "player_game_result")
public class PlayerGameResult extends PanacheEntityBase {

    @Id
    public String id;

    @Column(nullable = false)
    public String gameRecordId;

    @Column(nullable = false)
    public String playerId;

    /** Chip count at the moment the room emptied. */
    public int finalChips;

    /**
     * {@code finalChips − totalBuyins}: positive means net win, negative
     * means net loss over the entire session (including rebuys).
     */
    public int chipDelta;

    public int handsPlayed;
    public int handsWon;
}
