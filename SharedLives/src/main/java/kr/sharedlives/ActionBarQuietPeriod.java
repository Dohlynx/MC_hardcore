package kr.sharedlives;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * Tracks per-player action bar quiet periods.
 *
 * <p>ConcurrentHashMap.compute serializes the quiet-period check/send and
 * incoming overlay update for the same player. Different players do not share
 * one global monitor, so a slow send for one player does not block packet
 * handling for every other player.</p>
 */
final class ActionBarQuietPeriod {
    private final ConcurrentMap<UUID, Long> deadlines = new ConcurrentHashMap<>();

    void mark(UUID playerId, long nowNanos, long quietPeriodNanos) {
        deadlines.compute(playerId, (id, previousDeadline) -> {
            if (quietPeriodNanos <= 0L) {
                return null;
            }

            long newDeadline = nowNanos + quietPeriodNanos;
            // Keep the later deadline if packet callbacks arrive out of order.
            if (previousDeadline == null || newDeadline - previousDeadline > 0L) {
                return newDeadline;
            }
            return previousDeadline;
        });
    }

    boolean runIfAllowed(UUID playerId, long nowNanos, Runnable action) {
        boolean[] allowed = {false};
        deadlines.compute(playerId, (id, deadline) -> {
            if (deadline != null && nowNanos - deadline < 0L) {
                return deadline;
            }

            // Keep the action inside compute so a new overlay for this player
            // cannot slip between the check and the outgoing shared action bar.
            action.run();
            allowed[0] = true;
            return null;
        });
        return allowed[0];
    }

    void remove(UUID playerId) {
        deadlines.remove(playerId);
    }

    void clear() {
        deadlines.clear();
    }
}
