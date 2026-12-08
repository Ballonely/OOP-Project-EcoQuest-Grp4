package com.ecoquest.net;

/**
 * Where the game finds the EcoQuest server. While the address is empty, accounts and progress
 * are kept in files on this PC (the original offline behaviour).
 *
 * <p>The address is taken from, in order: the {@code -Decoquest.server=...} JVM option, the
 * {@code ECOQUEST_SERVER} environment variable, then {@link #DEFAULT_URL}. The value
 * {@code local} forces the local files even when a default is set.
 */
public final class ServerConfig {
    /**
     * The deployed server, e.g. {@code "https://ecoquest-server.onrender.com"}. Set this once the
     * server is live on Render, so every copy of the game uses it without extra setup.
     */
    public static final String DEFAULT_URL = "https://ecoquest-server-9727.onrender.com";

    private ServerConfig() { }

    /** The server address without a trailing slash, or "" for local files. */
    public static String url() {
        String url = System.getProperty("ecoquest.server");
        if (url == null || url.isBlank()) url = System.getenv("ECOQUEST_SERVER");
        if (url == null || url.isBlank()) url = DEFAULT_URL;
        url = url.trim();
        if (url.equalsIgnoreCase("local")) return "";
        while (url.endsWith("/")) url = url.substring(0, url.length() - 1);
        return url;
    }
}
