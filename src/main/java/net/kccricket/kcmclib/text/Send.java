package net.kccricket.kcmclib.text;

import net.kccricket.kcmclib.logging.Log;
import net.kccricket.kcmclib.text.lang.Localized;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;

import java.util.logging.Level;

/**
 * Fluent, single-use builder for one message: pick a severity (or leave it {@link #raw()}, the
 * default), optionally {@link #throttle(String, int)} it, then call a terminal {@code send}.
 * Obtained via {@link Messenger#to(Audience)} — never constructed directly.
 */
public final class Send {

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();

    private final Messenger messenger;
    private final Audience target;

    private NamedTextColor color;
    private boolean prefixed;
    private Level consoleLevel = Level.INFO;
    private String throttleKey;
    private int throttleSeconds;

    Send(Messenger messenger, Audience target) {
        this.messenger = messenger;
        this.target = target;
    }

    /** RED, prefixed, logs at {@code WARNING} on console. */
    public Send error() {
        return style(NamedTextColor.RED, true, Level.WARNING);
    }

    /** WHITE, prefixed, logs at {@code INFO} on console. The common case. */
    public Send status() {
        return style(NamedTextColor.WHITE, true, Level.INFO);
    }

    /** YELLOW, prefixed, logs at {@code INFO} on console. */
    public Send alert() {
        return style(NamedTextColor.YELLOW, true, Level.INFO);
    }

    /**
     * No default color, no prefix — the Component (or the lang value) owns its own styling
     * entirely. This is also the state a fresh {@link Send} starts in, so an unstyled call site is
     * indistinguishable from an explicit {@code .raw()}.
     */
    public Send raw() {
        return style(null, false, Level.INFO);
    }

    private Send style(NamedTextColor color, boolean prefixed, Level consoleLevel) {
        this.color = color;
        this.prefixed = prefixed;
        this.consoleLevel = consoleLevel;
        return this;
    }

    /**
     * Rate-limits this send: at most one message per {@code cooldownKey} per player per
     * {@code seconds}-second window. Ignored for a non-{@link Player} target — the cooldown state
     * is keyed by player UUID, so a console/command-block sender is never throttled.
     */
    public Send throttle(String cooldownKey, int seconds) {
        this.throttleKey = cooldownKey;
        this.throttleSeconds = seconds;
        return this;
    }

    /** Resolves {@code key} for the target's locale, renders it, and dispatches it. */
    public void send(String key, TagResolver... resolvers) {
        send(localized().render(key, resolvers));
    }

    /** Dispatches an already-built {@link Component} — still styled/prefixed/throttled/routed as configured. */
    public void send(Component component) {
        if (throttleKey != null && target instanceof Player player
                && !messenger.allow(player.getUniqueId(), throttleKey, throttleSeconds)) {
            return;
        }

        Component out = color != null ? component.colorIfAbsent(color) : component;
        if (prefixed) {
            // Siblings under an unstyled parent: were the message a child of the prefix, it would
            // inherit the prefix's decorations, click and hover events.
            out = Component.text().append(localized().render(messenger.prefixKey()), out).build();
        }

        if (target instanceof ConsoleCommandSender) {
            Log.log(consoleLevel, PLAIN.serialize(out));
        } else {
            target.sendMessage(out);
        }
    }

    private Localized localized() {
        return target instanceof Player p ? messenger.lang().lang(p.locale()) : messenger.lang().lang();
    }
}
