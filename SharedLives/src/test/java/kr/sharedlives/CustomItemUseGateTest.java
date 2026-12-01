package kr.sharedlives;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CustomItemUseGateTest {
    @Test
    void blocksASecondHandUntilTheFirstUseIsReleased() {
        CustomItemUseGate gate = new CustomItemUseGate();
        UUID playerId = UUID.randomUUID();

        CustomItemUseGate.Token first = gate.acquire(playerId);

        assertNotNull(first);
        assertNull(gate.acquire(playerId));
        assertTrue(gate.release(playerId, first));
        assertNotNull(gate.acquire(playerId));
    }

    @Test
    void staleScheduledReleaseCannotClearANewerUseAfterQuitAndRejoin() {
        CustomItemUseGate gate = new CustomItemUseGate();
        UUID playerId = UUID.randomUUID();

        CustomItemUseGate.Token previousSession = gate.acquire(playerId);
        assertNotNull(previousSession);

        // Quit removes the old session's pending use.
        gate.release(playerId);

        // A fast rejoin and interaction creates a different token.
        CustomItemUseGate.Token currentSession = gate.acquire(playerId);
        assertNotNull(currentSession);

        // The old one-tick callback must not clear the new session's guard.
        assertFalse(gate.release(playerId, previousSession));
        assertNull(gate.acquire(playerId));

        assertTrue(gate.release(playerId, currentSession));
        assertNotNull(gate.acquire(playerId));
    }

    @Test
    void clearRemovesEveryPendingPlayer() {
        CustomItemUseGate gate = new CustomItemUseGate();
        UUID firstPlayer = UUID.randomUUID();
        UUID secondPlayer = UUID.randomUUID();

        assertNotNull(gate.acquire(firstPlayer));
        assertNotNull(gate.acquire(secondPlayer));

        gate.clear();

        assertNotNull(gate.acquire(firstPlayer));
        assertNotNull(gate.acquire(secondPlayer));
    }
}
