package kr.sharedlives;

import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ActionBarQuietPeriodTest {
    private static final long FIVE_SECONDS = TimeUnit.SECONDS.toNanos(5);

    @Test
    void blocksSharedActionBarUntilFiveSecondsAfterLastOverlay() {
        ActionBarQuietPeriod quietPeriod = new ActionBarQuietPeriod();
        UUID playerId = UUID.randomUUID();
        AtomicBoolean sent = new AtomicBoolean();

        quietPeriod.mark(playerId, 1_000L, FIVE_SECONDS);

        assertFalse(quietPeriod.runIfAllowed(playerId, 1_000L + FIVE_SECONDS - 1L,
                () -> sent.set(true)));
        assertFalse(sent.get());

        assertTrue(quietPeriod.runIfAllowed(playerId, 1_000L + FIVE_SECONDS,
                () -> sent.set(true)));
        assertTrue(sent.get());
    }

    @Test
    void overlayForOnePlayerDoesNotSuppressAnotherPlayersSharedActionBar() {
        ActionBarQuietPeriod quietPeriod = new ActionBarQuietPeriod();
        UUID sleepingPlayer = UUID.randomUUID();
        UUID observingPlayer = UUID.randomUUID();

        quietPeriod.mark(sleepingPlayer, 1_000L, FIVE_SECONDS);

        assertFalse(quietPeriod.runIfAllowed(sleepingPlayer, 1_001L, () -> {
        }));
        assertTrue(quietPeriod.runIfAllowed(observingPlayer, 1_001L, () -> {
        }));
    }

    @Test
    void restartsTheFiveSecondWindowForEveryNewOverlay() {
        ActionBarQuietPeriod quietPeriod = new ActionBarQuietPeriod();
        UUID playerId = UUID.randomUUID();

        quietPeriod.mark(playerId, 0L, FIVE_SECONDS);
        quietPeriod.mark(playerId, TimeUnit.SECONDS.toNanos(3), FIVE_SECONDS);

        assertFalse(quietPeriod.runIfAllowed(playerId, TimeUnit.SECONDS.toNanos(6), () -> {
        }));
        assertTrue(quietPeriod.runIfAllowed(playerId, TimeUnit.SECONDS.toNanos(8), () -> {
        }));
    }

    @Test
    void outOfOrderOlderPacketCannotShortenTheLatestQuietWindow() {
        ActionBarQuietPeriod quietPeriod = new ActionBarQuietPeriod();
        UUID playerId = UUID.randomUUID();

        quietPeriod.mark(playerId, TimeUnit.SECONDS.toNanos(10), FIVE_SECONDS);
        quietPeriod.mark(playerId, 0L, FIVE_SECONDS);

        assertFalse(quietPeriod.runIfAllowed(playerId, TimeUnit.SECONDS.toNanos(14), () -> {
        }));
        assertTrue(quietPeriod.runIfAllowed(playerId, TimeUnit.SECONDS.toNanos(15), () -> {
        }));
    }

    @Test
    void zeroDurationAndRemovalAllowImmediateSending() {
        ActionBarQuietPeriod quietPeriod = new ActionBarQuietPeriod();
        UUID playerId = UUID.randomUUID();

        quietPeriod.mark(playerId, 0L, FIVE_SECONDS);
        quietPeriod.mark(playerId, 1L, 0L);
        assertTrue(quietPeriod.runIfAllowed(playerId, 2L, () -> {
        }));

        quietPeriod.mark(playerId, 3L, FIVE_SECONDS);
        quietPeriod.remove(playerId);
        assertTrue(quietPeriod.runIfAllowed(playerId, 4L, () -> {
        }));
    }

    @Test
    void packetOverlayCannotSlipBetweenQuietCheckAndSharedSend() throws Exception {
        ActionBarQuietPeriod quietPeriod = new ActionBarQuietPeriod();
        UUID playerId = UUID.randomUUID();
        CountDownLatch sendStarted = new CountDownLatch(1);
        CountDownLatch releaseSend = new CountDownLatch(1);
        CountDownLatch markStarted = new CountDownLatch(1);
        CountDownLatch markFinished = new CountDownLatch(1);

        Thread sender = new Thread(() -> quietPeriod.runIfAllowed(playerId, 0L, () -> {
            sendStarted.countDown();
            try {
                if (!releaseSend.await(2, TimeUnit.SECONDS)) {
                    throw new AssertionError("Timed out waiting to release the shared send");
                }
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new AssertionError(exception);
            }
        }));
        sender.start();
        assertTrue(sendStarted.await(1, TimeUnit.SECONDS));

        Thread packetListener = new Thread(() -> {
            markStarted.countDown();
            quietPeriod.mark(playerId, 1L, FIVE_SECONDS);
            markFinished.countDown();
        });
        packetListener.start();
        assertTrue(markStarted.await(1, TimeUnit.SECONDS));
        assertFalse(markFinished.await(50, TimeUnit.MILLISECONDS));

        releaseSend.countDown();
        sender.join(1_000L);
        packetListener.join(1_000L);

        assertFalse(sender.isAlive());
        assertFalse(packetListener.isAlive());
        assertTrue(markFinished.getCount() == 0L);
        assertFalse(quietPeriod.runIfAllowed(playerId, FIVE_SECONDS, () -> {
        }));
    }

    @Test
    void onePlayersSendDoesNotBlockAnotherPlayersOverlay() throws Exception {
        ActionBarQuietPeriod quietPeriod = new ActionBarQuietPeriod();
        // These UUIDs have distinct initial ConcurrentHashMap buckets.
        UUID sendingPlayer = new UUID(0L, 0L);
        UUID otherPlayer = new UUID(0L, 1L);
        CountDownLatch sendStarted = new CountDownLatch(1);
        CountDownLatch releaseSend = new CountDownLatch(1);
        CountDownLatch markFinished = new CountDownLatch(1);

        Thread sender = new Thread(() -> quietPeriod.runIfAllowed(sendingPlayer, 0L, () -> {
            sendStarted.countDown();
            try {
                if (!releaseSend.await(2, TimeUnit.SECONDS)) {
                    throw new AssertionError("Timed out waiting to release the shared send");
                }
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new AssertionError(exception);
            }
        }));
        sender.start();
        assertTrue(sendStarted.await(1, TimeUnit.SECONDS));

        Thread packetListener = new Thread(() -> {
            quietPeriod.mark(otherPlayer, 1L, FIVE_SECONDS);
            markFinished.countDown();
        });
        packetListener.start();

        boolean otherPlayerWasNotBlocked;
        try {
            otherPlayerWasNotBlocked = markFinished.await(1, TimeUnit.SECONDS);
        } finally {
            releaseSend.countDown();
        }

        sender.join(1_000L);
        packetListener.join(1_000L);
        assertTrue(otherPlayerWasNotBlocked);
        assertFalse(sender.isAlive());
        assertFalse(packetListener.isAlive());
        assertFalse(quietPeriod.runIfAllowed(otherPlayer, FIVE_SECONDS - 1L, () -> {
        }));
    }
}
