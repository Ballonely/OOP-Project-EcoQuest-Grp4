package com.ecoquest.data;

import com.ecoquest.data.UserDatabase.Account;
import com.ecoquest.data.UserDatabase.LeaderboardEntry;
import com.ecoquest.net.Json;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Accounts, level progress and shop inventories kept on the EcoQuest server, so a cleaner can
 * log in from any device and everyone shares one leaderboard. Login returns a session token
 * that authorizes the later saves; it is kept in memory only.
 *
 * <p>Progress and inventory changes are sent in the background, in order, so the game never
 * waits on the network for them. Score and coin updates wait for the server's answer, because
 * the game shows the saved totals.
 */
public final class OnlineAccountStore implements AccountStore {
    /** A free Render instance takes about a minute to wake up after 15 idle minutes. */
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(90);
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(20);
    /** Keeps the server awake while the game is open, so saves never wait for a cold start. */
    private static final long HEARTBEAT_MINUTES = 10;
    private static final int SAVE_ATTEMPTS = 3;
    private static final String UNREACHABLE =
            "Could not reach the EcoQuest server. Check your internet connection, or play as a guest.";

    private final String baseUrl;
    private final ExecutorService saver = Executors.newSingleThreadExecutor(r -> daemon(r, "EcoQuest-Saver"));
    private final ScheduledExecutorService heartbeat =
            Executors.newSingleThreadScheduledExecutor(r -> daemon(r, "EcoQuest-Heartbeat"));

    private volatile String token;           // session of the logged-in cleaner
    private volatile String sessionUser;     // lower-case username the token belongs to
    private volatile Map<String, Object> loginProgress = Map.of();
    private volatile Map<String, Object> loginInventory;

    /** @param baseUrl the server address, e.g. {@code https://ecoquest-server.onrender.com} */
    public OnlineAccountStore(String baseUrl) {
        String url = baseUrl.trim();
        while (url.endsWith("/")) url = url.substring(0, url.length() - 1);
        URI uri = URI.create(url);
        boolean local = "localhost".equalsIgnoreCase(uri.getHost()) || "127.0.0.1".equals(uri.getHost());
        if (!"https".equalsIgnoreCase(uri.getScheme()) && !(local && "http".equalsIgnoreCase(uri.getScheme()))) {
            // passcodes are sent to the server, so they must never travel unencrypted
            throw new IllegalArgumentException("The EcoQuest server address must start with https:// ("
                    + "http:// is allowed only for localhost): " + url);
        }
        this.baseUrl = url;
        heartbeat.scheduleAtFixedRate(this::wakeUp, 0, HEARTBEAT_MINUTES, TimeUnit.MINUTES);
        Runtime.getRuntime().addShutdownHook(new Thread(this::flushSaves, "EcoQuest-SaveFlush"));
    }

    private static Thread daemon(Runnable r, String name) {
        Thread t = new Thread(r, name);
        t.setDaemon(true);
        return t;
    }

    /** Pings the server without waiting, so a sleeping free instance starts waking up. */
    public void wakeUp() {
        HttpURLConnection connection = null;
        try {
            connection = open("GET", "/health");
            connection.getResponseCode();
        } catch (IOException ignored) {
            // Login and save calls report connection problems to the player.
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    /** Waits until every save queued so far has been sent (or given up). For tests. */
    void awaitPendingSaves(long timeoutMillis) throws Exception {
        saver.submit(() -> { }).get(timeoutMillis, TimeUnit.MILLISECONDS);
    }

    /** Waits a few seconds for queued saves when the game closes. */
    private void flushSaves() {
        saver.shutdown();
        try {
            saver.awaitTermination(8, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // ------------------------------------------------------------------ accounts

    @Override
    public Account register(String username, String email, char[] password, CleanerRole role)
            throws AccountException, IOException {
        AccountRules.validateUsername(username);
        if (AccountRules.DEV_USERNAME.equalsIgnoreCase(username)) {
            throw new AccountValidationException("That username is reserved.");
        }
        String cleanEmail = email == null ? "" : email.trim();
        AccountRules.validateEmail(cleanEmail);
        AccountRules.validateNewPassword(password);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("username", username);
        body.put("email", cleanEmail);
        body.put("password", new String(password));
        body.put("role", (role == null ? CleanerRole.LITTER_PICKER : role).name());
        return startSession(call("POST", "/api/register", body, false));
    }

    @Override
    public Account login(String usernameOrEmail, char[] password)
            throws AccountException, IOException, GeneralSecurityException {
        String identifier = usernameOrEmail == null ? "" : usernameOrEmail.trim();
        if (identifier.indexOf('@') < 0) AccountRules.validateUsername(identifier);
        if (password == null || password.length == 0) {
            throw new AccountValidationException("Enter your password.");
        }
        Account developer = UserDatabase.developerLogin(identifier, password);
        if (developer != null) return developer;

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("identifier", identifier);
        body.put("password", new String(password));
        return startSession(call("POST", "/api/login", body, false));
    }

    @Override
    public Account resetPassword(String username, String email, char[] newPassword)
            throws AccountException, IOException {
        String cleanName = username == null ? "" : username.trim();
        String cleanEmail = email == null ? "" : email.trim();
        AccountRules.validateUsername(cleanName);
        AccountRules.validateEmail(cleanEmail);
        AccountRules.validateNewPassword(newPassword);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("username", cleanName);
        body.put("email", cleanEmail);
        body.put("password", new String(newPassword));
        return toAccount(Json.object(call("POST", "/api/reset-password", body, false), "account"));
    }

    private Account startSession(Map<String, Object> response) throws IOException {
        Account account = toAccount(Json.object(response, "account"));
        String newToken = Json.string(response, "token", "");
        if (newToken.isEmpty()) throw new IOException("The EcoQuest server sent no session.");
        loginProgress = Json.object(response, "progress");
        loginInventory = response.get("inventory") instanceof Map ? Json.object(response, "inventory") : null;
        sessionUser = account.getUsername().toLowerCase(Locale.ROOT);
        token = newToken;
        return account;
    }

    private static Account toAccount(Map<String, Object> json) throws IOException {
        String username = Json.string(json, "username", "");
        if (!AccountRules.isValidUsername(username)) throw new IOException("The EcoQuest server sent a bad account.");
        CleanerRole role;
        try {
            role = CleanerRole.parse(Json.string(json, "role", ""));
        } catch (IllegalArgumentException e) {
            role = CleanerRole.LITTER_PICKER;
        }
        return Account.online(username, Math.max(0, Json.integer(json, "score", 0)),
                Math.max(0, Json.integer(json, "money", 0)), Json.string(json, "email", ""), role);
    }

    // ------------------------------------------------------------------ leaderboard

    @Override
    public int getCleanliness() throws IOException {
        return Json.integer(callQuietly("GET", "/api/stats", null), "cleanliness", 0);
    }

    @Override
    public List<LeaderboardEntry> getLeaderboard() throws IOException {
        List<LeaderboardEntry> entries = new ArrayList<>();
        for (Object row : Json.array(callQuietly("GET", "/api/leaderboard", null), "entries")) {
            if (!(row instanceof Map)) continue;
            @SuppressWarnings("unchecked")
            Map<String, Object> e = (Map<String, Object>) row;
            CleanerRole role;
            try {
                role = CleanerRole.parse(Json.string(e, "role", ""));
            } catch (IllegalArgumentException ex) {
                role = CleanerRole.LITTER_PICKER;
            }
            entries.add(new LeaderboardEntry(Json.string(e, "username", "?"), role,
                    Json.integer(e, "score", 0), Json.integer(e, "stars", 0), Json.integer(e, "cleared", 0)));
        }
        return entries;
    }

    // ------------------------------------------------------------------ score and coins

    @Override
    public Account updateProgress(String username, int scoreEarned, int money)
            throws AccountNotFoundException, IOException {
        if (scoreEarned < 0 || money < 0) {
            throw new IllegalArgumentException("Score and money must not be negative.");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("scoreEarned", scoreEarned);
        body.put("money", money);
        return toAccount(Json.object(callSaving("POST", "/api/score", body), "account"));
    }

    @Override
    public Account updateBalance(String username, int money) throws AccountNotFoundException, IOException {
        if (money < 0) throw new IllegalArgumentException("Money must not be negative.");
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("money", money);
        return toAccount(Json.object(callSaving("POST", "/api/balance", body), "account"));
    }

    // ------------------------------------------------------------------ progress and inventory

    @Override
    public LevelProgress loadProgress(Account account) {
        if (account == null || account.isGuest()) return LevelProgress.load(account);
        Map<String, Object> p = isSessionOf(account) ? loginProgress : Map.of();
        // The server keeps the best of what it has and what is sent, so even a progress object
        // that started empty can never erase stars already saved.
        return LevelProgress.restore(ints(Json.array(p, "stars")), ints(Json.array(p, "best")),
                Json.integer(p, "tutorial", 0), Json.integer(p, "story", 0), this::queueProgressSave);
    }

    @Override
    public ShopInventory loadInventory(Account account) {
        if (account == null || account.isGuest()) return ShopInventory.load(account);
        Map<String, Object> inv = isSessionOf(account) ? loginInventory : null;
        if (inv == null) {
            // Saving a blank inventory over the real one would lose purchases, so keep it unsaved.
            System.err.println("No inventory came with the login; shop changes will not be saved.");
            return ShopInventory.inMemory();
        }
        List<String> owned = new ArrayList<>();
        for (Object id : Json.array(inv, "owned")) if (id instanceof String) owned.add((String) id);
        return ShopInventory.restore(owned, Json.string(inv, "equippedBag", ""),
                Json.integer(inv, "shoes", 0), Json.integer(inv, "gloves", 0), Json.integer(inv, "stamina", 0),
                Json.integer(inv, "potions", 0), Json.integer(inv, "scanners", 0), this::queueInventorySave);
    }

    @Override
    public boolean isOnline() {
        return true;
    }

    private boolean isSessionOf(Account account) {
        return sessionUser != null && sessionUser.equals(account.getUsername().toLowerCase(Locale.ROOT));
    }

    private static int[] ints(List<Object> values) {
        int[] out = new int[values.size()];
        for (int i = 0; i < out.length; i++) {
            Object v = values.get(i);
            out[i] = v instanceof Long ? (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, (Long) v)) : 0;
        }
        return out;
    }

    private void queueProgressSave(LevelProgress progress) {
        Map<String, Object> body = new LinkedHashMap<>();   // snapshot now, on the game's thread
        body.put("stars", progress.starsSnapshot());
        body.put("best", progress.bestSnapshot());
        body.put("tutorial", progress.tutorialState());
        body.put("story", progress.storyMask());
        queueSave("PUT", "/api/progress", body);
    }

    private void queueInventorySave(ShopInventory inventory) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("owned", new ArrayList<>(inventory.getOwned()));
        body.put("equippedBag", inventory.getEquippedBag());
        body.put("shoes", inventory.getShoesLevel());
        body.put("gloves", inventory.getGlovesLevel());
        body.put("stamina", inventory.getStaminaLevel());
        body.put("potions", inventory.getPotions());
        body.put("scanners", inventory.getScanners());
        queueSave("PUT", "/api/inventory", body);
    }

    private void queueSave(String method, String path, Map<String, Object> body) {
        if (saver.isShutdown()) return;
        saver.execute(() -> {
            for (int attempt = 1; attempt <= SAVE_ATTEMPTS; attempt++) {
                try {
                    call(method, path, body, true);
                    return;
                } catch (AccountException e) {
                    System.err.println("The server refused to save " + path + ": " + e.getMessage());
                    return;   // retrying would be refused again
                } catch (IOException e) {
                    System.err.println("Could not save " + path + " (attempt " + attempt + "): " + e.getMessage());
                    try {
                        Thread.sleep(2000L * attempt);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
            }
        });
    }

    // ------------------------------------------------------------------ HTTP

    /** A call whose account problems (e.g. an expired session) are reported as save failures. */
    private Map<String, Object> callSaving(String method, String path, Map<String, Object> body)
            throws AccountNotFoundException, IOException {
        try {
            return call(method, path, body, true);
        } catch (AccountNotFoundException e) {
            throw e;
        } catch (AccountException e) {
            throw new IOException(e.getMessage(), e);
        }
    }

    private Map<String, Object> callQuietly(String method, String path, Map<String, Object> body)
            throws IOException {
        try {
            return call(method, path, body, false);
        } catch (AccountException e) {
            throw new IOException(e.getMessage(), e);
        }
    }

    private Map<String, Object> call(String method, String path, Map<String, Object> body, boolean auth)
            throws AccountException, IOException {
        HttpURLConnection connection = null;
        int status;
        String responseBody;
        try {
            connection = open(method, path);
            if (auth) {
                String session = token;
                if (session == null) throw new IOException("You are not logged in to the EcoQuest server.");
                connection.setRequestProperty("Authorization", "Bearer " + session);
            }
            if (body != null) {
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                connection.setDoOutput(true);
                byte[] payload = Json.write(body).getBytes(StandardCharsets.UTF_8);
                try (var output = connection.getOutputStream()) {
                    output.write(payload);
                }
            }
            status = connection.getResponseCode();
            InputStream stream = status >= 400 ? connection.getErrorStream() : connection.getInputStream();
            try (stream) {
                responseBody = stream == null ? "" : new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            }
        } catch (IOException e) {
            throw new IOException(UNREACHABLE, e);
        } finally {
            if (connection != null) connection.disconnect();
        }

        Map<String, Object> json;
        try {
            json = Json.parseObject(responseBody);
        } catch (IllegalArgumentException e) {
            // e.g. a hosting error page while the server is starting or redeploying
            throw new IOException("The EcoQuest server is not available right now (HTTP "
                    + status + "). Try again in a minute.");
        }
        if (status >= 200 && status < 300) return json;

        String message = Json.string(json, "error", "The EcoQuest server could not complete that (HTTP " + status + ").");
        switch (Json.string(json, "kind", "")) {
            case "validation":
            case "rate_limited":
                throw new AccountValidationException(message);
            case "auth":
                throw new AuthenticationException(message);
            case "not_found":
                throw new AccountNotFoundException(sessionUser == null ? "?" : sessionUser);
            default:
                throw new IOException(message);
        }
    }

    private HttpURLConnection open(String method, String path) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(baseUrl + path).openConnection();
        connection.setRequestMethod(method);
        connection.setConnectTimeout((int) CONNECT_TIMEOUT.toMillis());
        connection.setReadTimeout((int) REQUEST_TIMEOUT.toMillis());
        connection.setRequestProperty("Accept", "application/json");
        return connection;
    }
}
