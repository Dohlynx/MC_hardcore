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
    void acceptsNumericConfigurationValues() {
        assertTrue(SavedPositionValidator.isValid(0, 64L, -128.5, 90.0, -15.0f));
    }

    @Test
    void rejectsMissingOrNonNumericConfigurationValues() {
        assertFalse(SavedPositionValidator.isValid(null, 64, 0, 0, 0));
        assertFalse(SavedPositionValidator.isValid("0", 64, 0, 0, 0));
        assertFalse(SavedPositionValidator.isValid(0, "64", 0, 0, 0));
        assertFalse(SavedPositionValidator.isValid(0, 64, false, 0, 0));
        assertFalse(SavedPositionValidator.isValid(0, 64, 0, "90", 0));
    }

    @Test
    void rejectsNonFiniteCoordinates() {
        assertFalse(SavedPositionValidator.isFinite(Double.NaN, 64.0, 0.0, 0.0f, 0.0f));
        assertFalse(SavedPositionValidator.isFinite(0.0, Double.POSITIVE_INFINITY, 0.0, 0.0f, 0.0f));
        assertFalse(SavedPositionValidator.isFinite(0.0, 0.0, Double.NEGATIVE_INFINITY, 0.0f, 0.0f));
        assertFalse(SavedPositionValidator.isValid(Double.NaN, 64, 0, 0, 0));
    }

    @Test
    void rejectsNonFiniteOrOverflowingAngles() {
        assertFalse(SavedPositionValidator.isFinite(0.0, 64.0, 0.0, Float.NaN, 0.0f));
        assertFalse(SavedPositionValidator.isFinite(0.0, 64.0, 0.0, 0.0f, Float.POSITIVE_INFINITY));
        assertFalse(SavedPositionValidator.isValid(0, 64, 0, Double.MAX_VALUE, 0));
    }
}
