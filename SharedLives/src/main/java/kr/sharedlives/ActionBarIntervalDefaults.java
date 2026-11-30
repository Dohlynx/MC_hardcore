package kr.sharedlives;

/**
 * Keeps the action-bar refresh interval conservative by default.
 */
final class ActionBarIntervalDefaults {
    static final int CONFIG_VERSION = 2;
    static final long DEFAULT_INTERVAL_TICKS = 20L;
    private static final long PREVIOUS_DEFAULT_INTERVAL_TICKS = 2L;

    private ActionBarIntervalDefaults() {
    }

    static long resolve(int configVersion, boolean hasConfiguredValue, long configuredValue) {
        if (!hasConfiguredValue) {
            return DEFAULT_INTERVAL_TICKS;
        }
        if (configVersion < CONFIG_VERSION && configuredValue == PREVIOUS_DEFAULT_INTERVAL_TICKS) {
            return DEFAULT_INTERVAL_TICKS;
        }
        return Math.max(1L, configuredValue);
    }
}
