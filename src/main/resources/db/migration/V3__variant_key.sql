-- Add variant_key to room_state so rooms restore with the correct game variant.
-- Existing rooms default to Texas Hold'em.

ALTER TABLE room_state
    ADD COLUMN variant_key TEXT NOT NULL DEFAULT 'TEXAS_HOLDEM';
