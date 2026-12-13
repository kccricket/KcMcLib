package net.kccricket.kcmclib.config;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.plugin.PluginMock;

import java.io.File;
import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ResourceUpdaterTest {

    private ServerMock server;
    private PluginMock plugin;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        plugin = MockBukkit.createMockPlugin("KcMcLibTest");
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void missingKeyIsAddedAndExistingKeyIsPreserved() throws IOException {
        // Pre-write a sample.yml that has a custom key but is missing a bundled default key.
        File dataFolder = plugin.getDataFolder();
        File sampleFile = new File(dataFolder, "sample.yml");

        YamlConfiguration partial = new YamlConfiguration();
        partial.set("custom-key", "CUSTOM_VALUE");
        partial.save(sampleFile);

        YamlConfiguration result = ResourceUpdater.update(plugin, "sample.yml");

        // Existing key must be preserved
        assertEquals("CUSTOM_VALUE", result.getString("custom-key"),
                "Existing key must not be overwritten by update()");

        // Missing key must be added from the bundled default
        assertEquals(List.of("A", "B"), result.getStringList("another-key"),
                "Missing key from bundled default must be added by update()");

        // The file on disk must reflect the same state
        YamlConfiguration onDisk = YamlConfiguration.loadConfiguration(sampleFile);
        assertEquals("CUSTOM_VALUE", onDisk.getString("custom-key"),
                "File on disk must still have the preserved custom value");
        assertEquals(List.of("A", "B"), onDisk.getStringList("another-key"),
                "File on disk must contain the newly added default key");

        // A missing key that carries a comment in the bundled default must arrive documented,
        // not bare, in the saved file.
        assertEquals("commented-value", onDisk.getString("commented-key"),
                "Missing key's value must be added");
        assertEquals(List.of("A comment documenting the commented-key option."),
                onDisk.getComments("commented-key"),
                "Missing key's comment from the bundled default must be carried over by update()");
    }

    @Test
    void existingKeyCommentIsNeverOverwrittenByDefault() throws IOException {
        // A user who already has "commented-key" set, with their own differently-worded comment,
        // must keep exactly what they had — update() only adds keys the user file lacks, it never
        // touches a key the user file already has. Write the user file as real YAML text (as an
        // admin's file would look on disk) so the comment round-trips through the same
        // parse/serialize path as the bundled default, rather than the public setComments(List)
        // API — which takes comment text with the "#" marker already stripped and is not what an
        // on-disk file's raw comment line looks like.
        File dataFolder = plugin.getDataFolder();
        File sampleFile = new File(dataFolder, "sample.yml");
        java.nio.file.Files.writeString(sampleFile.toPath(),
                "custom-key: CUSTOM_VALUE\n# user's own comment\ncommented-key: USER_VALUE\n");

        ResourceUpdater.update(plugin, "sample.yml");

        YamlConfiguration onDisk = YamlConfiguration.loadConfiguration(sampleFile);
        assertEquals("USER_VALUE", onDisk.getString("commented-key"),
                "Existing key's value must not be overwritten by update()");
        assertEquals(List.of("user's own comment"), onDisk.getComments("commented-key"),
                "Existing key's own comment must not be overwritten by the bundled default's comment");
    }

    @Test
    void copyMissingKeyCommentsWorksAgainstPlainConfigurationSection() {
        // copyMissingKeyComments() is public specifically so a plugin's own config.yml — loaded the
        // classic JavaPlugin.getConfig() / copyDefaults(true) / saveConfig() way, not through
        // update() — can carry over comments for newly-added keys too. Simulate that pattern
        // directly against plain YamlConfiguration instances (standing in for plugin.getConfig()
        // and plugin.getConfig().getDefaults()), with no file or Plugin involved at all.
        YamlConfiguration userConfig = YamlConfiguration.loadConfiguration(
                new java.io.StringReader("custom-key: CUSTOM_VALUE\n"));
        YamlConfiguration defaultConfig = YamlConfiguration.loadConfiguration(
                new java.io.StringReader("custom-key: default-value\n# Documents new-key.\nnew-key: default\n"));

        userConfig.setDefaults(defaultConfig);
        userConfig.options().copyDefaults(true);
        ResourceUpdater.copyMissingKeyComments(userConfig, defaultConfig);

        String saved = userConfig.saveToString();
        YamlConfiguration reparsed = YamlConfiguration.loadConfiguration(new java.io.StringReader(saved));

        assertEquals("CUSTOM_VALUE", reparsed.getString("custom-key"),
                "Existing key's value must not be overwritten");
        assertEquals("default", reparsed.getString("new-key"),
                "Missing key's value must be added");
        assertEquals(List.of("Documents new-key."), reparsed.getComments("new-key"),
                "Missing key's comment must be carried over via the plain ConfigurationSection overload");
    }

    @Test
    void nullValuedMissingKeyIsSilentlyDroppedNotMaterialized() throws IOException {
        // Documents a real gotcha (see the copyMissingKeyComments javadoc): a bundled default's
        // bare "key:" (null value) can never be materialized for a user missing it, because
        // set(path, null) is MemorySection's removal API, not an actual set. This isn't a bug to
        // fix — it's consistent with Bukkit's own null semantics — but it must stay documented
        // behavior, not silently regress into a NullPointerException or a half-materialized entry.
        File dataFolder = plugin.getDataFolder();
        File sampleFile = new File(dataFolder, "sample.yml");

        YamlConfiguration partial = new YamlConfiguration();
        partial.set("custom-key", "CUSTOM_VALUE");
        partial.save(sampleFile);

        YamlConfiguration result = ResourceUpdater.update(plugin, "sample.yml");

        assertFalse(result.contains("null-valued-key", true),
                "A null-valued bundled default must not materialize as a real entry for a user missing it");

        YamlConfiguration onDisk = YamlConfiguration.loadConfiguration(sampleFile);
        assertFalse(onDisk.contains("null-valued-key", true),
                "The key must not appear on disk either — this documents the gotcha, not a desired outcome");
    }

    @Test
    void unparseableUserFileIsLeftUntouched() throws IOException {
        java.nio.file.Path file = new File(plugin.getDataFolder(), "sample.yml").toPath();
        java.nio.file.Files.createDirectories(file.getParent());
        String broken = "custom-key: MINE\nbroken: [unclosed\n";
        java.nio.file.Files.writeString(file, broken);

        YamlConfiguration result = ResourceUpdater.update(plugin, "sample.yml");

        assertEquals(broken, java.nio.file.Files.readString(file), "A YAML typo must not cost the user their file");
        assertEquals("default-value", result.getString("default-key"));
    }

    private static YamlConfiguration yaml(String text) {
        return YamlConfiguration.loadConfiguration(new java.io.StringReader(text));
    }

    @Test
    void userScalarIsKeptWhenDefaultTurnsItIntoASection() {
        YamlConfiguration user = yaml("sound: false\n");
        YamlConfiguration defaults = yaml("sound:\n  enabled: true\n");
        user.setDefaults(defaults);
        user.options().copyDefaults(true);

        ResourceUpdater.copyMissingKeyComments(user, defaults);

        assertEquals(false, yaml(user.saveToString()).get("sound"), "Existing user values are never replaced");
    }

    @Test
    void newSectionKeepsItsOwnComment() {
        YamlConfiguration user = yaml("a: 1\n");
        YamlConfiguration defaults = yaml("a: 1\n# Section header.\nsec:\n  x: 2\n");
        user.setDefaults(defaults);
        user.options().copyDefaults(true);

        ResourceUpdater.copyMissingKeyComments(user, defaults);

        YamlConfiguration saved = yaml(user.saveToString());
        assertEquals(2, saved.getInt("sec.x"));
        assertEquals(List.of("Section header."), saved.getComments("sec"));
    }
}
