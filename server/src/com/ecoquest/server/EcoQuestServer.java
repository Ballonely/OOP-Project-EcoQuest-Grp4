package com.ecoquest.server;

import com.ecoquest.data.AccountRules;
import com.ecoquest.data.AccountValidationException;
import com.ecoquest.data.CleanerRole;
import com.ecoquest.net.Json;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Array;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

/**
 * The EcoQuest online server: accounts, sessions, level progress, shop inventories and the
 * shared leaderboard, stored in PostgreSQL and served as a small JSON API.
 *
 * <p>Configuration (environment variables): {@code DATABASE_URL} (required) and {@code PORT}
 * (Render sets it; 8080 otherwise). Run on Render with {@code server/Dockerfile}.
 */
public final class EcoQuestServer {
    private static final int MAX_BODY_BYTES = 16 * 1024;
    /** Largest score one run can add; a cleared level scores a few hundred to a few thousand. */
    static final int MAX_SCORE_PER_RUN = 50_000;
    static final int MAX_MONEY = 10_000_000;
    private static final int LEVELS = 5;
    private static final int MAX_ITEMS = 64;
    private static final int MAX_UPGRADE = 5;
    private static final int MAX_POTIONS = 5;
    private static final int MAX_SCANNERS = 5;
    private static final int LEADERBOARD_SIZE = 500;
    private static final Duration SESSION_LIFETIME = Duration.ofDays(30);
    private static final Pattern ITEM_ID = Pattern.compile("[A-Za-z0-9_]{1,40}");

    private final Database db;
    private final SecureRandom random = new SecureRandom();
    /** Hashed for unknown cleaners too, so a login takes as long whether the ID exists or not. */
    private final byte[] dummySalt = new byte[AccountRules.SALT_BYTES];
    /**
     * Any account request, per network address. Generous, because a whole classroom can share one
     * public address; {@link #failuresPerAccount} is what stops passcode guessing.
     */
    private final RateLimiter requestsPerAddress = new RateLimiter(120, Duration.ofMinutes(1).toMillis());
    /** Wrong passcodes (or reset answers) per cleaner, against guessing one account's passcode. */
    private final RateLimiter failuresPerAccount = new RateLimiter(10, Duration.ofMinutes(15).toMillis());

    EcoQuestServer(Database db) {
        this.db = db;
        random.nextBytes(dummySalt);
    }

    public static void main(String[] args) throws Exception {
        String databaseUrl = System.getenv("DATABASE_URL");
        if (databaseUrl == null || databaseUrl.isBlank()) {
            System.err.println("Set the DATABASE_URL environment variable to your PostgreSQL connection string.");
            System.exit(1);
        }
        String portText = System.getenv("PORT");
        int port = portText == null || portText.isBlank() ? 8080 : Integer.parseInt(portText.trim());

        Database db = new Database(databaseUrl, 4);
        db.createSchema();
        EcoQuestServer app = new EcoQuestServer(db);

        HttpServer server = HttpServer.create(new InetSocketAddress(port), 64);
        server.createContext("/", app::handle);
        server.setExecutor(Executors.newFixedThreadPool(8));
        server.start();
        System.out.println("EcoQuest server listening on port " + port);
    }

    // ------------------------------------------------------------------ routing

    void handle(HttpExchange exchange) {
        try {
            String route = exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath();
            if (route.equals("HEAD /health") || route.equals("HEAD /")) {
                exchange.sendResponseHeaders(200, -1);
                return;
            }
            Object result;
            switch (route) {
                case "GET /":
                case "GET /health": result = Map.of("ok", true, "service", "ecoquest"); break;
                case "POST /api/register": result = register(exchange); break;
                case "POST /api/login": result = login(exchange); break;
                case "POST /api/reset-password": result = resetPassword(exchange); break;
                case "GET /api/leaderboard": result = leaderboard(); break;
                case "GET /api/stats": result = Map.of("cleanliness", cleanliness()); break;
                case "POST /api/score": result = score(exchange); break;
                case "POST /api/balance": result = balance(exchange); break;
                case "PUT /api/progress": result = saveProgress(exchange); break;
                case "PUT /api/inventory": result = saveInventory(exchange); break;
                default: throw new ApiException(404, "bad_request", "Unknown request: " + route);
            }
            send(exchange, 200, result);
        } catch (ApiException e) {
            send(exchange, e.status, Map.of("error", e.getMessage(), "kind", e.kind));
        } catch (SQLException e) {
            System.err.println("Database error: " + e);
            send(exchange, 503, Map.of("error",
                    "The EcoQuest database is not available right now. Try again in a minute.", "kind", "server"));
        } catch (Exception e) {
            System.err.println("Unexpected error: " + e);
            e.printStackTrace();
            send(exchange, 500, Map.of("error", "The EcoQuest server hit an error. Try again.", "kind", "server"));
        } finally {
            exchange.close();
        }
    }

    private static void send(HttpExchange exchange, int status, Object body) {
        try {
            byte[] bytes = Json.write(body).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
            exchange.getResponseHeaders().set("Cache-Control", "no-store");
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        } catch (IOException e) {
            // the player disconnected; nothing left to tell them
        }
    }

    private static Map<String, Object> readBody(HttpExchange exchange) throws ApiException, IOException {
        byte[] bytes;
        try (InputStream in = exchange.getRequestBody()) {
            bytes = in.readNBytes(MAX_BODY_BYTES + 1);
        }
        if (bytes.length > MAX_BODY_BYTES) throw new ApiException(413, "bad_request", "Request too large.");
        try {
            return Json.parseObject(new String(bytes, StandardCharsets.UTF_8));
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("The request is not valid JSON.");
        }
    }

    private static String clientAddress(HttpExchange exchange) {
        String forwarded = exchange.getRequestHeaders().getFirst("X-Forwarded-For");   // set by Render's proxy
        if (forwarded != null && !forwarded.isBlank()) return forwarded.split(",")[0].trim();
        return exchange.getRemoteAddress().getAddress().getHostAddress();
    }

    private void limitAddress(HttpExchange exchange) throws ApiException {
        if (!requestsPerAddress.tryHit(clientAddress(exchange))) {
            throw new ApiException(429, "rate_limited", "Too many attempts. Wait a minute and try again.");
        }
    }

    // ------------------------------------------------------------------ accounts

    private Map<String, Object> register(HttpExchange exchange) throws Exception {
        limitAddress(exchange);
        Map<String, Object> body = readBody(exchange);
        String username = Json.string(body, "username", "").trim();
        String email = Json.string(body, "email", "").trim();
        char[] password = Json.string(body, "password", "").toCharArray();
        try {
            AccountRules.validateUsername(username);
            if (AccountRules.DEV_USERNAME.equalsIgnoreCase(username)) {
                throw new AccountValidationException("That username is reserved.");
            }
            AccountRules.validateEmail(email);
            AccountRules.validateNewPassword(password);
        } catch (AccountValidationException e) {
            throw ApiException.validation(e.getMessage());
        }
        CleanerRole role;
        try {
            role = CleanerRole.valueOf(Json.string(body, "role", "LITTER_PICKER").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw ApiException.validation("Pick a starter role.");
        }

        byte[] salt = new byte[AccountRules.SALT_BYTES];
        random.nextBytes(salt);
        byte[] hash;
        try {
            hash = AccountRules.hashPassword(password, salt);
        } finally {
            Arrays.fill(password, '\0');
        }

        return db.transaction(c -> {
            long id;
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO players (username, username_key, email, email_key, salt, password_hash, role, money)"
                            + " VALUES (?, ?, ?, ?, ?, ?, ?, ?) RETURNING id")) {
                ps.setString(1, username);
                ps.setString(2, username.toLowerCase(Locale.ROOT));
                ps.setString(3, email);
                ps.setString(4, email.toLowerCase(Locale.ROOT));
                ps.setBytes(5, salt);
                ps.setBytes(6, hash);
                ps.setString(7, role.name());
                ps.setInt(8, AccountRules.STARTER_BONUS);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    id = rs.getLong(1);
                }
            } catch (SQLException e) {
                if ("23505".equals(e.getSQLState())) {   // unique_violation
                    String which = String.valueOf(e.getMessage());
                    throw new ApiException(409, "validation", which.contains("players_email_unique")
                            ? "That email is already registered." : "That username is already registered.");
                }
                throw e;
            }
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO inventories (player_id) VALUES (?)")) {
                ps.setLong(1, id);
                ps.executeUpdate();
            }
            return startSession(c, id);
        });
    }

    private Map<String, Object> login(HttpExchange exchange) throws Exception {
        limitAddress(exchange);
        Map<String, Object> body = readBody(exchange);
        String identifier = Json.string(body, "identifier", "").trim();
        char[] password = Json.string(body, "password", "").toCharArray();
        boolean byEmail = identifier.indexOf('@') >= 0;
        try {
            if (!byEmail) AccountRules.validateUsername(identifier);
        } catch (AccountValidationException e) {
            throw ApiException.validation(e.getMessage());
        }
        if (password.length == 0) throw ApiException.validation("Enter your password.");
        String key = identifier.toLowerCase(Locale.ROOT);
        if (failuresPerAccount.isLimited("login:" + key)) {
            throw new ApiException(429, "rate_limited",
                    "Too many wrong passcodes for that cleaner. Wait 15 minutes and try again.");
        }

        Object[] row = db.read(c -> {
            try (PreparedStatement ps = c.prepareStatement("SELECT id, salt, password_hash FROM players WHERE "
                    + (byEmail ? "email_key" : "username_key") + " = ?")) {
                ps.setString(1, key);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? new Object[] {rs.getLong(1), rs.getBytes(2), rs.getBytes(3)} : null;
                }
            }
        });
        byte[] computed;
        try {
            computed = AccountRules.hashPassword(password, row == null ? dummySalt : (byte[]) row[1]);
        } finally {
            Arrays.fill(password, '\0');
        }
        if (row == null || !MessageDigest.isEqual((byte[]) row[2], computed)) {
            failuresPerAccount.hit("login:" + key);
            throw new ApiException(401, "auth", "Invalid username or password.");
        }
        long id = (Long) row[0];
        return db.transaction(c -> {
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM sessions WHERE expires_at < now()")) {
                ps.executeUpdate();
            }
            return startSession(c, id);
        });
    }

    private Map<String, Object> resetPassword(HttpExchange exchange) throws Exception {
        limitAddress(exchange);
        Map<String, Object> body = readBody(exchange);
        String username = Json.string(body, "username", "").trim();
        String email = Json.string(body, "email", "").trim();
        char[] password = Json.string(body, "password", "").toCharArray();
        try {
            AccountRules.validateUsername(username);
            AccountRules.validateEmail(email);
            AccountRules.validateNewPassword(password);
        } catch (AccountValidationException e) {
            throw ApiException.validation(e.getMessage());
        }
        String key = username.toLowerCase(Locale.ROOT);
        if (failuresPerAccount.isLimited("reset:" + key)) {
            throw new ApiException(429, "rate_limited", "Too many attempts for that cleaner. Wait 15 minutes and try again.");
        }

        byte[] salt = new byte[AccountRules.SALT_BYTES];
        random.nextBytes(salt);
        byte[] hash;
        try {
            hash = AccountRules.hashPassword(password, salt);
        } finally {
            Arrays.fill(password, '\0');
        }
        try {
            return db.transaction(c -> {
                long id;
                try (PreparedStatement ps = c.prepareStatement(
                        "SELECT id FROM players WHERE username_key = ? AND email_key = ? FOR UPDATE")) {
                    ps.setString(1, key);
                    ps.setString(2, email.toLowerCase(Locale.ROOT));
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) throw new ApiException(401, "auth", "No cleaner matches that ID and email.");
                        id = rs.getLong(1);
                    }
                }
                try (PreparedStatement ps = c.prepareStatement(
                        "UPDATE players SET salt = ?, password_hash = ? WHERE id = ?")) {
                    ps.setBytes(1, salt);
                    ps.setBytes(2, hash);
                    ps.setLong(3, id);
                    ps.executeUpdate();
                }
                // Sign out every device that used the old passcode.
                try (PreparedStatement ps = c.prepareStatement("DELETE FROM sessions WHERE player_id = ?")) {
                    ps.setLong(1, id);
                    ps.executeUpdate();
                }
                return Map.of("account", account(c, id));
            });
        } catch (ApiException e) {
            if ("auth".equals(e.kind)) failuresPerAccount.hit("reset:" + key);
            throw e;
        }
    }

    /** Creates a session and returns everything the game needs after logging in. */
    private Map<String, Object> startSession(Connection c, long playerId) throws SQLException, ApiException {
        byte[] tokenBytes = new byte[32];
        random.nextBytes(tokenBytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO sessions (token_hash, player_id, expires_at) VALUES (?, ?, ?)")) {
            ps.setBytes(1, sha256(token));
            ps.setLong(2, playerId);
            ps.setTimestamp(3, Timestamp.from(Instant.now().plus(SESSION_LIFETIME)));
            ps.executeUpdate();
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("token", token);
        out.put("account", account(c, playerId));
        out.put("progress", progress(c, playerId));
        out.put("inventory", inventory(c, playerId));
        return out;
    }

    /** The player behind the request's session token. */
    private long authenticate(HttpExchange exchange) throws SQLException, ApiException {
        String header = exchange.getRequestHeaders().getFirst("Authorization");
        if (header == null || !header.startsWith("Bearer ") || header.length() > 200) {
            throw new ApiException(401, "session", "Log in to save your progress.");
        }
        byte[] tokenHash = sha256(header.substring(7).trim());
        Long id = db.read(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT player_id FROM sessions WHERE token_hash = ? AND expires_at > now()")) {
                ps.setBytes(1, tokenHash);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? rs.getLong(1) : null;
                }
            }
        });
        if (id == null) throw new ApiException(401, "session", "Your session expired. Log in again to keep saving.");
        return id;
    }

    private static byte[] sha256(String text) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);   // every Java runtime has SHA-256
        }
    }

    // ------------------------------------------------------------------ leaderboard

    private Map<String, Object> leaderboard() throws SQLException, ApiException {
        List<Object> entries = db.read(c -> {
            List<Object> rows = new ArrayList<>();
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT p.username, p.role, p.score,"
                            + " COALESCE(SUM(lp.stars), 0) AS stars,"
                            + " COUNT(lp.level) FILTER (WHERE lp.stars > 0) AS cleared"
                            + " FROM players p LEFT JOIN level_progress lp ON lp.player_id = p.id"
                            + " GROUP BY p.id"
                            + " ORDER BY p.score DESC, stars DESC, lower(p.username)"
                            + " LIMIT " + LEADERBOARD_SIZE)) {
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> row = new LinkedHashMap<>();
                        row.put("username", rs.getString("username"));
                        row.put("role", rs.getString("role"));
                        row.put("score", rs.getInt("score"));
                        row.put("stars", rs.getInt("stars"));
                        row.put("cleared", rs.getInt("cleared"));
                        rows.add(row);
                    }
                }
            }
            return rows;
        });
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("cleanliness", cleanliness());
        out.put("entries", entries);
        return out;
    }

    private int cleanliness() throws SQLException, ApiException {
        long total = db.read(c -> {
            try (PreparedStatement ps = c.prepareStatement("SELECT COALESCE(SUM(score), 0) FROM players");
                 ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        });
        return (int) Math.min(100, AccountRules.CLEANLINESS_BASE + total / AccountRules.POINTS_PER_CLEANLINESS_PERCENT);
    }

    // ------------------------------------------------------------------ score and coins

    private Map<String, Object> score(HttpExchange exchange) throws Exception {
        long id = authenticate(exchange);
        Map<String, Object> body = readBody(exchange);
        int earned = requireInt(body, "scoreEarned", 0, MAX_SCORE_PER_RUN);
        int money = requireInt(body, "money", 0, MAX_MONEY);
        return db.read(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "UPDATE players SET score = LEAST(score::BIGINT + ?, 2147483647)::INTEGER, money = ? WHERE id = ?")) {
                ps.setInt(1, earned);
                ps.setInt(2, money);
                ps.setLong(3, id);
                if (ps.executeUpdate() == 0) throw new ApiException(404, "not_found", "That account no longer exists.");
            }
            return Map.of("account", account(c, id));
        });
    }

    private Map<String, Object> balance(HttpExchange exchange) throws Exception {
        long id = authenticate(exchange);
        Map<String, Object> body = readBody(exchange);
        int money = requireInt(body, "money", 0, MAX_MONEY);
        return db.read(c -> {
            try (PreparedStatement ps = c.prepareStatement("UPDATE players SET money = ? WHERE id = ?")) {
                ps.setInt(1, money);
                ps.setLong(2, id);
                if (ps.executeUpdate() == 0) throw new ApiException(404, "not_found", "That account no longer exists.");
            }
            return Map.of("account", account(c, id));
        });
    }

    private static int requireInt(Map<String, Object> body, String key, int min, int max) throws ApiException {
        Object value = body.get(key);
        if (!(value instanceof Long) || (Long) value < min || (Long) value > max) {
            throw ApiException.validation(key + " must be a whole number from " + min + " to " + max + ".");
        }
        return (int) (long) (Long) value;
    }

    // ------------------------------------------------------------------ progress and inventory

    /**
     * Saves level progress. Stars, best cleanliness, tutorial state and seen story scenes only
     * ever go up, so a stale or empty copy from another device can never erase progress.
     */
    private Map<String, Object> saveProgress(HttpExchange exchange) throws Exception {
        long id = authenticate(exchange);
        Map<String, Object> body = readBody(exchange);
        List<Object> stars = Json.array(body, "stars");
        List<Object> best = Json.array(body, "best");
        int tutorial = clamp(Json.integer(body, "tutorial", 0), 0, 2);
        int story = Json.integer(body, "story", 0) & 0xFFFF;
        return db.transaction(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO level_progress (player_id, level, stars, best) VALUES (?, ?, ?, ?)"
                            + " ON CONFLICT (player_id, level) DO UPDATE SET"
                            + " stars = GREATEST(level_progress.stars, EXCLUDED.stars),"
                            + " best = GREATEST(level_progress.best, EXCLUDED.best)")) {
                boolean any = false;
                for (int level = 0; level < LEVELS; level++) {
                    int s = clamp(intAt(stars, level, 0), 0, 3);
                    int b = clamp(intAt(best, level, -1), -1, 100);
                    if (s == 0 && b == -1) continue;   // never played: nothing to keep
                    ps.setLong(1, id);
                    ps.setInt(2, level);
                    ps.setInt(3, s);
                    ps.setInt(4, b);
                    ps.addBatch();
                    any = true;
                }
                if (any) ps.executeBatch();
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "UPDATE players SET tutorial = GREATEST(tutorial, ?), story = story | ? WHERE id = ?")) {
                ps.setInt(1, tutorial);
                ps.setInt(2, story);
                ps.setLong(3, id);
                ps.executeUpdate();
            }
            return Map.of("progress", progress(c, id));
        });
    }

    private Map<String, Object> saveInventory(HttpExchange exchange) throws Exception {
        long id = authenticate(exchange);
        Map<String, Object> body = readBody(exchange);
        Set<String> owned = new LinkedHashSet<>();
        for (Object item : Json.array(body, "owned")) {
            if (!(item instanceof String) || !ITEM_ID.matcher((String) item).matches()) {
                throw ApiException.validation("Unknown shop item.");
            }
            owned.add((String) item);
        }
        if (owned.size() > MAX_ITEMS) throw ApiException.validation("Too many shop items.");
        String equipped = Json.string(body, "equippedBag", "");
        if (!owned.contains(equipped)) equipped = "";
        String equippedBag = equipped;
        return db.read(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO inventories (player_id, owned, equipped_bag, shoes, gloves, stamina, potions, scanners)"
                            + " VALUES (?, ?, ?, ?, ?, ?, ?, ?)"
                            + " ON CONFLICT (player_id) DO UPDATE SET owned = EXCLUDED.owned,"
                            + " equipped_bag = EXCLUDED.equipped_bag, shoes = EXCLUDED.shoes,"
                            + " gloves = EXCLUDED.gloves, stamina = EXCLUDED.stamina,"
                            + " potions = EXCLUDED.potions, scanners = EXCLUDED.scanners")) {
                ps.setLong(1, id);
                ps.setArray(2, c.createArrayOf("text", owned.toArray()));
                ps.setString(3, equippedBag);
                ps.setInt(4, clamp(Json.integer(body, "shoes", 0), 0, MAX_UPGRADE));
                ps.setInt(5, clamp(Json.integer(body, "gloves", 0), 0, MAX_UPGRADE));
                ps.setInt(6, clamp(Json.integer(body, "stamina", 0), 0, MAX_UPGRADE));
                ps.setInt(7, clamp(Json.integer(body, "potions", 0), 0, MAX_POTIONS));
                ps.setInt(8, clamp(Json.integer(body, "scanners", 0), 0, MAX_SCANNERS));
                ps.executeUpdate();
            }
            return Map.of("inventory", inventory(c, id));
        });
    }

    private static int intAt(List<Object> values, int index, int fallback) {
        if (index >= values.size() || !(values.get(index) instanceof Long)) return fallback;
        long v = (Long) values.get(index);
        return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, v));
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    // ------------------------------------------------------------------ reading rows as JSON

    private static Map<String, Object> account(Connection c, long id) throws SQLException, ApiException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT username, email, role, score, money FROM players WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new ApiException(404, "not_found", "That account no longer exists.");
                Map<String, Object> out = new LinkedHashMap<>();
                out.put("username", rs.getString("username"));
                out.put("email", rs.getString("email"));
                out.put("role", rs.getString("role"));
                out.put("score", rs.getInt("score"));
                out.put("money", rs.getInt("money"));
                return out;
            }
        }
    }

    private static Map<String, Object> progress(Connection c, long id) throws SQLException {
        int[] stars = new int[LEVELS];
        int[] best = new int[LEVELS];
        Arrays.fill(best, -1);
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT level, stars, best FROM level_progress WHERE player_id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    int level = rs.getInt(1);
                    if (level < 0 || level >= LEVELS) continue;
                    stars[level] = rs.getInt(2);
                    best[level] = rs.getInt(3);
                }
            }
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("stars", stars);
        out.put("best", best);
        try (PreparedStatement ps = c.prepareStatement("SELECT tutorial, story FROM players WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    out.put("tutorial", rs.getInt(1));
                    out.put("story", rs.getInt(2));
                }
            }
        }
        return out;
    }

    private static Map<String, Object> inventory(Connection c, long id) throws SQLException {
        Map<String, Object> out = new LinkedHashMap<>();
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT owned, equipped_bag, shoes, gloves, stamina, potions, scanners FROM inventories WHERE player_id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                List<Object> owned = new ArrayList<>();
                if (rs.next()) {
                    Array array = rs.getArray("owned");
                    if (array != null) owned.addAll(Arrays.asList((Object[]) array.getArray()));
                    out.put("owned", owned);
                    out.put("equippedBag", rs.getString("equipped_bag"));
                    out.put("shoes", rs.getInt("shoes"));
                    out.put("gloves", rs.getInt("gloves"));
                    out.put("stamina", rs.getInt("stamina"));
                    out.put("potions", rs.getInt("potions"));
                    out.put("scanners", rs.getInt("scanners"));
                } else {
                    out.put("owned", owned);
                    out.put("equippedBag", "");
                }
            }
        }
        return out;
    }
}
