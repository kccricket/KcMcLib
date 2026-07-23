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
    }
}
