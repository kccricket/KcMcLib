package net.kccricket.kcmclib.text.lang;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;

import java.util.Locale;

/**
 * A {@link MessageSource} with a {@link Locale} bound to it, so call sites resolve messages for a
 * specific player (or the server default) without threading the locale through every call.
 * Binding the locale here — rather than passing it per-call — means a scope that already captures
 * {@code var lang = configManager.lang();} only needs to change that one line (to
 * {@code configManager.lang(player.locale());}) to become locale-aware; every {@code
 * lang.render(...)} call in the scope is untouched.
 */
public record Localized(MessageSource source, Locale locale) {

    /** Renders {@code path} as MiniMessage, substituting {@code resolvers} — the rendered {@link Component}. */
    public Component render(String path, TagResolver... resolvers) {
        return source.render(locale, path, resolvers);
    }

    /** The raw (unrendered) MiniMessage template stored at {@code path}, or {@code null} if absent. */
    public String raw(String path) {
        return source.raw(locale, path);
    }

    /** {@link #raw(String)}, falling back to {@code def} if the key is absent. */
    public String raw(String path, String def) {
        String msg = source.raw(locale, path);
        return msg != null ? msg : def;
    }
}
