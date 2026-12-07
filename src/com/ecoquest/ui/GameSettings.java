package com.ecoquest.ui;

import com.ecoquest.util.SettingsStore;

/**
 * Gameplay options shared by the main-menu Settings screen and the in-game pause menu. Saved with
 * java.util.prefs, so they survive restarts. Audio options live in {@link SoundFx}.
 */
public final class GameSettings {
    /** Same preference node the pause menu used before, so earlier choices are kept. */
    private static final String NODE = "/com/ecoquest/level1";
    private static final String PREF_SHAKE = "screenShake", PREF_KEY_HINTS = "keyHints";
    private static final SettingsStore STORE = SettingsStore.atPath(NODE);

    private static volatile boolean screenShake = load(PREF_SHAKE, true);
    private static volatile boolean keyHints = load(PREF_KEY_HINTS, true);

    private GameSettings() {
    }

    /** Shake the screen on big hits (boss slams, explosions). */
    public static boolean screenShake() { return screenShake; }

    /** Show the control reminder in the corner of the HUD. */
    public static boolean keyHints() { return keyHints; }

    public static void setScreenShake(boolean on) { screenShake = save(PREF_SHAKE, on); }

    public static void setKeyHints(boolean on) { keyHints = save(PREF_KEY_HINTS, on); }

    private static boolean load(String key, boolean fallback) {
        return STORE.getBoolean(key, fallback);
    }

    private static boolean save(String key, boolean value) {
        STORE.putBoolean(key, value);   // skipped if the store is unavailable: the setting just won't persist
        return value;
    }
}
