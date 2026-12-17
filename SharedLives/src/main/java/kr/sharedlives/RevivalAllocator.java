package kr.sharedlives;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Assigns available shared-life tickets to pending players in insertion order.
 */
final class RevivalAllocator {
    private RevivalAllocator() {
    }

    static <K, V> V getOrCreate(
            LinkedHashMap<K, V> pending, K key, Supplier<? extends V> factory
    ) {
        return pending.computeIfAbsent(key, ignored -> factory.get());
    }

    static boolean shouldRestoreForcedSpectator(
            boolean forcedAlive, boolean funded, boolean forceAllSpectatorsOnGameOver
    ) {
        return forcedAlive && !funded && !forceAllSpectatorsOnGameOver;
    }

    static boolean shouldResumeAtWorldLoad(
            boolean funded, boolean forcedAlive, boolean forceAllSpectatorsOnGameOver
    ) {
        return funded || shouldRestoreForcedSpectator(
                forcedAlive, funded, forceAllSpectatorsOnGameOver
        );
    }

    static boolean shouldFundCurrentDeath(
            boolean previouslyFunded,
            int livesBeforeDeath,
            int deathCost,
            boolean spentDeathLifeAssignedToOlderWaiter,
            int remainingLives
    ) {
        if (previouslyFunded) {
            return true;
        }
        if (livesBeforeDeath > 0 && deathCost > 0) {
            // The life consumed by this death first belongs to an older FIFO waiter, if one exists.
            return !spentDeathLifeAssignedToOlderWaiter;
        }
        return remainingLives > 0;
    }

    static boolean shouldTriggerGameOver(boolean forceAllSpectatorsOnGameOver, int livesBeforeDeath) {
        return forceAllSpectatorsOnGameOver && livesBeforeDeath <= 0;
    }

    /**
     * Allocates one ticket to the first eligible player without creating a temporary result list.
     */
    static <K, V> K allocateOldestOne(
            LinkedHashMap<K, V> pending,
            Predicate<? super V> isFunded,
            Consumer<? super V> markFunded
    ) {
        for (Map.Entry<K, V> entry : pending.entrySet()) {
            V value = entry.getValue();
            if (isFunded.test(value)) {
                continue;
            }

            markFunded.accept(value);
            return entry.getKey();
        }
        return null;
    }

    static <K, V> List<K> allocateOldest(
            LinkedHashMap<K, V> pending,
            int availableLives,
            Predicate<? super V> isFunded,
            Consumer<? super V> markFunded
    ) {
        if (availableLives <= 0 || pending.isEmpty()) {
            return List.of();
        }

        List<K> fundedKeys = new ArrayList<>(Math.min(availableLives, pending.size()));
        for (Map.Entry<K, V> entry : pending.entrySet()) {
            if (availableLives == 0) {
                break;
            }
            V value = entry.getValue();
            if (isFunded.test(value)) {
                continue;
            }

            markFunded.accept(value);
            fundedKeys.add(entry.getKey());
            availableLives--;
        }

        return List.copyOf(fundedKeys);
    }
}
