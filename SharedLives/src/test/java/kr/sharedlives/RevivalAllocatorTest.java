package kr.sharedlives;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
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
    void allocatesOneTicketToTheOldestUnfundedWaiter() {
        UUID alreadyFunded = UUID.randomUUID();
        UUID oldestUnfunded = UUID.randomUUID();
        UUID nextUnfunded = UUID.randomUUID();
        LinkedHashMap<UUID, Ticket> queue = new LinkedHashMap<>();
        queue.put(alreadyFunded, new Ticket(true));
        queue.put(oldestUnfunded, new Ticket(false));
        queue.put(nextUnfunded, new Ticket(false));

        UUID allocated = RevivalAllocator.allocateOldestOne(
                queue, ticket -> ticket.funded, ticket -> ticket.funded = true
        );

        assertEquals(oldestUnfunded, allocated);
        assertTrue(queue.get(alreadyFunded).funded);
        assertTrue(queue.get(oldestUnfunded).funded);
        assertFalse(queue.get(nextUnfunded).funded);
    }

    @Test
    void singleTicketAllocationReturnsNullWhenNoEligibleWaiterExists() {
        LinkedHashMap<UUID, Ticket> queue = new LinkedHashMap<>();
        UUID fundedPlayer = UUID.randomUUID();
        queue.put(fundedPlayer, new Ticket(true));

        UUID allocated = RevivalAllocator.allocateOldestOne(
                queue, ticket -> ticket.funded, ticket -> ticket.funded = true
        );

        assertNull(allocated);
        assertTrue(queue.get(fundedPlayer).funded);
        LinkedHashMap<UUID, Ticket> emptyQueue = new LinkedHashMap<>();
        assertNull(RevivalAllocator.allocateOldestOne(
                emptyQueue, ticket -> ticket.funded, ticket -> ticket.funded = true
        ));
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
    void lastLifeSpentByDeathFundsTheCurrentPlayerWhenNoOlderWaiterExists() {
        assertTrue(RevivalAllocator.shouldFundCurrentDeath(
                false, 1, 1, false, 0
        ));
    }

    @Test
    void lastLifeSpentByDeathGoesToAnOlderFifoWaiterBeforeTheCurrentPlayer() {
        assertFalse(RevivalAllocator.shouldFundCurrentDeath(
                false, 1, 1, true, 0
        ));
        assertTrue(RevivalAllocator.shouldFundCurrentDeath(
                false, 2, 1, false, 1
        ));
    }

    @Test
    void spentFinalLifeFundsTheOldestWaiterBeforeTheNewDeath() {
        UUID olderWaiter = UUID.randomUUID();
        LinkedHashMap<UUID, Ticket> queue = new LinkedHashMap<>();
        queue.put(olderWaiter, new Ticket(false));

        UUID funded = RevivalAllocator.allocateOldestOne(
                queue, ticket -> ticket.funded, ticket -> ticket.funded = true
        );

        assertEquals(olderWaiter, funded);
        assertTrue(queue.get(olderWaiter).funded);
        assertFalse(RevivalAllocator.shouldFundCurrentDeath(
                false, 1, 1, true, 0
        ));
    }

    @Test
    void previouslyFundedPlayerKeepsTheirRevivalTicket() {
        assertTrue(RevivalAllocator.shouldFundCurrentDeath(
                true, 0, 1, false, 0
        ));
    }

    @Test
    void gameOverRequiresAnAdditionalDeathAtZeroLivesInAllSpectatorMode() {
        assertTrue(RevivalAllocator.shouldTriggerGameOver(true, 0));
        assertTrue(RevivalAllocator.shouldTriggerGameOver(true, -1));
        assertFalse(RevivalAllocator.shouldTriggerGameOver(true, 1));
        assertFalse(RevivalAllocator.shouldTriggerGameOver(false, 0));
        assertFalse(RevivalAllocator.shouldTriggerGameOver(false, 1));
    }

    @Test
    void changingTheLifeBalanceToZeroDoesNotItselfTriggerGameOver() {
        // Game-over triggering is evaluated against the balance before a death, not a command's new balance.
        assertFalse(RevivalAllocator.shouldTriggerGameOver(true, 1));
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
