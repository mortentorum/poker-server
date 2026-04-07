package com.poker.server.model;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.time.Instant;

/**
 * Stores {@link Instant} values as ISO-8601 TEXT strings so they work
 * in both SQLite (no native timestamp type) and PostgreSQL (TEXT columns
 * from the Flyway migration).
 *
 * <p>{@code autoApply = true} means every {@code Instant} field on every
 * entity is handled here automatically — no per-field annotation needed.
 */
@Converter(autoApply = true)
public class InstantConverter implements AttributeConverter<Instant, String> {

    @Override
    public String convertToDatabaseColumn(Instant instant) {
        return instant != null ? instant.toString() : null;
    }

    @Override
    public Instant convertToEntityAttribute(String value) {
        return value != null ? Instant.parse(value) : null;
    }
}
