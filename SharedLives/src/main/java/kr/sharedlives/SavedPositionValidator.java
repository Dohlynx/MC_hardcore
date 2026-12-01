package kr.sharedlives;

/**
 * Validates persisted player coordinates before they are used for teleportation.
 */
final class SavedPositionValidator {
    private SavedPositionValidator() {
    }

    static boolean isFinite(double x, double y, double z, float yaw, float pitch) {
        return Double.isFinite(x)
                && Double.isFinite(y)
                && Double.isFinite(z)
                && Float.isFinite(yaw)
                && Float.isFinite(pitch);
    }
}
