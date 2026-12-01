package kr.sharedlives;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Prevents the main-hand and off-hand interaction events for one player
 * from consuming multiple custom items in the same tick.
 *
 * <p>All methods are intended to be called on the Bukkit server thread.</p>
 */
final class CustomItemUseGate {
    static final class Token {
        private Token() {
        }
    }

    private final Map<UUID, Token> pending = new HashMap<>();

    Token acquire(UUID playerId) {
        Token token = new Token();
        return pending.putIfAbsent(playerId, token) == null ? token : null;
    }

    boolean release(UUID playerId, Token token) {
        return pending.remove(playerId, token);
    }

    void release(UUID playerId) {
        pending.remove(playerId);
    }

    void clear() {
        pending.clear();
    }
}
