package net.kccricket.kcmclib.util;

import net.kccricket.kcmclib.logging.Log;

/**
 * Shared, null-tolerant parsing of a stored string into an enum constant. Centralizes the
 * "null → default, unknown → warn + default" behavior that player-preference enums typically
 * need, so the fallback semantics and the warning message stay identical across all of them.
 */
public final class EnumParse {

    private EnumParse() {
    }

    /**
     * @param type        the enum class to resolve {@code raw} against
     * @param raw         the stored value (may be {@code null} or unknown)
     * @param defaultValue the value to fall back to when {@code raw} is {@code null} or not a constant
     * @return the matching constant, or {@code defaultValue} (with a warning) when it cannot be resolved
     */
    public static <E extends Enum<E>> E parse(Class<E> type, String raw, E defaultValue) {
        if (raw == null) {
            return defaultValue;
        }
        try {
            return Enum.valueOf(type, raw);
        } catch (IllegalArgumentException e) {
            Log.warning("invalid " + type.getSimpleName() + " '" + raw + "' - default to " + defaultValue);
            return defaultValue;
        }
    }
}
