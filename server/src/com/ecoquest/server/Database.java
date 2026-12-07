package com.ecoquest.server;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * PostgreSQL access: turns a {@code DATABASE_URL} (as Neon, Render or Supabase give it) into a
 * JDBC connection, keeps a few connections open for reuse, and creates the tables on start.
 */
final class Database {
    /** Work done with one connection. */
    interface Work<T> {
        T run(Connection connection) throws SQLException, ApiException;
    }

    private static final String[] SCHEMA = {
        """
        CREATE TABLE IF NOT EXISTS players (
            id            BIGSERIAL   PRIMARY KEY,
            username      TEXT        NOT NULL,
            username_key  TEXT        NOT NULL CONSTRAINT players_username_unique UNIQUE,
            email         TEXT        NOT NULL,
            email_key     TEXT        NOT NULL CONSTRAINT players_email_unique UNIQUE,
            salt          BYTEA       NOT NULL,
            password_hash BYTEA       NOT NULL,
            role          TEXT        NOT NULL,
            score         INTEGER     NOT NULL DEFAULT 0 CHECK (score >= 0),
            money         INTEGER     NOT NULL DEFAULT 0 CHECK (money >= 0),
            tutorial      SMALLINT    NOT NULL DEFAULT 0,
            story         INTEGER     NOT NULL DEFAULT 0,
            created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
        )""",
        "CREATE INDEX IF NOT EXISTS players_by_score ON players (score DESC)",
        """
        CREATE TABLE IF NOT EXISTS sessions (
            token_hash BYTEA       PRIMARY KEY,
            player_id  BIGINT      NOT NULL REFERENCES players (id) ON DELETE CASCADE,
            expires_at TIMESTAMPTZ NOT NULL
        )""",
        "CREATE INDEX IF NOT EXISTS sessions_by_player ON sessions (player_id)",
        """
        CREATE TABLE IF NOT EXISTS level_progress (
            player_id BIGINT   NOT NULL REFERENCES players (id) ON DELETE CASCADE,
            level     SMALLINT NOT NULL CHECK (level BETWEEN 0 AND 4),
            stars     SMALLINT NOT NULL CHECK (stars BETWEEN 0 AND 3),
            best      SMALLINT NOT NULL CHECK (best BETWEEN -1 AND 100),
            PRIMARY KEY (player_id, level)
        )""",
        """
        CREATE TABLE IF NOT EXISTS inventories (
            player_id    BIGINT   PRIMARY KEY REFERENCES players (id) ON DELETE CASCADE,
            owned        TEXT[]   NOT NULL DEFAULT '{}',
            equipped_bag TEXT     NOT NULL DEFAULT '',
            shoes        SMALLINT NOT NULL DEFAULT 0,
            gloves       SMALLINT NOT NULL DEFAULT 0,
            stamina      SMALLINT NOT NULL DEFAULT 0,
            potions      SMALLINT NOT NULL DEFAULT 0,
            scanners     SMALLINT NOT NULL DEFAULT 0
        )""",
    };

    private final String jdbcUrl;
    private final Properties properties;
    private final BlockingQueue<Connection> idle;
    private final Semaphore permits;

    Database(String databaseUrl, int poolSize) {
        try {
            Class.forName("org.postgresql.Driver");
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("The PostgreSQL JDBC driver is missing from the classpath.", e);
        }
        Map<String, String> parsed = parse(databaseUrl);
        this.jdbcUrl = parsed.get("url");
        this.properties = new Properties();
        properties.setProperty("user", parsed.get("user"));
        properties.setProperty("password", parsed.get("password"));
        properties.setProperty("sslmode", parsed.get("sslmode"));
        properties.setProperty("ApplicationName", "ecoquest-server");
        properties.setProperty("connectTimeout", "15");
        properties.setProperty("socketTimeout", "30");
        properties.setProperty("tcpKeepAlive", "true");
        // Neon's pooled endpoint (PgBouncer) cannot keep server-side prepared statements.
        properties.setProperty("prepareThreshold", "0");
        this.idle = new ArrayBlockingQueue<>(poolSize);
        this.permits = new Semaphore(poolSize);
    }

    /**
     * Reads {@code postgres://user:password@host:port/db?sslmode=...} (also {@code postgresql://}
     * and {@code jdbc:postgresql://}). SSL is required unless the host is this machine.
     */
    static Map<String, String> parse(String databaseUrl) {
        String text = databaseUrl.trim();
        if (text.startsWith("jdbc:")) text = text.substring(5);
        URI uri = URI.create(text);
        String scheme = uri.getScheme();
        if (!"postgres".equals(scheme) && !"postgresql".equals(scheme)) {
            throw new IllegalArgumentException("DATABASE_URL must start with postgres:// or postgresql://");
        }
        if (uri.getHost() == null) throw new IllegalArgumentException("DATABASE_URL has no host");

        Map<String, String> query = new HashMap<>();
        if (uri.getRawQuery() != null) {
            for (String pair : uri.getRawQuery().split("&")) {
                int eq = pair.indexOf('=');
                if (eq > 0) query.put(decode(pair.substring(0, eq)), decode(pair.substring(eq + 1)));
            }
        }
        String user = query.getOrDefault("user", "");
        String password = query.getOrDefault("password", "");
        if (uri.getRawUserInfo() != null) {
            String[] parts = uri.getRawUserInfo().split(":", 2);
            user = decode(parts[0]);
            password = parts.length > 1 ? decode(parts[1]) : "";
        }
        String host = uri.getHost();
        boolean local = host.equals("localhost") || host.equals("127.0.0.1");
        String path = uri.getPath() == null ? "" : uri.getPath();
        String dbName = path.startsWith("/") ? path.substring(1) : path;
        if (dbName.isEmpty()) dbName = "postgres";

        Map<String, String> out = new HashMap<>();
        out.put("url", "jdbc:postgresql://" + host + (uri.getPort() > 0 ? ":" + uri.getPort() : "") + "/" + dbName);
        out.put("user", user);
        out.put("password", password);
        out.put("sslmode", query.getOrDefault("sslmode", local ? "prefer" : "require"));
        return out;
    }

    private static String decode(String s) {
        return URLDecoder.decode(s, StandardCharsets.UTF_8);
    }

    /** Creates any missing tables. Safe to run on every start. */
    void createSchema() throws SQLException, ApiException {
        transaction(connection -> {
            try (Statement statement = connection.createStatement()) {
                for (String sql : SCHEMA) statement.execute(sql);
            }
            return null;
        });
    }

    /** Runs work with auto-commit on: each statement is saved by itself. */
    <T> T read(Work<T> work) throws SQLException, ApiException {
        Connection connection = borrow();
        boolean broken = true;
        try {
            T result = work.run(connection);
            broken = false;
            return result;
        } catch (ApiException e) {
            broken = false;
            throw e;
        } finally {
            release(connection, broken);
        }
    }

    /** Runs work in one transaction: everything is saved, or nothing when it throws. */
    <T> T transaction(Work<T> work) throws SQLException, ApiException {
        Connection connection = borrow();
        boolean broken = true;
        try {
            connection.setAutoCommit(false);
            try {
                T result = work.run(connection);
                connection.commit();
                broken = false;
                return result;
            } catch (SQLException | ApiException | RuntimeException e) {
                try {
                    connection.rollback();
                    broken = false;   // rolled back cleanly: the connection can be reused
                } catch (SQLException rollbackFailed) {
                    e.addSuppressed(rollbackFailed);
                }
                throw e;
            } finally {
                if (!broken) connection.setAutoCommit(true);
            }
        } finally {
            release(connection, broken);
        }
    }

    private Connection borrow() throws SQLException {
        try {
            if (!permits.tryAcquire(20, TimeUnit.SECONDS)) throw new SQLException("All database connections are busy");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SQLException("Interrupted while waiting for a database connection", e);
        }
        try {
            Connection connection;
            while ((connection = idle.poll()) != null) {
                // Neon closes idle connections when its compute sleeps; drop those.
                if (connection.isValid(3)) return connection;
                closeQuietly(connection);
            }
            return DriverManager.getConnection(jdbcUrl, properties);
        } catch (SQLException | RuntimeException e) {
            permits.release();
            throw e;
        }
    }

    private void release(Connection connection, boolean broken) {
        try {
            if (broken || connection.isClosed() || !idle.offer(connection)) closeQuietly(connection);
        } catch (SQLException e) {
            closeQuietly(connection);
        } finally {
            permits.release();
        }
    }

    private static void closeQuietly(Connection connection) {
        try {
            connection.close();
        } catch (SQLException ignored) {
            // already unusable
        }
    }
}
