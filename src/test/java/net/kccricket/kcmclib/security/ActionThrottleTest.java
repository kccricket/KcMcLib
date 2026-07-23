package net.kccricket.kcmclib.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for {@link ActionThrottle}: the per-player cooldown decision, independent per-player
 * clocks, the disabled (cooldown ≤ 0) case, and the bypass permission. A fake clock is injected via
 * the package-private {@code setClock} seam so the tests never sleep.
 */
class ActionThrottleTest {

    private static final String BYPASS_NODE = "kcmclib.throttle.bypass";

    private ServerMock server;

    /** Drive the throttle's clock manually so cooldown windows are deterministic. */
    private final AtomicLong now = new AtomicLong(1_000_000L);

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    private ActionThrottle newThrottle() {
        ActionThrottle throttle = new ActionThrottle(BYPASS_NODE, () -> 0);
        setClock(throttle, now::get);
        return throttle;
    }

    /** Reflectively invoke the package-private {@code allow(Player, int)} core. */
    private boolean allow(ActionThrottle throttle, PlayerMock player, int cooldownMs) {
        try {
            Method m = ActionThrottle.class.getDeclaredMethod("allow",
                    org.bukkit.entity.Player.class, int.class);
            m.setAccessible(true);
            return (boolean) m.invoke(throttle, player, cooldownMs);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    private void setClock(ActionThrottle throttle, LongSupplier clock) {
        try {
            Method m = ActionThrottle.class.getDeclaredMethod("setClock", LongSupplier.class);
            m.setAccessible(true);
            m.invoke(throttle, clock);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    @Test
    void firstActionAllowed_immediateSecondDenied() {
        ActionThrottle throttle = newThrottle();
        PlayerMock player = server.addPlayer("Throttled"); // non-op: no bypass

        assertTrue(allow(throttle, player, 500), "first action should be allowed");
        assertFalse(allow(throttle, player, 500), "immediate second action should be denied");
    }

    @Test
    void allowedAgainAfterCooldownElapses() {
        ActionThrottle throttle = newThrottle();
        PlayerMock player = server.addPlayer("Throttled");

        assertTrue(allow(throttle, player, 500));
        now.addAndGet(499);
        assertFalse(allow(throttle, player, 500), "still within the window");
        now.addAndGet(1);
        assertTrue(allow(throttle, player, 500), "cooldown elapsed → allowed");
    }

    @Test
    void deniedActionDoesNotSlideTheWindow() {
        ActionThrottle throttle = newThrottle();
        PlayerMock player = server.addPlayer("Flooder");

        assertTrue(allow(throttle, player, 500));
        now.addAndGet(200);
        assertFalse(allow(throttle, player, 500)); // denied, must not reset the clock
        now.addAndGet(300);                         // 500ms since the *allowed* action
        assertTrue(allow(throttle, player, 500), "window measured from last allowed action");
    }

    @Test
    void playersTrackedIndependently() {
        ActionThrottle throttle = newThrottle();
        PlayerMock p1 = server.addPlayer("One");
        PlayerMock p2 = server.addPlayer("Two");

        assertTrue(allow(throttle, p1, 500));
        assertTrue(allow(throttle, p2, 500), "second player has its own clock");
        assertFalse(allow(throttle, p1, 500));
        assertFalse(allow(throttle, p2, 500));
    }

    @Test
    void zeroCooldownDisablesThrottle() {
        ActionThrottle throttle = newThrottle();
        PlayerMock player = server.addPlayer("Unthrottled");

        assertTrue(allow(throttle, player, 0));
        assertTrue(allow(throttle, player, 0), "cooldown 0 → always allowed");
    }

    @Test
    void bypassPermissionAlwaysAllows() {
        ActionThrottle throttle = newThrottle();
        PlayerMock op = server.addPlayer("Admin");
        op.setOp(true); // op → has kcmclib.throttle.bypass by default

        assertTrue(allow(throttle, op, 500));
        assertTrue(allow(throttle, op, 500), "bypass permission is never throttled");
    }

    @Test
    void allowPlayer_usesCooldownSupplier() {
        AtomicLong cooldown = new AtomicLong(500);
        ActionThrottle throttle = new ActionThrottle(BYPASS_NODE, () -> (int) cooldown.get());
        setClock(throttle, now::get);
        PlayerMock player = server.addPlayer("Live");

        assertTrue(throttle.allow(player), "first action should be allowed");
        assertFalse(throttle.allow(player), "immediate second action should be denied");

        cooldown.set(0);
        assertTrue(throttle.allow(player), "supplier change to 0 disables throttling live");
    }
}
