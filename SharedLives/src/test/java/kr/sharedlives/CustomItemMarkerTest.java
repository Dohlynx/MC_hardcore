package kr.sharedlives;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CustomItemMarkerTest {
    @Test
    void acceptsThePluginMarker() {
        assertTrue(CustomItemMarker.isMarked((byte) 1));
    }

    @Test
    void rejectsMissingOrUnexpectedMarkers() {
        assertFalse(CustomItemMarker.isMarked(null));
        assertFalse(CustomItemMarker.isMarked((byte) 0));
        assertFalse(CustomItemMarker.isMarked((byte) 2));
        assertFalse(CustomItemMarker.isMarked((byte) -1));
    }
}
