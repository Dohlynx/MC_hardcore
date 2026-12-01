package kr.sharedlives;

/**
 * Shared marker validation for items created by this plugin.
 *
 * <p>The marker is stored on the ItemStack, not on a player. Moving the item
 * between inventories therefore does not change its identity.</p>
 */
final class CustomItemMarker {
    private static final byte ACTIVE = 1;

    private CustomItemMarker() {
    }

    static boolean isMarked(Byte marker) {
        return marker != null && marker.byteValue() == ACTIVE;
    }
}
