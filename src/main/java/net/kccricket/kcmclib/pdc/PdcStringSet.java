package net.kccricket.kcmclib.pdc;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;

import java.util.Collections;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Stores a {@code Set<T>} player preference as one delimited {@link PersistentDataType#STRING} PDC
 * leaf. {@code parse} returning {@code null} skips an unparseable token — forward-compatible with
 * values that no longer resolve (e.g. a material removed from a future API), rather than corrupting
 * the whole set or throwing. Promoted out of ClickSorted's {@code PlayerSortingPrefs}.
 *
 * @param <T> the element type (e.g. {@link org.bukkit.Material}, or a plain {@link String})
 */
public final class PdcStringSet<T> {
    private final NamespacedKey key;
    private final String delimiter;
    private final Function<String, T> parse;   // returns null to skip an unparseable token
    private final Function<T, String> format;
    private final Supplier<Set<T>> newSet;     // factory for the mutable working set

    public PdcStringSet(NamespacedKey key, String delimiter,
                         Function<String, T> parse, Function<T, String> format,
                         Supplier<Set<T>> newSet) {
        this.key = key;
        this.delimiter = delimiter;
        this.parse = parse;
        this.format = format;
        this.newSet = newSet;
    }

    public Set<T> get(Player player) {
        String stored = player.getPersistentDataContainer().get(key, PersistentDataType.STRING);
        if (stored == null || stored.isBlank()) return Set.of();
        Set<T> result = newSet.get();
        for (String token : stored.split(Pattern.quote(delimiter))) {
            T v = parse.apply(token);
            if (v != null) result.add(v);
        }
        return result.isEmpty() ? Set.of() : Collections.unmodifiableSet(result);
    }

    /** Atomic read-modify-write add; reads current PDC state at call time. */
    public void add(Player player, T value) {
        Set<T> current = newSet.get();
        current.addAll(get(player));
        current.add(value);
        store(player, current);
    }

    /** Atomic read-modify-write remove; reads current PDC state at call time. */
    public void remove(Player player, T value) {
        Set<T> current = newSet.get();
        current.addAll(get(player));
        current.remove(value);
        store(player, current);
    }

    public void clear(Player player) {
        player.getPersistentDataContainer().remove(key);
    }

    private void store(Player player, Set<T> values) {
        if (values.isEmpty()) {
            player.getPersistentDataContainer().remove(key);
        } else {
            String joined = values.stream().map(format).collect(Collectors.joining(delimiter));
            player.getPersistentDataContainer().set(key, PersistentDataType.STRING, joined);
        }
    }
}
