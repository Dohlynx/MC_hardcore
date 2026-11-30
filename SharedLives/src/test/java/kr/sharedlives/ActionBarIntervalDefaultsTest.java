package kr.sharedlives;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ActionBarIntervalDefaultsTest {
    @Test
    void usesOneSecondForNewInstallations() {
        assertEquals(20L, ActionBarIntervalDefaults.resolve(0, false, 0L));
    }

    @Test
    void migratesThePreviousTwoTickDefaultToTwentyTicks() {
        assertEquals(20L, ActionBarIntervalDefaults.resolve(0, true, 2L));
        assertEquals(20L, ActionBarIntervalDefaults.resolve(1, true, 2L));
    }

    @Test
    void preservesCustomIntervalsAndAlreadyVersionedValues() {
        assertEquals(5L, ActionBarIntervalDefaults.resolve(0, true, 5L));
        assertEquals(10L, ActionBarIntervalDefaults.resolve(1, true, 10L));
        assertEquals(2L, ActionBarIntervalDefaults.resolve(2, true, 2L));
    }

    @Test
    void clampsInvalidIntervalsToAtLeastOneTick() {
        assertEquals(1L, ActionBarIntervalDefaults.resolve(2, true, 0L));
        assertEquals(1L, ActionBarIntervalDefaults.resolve(2, true, -5L));
    }
}
