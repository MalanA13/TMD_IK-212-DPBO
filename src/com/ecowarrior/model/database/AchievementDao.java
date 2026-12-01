package com.ecowarrior.model.database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * DAO untuk tabel tachievement - CRUD dan query skor pemain.
 * Semua operasi database dijalankan pada dedicated DB executor thread.
 */
public class AchievementDao {
    private final DatabaseConnection dbConnection;

    public AchievementDao() {
        this.dbConnection = DatabaseConnection.getInstance();
    }

    // ========== ASYNC OPERATIONS ==========

    public CompletableFuture<Boolean> insertUserAsync(String username) {
        return dbConnection.submit(conn -> {
            String sql = "INSERT OR IGNORE INTO tachievement (username, destroyer, fire, achievement, level) VALUES (?, 0, 0, 0, 0)";
            try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
                pstmt.setString(1, username.toLowerCase());
                return pstmt.executeUpdate() > 0;
            }
        });
    }

    public CompletableFuture<Boolean> updateScoreAsync(String username, int deltaDestroyer, int deltaFire, int deltaAchievement) {
        return dbConnection.submit(conn -> {
            String sql = """
                UPDATE tachievement
                SET destroyer = destroyer + ?,
                    fire = fire + ?,
                    achievement = achievement + ?
                WHERE LOWER(username) = LOWER(?)
            """;
            try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
                pstmt.setInt(1, deltaDestroyer);
                pstmt.setInt(2, deltaFire);
                pstmt.setInt(3, deltaAchievement);
                pstmt.setString(4, username);
                return pstmt.executeUpdate() > 0;
            }
        });
    }

    public CompletableFuture<AchievementData> getUserDataAsync(String username) {
        return dbConnection.submit(conn -> {
            String sql = "SELECT username, destroyer, fire, achievement, level FROM tachievement WHERE LOWER(username) = LOWER(?)";
            try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
                pstmt.setString(1, username);
                try (ResultSet rs = pstmt.executeQuery()) {
                    if (rs.next()) {
                        return new AchievementData(
                            rs.getString("username"),
                            rs.getInt("destroyer"),
                            rs.getInt("fire"),
                            rs.getInt("achievement"),
                            rs.getInt("level")
                        );
                    }
                    return null;
                }
            }
        });
    }

    public CompletableFuture<List<AchievementData>> getLeaderboardAsync() {
        return dbConnection.submit(conn -> {
            List<AchievementData> leaderboard = new ArrayList<>();
            String sql = "SELECT username, destroyer, fire, achievement, level FROM tachievement ORDER BY achievement DESC";
            try (PreparedStatement pstmt = conn.prepareStatement(sql);
                 ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    leaderboard.add(new AchievementData(
                        rs.getString("username"),
                        rs.getInt("destroyer"),
                        rs.getInt("fire"),
                        rs.getInt("achievement"),
                        rs.getInt("level")
                    ));
                }
            }
            return leaderboard;
        });
    }

    public CompletableFuture<Boolean> userExistsAsync(String username) {
        return dbConnection.submit(conn -> {
            String sql = "SELECT 1 FROM tachievement WHERE LOWER(username) = LOWER(?)";
            try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
                pstmt.setString(1, username);
                try (ResultSet rs = pstmt.executeQuery()) {
                    return rs.next();
                }
            }
        });
    }

    public CompletableFuture<Integer> getTotalUsersAsync() {
        return dbConnection.submit(conn -> {
            String sql = "SELECT COUNT(*) FROM tachievement";
            try (PreparedStatement pstmt = conn.prepareStatement(sql);
                 ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) return rs.getInt(1);
                return 0;
            }
        });
    }

    public CompletableFuture<Integer> getUserHighestLevelAsync(String username) {
        return dbConnection.submit(conn -> {
            if (username == null || username.trim().isEmpty()) return 0;
            String cleanUser = username.trim().toLowerCase();
            int levelFromAchTable = 0;
            int levelFromProgressTable = 0;

            String sqlAch = "SELECT level FROM tachievement WHERE LOWER(username) = LOWER(?)";
            try (PreparedStatement pstmt = conn.prepareStatement(sqlAch)) {
                pstmt.setString(1, cleanUser);
                try (ResultSet rs = pstmt.executeQuery()) {
                    if (rs.next()) levelFromAchTable = rs.getInt("level");
                }
            } catch (SQLException ignored) {}

            String sqlProg = "SELECT highest_level FROM tuser_progress WHERE LOWER(username) = LOWER(?)";
            try (PreparedStatement pstmt = conn.prepareStatement(sqlProg)) {
                pstmt.setString(1, cleanUser);
                try (ResultSet rs = pstmt.executeQuery()) {
                    if (rs.next()) levelFromProgressTable = rs.getInt("highest_level");
                }
            } catch (SQLException ignored) {}

            // Preferences fallback handled by caller if needed
            return Math.max(levelFromAchTable, levelFromProgressTable);
        });
    }

    public CompletableFuture<Boolean> saveUserHighestLevelAsync(String username, int completedLevel) {
        return dbConnection.submit(conn -> {
            if (username == null || username.trim().isEmpty() || completedLevel <= 0) return false;
            String cleanUser = username.trim().toLowerCase();

            String sqlAch = """
                UPDATE tachievement
                SET level = MAX(level, ?)
                WHERE LOWER(username) = LOWER(?)
            """;
            try (PreparedStatement pstmt = conn.prepareStatement(sqlAch)) {
                pstmt.setInt(1, completedLevel);
                pstmt.setString(2, cleanUser);
                pstmt.executeUpdate();
            } catch (SQLException e) {
                System.err.println("Error saving level to tachievement: " + e.getMessage());
            }

            String sqlProg = """
                INSERT INTO tuser_progress (username, highest_level)
                VALUES (?, ?)
                ON CONFLICT(username) DO UPDATE SET highest_level = MAX(highest_level, excluded.highest_level)
            """;

            try (PreparedStatement pstmt = conn.prepareStatement(sqlProg)) {
                pstmt.setString(1, cleanUser);
                pstmt.setInt(2, completedLevel);
                pstmt.executeUpdate();
                return true;
            } catch (SQLException e) {
                System.err.println("Error saving user progress to DB: " + e.getMessage());
                return false;
            }
        });
    }

    // ========== SYNC OPERATIONS (for backward compatibility) ==========
    
    public boolean insertUser(String username) {
        try { return insertUserAsync(username).get(); } catch (Exception e) { return false; }
    }
    public boolean updateScore(String username, int deltaDestroyer, int deltaFire, int deltaAchievement) {
        try { return updateScoreAsync(username, deltaDestroyer, deltaFire, deltaAchievement).get(); } catch (Exception e) { return false; }
    }
    public AchievementData getUserData(String username) {
        try { return getUserDataAsync(username).get(); } catch (Exception e) { return null; }
    }
    public List<AchievementData> getLeaderboard() {
        try { return getLeaderboardAsync().get(); } catch (Exception e) { return new ArrayList<>(); }
    }
    public boolean userExists(String username) {
        try { return userExistsAsync(username).get(); } catch (Exception e) { return false; }
    }
    public int getTotalUsers() {
        try { return getTotalUsersAsync().get(); } catch (Exception e) { return 0; }
    }
    public int getUserHighestLevel(String username) {
        try { return getUserHighestLevelAsync(username).get(); } catch (Exception e) { return 0; }
    }
    public boolean saveUserHighestLevel(String username, int completedLevel) {
        try { return saveUserHighestLevelAsync(username, completedLevel).get(); } catch (Exception e) { return false; }
    }
}