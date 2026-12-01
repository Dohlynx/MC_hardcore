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
    void resumesFundedRevivalAndUnfundedForcedSpectatorRestoreWhenWorldLoads() {
        assertTrue(RevivalAllocator.shouldResumeAtWorldLoad(true, false, true));
        assertTrue(RevivalAllocator.shouldResumeAtWorldLoad(true, true, false));
        assertTrue(RevivalAllocator.shouldResumeAtWorldLoad(false, true, false));
        assertFalse(RevivalAllocator.shouldResumeAtWorldLoad(false, true, true));
        assertFalse(RevivalAllocator.shouldResumeAtWorldLoad(false, false, false));
    }

    @Test
    void detectsGameOverAfterReservedRevivalTicketsConsumeTheLastLife() {
        UUID waiter = UUID.randomUUID();
        LinkedHashMap<UUID, Ticket> queue = new LinkedHashMap<>();
        queue.put(waiter, new Ticket(false));

        int remainingLives = 1;
        List<UUID> funded = RevivalAllocator.allocateOldest(
                queue, remainingLives, ticket -> ticket.funded, ticket -> ticket.funded = true
        );
        remainingLives -= funded.size();

        assertEquals(List.of(waiter), funded);
        assertEquals(0, remainingLives);
        assertTrue(RevivalAllocator.shouldAnnounceGameOver(2, remainingLives));
        assertTrue(RevivalAllocator.shouldAnnounceGameOver(1, 0));
        assertFalse(RevivalAllocator.shouldAnnounceGameOver(2, 1));
        assertFalse(RevivalAllocator.shouldAnnounceGameOver(0, 0));
        assertFalse(RevivalAllocator.shouldAnnounceGameOver(0, 5));
    }

    @Test
    void detectsGameOverWhenJoinProcessingAllocatesTheFinalLife() {
        UUID joinedWaiter = UUID.randomUUID();
        LinkedHashMap<UUID, Ticket> queue = new LinkedHashMap<>();
        queue.put(joinedWaiter, new Ticket(false));

        int previousLives = 1;
        int remainingLives = 1;
        List<UUID> funded = RevivalAllocator.allocateOldest(
                queue, remainingLives, ticket -> ticket.funded, ticket -> ticket.funded = true
        );
        remainingLives -= funded.size();

        assertEquals(List.of(joinedWaiter), funded);
        assertEquals(0, remainingLives);
        assertTrue(RevivalAllocator.shouldAnnounceGameOver(previousLives, remainingLives));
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
