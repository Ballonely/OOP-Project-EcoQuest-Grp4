package com.ecoquest.util;

import java.util.prefs.Preferences;

/**
 * Small saved settings (audio, gameplay options, the remembered cleaner ID) kept in the Java
 * preference store. The store can be unavailable: a locked-down registry, a sandbox without the
 * "preferences" permission, or a node removed by another program. Reads then return the
 * default and writes are skipped, so the setting just does not survive a restart. Every such
 * failure is handled here, in one place, instead of a broad catch at each call site.
 */
public final class SettingsStore {

    private final String name;
    private final Preferences node;   // null when the store could not be opened

    private SettingsStore(String name, Preferences node) {
        this.name = name;
        this.node = node;
    }

    /** The preference node of {@code type}'s package. */
    public static SettingsStore forPackageOf(Class<?> type) {
        try {
            return new SettingsStore(type.getPackageName(), Preferences.userNodeForPackage(type));
        } catch (SecurityException e) {
            warn(type.getPackageName(), "open", e);
            return new SettingsStore(type.getPackageName(), null);
        }
    }

    /** A preference node by absolute path, such as {@code "/com/ecoquest/level1"}. */
    public static SettingsStore atPath(String path) {
        try {
            return new SettingsStore(path, Preferences.userRoot().node(path));
        } catch (SecurityException | IllegalStateException e) {
            warn(path, "open", e);
            return new SettingsStore(path, null);
        }
    }

    public boolean getBoolean(String key, boolean fallback) {
        if (node == null) return fallback;
        try {
            return node.getBoolean(key, fallback);
        } catch (SecurityException | IllegalStateException e) {
            warn(name, "read " + key, e);
            return fallback;
        }
    }

    public int getInt(String key, int fallback) {
        if (node == null) return fallback;
        try {
            return node.getInt(key, fallback);
        } catch (SecurityException | IllegalStateException e) {
            warn(name, "read " + key, e);
            return fallback;
        }
    }

    public String get(String key, String fallback) {
        if (node == null) return fallback;
        try {
            return node.get(key, fallback);
        } catch (SecurityException | IllegalStateException e) {
            warn(name, "read " + key, e);
            return fallback;
        }
    }

    public void putBoolean(String key, boolean value) {
        write(key, () -> node.putBoolean(key, value));
    }

    public void putInt(String key, int value) {
        write(key, () -> node.putInt(key, value));
    }

    public void put(String key, String value) {
        write(key, () -> node.put(key, value));
    }

    public void remove(String key) {
        write(key, () -> node.remove(key));
    }

    private void write(String key, Runnable action) {
        if (node == null) return;
        try {
            action.run();
        } catch (SecurityException | IllegalStateException e) {
            warn(name, "save " + key, e);
        }
    }

    private static void warn(String node, String action, RuntimeException e) {
        System.err.println("Settings store " + node + ": could not " + action + " (" + e.getMessage() + ")");
    }
}
