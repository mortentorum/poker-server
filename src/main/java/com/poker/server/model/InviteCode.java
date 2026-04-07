package com.poker.server.model;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.*;
import java.time.Instant;

/**
 * A single-use invite code that an admin generates and shares with a friend
 * so they can self-register an account.
 */
@Entity
@Table(name = "invite_code")
public class InviteCode extends PanacheEntityBase {

    @Id
    public String id;

    /** 8-char human-friendly alphanumeric code (no ambiguous chars). */
    @Column(unique = true, nullable = false)
    public String code;

    @Column(nullable = false)
    public boolean used;

    /** FK → player_account.id; null until the code is redeemed. */
    public String usedByPlayerId;

    /** FK → player_account.id of the admin who generated this code. */
    @Column(nullable = false)
    public String createdByPlayerId;

    @Column(nullable = false)
    public Instant createdAt;

    public Instant usedAt;
}
