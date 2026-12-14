package net.kccricket.kcmclib.update;

/**
 * How a plugin's {@link ModrinthUpdateChecker} should behave: check once on startup only, check on
 * startup and then repeatedly on a schedule, or not at all. Distinct from a plain enabled/disabled
 * boolean because "check once, never again" is a real, useful third state for a server that
 * restarts rarely and would rather not poll Modrinth continuously.
 */
public enum UpdateCheckMode {
    /** Check on startup/reload, then keep checking on the configured recurring schedule. */
    ALWAYS,
    /** Check exactly once, on startup/reload — never arm a recurring schedule. */
    ON_STARTUP,
    /** Never check. */
    OFF;

    /**
     * Parses a config value into a mode: {@code "true"} (case-insensitive) -> {@link #ALWAYS},
     * {@code "on-startup"} (case-insensitive) -> {@link #ON_STARTUP}, anything else (including
     * {@code "false"}, {@code null}, or a typo) -> {@link #OFF}. Deliberately lenient/silent on an
     * unrecognized value, matching the boolean {@code check_for_updates} config keys this tri-state
     * generalizes — there is nothing to warn about here that isn't already just "disabled".
     */
    public static UpdateCheckMode parse(String raw) {
        if (raw == null) {
            return OFF;
        }
        if (raw.equalsIgnoreCase("on-startup")) {
            return ON_STARTUP;
        }
        if (raw.equalsIgnoreCase("true")) {
            return ALWAYS;
        }
        return OFF;
    }
}
