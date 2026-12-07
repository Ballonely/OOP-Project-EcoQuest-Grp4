package com.ecoquest.util;

/**
 * A file the game cannot run without (a level map, a sprite sheet) is missing or unreadable.
 * Unchecked on purpose: it means the install is broken, not that the player did something wrong.
 */
public final class AssetLoadException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    private final String path;

    public AssetLoadException(String path, String reason) {
        super("Could not load " + path + ": " + reason);
        this.path = path;
    }

    public AssetLoadException(String path, Throwable cause) {
        super("Could not load " + path + ": " + cause.getMessage(), cause);
        this.path = path;
    }

    /** The asset path, relative to the game folder. */
    public String getPath() {
        return path;
    }
}
