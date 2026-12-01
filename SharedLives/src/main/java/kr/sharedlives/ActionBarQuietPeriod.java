package kr.sharedlives;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Tracks per-player action bar quiet periods.
 *
 * <p>All methods are synchronized. In particular, the outgoing shared action-bar
 * send is executed under the same lock used to record incoming vanilla overlays.
 * This prevents a packet-listener thread from recording a new quiet period
 * between the scheduler's check and its send.</p>
 */
final class ActionBarQuietPeriod {
    private final Map<UUID, Long> deadlines = new HashMap<>();

    synchronized void mark(UUID playerId, long nowNanos, long quietPeriodNanos) {
        if (quietPeriodNanos <= 0L) {
            deadlines.remove(playerId);
            return;
        }
        long newDeadline = nowNanos + quietPeriodNanos;
        Long previousDeadline = deadlines.get(playerId);
        // Packet callbacks are serialized per connection in normal operation, but keep the
        // later deadline as a safeguard against callbacks arriving out of order.
        if (previousDeadline == null || newDeadline - previousDeadline > 0L) {
            deadlines.put(playerId, newDeadline);
        }
    }

    synchronized boolean runIfAllowed(UUID playerId, long nowNanos, Runnable action) {
        Long deadline = deadlines.get(playerId);
        if (deadline != null) {
            // Subtraction remains correct if System.nanoTime() wraps around.
            if (nowNanos - deadline < 0L) {
                return false;
            }
            deadlines.remove(playerId);
        }

        action.run();
        return true;
    }

    synchronized void remove(UUID playerId) {
        deadlines.remove(playerId);
    }

    synchronized void clear() {
        deadlines.clear();
    }
}
