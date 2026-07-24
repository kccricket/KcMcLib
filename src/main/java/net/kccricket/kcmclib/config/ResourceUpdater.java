package net.kccricket.kcmclib.config;

import net.kccricket.kcmclib.logging.Log;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;

public final class ResourceUpdater {

    private ResourceUpdater() {}

    /**
     * Add-only merge of a bundled resource into the plugin data folder.
     * Keys already present in the user file are never modified or removed.
     * Keys present in the bundled default but absent from the user file are added and saved to disk,
     * carrying over that key's block/inline comments from the bundled default so newly-introduced
     * options arrive documented rather than bare.
     */
    public static YamlConfiguration update(Plugin plugin, String resourceName) {
        File userFile = new File(plugin.getDataFolder(), resourceName);

        if (!userFile.exists()) {
            plugin.saveResource(resourceName, false);
        }

        YamlConfiguration userConfig = YamlConfiguration.loadConfiguration(userFile);

        InputStream defaultStream = plugin.getResource(resourceName);
        if (defaultStream == null) {
            return userConfig;
        }

        YamlConfiguration defaultConfig = YamlConfiguration.loadConfiguration(new InputStreamReader(defaultStream));
        userConfig.setDefaults(defaultConfig);
        userConfig.options().copyDefaults(true);
        copyMissingKeyComments(userConfig, defaultConfig);

        try {
            userConfig.save(userFile);
        } catch (IOException e) {
            Log.warning("Failed to save updated " + resourceName + ": " + e.getMessage(), e);
        }

        return userConfig;
    }

    /**
     * {@code copyDefaults(true)} merges default-only keys' values into {@code userConfig}, but a
     * key with no entry of its own in the user file has no {@code SectionPathData} to hang a
     * comment on, so {@link YamlConfiguration} serializes it bare. Materialize each default-only
     * key with an explicit {@code set()} (giving it that path data) and copy its comments from the
     * default so the saved file documents it like every other key.
     */
    private static void copyMissingKeyComments(YamlConfiguration userConfig, YamlConfiguration defaultConfig) {
        for (String path : defaultConfig.getKeys(true)) {
            if (userConfig.isConfigurationSection(path) || userConfig.contains(path, true)) {
                continue;
            }
            userConfig.set(path, defaultConfig.get(path));
            userConfig.setComments(path, defaultConfig.getComments(path));
            userConfig.setInlineComments(path, defaultConfig.getInlineComments(path));
        }
    }
}
