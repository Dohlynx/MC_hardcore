package kr.sharedlives;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RevivalAllocatorTest {
    private static final class Ticket {
        private boolean funded;
        private boolean forcedAlive;

        private Ticket(boolean funded) {
            this.funded = funded;
        }
    }

    @Test
    void migratesThePreviousDefaultFromThreeToSix() {
        assertEquals(6, StartingLivesDefaults.resolve(0, true, 3));
        assertEquals(6, StartingLivesDefaults.resolve(1, true, 3));
    }

    @Test
    void preservesCustomStartingLivesDuringMigration() {
        assertEquals(8, StartingLivesDefaults.resolve(0, true, 8));
        assertEquals(4, StartingLivesDefaults.resolve(1, true, 4));
    }

    @Test
    void usesSixWhenStartingLivesIsMissingAndPreservesVersionedValues() {
        assertEquals(6, StartingLivesDefaults.resolve(0, false, 0));
        assertEquals(3, StartingLivesDefaults.resolve(2, true, 3));
        assertEquals(6, StartingLivesDefaults.resolve(2, true, 6));
    }

    @Test
    void createsAndReusesAnEntryForAPlayer() {
        UUID playerId = UUID.randomUUID();
        LinkedHashMap<UUID, Ticket> queue = new LinkedHashMap<>();

        Ticket created = RevivalAllocator.getOrCreate(queue, playerId, () -> new Ticket(false));
        Ticket reused = RevivalAllocator.getOrCreate(queue, playerId, () -> new Ticket(true));

        assertNotNull(created);
        assertSame(created, reused);
        assertEquals(1, queue.size());
        assertFalse(queue.get(playerId).funded);
    }

    @Test
    void allocatesOnlyTheOldestWaiterWhenOneLifeIsAvailable() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        LinkedHashMap<UUID, Ticket> queue = new LinkedHashMap<>();
        queue.put(first, new Ticket(false));
        queue.put(second, new Ticket(false));

        List<UUID> allocated = RevivalAllocator.allocateOldest(
                queue, 1, ticket -> ticket.funded, ticket -> ticket.funded = true
        );

        assertEquals(List.of(first), allocated);
        assertTrue(queue.get(first).funded);
        assertFalse(queue.get(second).funded);
    }

    @Test
    void allocatesMultipleLivesInFifoOrderAndSkipsAlreadyFundedTickets() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        UUID third = UUID.randomUUID();
        LinkedHashMap<UUID, Ticket> queue = new LinkedHashMap<>();
        queue.put(first, new Ticket(true));
        queue.put(second, new Ticket(false));
        queue.put(third, new Ticket(false));

        List<UUID> allocated = RevivalAllocator.allocateOldest(
                queue, 2, ticket -> ticket.funded, ticket -> ticket.funded = true
        );

        assertEquals(List.of(second, third), allocated);
        assertTrue(queue.get(first).funded);
        assertTrue(queue.get(second).funded);
        assertTrue(queue.get(third).funded);
    }

    @Test
    void doesNotSpendLivesOnAlivePlayersReleasedByDisablingAllSpectatorMode() {
        UUID forcedPlayer = UUID.randomUUID();
        UUID deadWaiter = UUID.randomUUID();
        LinkedHashMap<UUID, Ticket> queue = new LinkedHashMap<>();
        Ticket forced = new Ticket(false);
        forced.forcedAlive = true;
        queue.put(forcedPlayer, forced);
        queue.put(deadWaiter, new Ticket(false));

        List<UUID> allocated = RevivalAllocator.allocateOldest(
                queue, 1,
                ticket -> ticket.funded || ticket.forcedAlive,
                ticket -> ticket.funded = true
        );

        assertEquals(List.of(deadWaiter), allocated);
        assertFalse(queue.get(forcedPlayer).funded);
        assertTrue(queue.get(forcedPlayer).forcedAlive);
        assertTrue(queue.get(deadWaiter).funded);
    }

    @Test
    void restoresOnlyUnfundedForcedPlayersWhenAllSpectatorModeIsDisabled() {
        assertTrue(RevivalAllocator.shouldRestoreForcedSpectator(true, false, false));
        assertFalse(RevivalAllocator.shouldRestoreForcedSpectator(true, true, false));
        assertFalse(RevivalAllocator.shouldRestoreForcedSpectator(true, false, true));
        assertFalse(RevivalAllocator.shouldRestoreForcedSpectator(false, false, false));
    }

    @Test
    void doesNotAllocateOrChangeTicketsWhenNoLivesAreAvailable() {
        UUID first = UUID.randomUUID();
        LinkedHashMap<UUID, Ticket> queue = new LinkedHashMap<>();
        queue.put(first, new Ticket(false));

        List<UUID> allocated = RevivalAllocator.allocateOldest(
                queue, 0, ticket -> ticket.funded, ticket -> ticket.funded = true
        );

        assertTrue(allocated.isEmpty());
        assertFalse(queue.get(first).funded);
    }
}
