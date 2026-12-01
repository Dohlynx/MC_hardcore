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

    static boolean isValid(Object x, Object y, Object z, Object yaw, Object pitch) {
        if (!(x instanceof Number xNumber)
                || !(y instanceof Number yNumber)
                || !(z instanceof Number zNumber)
                || !(yaw instanceof Number yawNumber)
                || !(pitch instanceof Number pitchNumber)) {
            return false;
        }

        return isFinite(
                xNumber.doubleValue(),
                yNumber.doubleValue(),
                zNumber.doubleValue(),
                yawNumber.floatValue(),
                pitchNumber.floatValue()
        );
    }
}
