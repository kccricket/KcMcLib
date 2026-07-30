package net.kccricket.kcmclib.text;

import org.bukkit.entity.Player;

import net.kyori.adventure.audience.Audience;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The single entry point for sending a message to a player or console — replaces the old split
 * between a plugin-local {@code MessageUtil} (lang resolution, prefixing, severity, console
 * routing) and this library's rate-limiting, which used to live in a separate
 * {@code CooldownMessenger} that knew nothing about lang or prefixes. Every send now goes through
 * {@link #to(Audience)}:
 *
 * <pre>{@code
 * plugin.messages().to(player).status().send("setFillAxisTo", Placeholder.unparsed("axis", name));
 * plugin.messages().to(player).error().throttle("throttle", 3).send("actionTooFast");
 * plugin.messages().to(sender).raw().send(component);
 * }</pre>
 *
 * <p>One instance is owned by the plugin (built in {@code onEnable}, not a static holder) and
 * outlives {@code /reload} — the {@link LangProvider} it wraps reads live config, so there is
 * nothing to re-init on reload. Rate-limit state is in-memory only, keyed by player, and should be
 * pruned via {@link #forget(Player)} on quit to avoid growing unbounded across server uptime.
 */
public final class Messenger {

    private final LangProvider lang;
    private final String prefixKey;
    private final Map<String, Long> cooldowns = new ConcurrentHashMap<>();

    public Messenger(LangProvider lang) {
        this(lang, "prefix");
    }

    /** @param prefixKey the lang key prepended to every non-{@code raw} send */
    public Messenger(LangProvider lang, String prefixKey) {
        this.lang = lang;
        this.prefixKey = prefixKey;
    }

    /** Begins a send to {@code target} — call a severity method, then a terminal {@code send}. */
    public Send to(Audience target) {
        return new Send(this, target);
    }

    /**
     * Clears all rate-limit state for {@code player}. Call this from a {@code PlayerQuitEvent}
     * handler so the cooldown map doesn't grow for the lifetime of the server.
     */
    public void forget(Player player) {
        String prefix = player.getUniqueId() + ".";
        cooldowns.keySet().removeIf(key -> key.startsWith(prefix));
    }

    LangProvider lang() {
        return lang;
    }

    String prefixKey() {
        return prefixKey;
    }

    /** Package-private: {@link Send} is the only consumer of the raw cooldown state. */
    boolean allow(UUID playerId, String cooldownKey, int seconds) {
        String key = playerId + "." + cooldownKey;
        long now = System.currentTimeMillis();
        Long last = cooldowns.get(key);
        if (last != null && now - last < seconds * 1000L) {
            return false;
        }
        cooldowns.put(key, now);
        return true;
    }
}
