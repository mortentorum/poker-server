package com.poker.server.room;

import com.poker.engine.game.Player;

import java.util.List;
import java.util.Set;

/**
 * Pure helpers for computing dealer rotation in a {@link GameRoom}.
 *
 * <p>Kept as static methods with no room-state dependencies so the rotation
 * rules can be unit-tested in isolation.
 */
final class DealerRotation {

    private DealerRotation() {}

    /**
     * Returns the ID of the player who should hold the dealer button for the
     * next hand, or {@code null} if fewer than one player is eligible.
     *
     * <p>Rules:
     * <ul>
     *   <li>Eligible = has {@code > 0} chips AND is currently connected.</li>
     *   <li>If there was no previous dealer, returns the first eligible player in seat order.</li>
     *   <li>If the previous dealer is still eligible, returns the next eligible player
     *       clockwise (seat order) from them.</li>
     *   <li>If the previous dealer is no longer eligible, picks up the rotation
     *       from their original seat: returns the first eligible player at or
     *       after their seat index, wrapping around.</li>
     * </ul>
     *
     * @param allPlayers    every player ever seated in the room, in seat order
     * @param connectedIds  IDs of currently-connected player connections
     * @param lastDealerId  ID of the previous dealer, or {@code null} for the first hand
     * @return the next dealer's player ID, or {@code null} if no one is eligible
     */
    static String computeNextDealerPlayerId(List<Player> allPlayers,
                                            Set<String> connectedIds,
                                            String lastDealerId) {
        List<Player> eligible = allPlayers.stream()
                .filter(p -> p.getChips() > 0 && connectedIds.contains(p.getId()))
                .toList();
        if (eligible.isEmpty()) return null;
        if (lastDealerId == null) return eligible.get(0).getId();

        // Fast path — last dealer is still eligible: return the next eligible player.
        for (int i = 0; i < eligible.size(); i++) {
            if (eligible.get(i).getId().equals(lastDealerId)) {
                return eligible.get((i + 1) % eligible.size()).getId();
            }
        }

        // Last dealer is no longer eligible (busted or disconnected).
        // Resume rotation from their original seat index in the master seat list.
        int lastDealerSeat = -1;
        for (int i = 0; i < allPlayers.size(); i++) {
            if (allPlayers.get(i).getId().equals(lastDealerId)) {
                lastDealerSeat = i;
                break;
            }
        }
        if (lastDealerSeat < 0) {
            // Last dealer isn't even in the seat list — fall back to first eligible.
            return eligible.get(0).getId();
        }
        int n = allPlayers.size();
        for (int step = 1; step <= n; step++) {
            Player p = allPlayers.get((lastDealerSeat + step) % n);
            if (p.getChips() > 0 && connectedIds.contains(p.getId())) {
                return p.getId();
            }
        }
        // Unreachable — eligible was non-empty, so at least one step must match.
        return eligible.get(0).getId();
    }
}
