package net.kccricket.kcmclib.config;

import net.kccricket.kcmclib.logging.Log;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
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
     *
     * <p>If the user file cannot be read or parsed, it is left untouched on disk, the problem is
     * logged, and the returned configuration holds the bundled defaults only. Do not save that
     * result back over the file.
     */
    public static YamlConfiguration update(Plugin plugin, String resourceName) {
        File userFile = new File(plugin.getDataFolder(), resourceName);

        if (!userFile.exists()) {
            plugin.saveResource(resourceName, false);
        }

        // Deliberately not YamlConfiguration.loadConfiguration: it swallows parse errors and returns
        // an empty config, which the save below would then write over the user's file.
        YamlConfiguration userConfig = new YamlConfiguration();
        boolean loaded = true;
        try {
            userConfig.load(userFile);
        } catch (IOException | InvalidConfigurationException e) {
            Log.severe("Could not load " + resourceName
                    + " - using bundled defaults and leaving the file untouched: " + e.getMessage(), e);
            userConfig = new YamlConfiguration();
            loaded = false;
        }

        InputStream defaultStream = plugin.getResource(resourceName);
        if (defaultStream == null) {
            return userConfig;
        }

        YamlConfiguration defaultConfig = YamlConfiguration.loadConfiguration(new InputStreamReader(defaultStream));
        userConfig.setDefaults(defaultConfig);
        userConfig.options().copyDefaults(true);
        copyMissingKeyComments(userConfig, defaultConfig);

        if (loaded) {
            try {
                userConfig.save(userFile);
            } catch (IOException e) {
                Log.warning("Failed to save updated " + resourceName + ": " + e.getMessage(), e);
            }
        }

        return userConfig;
    }

    /**
     * {@code copyDefaults(true)} merges default-only keys' values into {@code userConfig}, but a
     * key with no entry of its own in the user file has no {@code SectionPathData} to hang a
     * comment on, so {@link YamlConfiguration} serializes it bare. Materialize each default-only
     * key with an explicit {@code set()} (giving it that path data) and copy its comments from the
     * default so the saved file documents it like every other key.
     *
     * <p>Takes the generic {@link ConfigurationSection} interface (not the {@link YamlConfiguration}
     * class) so it applies equally to {@link #update} above and to a plugin's own {@code config.yml}
     * loaded the classic {@code JavaPlugin.getConfig()} / {@code copyDefaults(true)} /
     * {@code saveConfig()} way (call this between {@code copyDefaults(true)} and {@code saveConfig()},
     * passing {@code plugin.getConfig()} and {@code plugin.getConfig().getDefaults()}) — the bare-key
     * gap is inherent to {@code MemorySection}'s comment lookup, not specific to either loading path.
     *
     * <p><b>Bundled defaults must not use a bare {@code key:} (null-valued) placeholder</b> — a
     * missing key whose default value is {@code null} calls {@code set(path, null)} below, which
     * {@code MemorySection} treats as a removal, so the key (and its comment) silently never
     * materializes at all. Use an explicit empty value instead ({@code key: []} for a list,
     * {@code key: ""} for a string) if the intent is "present but empty, here's how to fill it in."
     */
    public static void copyMissingKeyComments(ConfigurationSection userConfig, ConfigurationSection defaultConfig) {
        for (String path : defaultConfig.getKeys(true)) {
            if (userConfig.contains(path, true) || isShadowedByUserValue(userConfig, path)) {
                continue;
            }
            if (defaultConfig.isConfigurationSection(path)) {
                userConfig.createSection(path); // parents precede children, so comments can attach here
            } else {
                userConfig.set(path, defaultConfig.get(path));
            }
            userConfig.setComments(path, defaultConfig.getComments(path));
            userConfig.setInlineComments(path, defaultConfig.getInlineComments(path));
        }
    }

    /** Whether the user holds a non-section value where {@code path} would need a section. */
    private static boolean isShadowedByUserValue(ConfigurationSection userConfig, String path) {
        char separator = userConfig.getRoot().options().pathSeparator();
        for (int i = path.indexOf(separator); i >= 0; i = path.indexOf(separator, i + 1)) {
            String ancestor = path.substring(0, i);
            if (userConfig.contains(ancestor, true) && !userConfig.isConfigurationSection(ancestor)) {
                return true;
            }
        }
        return false;
    }
}
