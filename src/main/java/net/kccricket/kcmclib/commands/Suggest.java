package net.kccricket.kcmclib.commands;

import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import org.bukkit.Material;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Shared Brigadier suggestion helpers for Paper's {@code io.papermc.paper.command.brigadier}
 * command tree: namespaced {@link Material} name lists, prefix filtering (single-value and
 * greedy-token), and enum name suggestions. No plugin dependency — every method takes exactly
 * what it needs.
 */
public final class Suggest {

    private Suggest() {
    }

    // Material.values() has 2000+ constants; filtering+mapping the full set is wasted work to
    // repeat on every keystroke for a value that is immutable for the server's lifetime, so each
    // distinct predicate's namespaced-name list is computed once and cached here — keyed by
    // Predicate identity, so callers should pass a stable (e.g. static final) predicate instance
    // for the cache to actually help.
    //
    // Deliberately lazy, not a static final list built at class-load: Material#isItem()/#isBlock()
    // route through the live server registry, which a library class cannot assume is up before a
    // plugin's onEnable — and it is exactly the case that bites under MockBukkit, where the
    // registry isn't populated until the server mock is bootstrapped.
    private static final Map<Predicate<Material>, List<String>> MATERIAL_NAME_CACHE = new ConcurrentHashMap<>();

    /**
     * Namespaced material IDs (e.g. {@code minecraft:stone}), lower-cased and sorted, for every
     * {@link Material} matching {@code predicate} — memoized per distinct predicate instance.
     * Namespaced via {@link Material#getKey()} rather than {@link Material#name()}: {@code name()}
     * cannot express a non-{@code minecraft} namespace (datapack/modded materials), and
     * {@code getKey()} throws for {@link Material#isLegacy() legacy} materials, so a predicate
     * that doesn't already exclude legacy materials will throw here.
     */
    public static List<String> materialNames(Predicate<Material> predicate) {
        return MATERIAL_NAME_CACHE.computeIfAbsent(predicate, p -> Arrays.stream(Material.values())
                .filter(p)
                .map(m -> m.getKey().toString())
                .sorted()
                .toList());
    }

    /**
     * Suggests every candidate in {@code candidates} whose lower-cased form starts with the
     * builder's entire remaining input (case-insensitive). For a single-value argument where the
     * whole remaining input is the token being completed.
     */
    public static CompletableFuture<Suggestions> prefixed(SuggestionsBuilder builder, Collection<String> candidates) {
        String prefix = builder.getRemaining().toLowerCase(Locale.ROOT);
        for (String candidate : candidates) {
            if (candidate.regionMatches(true, 0, prefix, 0, prefix.length())) builder.suggest(candidate);
        }
        return builder.buildFuture();
    }

    /**
     * Suggests {@code candidates} matching the last whitespace-separated token of a greedy-string
     * argument's remaining input, replacing only that token (not everything typed so far). For a
     * multi-value argument, e.g. {@code blacklist add <materials...>}.
     */
    public static CompletableFuture<Suggestions> token(SuggestionsBuilder builder, Collection<String> candidates) {
        String remaining = builder.getRemaining();
        int lastSpace = remaining.lastIndexOf(' ');
        String prefix = (lastSpace >= 0 ? remaining.substring(lastSpace + 1) : remaining).toLowerCase(Locale.ROOT);
        SuggestionsBuilder tokenBuilder = builder.createOffset(builder.getStart() + lastSpace + 1);
        for (String candidate : candidates) {
            if (candidate.regionMatches(true, 0, prefix, 0, prefix.length())) tokenBuilder.suggest(candidate);
        }
        return tokenBuilder.buildFuture();
    }

    /**
     * Suggests the lower-cased {@link Enum#name()} of every {@code values} entry {@code include}
     * accepts and whose name starts with the builder's remaining input (case-insensitive).
     */
    public static <E extends Enum<E>> CompletableFuture<Suggestions> enumValues(
            SuggestionsBuilder builder, E[] values, Predicate<E> include) {
        String input = builder.getRemaining().toUpperCase(Locale.ROOT);
        for (E value : values) {
            if (include.test(value) && value.name().startsWith(input)) {
                builder.suggest(value.name().toLowerCase(Locale.ROOT));
            }
        }
        return builder.buildFuture();
    }
}
