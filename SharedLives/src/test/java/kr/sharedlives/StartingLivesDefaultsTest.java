package kr.sharedlives;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StartingLivesDefaultsTest {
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
}
