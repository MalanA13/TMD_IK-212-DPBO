package com.ecowarrior.model.database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Async wrapper for AchievementDao - all database operations run off EDT.
 * Uses CompletableFuture for non-blocking async operations.
 */
public class AsyncAchievementDao {
    private final AchievementDao dao;

    public AsyncAchievementDao() {
        this.dao = new AchievementDao();
    }

    public AsyncAchievementDao(AchievementDao dao) {
        this.dao = dao;
    }

    // ========== ASYNC OPERATIONS ==========

    public CompletableFuture<Boolean> insertUserAsync(String username) {
        return CompletableFuture.supplyAsync(() -> dao.insertUser(username));
    }

    public CompletableFuture<Boolean> updateScoreAsync(String username, int deltaDestroyer, int deltaFire, int deltaAchievement) {
        return CompletableFuture.supplyAsync(() -> dao.updateScore(username, deltaDestroyer, deltaFire, deltaAchievement));
    }

    public CompletableFuture<AchievementData> getUserDataAsync(String username) {
        return CompletableFuture.supplyAsync(() -> dao.getUserData(username));
    }

    public CompletableFuture<List<AchievementData>> getLeaderboardAsync() {
        return CompletableFuture.supplyAsync(() -> dao.getLeaderboard());
    }

    public CompletableFuture<Boolean> userExistsAsync(String username) {
        return CompletableFuture.supplyAsync(() -> dao.userExists(username));
    }

    public CompletableFuture<Integer> getTotalUsersAsync() {
        return CompletableFuture.supplyAsync(() -> dao.getTotalUsers());
    }

    public CompletableFuture<Integer> getUserHighestLevelAsync(String username) {
        return CompletableFuture.supplyAsync(() -> dao.getUserHighestLevel(username));
    }

    public CompletableFuture<Boolean> saveUserHighestLevelAsync(String username, int completedLevel) {
        return CompletableFuture.supplyAsync(() -> dao.saveUserHighestLevel(username, completedLevel));
    }

    // ========== SYNC OPERATIONS (for backward compatibility) ==========
    
    public boolean insertUser(String username) { return dao.insertUser(username); }
    public boolean updateScore(String username, int deltaDestroyer, int deltaFire, int deltaAchievement) { 
        return dao.updateScore(username, deltaDestroyer, deltaFire, deltaAchievement); 
    }
    public AchievementData getUserData(String username) { return dao.getUserData(username); }
    public List<AchievementData> getLeaderboard() { return dao.getLeaderboard(); }
    public boolean userExists(String username) { return dao.userExists(username); }
    public int getTotalUsers() { return dao.getTotalUsers(); }
    public int getUserHighestLevel(String username) { return dao.getUserHighestLevel(username); }
    public boolean saveUserHighestLevel(String username, int completedLevel) { return dao.saveUserHighestLevel(username, completedLevel); }
}