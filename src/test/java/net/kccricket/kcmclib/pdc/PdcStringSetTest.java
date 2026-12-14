package net.kccricket.kcmclib.pdc;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PdcStringSetTest {

    private static java.util.Set<String> roundTrip(String delimiter,
            java.util.function.Supplier<java.util.Set<String>> newSet, String... values) {
        var server = org.mockbukkit.mockbukkit.MockBukkit.mock();
        try {
            var set = new PdcStringSet<String>(new org.bukkit.NamespacedKey("test", "set"),
                    delimiter, s -> s, s -> s, newSet);
            var player = server.addPlayer();
            for (String value : values) set.add(player, value);
            return set.get(player);
        } finally {
            org.mockbukkit.mockbukkit.MockBukkit.unmock();
        }
    }

    @Test
    void regexMetacharacterDelimiterRoundTrips() {
        assertEquals(java.util.Set.of("ab", "cd"), roundTrip("|", java.util.HashSet::new, "ab", "cd"));
    }

    @Test
    void getKeepsTheSuppliedSetSemantics() {
        var caseInsensitive = roundTrip(",",
                () -> new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER), "ab");
        assertTrue(caseInsensitive.contains("AB"));

        var ordered = roundTrip(",", java.util.LinkedHashSet::new, "h", "c", "a", "g", "b", "f", "d", "e");
        assertEquals(java.util.List.of("h", "c", "a", "g", "b", "f", "d", "e"), java.util.List.copyOf(ordered));
    }
}
