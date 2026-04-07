package com.poker.server.model;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.*;
import java.time.Instant;

/**
 * A registered player account.  The {@code id} is a UUID string generated
 * in Java (not the database) for SQLite / PostgreSQL portability.
 *
 * <p>The physical naming strategy in {@code application.properties} converts
 * camelCase field names to snake_case column names automatically, so
 * {@code displayName} → {@code display_name}, etc.
 */
@Entity
@Table(name = "player_account")
public class PlayerAccount extends PanacheEntityBase {

    @Id
    public String id;

    @Column(unique = true, nullable = false)
    public String username;

    @Column(nullable = false)
    public String displayName;

    @Column(nullable = false)
    public String passwordHash;

    /** {@code "ADMIN"} or {@code "PLAYER"}. */
    @Column(nullable = false)
    public String role;

    @Column(nullable = false)
    public Instant createdAt;

    public Instant lastLoginAt;
}
