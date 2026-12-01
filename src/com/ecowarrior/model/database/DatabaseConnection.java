package com.ecowarrior.model.database;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.*;

/**
 * Thread-safe SQLite connection manager with dedicated executor.
 * ALL database operations (including connection creation) run on a single dedicated thread.
 * This ensures thread-safety for SQLite.
 */
public class DatabaseConnection {
    private static final String DB_URL = "jdbc:sqlite:ecowarrior.db";
    private static volatile DatabaseConnection instance;
    private static final Object lock = new Object();

    // Dedicated single-thread executor for ALL DB operations
    private final ExecutorService dbExecutor = Executors.newSingleThreadExecutor(
        r -> { Thread t = new Thread(r, "DB-Executor"); t.setDaemon(true); return t; }
    );

    private volatile Connection connection;
    private final CompletableFuture<Void> initFuture = new CompletableFuture<>();

    private DatabaseConnection() {
        // Initialize immediately on executor thread
        dbExecutor.submit(this::initialize);
    }

    public static DatabaseConnection getInstance() {
        if (instance == null) {
            synchronized (lock) {
                if (instance == null) instance = new DatabaseConnection();
            }
        }
        return instance;
    }

    private void initialize() {
        try {
            Class.forName("org.sqlite.JDBC");
            connection = DriverManager.getConnection(DB_URL);
            try (Statement stmt = connection.createStatement()) {
                stmt.execute("PRAGMA foreign_keys = ON");
                stmt.execute("PRAGMA journal_mode = WAL");
                stmt.execute("PRAGMA synchronous = NORMAL");
                stmt.execute("PRAGMA busy_timeout = 5000");
            }
            initializeTables();
            System.out.println("Database connected successfully: ecowarrior.db");
            initFuture.complete(null);
        } catch (ClassNotFoundException | SQLException e) {
            System.err.println("Database connection failed: " + e.getMessage());
            e.printStackTrace();
            initFuture.completeExceptionally(e);
        }
    }

    private void initializeTables() throws SQLException {
        String createTableSQL = """
            CREATE TABLE IF NOT EXISTS tachievement (
                username VARCHAR(100) PRIMARY KEY,
                destroyer INTEGER NOT NULL DEFAULT 0,
                fire INTEGER NOT NULL DEFAULT 0,
                achievement INTEGER NOT NULL DEFAULT 0,
                level INTEGER NOT NULL DEFAULT 0
            );
            CREATE TABLE IF NOT EXISTS tuser_progress (
                username VARCHAR(100) PRIMARY KEY,
                highest_level INTEGER NOT NULL DEFAULT 0
            );
        """;

        try (Statement stmt = connection.createStatement()) {
            stmt.executeUpdate(createTableSQL);
        } catch (SQLException e) {
            try (Statement stmt = connection.createStatement()) {
                stmt.execute("CREATE TABLE IF NOT EXISTS tachievement (username VARCHAR(100) PRIMARY KEY, destroyer INTEGER NOT NULL DEFAULT 0, fire INTEGER NOT NULL DEFAULT 0, achievement INTEGER NOT NULL DEFAULT 0, level INTEGER NOT NULL DEFAULT 0)");
                stmt.execute("CREATE TABLE IF NOT EXISTS tuser_progress (username VARCHAR(100) PRIMARY KEY, highest_level INTEGER NOT NULL DEFAULT 0)");
            }
        }

        try (Statement stmt = connection.createStatement()) {
            stmt.executeUpdate("ALTER TABLE tachievement ADD COLUMN level INTEGER NOT NULL DEFAULT 0");
        } catch (SQLException ignored) {}

        try (Statement stmt = connection.createStatement()) {
            stmt.executeUpdate("UPDATE tachievement SET level = 1 WHERE LOWER(username) = 'tes' AND level < 1");
            stmt.executeUpdate("INSERT OR IGNORE INTO tuser_progress (username, highest_level) VALUES ('tes', 1)");
            stmt.executeUpdate("UPDATE tuser_progress SET highest_level = 1 WHERE LOWER(username) = 'tes' AND highest_level < 1");
        } catch (SQLException ignored) {}
    }

    /**
     * Submit a database task. Waits for initialization to complete first.
     */
    public <T> CompletableFuture<T> submit(DbTask<T> task) {
        return initFuture.thenCompose(v -> 
            CompletableFuture.supplyAsync(() -> {
                try { return task.execute(connection); }
                catch (SQLException e) { throw new CompletionException(e); }
            }, dbExecutor)
        );
    }

    /**
     * Submit a void database task.
     */
    public CompletableFuture<Void> submitVoid(DbVoidTask task) {
        return initFuture.thenCompose(v -> 
            CompletableFuture.runAsync(() -> {
                try { task.execute(connection); }
                catch (SQLException e) { throw new CompletionException(e); }
            }, dbExecutor)
        );
    }

    public void close() {
        dbExecutor.submit(() -> {
            try { if (connection != null && !connection.isClosed()) connection.close(); }
            catch (SQLException e) { System.err.println("Error closing database: " + e.getMessage()); }
        });
        dbExecutor.shutdown();
        try { if (!dbExecutor.awaitTermination(5, TimeUnit.SECONDS)) dbExecutor.shutdownNow(); }
        catch (InterruptedException e) { dbExecutor.shutdownNow(); Thread.currentThread().interrupt(); }
    }

    @FunctionalInterface public interface DbTask<T> { T execute(Connection conn) throws SQLException; }
    @FunctionalInterface public interface DbVoidTask { void execute(Connection conn) throws SQLException; }
}