package com.ecowarrior.model.database;

/**
 * Data class untuk menyimpan data achievement dan progres level pemain.
 */
public class AchievementData {
    private final String username;
    private final int destroyer;
    private final int fire;
    private final int achievement;
    private final int level; // index level tertinggi yang diselesaikan (0: baru, 1: Easy selesai, 2: Normal selesai, 3: WNK tamat)

    public AchievementData(String username, int destroyer, int fire, int achievement, int level) {
        this.username = username;
        this.destroyer = destroyer;
        this.fire = fire;
        this.achievement = achievement;
        this.level = level;
    }

    public AchievementData(String username, int destroyer, int fire, int achievement) {
        this(username, destroyer, fire, achievement, 0);
    }

    public String getUsername() { return username; }
    public int getDestroyer() { return destroyer; }
    public int getFire() { return fire; }
    public int getAchievement() { return achievement; }
    public int getLevel() { return level; }

    @Override
    public String toString() {
        return String.format("%s | Destroyer: %d | Fire: %d | Achievement: %d | Level: %d",
            username, destroyer, fire, achievement, level);
    }
}