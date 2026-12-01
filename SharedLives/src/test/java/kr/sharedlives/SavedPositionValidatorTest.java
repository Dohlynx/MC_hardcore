package kr.sharedlives;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SavedPositionValidatorTest {
    @Test
    void acceptsFiniteCoordinatesAndAngles() {
        assertTrue(SavedPositionValidator.isFinite(0.0, 64.0, -128.5, 90.0f, -15.0f));
    }

    @Test
    void rejectsNonFiniteCoordinates() {
        assertFalse(SavedPositionValidator.isFinite(Double.NaN, 64.0, 0.0, 0.0f, 0.0f));
        assertFalse(SavedPositionValidator.isFinite(0.0, Double.POSITIVE_INFINITY, 0.0, 0.0f, 0.0f));
        assertFalse(SavedPositionValidator.isFinite(0.0, 0.0, Double.NEGATIVE_INFINITY, 0.0f, 0.0f));
    }

    @Test
    void rejectsNonFiniteAngles() {
        assertFalse(SavedPositionValidator.isFinite(0.0, 64.0, 0.0, Float.NaN, 0.0f));
        assertFalse(SavedPositionValidator.isFinite(0.0, 64.0, 0.0, 0.0f, Float.POSITIVE_INFINITY));
    }
}
