package kr.sharedlives;

/**
 * Resolves the configured starting-life count while migrating the original default.
 */
final class StartingLivesDefaults {
    static final int CONFIG_VERSION = 2;
    static final int DEFAULT_LIVES = 6;
    private static final int PREVIOUS_DEFAULT_LIVES = 3;

    private StartingLivesDefaults() {
    }

    static int resolve(int configVersion, boolean hasConfiguredValue, int configuredValue) {
        if (!hasConfiguredValue) {
            return DEFAULT_LIVES;
        }
        if (configVersion < CONFIG_VERSION && configuredValue == PREVIOUS_DEFAULT_LIVES) {
            return DEFAULT_LIVES;
        }
        return Math.max(0, configuredValue);
    }
}
