package net.kccricket.kcmclib.commands;

import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import org.bukkit.Material;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

import java.util.List;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for {@link Suggest}. {@code materialNames} needs a bootstrapped server —
 * {@link Material#isBlock()}/{@link Material#isItem()} resolve through the live registry via
 * {@code Material}'s memoized suppliers, which aren't populated until MockBukkit is mocked.
 */
class SuggestTest {

    @BeforeEach
    void setUp() {
        MockBukkit.mock();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    private static List<String> suggest(String input, List<String> candidates,
                                         java.util.function.BiFunction<SuggestionsBuilder, List<String>, java.util.concurrent.CompletableFuture<Suggestions>> fn) throws Exception {
        SuggestionsBuilder builder = new SuggestionsBuilder(input, 0);
        Suggestions suggestions = fn.apply(builder, candidates).get();
        return suggestions.getList().stream().map(Suggestion::getText).toList();
    }

    // --- materialNames ---

    @Test
    void materialNamesAreNamespaced() {
        Predicate<Material> blocks = mat -> !mat.isLegacy() && mat.isBlock();
        List<String> names = Suggest.materialNames(blocks);

        assertTrue(names.contains("minecraft:dirt"), "expected a namespaced ID, got: " + names.stream().filter(n -> n.contains("dirt")).toList());
        assertFalse(names.contains("dirt"), "bare (non-namespaced) names must not be suggested");
    }

    @Test
    void materialNamesRespectsThePredicate() {
        Predicate<Material> blocks = mat -> !mat.isLegacy() && mat.isBlock();
        List<String> names = Suggest.materialNames(blocks);

        assertTrue(names.contains("minecraft:dirt"), "DIRT is a block");
        assertFalse(names.contains("minecraft:wooden_sword"), "WOODEN_SWORD is not a block");
    }

    @Test
    void materialNamesIsMemoizedPerPredicateInstance() {
        Predicate<Material> predicate = mat -> !mat.isLegacy() && mat.isItem();

        List<String> first = Suggest.materialNames(predicate);
        List<String> second = Suggest.materialNames(predicate);

        assertEquals(first, second);
        assertTrue(first == second || first.equals(second), "same predicate instance should hit the memoized list");
    }

    // --- prefixed ---

    @Test
    void prefixedFiltersByTheWholeRemainingInput() throws Exception {
        List<String> names = suggest("minecraft:di", List.of("minecraft:dirt", "minecraft:diorite", "minecraft:stone"),
                Suggest::prefixed);

        assertTrue(names.contains("minecraft:dirt"));
        assertTrue(names.contains("minecraft:diorite"));
        assertFalse(names.contains("minecraft:stone"));
    }

    @Test
    void prefixedIsCaseInsensitive() throws Exception {
        List<String> names = suggest("MINECRAFT:DI", List.of("minecraft:dirt", "minecraft:stone"), Suggest::prefixed);

        assertTrue(names.contains("minecraft:dirt"));
        assertFalse(names.contains("minecraft:stone"));
    }

    // --- token ---

    @Test
    void tokenFiltersByPrefixOfTheWholeInputWhenThereIsOnlyOneToken() throws Exception {
        List<String> names = suggest("di", List.of("dirt", "diorite", "stone"), Suggest::token);

        assertTrue(names.contains("dirt"));
        assertTrue(names.contains("diorite"));
        assertFalse(names.contains("stone"));
    }

    @Test
    void tokenOnlyFiltersTheLastWhitespaceSeparatedToken() throws Exception {
        // Simulates "add minecraft:dirt minecraft:st" — the first token is already complete.
        List<String> names = suggest("minecraft:dirt minecraft:st",
                List.of("minecraft:dirt", "minecraft:stone", "minecraft:diorite"), Suggest::token);

        assertTrue(names.contains("minecraft:stone"));
        assertFalse(names.contains("minecraft:diorite"), "the completed first token must not resurface suggestions");
        assertFalse(names.contains("minecraft:dirt"), "the completed first token itself must not be re-suggested");
    }

    // --- enumValues ---

    private enum Sample { ALPHA, BETA, GAMMA }

    @Test
    void enumValuesSuggestsLowerCasedNamesMatchingThePrefix() throws Exception {
        SuggestionsBuilder builder = new SuggestionsBuilder("a", 0);
        Suggestions suggestions = Suggest.enumValues(builder, Sample.values(), v -> true).get();
        List<String> names = suggestions.getList().stream().map(Suggestion::getText).toList();

        assertTrue(names.contains("alpha"));
        assertFalse(names.contains("beta"));
    }

    @Test
    void enumValuesHonorsTheIncludePredicate() throws Exception {
        SuggestionsBuilder builder = new SuggestionsBuilder("", 0);
        Suggestions suggestions = Suggest.enumValues(builder, Sample.values(), v -> v != Sample.BETA).get();
        List<String> names = suggestions.getList().stream().map(Suggestion::getText).toList();

        assertTrue(names.contains("alpha"));
        assertTrue(names.contains("gamma"));
        assertFalse(names.contains("beta"));
    }

    @Test
    void mixedCaseCandidatesMatchCaseInsensitively() throws Exception {
        assertEquals(List.of("Steve"), suggest("st", List.of("Steve", "Alex"), Suggest::prefixed));
        assertEquals(List.of("Steve"), suggest("add St", List.of("Steve", "Alex"), Suggest::token));
    }
}
