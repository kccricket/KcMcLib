package net.kccricket.kcmclib.migration;

import static net.kccricket.kcmclib.migration.Migration.*;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Covers the generic {@link ValueMigration} / {@link Migration} framework primitives — pure,
 * store-neutral, and independent of any consumer's migration catalog.
 */
class MigrationTest {

    // --- ValueMigration (pure) ---

    @Test
    void valueMigration_remapsCaseInsensitivelyAndPassesUnknownThrough() {
        ValueMigration m = ValueMigration.builder().rename("OLD").to("NEW").build();
        assertEquals("NEW", m.migrate("OLD"));
        assertEquals("NEW", m.migrate("old"));
        assertEquals("KEEP", m.migrate("KEEP"), "Unmapped tokens are returned unchanged");
        assertNull(m.migrate(null), "null is returned unchanged");
    }

    @Test
    void builder_chainedLineageMapsEveryHopDirectlyToCanonical() {
        ValueMigration m = ValueMigration.builder()
                .rename("A").to("B").to("C")
                .build();

        assertEquals("C", m.migrate("A"));
        assertEquals("C", m.migrate("B"));
        assertEquals("C", m.migrate("C"));
    }

    @Test
    void builder_multiplePathsResolveIndependently() {
        ValueMigration m = ValueMigration.builder()
                .rename("DOUBLE").to("DOUBLE_CLICK")
                .rename("SINGLE").to("SINGLE_CLICK")
                .build();

        assertEquals("DOUBLE_CLICK", m.migrate("DOUBLE"));
        assertEquals("SINGLE_CLICK", m.migrate("SINGLE"));
    }

    @Test
    void builder_convergesInOnePassAcrossMultipleHops() {
        // SINGLE → SINGLE_CLICK → SINGLE_PUNCH: a value stored as the oldest alias must reach the
        // current canonical in a single migrate() call, not one hop per pass.
        ValueMigration m = ValueMigration.builder()
                .rename("SINGLE").to("SINGLE_CLICK").to("SINGLE_PUNCH")
                .build();

        assertEquals("SINGLE_PUNCH", m.migrate("SINGLE"));
        assertEquals("SINGLE_PUNCH", m.migrate("SINGLE_CLICK"));
        assertEquals("SINGLE_PUNCH", m.migrate("SINGLE_PUNCH"));
    }

    @Test
    void builder_toBeforeRenameThrows() {
        assertThrows(IllegalStateException.class, () -> ValueMigration.builder().to("X"));
    }

    // --- when…then primitive in isolation ---

    @Test
    void whenThenPrimitive_firesOnMatchAndIsNoOpOnMismatch() {
        // Use an in-memory store fake to verify the when…then mechanism independently.
        Map<String, String> data = new HashMap<>();
        Store fake = new Store() {
            @Override public String getString(String key) { return data.get(key); }
            @Override public Boolean getBoolean(String key) { String v = data.get(key); return v != null ? Boolean.parseBoolean(v) : null; }
            @Override public void setString(String key, String value) { data.put(key, value); }
            @Override public void setBoolean(String key, boolean value) { data.put(key, String.valueOf(value)); }
            @Override public void clear(String key) { data.remove(key); }
            @Override public boolean contains(String key) { return data.containsKey(key); }
        };

        Migration rule = when("mode").is("LEGACY").then(set("mode", "MODERN"), set("flag", "true"));

        // Absent key → no-op.
        assertFalse(rule.apply(fake), "Should be a no-op when key is absent");

        // Wrong value → no-op.
        data.put("mode", "OTHER");
        assertFalse(rule.apply(fake), "Should be a no-op when value doesn't match");
        assertEquals("OTHER", data.get("mode"));

        // Matching value → effects applied.
        data.put("mode", "LEGACY");
        assertTrue(rule.apply(fake));
        assertEquals("MODERN", data.get("mode"), "mode must be rewritten to MODERN");
        assertEquals("true", data.get("flag"), "flag must be set to true");
    }

    // --- renameKey / renameBooleanKey / remap / remove primitives ---

    @Test
    void renameKey_movesStringValueAndClearsOldLeaf() {
        Map<String, String> data = new HashMap<>(Map.of("old", "value"));
        Store fake = new Store() {
            @Override public String getString(String key) { return data.get(key); }
            @Override public Boolean getBoolean(String key) { return null; }
            @Override public void setString(String key, String value) { data.put(key, value); }
            @Override public void setBoolean(String key, boolean value) { }
            @Override public void clear(String key) { data.remove(key); }
            @Override public boolean contains(String key) { return data.containsKey(key); }
        };

        assertTrue(renameKey("old", "new").apply(fake));
        assertFalse(data.containsKey("old"));
        assertEquals("value", data.get("new"));
        assertFalse(renameKey("old", "new").apply(fake), "no-op once the old leaf is gone");
    }

    @Test
    void remove_dropsDeprecatedLeaf() {
        Map<String, String> data = new HashMap<>(Map.of("deprecated", "x"));
        Store fake = new Store() {
            @Override public String getString(String key) { return data.get(key); }
            @Override public Boolean getBoolean(String key) { return null; }
            @Override public void setString(String key, String value) { data.put(key, value); }
            @Override public void setBoolean(String key, boolean value) { }
            @Override public void clear(String key) { data.remove(key); }
            @Override public boolean contains(String key) { return data.containsKey(key); }
        };

        assertTrue(remove("deprecated").apply(fake));
        assertFalse(data.containsKey("deprecated"));
        assertFalse(remove("deprecated").apply(fake), "no-op once absent");
    }

    @Test
    void renameBooleanKey_keepsOldLeafThatIsNotABoolean() {
        var config = new org.bukkit.configuration.file.YamlConfiguration();
        config.set("defaults.old", "false");

        assertFalse(renameBooleanKey("old", "new").apply(new Store.ConfigStore(config)));
        assertEquals("false", config.getString("defaults.old"), "An unreadable value must not be destroyed");
    }

    @Test
    void builder_rejectsLineagesThatChainIntoEachOther() {
        var chained = ValueMigration.builder().rename("A").to("B").rename("b").to("C");
        assertThrows(IllegalStateException.class, chained::build);

        var loop = ValueMigration.builder().rename("A").to("B").rename("B").to("A");
        assertThrows(IllegalStateException.class, loop::build);
    }

    @Test
    void builder_allowsCapitalizationOnlyRenameAndSharedTarget() {
        ValueMigration m = ValueMigration.builder()
                .rename("double").to("DOUBLE")
                .rename("A").to("C")
                .rename("B").to("C")
                .build();

        assertEquals("DOUBLE", m.migrate("Double"));
        assertEquals("C", m.migrate("B"));
    }
}
