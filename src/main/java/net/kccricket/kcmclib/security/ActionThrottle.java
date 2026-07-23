package net.kccricket.kcmclib.security;

import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;

/**
 * Global per-player rate limiter. A single transient cooldown clock per player gates every
 * caller-driven action, capping how fast a scripted or hacked client can force main-thread work
 * regardless of which feature is invoked.
 *
 * <p>The minimum interval between actions is read from the supplied {@link IntSupplier} on each
 * call, so a live config reload takes effect immediately. A value &le; 0 disables throttling
 * entirely. Players holding {@code bypassNode} are never throttled.
 *
 * <p>State is in-memory only — never persisted. The map is keyed by {@link UUID} so it is unaffected
 * by name changes and bounded by the online player count in practice.
 */
public class ActionThrottle {

    private final String bypassNode;
    private final IntSupplier cooldownSupplier;
    private final Map<UUID, Long> lastAction = new ConcurrentHashMap<>();

    /** Time source, overridable in tests to avoid real sleeps. */
    private LongSupplier clock = System::currentTimeMillis;

    /**
     * @param bypassNode        permission node that exempts a player from throttling
     * @param cooldownSupplier  supplies the current minimum interval between actions, in milliseconds
     */
    public ActionThrottle(String bypassNode, IntSupplier cooldownSupplier) {
        this.bypassNode = bypassNode;
        this.cooldownSupplier = cooldownSupplier;
    }

    /**
     * Record an action attempt for {@code player} and decide whether it may proceed, using the
     * configured cooldown.
     *
     * @return {@code true} if the action is allowed (and the player's clock is advanced);
     *         {@code false} if it falls within the cooldown window and should be dropped.
     */
    public boolean allow(Player player) {
        return allow(player, cooldownSupplier.getAsInt());
    }

    /**
     * Core throttle decision against an explicit cooldown. Exposed (package-private) for tests.
     *
     * <p>On denial the player's timestamp is intentionally <em>not</em> updated, so a sustained flood
     * does not keep sliding the window forward — the next allowed action is still measured from the
     * last action that actually ran.
     */
    boolean allow(Player player, int cooldownMs) {
        if (cooldownMs <= 0) {
            return true;
        }
        if (Permissions.isAllowedTo(player, bypassNode)) {
            return true;
        }
        long now = clock.getAsLong();
        // Atomic check-then-act: a single compute() decides and conditionally advances the
        // window so concurrent callers for the same player can't both pass the gate.
        AtomicBoolean allowed = new AtomicBoolean(false);
        lastAction.compute(player.getUniqueId(), (id, last) -> {
            if (last == null || now - last >= cooldownMs) {
                allowed.set(true);
                return now;          // allowed: advance the window
            }
            return last;             // denied: leave the timestamp untouched
        });
        return allowed.get();
    }

    /** Test seam: override the time source. */
    void setClock(LongSupplier clock) {
        this.clock = clock;
    }
}
