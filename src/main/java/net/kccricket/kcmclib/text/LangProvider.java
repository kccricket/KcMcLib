package net.kccricket.kcmclib.text;

import net.kccricket.kcmclib.text.lang.Localized;

import java.util.Locale;

/**
 * Store-neutral access to a plugin's lang system, bound to a specific {@link Locale} on request.
 * Implemented by each consuming plugin's {@code ConfigManager} so {@link Messenger} can resolve and
 * render lang keys without depending on any plugin-specific config type.
 */
public interface LangProvider {

    /** The default-locale-bound message handle — console output and any non-player sender. */
    Localized lang();

    /** The message handle bound to {@code locale} — used for player-facing call sites. */
    Localized lang(Locale locale);
}
