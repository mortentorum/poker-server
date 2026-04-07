package com.poker.server.model;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.*;
import java.time.Instant;

/**
 * Summary of a single played hand, stored for stats and future replay support.
 * Actions are serialised as a JSON string rather than normalised rows; for a
 * friends-game scale this is simpler and sufficient.
 */
@Entity
@Table(name = "hand_history")
public class HandHistory extends PanacheEntityBase {

    @Id
    public String id;

    @Column(nullable = false)
    public String gameRecordId;

    public int handNumber;

    /** Serialised list of player actions, e.g. {@code [{"player":"x","action":"RAISE","amount":20},...]}. */
    @Column(length = 4000)
    public String actionsJson;

    /** Comma-separated card strings, e.g. {@code "ACE_SPADES,KING_HEARTS,..."}. */
    public String communityCardsJson;

    /** Comma-separated player-account UUIDs of hand winners. */
    public String winnerIds;

    public int potSize;

    @Column(nullable = false)
    public Instant playedAt;
}
