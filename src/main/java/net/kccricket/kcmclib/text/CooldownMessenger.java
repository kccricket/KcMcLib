package net.kccricket.kcmclib.text;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Rate-limits repeated messages to a player: a message keyed by {@code cooldown} is sent at most
 * once per {@code secs} seconds. Pure Bukkit + Adventure — sends directly via
 * {@link Player#sendMessage(Component)}, so callers own any prefixing or additional styling of
 * {@code message} before it is passed in.
 */
public class CooldownMessenger {
    private final Map<String, Long> cooldowns = new ConcurrentHashMap<>();

    public void message(Player player, String cooldown, int secs, Component message) {
        long last = getLast(player, cooldown);
        if (System.currentTimeMillis() - last > secs * 1000L) {
            player.sendMessage(message.colorIfAbsent(NamedTextColor.WHITE));
            cooldowns.put(key(player, cooldown), System.currentTimeMillis());
        }
    }

    public void message(Player player, String cooldown, int secs, String message) {
        message(player, cooldown, secs, Component.text(message));
    }

    private long getLast(Player player, String cooldown) {
        return cooldowns.getOrDefault(key(player, cooldown), 0L);
    }

    private static String key(Player player, String cooldown) {
        UUID id = player.getUniqueId();
        return id + "." + cooldown;
    }
}
