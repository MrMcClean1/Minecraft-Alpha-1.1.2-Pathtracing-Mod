package com.mrmcclean.alphaserver;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Properties;
import java.util.logging.Logger;

/**
 * Loads and persists AlphaPT server tuning options in server.properties.
 * Defaults are tuned for Raspberry Pi 4 (ARM64) while remaining configurable for desktop/i7 servers.
 */
public final class AlphaServerConfig {
    private static final Logger LOGGER = Logger.getLogger("Minecraft");

    public static int viewDistance = 7;
    public static int lightingBudgetMs = 15;
    public static int entityActivationRange = 32;
    public static boolean asyncChunkSave = true;
    public static boolean pvp = true;
    public static boolean deathChest = true;
    public static boolean timber = true;
    public static boolean timberNeedsAxe = true;
    public static int timberMaxLogs = 128;
    public static boolean autoSleepSkip = true;

    private AlphaServerConfig() {}

    public static void load(File propsFile) {
        Properties props = new Properties();
        boolean dirty = false;
        if (propsFile != null && propsFile.exists()) {
            try (FileInputStream in = new FileInputStream(propsFile)) {
                props.load(in);
            } catch (IOException e) {
                LOGGER.warning("[AlphaServer] Failed to read " + propsFile + ": " + e.getMessage());
            }
        }

        viewDistance = clamp(getInt(props, "view-distance", 7), 3, 12);
        lightingBudgetMs = clamp(getInt(props, "lighting-budget-ms", 15), 2, 50);
        entityActivationRange = clamp(getInt(props, "entity-activation-range", 32), 12, 64);
        asyncChunkSave = getBool(props, "async-chunk-save", true);
        pvp = getBool(props, "pvp", true);
        deathChest = getBool(props, "death-chest", true);
        timber = getBool(props, "timber", true);
        timberNeedsAxe = getBool(props, "timber-needs-axe", true);
        timberMaxLogs = clamp(getInt(props, "timber-max-logs", 128), 16, 256);
        autoSleepSkip = getBool(props, "auto-sleep-skip", true);

        dirty |= ensure(props, "view-distance", Integer.toString(viewDistance));
        dirty |= ensure(props, "lighting-budget-ms", Integer.toString(lightingBudgetMs));
        dirty |= ensure(props, "entity-activation-range", Integer.toString(entityActivationRange));
        dirty |= ensure(props, "async-chunk-save", Boolean.toString(asyncChunkSave));
        dirty |= ensure(props, "pvp", Boolean.toString(pvp));
        dirty |= ensure(props, "death-chest", Boolean.toString(deathChest));
        dirty |= ensure(props, "timber", Boolean.toString(timber));
        dirty |= ensure(props, "timber-needs-axe", Boolean.toString(timberNeedsAxe));
        dirty |= ensure(props, "timber-max-logs", Integer.toString(timberMaxLogs));
        dirty |= ensure(props, "auto-sleep-skip", Boolean.toString(autoSleepSkip));

        if (dirty && propsFile != null) {
            try (FileOutputStream out = new FileOutputStream(propsFile)) {
                props.store(out, "Minecraft Alpha 0.2.1 server properties (AlphaPT Server)");
            } catch (IOException e) {
                LOGGER.warning("[AlphaServer] Failed to update " + propsFile + ": " + e.getMessage());
            }
        }

        LOGGER.info("[AlphaServer] Config: view-distance=" + viewDistance
                + ", lighting-budget-ms=" + lightingBudgetMs
                + ", entity-activation-range=" + entityActivationRange
                + ", async-chunk-save=" + asyncChunkSave
                + ", pvp=" + pvp
                + ", death-chest=" + deathChest
                + ", timber=" + timber);
    }

    private static boolean ensure(Properties props, String key, String value) {
        if (!props.containsKey(key)) {
            props.setProperty(key, value);
            return true;
        }
        return false;
    }

    private static int getInt(Properties props, String key, int def) {
        String raw = props.getProperty(key);
        if (raw == null) return def;
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static boolean getBool(Properties props, String key, boolean def) {
        String raw = props.getProperty(key);
        if (raw == null) return def;
        return Boolean.parseBoolean(raw.trim());
    }

    public static int clamp(int v, int lo, int hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }
}
