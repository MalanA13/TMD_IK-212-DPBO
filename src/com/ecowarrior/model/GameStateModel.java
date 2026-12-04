package com.ecowarrior.model;

import com.ecowarrior.model.entity.*;
import com.ecowarrior.model.entity.EnemyState;
import com.ecowarrior.model.entity.Projectile.ProjectileType;

import java.awt.Point;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Model state aktif permainan - menyimpan semua state game (Poin, Timer, Skor, Entity lists, dll).
 * Thread-safe menggunakan CopyOnWriteArrayList untuk entity lists (aman iterasi dari thread game-loop
 * sambil add/remove dari thread yang sama).
 * 
 * Arsitektur:
 * - Semua field volatile untuk visibility antar thread (game-loop thread & EDT)
 * - CopyOnWriteArrayList untuk entity collections: iterasi aman tanpa sync
 * - AtomicInteger untuk ID generation thread-safe
 * - LevelConfig inner class untuk konfigurasi per level
 */
public class GameStateModel {
    // ========== WORLD CONSTANTS ==========
    
    // Lebar dunia game (pixel) - fixed 800
    public static final int WORLD_WIDTH = 800;
    // Tinggi dunia game (pixel) - jalan memanjang vertikal 2400px
    public static final int WORLD_HEIGHT = 2400;
    // Lebar layar/viewport (pixel) - fixed 800
    public static final int VIEWPORT_WIDTH = 800;
    // Tinggi layar/viewport (pixel) - fixed 700
    public static final int VIEWPORT_HEIGHT = 700;
    // Y target kemenangan (dekat Gerbang Istana) - Y=50 (atas dunia)
    public static final int VICTORY_Y = 50;

    // Batas koordinat dunia zona pelepasan pasukan (Muster / Konsolidasi Mahasiswa)
    // Pasukan HANYA boleh di-deploy di pangkal jalan mahasiswa, dilarang di dekat markas musuh
    public static final int DROP_ZONE_MIN_Y = 2000;
    public static final int DROP_ZONE_MAX_Y = 2360;

    // ========== GAME STATE FLAGS ==========
    
    // Game sedang berjalan (true) atau berhenti (false)
    private volatile boolean running;
    // Game di-pause (true) atau lanjut (false)
    private volatile boolean paused;
    // Level saat ini (1, 2, 3)
    private volatile int currentLevel;
    // Timestamp mulai game (System.currentTimeMillis)
    private volatile long gameStartTime;
    // Waktu berlalu (ms) - update tiap frame
    private volatile long elapsedTime;
    // Timestamp update terakhir (untuk delta time calculation jika perlu)
    private volatile long lastUpdateTime;

    // ========== PROGRESI MISI ==========
    
    // Progres Akumulasi Tuntutan Sidang Rakyat (Delegasi yang tembus ke Gerbang)
    private volatile int troopsBreachedCount;    // Jumlah delegasi yang tembus
    private volatile int targetBreachedCount;    // Target delegasi untuk kuorum (5/6/7 per level)

    // ========== RESOURCES ==========
    
    // Poin Kebersamaan (mata uang deploy pasukan/turret)
    private volatile int solidarityPoints;
    // Timer passive income (ms) - accumulates sampai 1000ms lalu +2 poin
    private volatile int passiveIncomeTimer;

    // ========== PLAYER DATA ==========
    
    // Username pemain aktif
    private volatile String currentUsername;
    // Total musuh dikalahkan (run ini) - untuk achievement
    private volatile int playerDestroyerCount;
    // Total kabut dipadamkan (run ini) - untuk achievement
    private volatile int playerFireCount;
    // Skor achievement run ini (destroyer*value + fire*2 + bonus)
    private volatile int playerAchievement;
    // Gelar terkini (0=Pejuang Baru, 1=Suara Kecil, 2=Barisan Panjang, 3=Sampai Gerbang)
    private volatile int currentGelar;

    // ========== ENTITY COLLECTIONS (Thread-safe CopyOnWriteArrayList) ==========
    // CopyOnWriteArrayList: iterasi aman dari game-loop thread, add/remove dari thread yang sama
    private final CopyOnWriteArrayList<Troop> playerTroops;
    private final CopyOnWriteArrayList<Enemy> enemies;
    private final CopyOnWriteArrayList<HazardFog> hazards;
    private final CopyOnWriteArrayList<Projectile> projectiles;
    private final CopyOnWriteArrayList<Turret> turrets;
    private final CopyOnWriteArrayList<TimRedamResponder> timRedamResponders;

    // ========== SPAWN MANAGEMENT ==========
    
    // Timestamp spawn terakhir per tipe musuh (key: enemy type string)
    private final Map<String, Long> lastEnemySpawnTime;
    // Counter spawn per tipe musuh (untuk statistik/debug)
    private final Map<String, Integer> enemySpawnCounts;

    // ========== ID GENERATORS (AtomicInteger = thread-safe) ==========
    
    private final AtomicInteger nextEnemyId = new AtomicInteger(1);
    private final AtomicInteger nextTroopId = new AtomicInteger(1);
    private final AtomicInteger nextProjectileId = new AtomicInteger(1);

    // ========== LEVEL CONFIG ==========
    
    // Config level aktif (spawn intervals, enemy types, max enemies, special rules)
    private LevelConfig currentLevelConfig;
    // Semua level config by level number (1, 2, 3)
    private final Map<Integer, LevelConfig> levelConfigs;

    // ========== CAMERA ==========
    
    // Kamera Y position (world coordinates)
    private volatile double cameraY;
    // Kamera target Y (smooth follow frontline)
    private volatile double cameraTargetY;
    // Timestamp terakhir manual scroll (mouse wheel, keyboard)
    private volatile long lastManualCameraTime;
    // Flag mode kamera manual (true = manual, false = auto-follow frontline)
    private volatile boolean manualCameraActive;

    // ========== ACHIEVEMENT TRACKING (Run ini) ==========
    
    private volatile int enemiesDefeatedThisRun;
    private volatile int fogExtinguishedThisRun;
    private volatile boolean siPemberaniActivated;
    private volatile long gameEndTime;
    private volatile boolean awcEasyTriggered; // Event AWC Level 1 triggered

    // ========== IN-GAME GELAR & ACHIEVEMENT POPUP BANNER ==========
    
    private volatile String activeBannerTitle = null;
    private volatile String activeBannerSubtitle = null;
    private volatile String activeBannerIcon = null;
    private volatile long bannerStartTime = 0;
    private static final long BANNER_DURATION = 4200; // ms (4.2 detik total)

    /**
     * Konstruktor - inisialisasi collections, ID generators, dan level configs.
     * Dipanggil sekali saat aplikasi start (Main.initialize()).
     */
    public GameStateModel() {
        // Init flags
        this.running = false;
        this.paused = false;
        this.currentLevel = 1;
        this.solidarityPoints = 0;
        this.passiveIncomeTimer = 0;
        this.currentUsername = "";
        this.playerDestroyerCount = 0;
        this.playerFireCount = 0;
        this.playerAchievement = 0;
        this.currentGelar = 0;
        // Kamera start di bawah dunia (player start area)
        this.cameraY = WORLD_HEIGHT - VIEWPORT_HEIGHT;
        this.cameraTargetY = WORLD_HEIGHT - VIEWPORT_HEIGHT;
        this.enemiesDefeatedThisRun = 0;
        this.fogExtinguishedThisRun = 0;
        this.siPemberaniActivated = false;
        this.awcEasyTriggered = false;

        // Thread-safe entity lists (CopyOnWriteArrayList)
        this.playerTroops = new CopyOnWriteArrayList<>();
        this.enemies = new CopyOnWriteArrayList<>();
        this.hazards = new CopyOnWriteArrayList<>();
        this.projectiles = new CopyOnWriteArrayList<>();
        this.turrets = new CopyOnWriteArrayList<>();
        this.timRedamResponders = new CopyOnWriteArrayList<>();

        // Spawn management maps
        this.lastEnemySpawnTime = new HashMap<>();
        this.enemySpawnCounts = new HashMap<>();
        // AtomicInteger sudah di-inisialisasi di field declaration
        this.levelConfigs = new HashMap<>();
        
        // Inisialisasi konfigurasi 3 level
        initializeLevelConfigs();
    }

    /**
     * Inisialisasi konfigurasi 3 level permainan.
     * Level 1: Simpang Kampus (Easy)
     * Level 2: Depan Gedung Sidang (Normal)
     * Level 3: Gerbang Istana (WNK - Hardcore)
     */
    private void initializeLevelConfigs() {
        // Level 1: Simpang Kampus (Easy) - Pengenalan aksi, spawn bertahap & bersahabat
        LevelConfig easy = new LevelConfig();
        easy.level = 1;
        easy.name = "Simpang Kampus";
        easy.enemyTypes = List.of("TAMENG", "TONGKAT", "PREMAN");
        easy.spawnIntervals = Map.of("TAMENG", 8500L, "TONGKAT", 12500L, "PREMAN", 20000L);
        easy.maxEnemies = 6;
        easy.fogSpawnRate = 0.85; // Pasti muncul berkala tiap hembusan interval
        easy.hasPenyamar = false;
        easy.hasPenembak = false;
        easy.hasMobilSemprot = false; // Muncul via event khusus saat delegasi ke-4 tembus
        levelConfigs.put(1, easy);

        // Level 2: Depan Gedung Sidang (Normal) - Tantangan barikade aparat & preman
        LevelConfig normal = new LevelConfig();
        normal.level = 2;
        normal.name = "Depan Gedung Sidang";
        normal.enemyTypes = List.of("TAMENG", "TONGKAT", "PREMAN", "MOBIL_SEMPROT", "PENYAMAR");
        normal.spawnIntervals = Map.of(
            "TAMENG", 6500L, "TONGKAT", 9000L, "PREMAN", 14500L,
            "MOBIL_SEMPROT", 42000L, "PENYAMAR", 24000L
        );
        normal.maxEnemies = 12;
        normal.fogSpawnRate = 0.90;
        normal.hasPenyamar = true;
        normal.hasPenembak = false;
        normal.hasMobilSemprot = true;
        levelConfigs.put(2, normal);

        // Level 3: Gerbang Istana (WNK - Hardcore) - Medan penuh jammer & hembusan gas
        LevelConfig wnk = new LevelConfig();
        wnk.level = 3;
        wnk.name = "Gerbang Istana (WNK)";
        wnk.enemyTypes = List.of("TAMENG", "TONGKAT", "PREMAN", "MOBIL_SEMPROT", "PENYAMAR", "PENEMBAK");
        wnk.spawnIntervals = Map.of(
            "TAMENG", 4500L, "TONGKAT", 6500L, "PREMAN", 11000L,
            "MOBIL_SEMPROT", 32000L, "PENYAMAR", 16000L, "PENEMBAK", 18000L
        );
        wnk.maxEnemies = 20;
        wnk.fogSpawnRate = 1.0;
        wnk.hasPenyamar = true;
        wnk.hasPenembak = true;
        wnk.hasMobilSemprot = true;
        wnk.specialRules = List.of(
            "BARIKADE_KAWAT", "JAMMER_SINYAL", "HEMBUSAN_GAS"
        );
        wnk.jammerInterval = 45000;
        wnk.jammerDuration = 6000;
        wnk.jammerCooldown = 6000;
        wnk.fogWindSpeed = 50;
        levelConfigs.put(3, wnk);
    }

    /**
     * Memulai game baru - reset semua state, clear entities, set level config.
     * Dipanggil dari Main.startGame() saat user klik PLAY.
     * 
     * @param username nama pemain
     * @param level    level yang dipilih (1-3)
     */
    public void startNewGame(String username, int level) {
        this.currentUsername = username;
        this.currentLevel = level;
        this.currentLevelConfig = levelConfigs.getOrDefault(level, levelConfigs.get(1));

        // Reset game state flags
        this.running = true;
        this.paused = false;
        // Hitung starting points (base 120 + bonus gelar)
        this.solidarityPoints = calculateStartingPoints();
        this.passiveIncomeTimer = 0;
        this.playerDestroyerCount = 0;
        this.playerFireCount = 0;
        this.playerAchievement = 0;
        this.enemiesDefeatedThisRun = 0;
        this.fogExtinguishedThisRun = 0;
        this.siPemberaniActivated = false;
        this.awcEasyTriggered = false;
        this.activeBannerTitle = null;
        this.activeBannerSubtitle = null;
        this.activeBannerIcon = null;
        this.bannerStartTime = 0;
        this.troopsBreachedCount = 0;
        // Target kuorum: Level 1=5, Level 2=6, Level 3=7 delegasi
        this.targetBreachedCount = (level == 1) ? 5 : (level == 2) ? 6 : 7;
        this.gameStartTime = System.currentTimeMillis();
        this.elapsedTime = 0;
        this.lastUpdateTime = System.currentTimeMillis();

        // Clear all entity lists
        playerTroops.clear();
        enemies.clear();
        hazards.clear();
        projectiles.clear();
        turrets.clear();
        timRedamResponders.clear();

        // Reset spawn management
        lastEnemySpawnTime.clear();
        enemySpawnCounts.clear();
        nextEnemyId.set(1);
        nextTroopId.set(1);
        nextProjectileId.set(1);

        // Reset camera ke bawah (player start area)
        cameraY = WORLD_HEIGHT - VIEWPORT_HEIGHT;
        cameraTargetY = WORLD_HEIGHT - VIEWPORT_HEIGHT;

        // Load gelar dari DB (set currentGelar & solidarityPoints bonus)
        loadPlayerGelar();
    }

    /**
     * Hitung starting solidarity points berdasarkan gelar.
     * Base 120 + bonus gelar (Lv1:+40, Lv2:+80, Lv3:+120).
     * 
     * @return starting points
     */
    private int calculateStartingPoints() {
        int basePoints = 120;
        int gelarBonus = 0;

        switch (currentGelar) {
            case 1: gelarBonus = 40; break;
            case 2: gelarBonus = 80; break;
            case 3: gelarBonus = 120; break;
        }

        return basePoints + gelarBonus;
    }

    /**
     * Load gelar pemain dari DB via AchievementDao.
     * Dipanggil dari GamePresenter.initSpawnTimers() setelah DAO ready.
     * solidarityPoints sudah dihitung oleh calculateStartingPoints() yang membaca currentGelar.
     */
    private void loadPlayerGelar() {
        // Gelar dikonfigurasi dari luar (via MainMenuPresenter) sebelum startNewGame dipanggil.
        // solidarityPoints sudah dihitung oleh calculateStartingPoints() yang membaca currentGelar.
    }

    // ========== GAME STATE GETTERS/SETTERS ==========

    public boolean isRunning() { return running; }
    public void setRunning(boolean running) { this.running = running; }
    public boolean isPaused() { return paused; }
    public void setPaused(boolean paused) { this.paused = paused; }
    public int getCurrentLevel() { return currentLevel; }
    public void setCurrentLevel(int level) { this.currentLevel = level; }
    public LevelConfig getCurrentLevelConfig() { return currentLevelConfig; }

    // ========== KUORUM / MISI ==========

    public int getTroopsBreachedCount() { return troopsBreachedCount; }
    public int getTargetBreachedCount() { return targetBreachedCount; }
    public void incrementTroopsBreached() { troopsBreachedCount++; }
    
    /**
     * Hitung persentase kuorum (0-100).
     * @return persentase kuorum
     */
    public int getBreachedPercentage() {
        if (targetBreachedCount <= 0) return 100;
        return Math.min(100, (int) Math.round((troopsBreachedCount * 100.0) / targetBreachedCount));
    }
    
    /**
     * Cek apakah kuorum tercapai (delegasi tembus >= target).
     * @return true jika kuorum achieved
     */
    public boolean isKuorumAchieved() { return troopsBreachedCount >= targetBreachedCount; }

    // ========== SOLIDARITY POINTS (RESOURCE) ==========

    public int getSolidarityPoints() { return solidarityPoints; }
    public void setSolidarityPoints(int points) { this.solidarityPoints = Math.max(0, points); }
    public void addSolidarityPoints(int points) { this.solidarityPoints += points; }
    public void spendSolidarityPoints(int cost) { this.solidarityPoints = Math.max(0, this.solidarityPoints - cost); }

    // ========== PLAYER INFO ==========

    public String getCurrentUsername() { return currentUsername; }
    public void setCurrentUsername(String username) { this.currentUsername = username; }

    public int getPlayerDestroyerCount() { return playerDestroyerCount; }
    public void incrementDestroyerCount() { this.playerDestroyerCount++; }
    public void addDestroyerCount(int count) { this.playerDestroyerCount += count; }

    public int getPlayerFireCount() { return playerFireCount; }
    public void incrementFireCount() { this.playerFireCount++; }
    public void addFireCount(int count) { this.playerFireCount += count; }

    public int getPlayerAchievement() { return playerAchievement; }
    public void addAchievement(int amount) { this.playerAchievement += amount; }

    public int getCurrentGelar() { return currentGelar; }
    public void setCurrentGelar(int gelar) { this.currentGelar = gelar; }

    // ========== CAMERA ==========

    public double getCameraY() { return cameraY; }
    public void setCameraY(double y) { this.cameraY = y; }
    public double getCameraTargetY() { return cameraTargetY; }
    public void setCameraTargetY(double y) { this.cameraTargetY = y; }

    // ========== RUN STATS ==========

    public int getEnemiesDefeatedThisRun() { return enemiesDefeatedThisRun; }
    public void incrementEnemiesDefeated() { enemiesDefeatedThisRun++; }
    public int getFogExtinguishedThisRun() { return fogExtinguishedThisRun; }
    public void incrementFogExtinguished() { fogExtinguishedThisRun++; }
    public boolean isSiPemberaniActivated() { return siPemberaniActivated; }
    public void setSiPemberaniActivated(boolean activated) { this.siPemberaniActivated = activated; }

    public long getElapsedTime() { return elapsedTime; }
    public long getGameStartTime() { return gameStartTime; }

    // ========== ENTITY LIST ACCESSORS (CopyOnWriteArrayList - safe iteration) ==========

    public List<Troop> getPlayerTroops() { return playerTroops; }
    public List<Enemy> getEnemies() { return enemies; }
    public List<HazardFog> getHazards() { return hazards; }
    public List<Projectile> getProjectiles() { return projectiles; }
    public List<Turret> getTurrets() { return turrets; }
    public List<TimRedamResponder> getTimRedamResponders() { return timRedamResponders; }

    // ========== ENTITY MANAGEMENT ==========

    /**
     * Spawn Tim Redam Responder di trotoar terdekat saat kabut muncul.
     * 
     * @param targetX X target kabut
     * @param targetY Y target kabut
     */
    public void spawnTimRedamResponder(double targetX, double targetY) {
        // Spawn di trotoar terdekat (kiri x=40, kanan x=760)
        double spawnX = (targetX < 400) ? 40 : 760;
        double spawnY = Math.min(WORLD_HEIGHT - 60, Math.max(200, targetY + 60));
        timRedamResponders.add(new TimRedamResponder(spawnX, spawnY, targetX, targetY));
    }

    /**
     * Update Tim Redam Responders - gerak ke kabut, padamkan, mundur.
     * 
     * @param deltaTime     delta time ms
     * @param onExtinguishCallback callback saat kabut dipadamkan
     */
    public void updateTimRedamResponders(long deltaTime, Runnable onExtinguishCallback) {
        for (TimRedamResponder responder : timRedamResponders) {
            responder.update(deltaTime, hazards, onExtinguishCallback);
        }
        timRedamResponders.removeIf(TimRedamResponder::isFinished);
    }

    // Add/Remove entity helpers
    public void addTroop(Troop troop) { playerTroops.add(troop); }
    public void removeTroop(Troop troop) { playerTroops.remove(troop); }
    public void clearTroops() { playerTroops.clear(); }

    public void addEnemy(Enemy enemy) { enemies.add(enemy); }
    public void removeEnemy(Enemy enemy) { enemies.remove(enemy); }
    public void clearEnemies() { enemies.clear(); }

    public void addHazard(HazardFog hazard) { hazards.add(hazard); }
    public void removeHazard(HazardFog hazard) { hazards.remove(hazard); }
    public void clearHazards() { hazards.clear(); }

    public void addProjectile(Projectile projectile) { projectiles.add(projectile); }
    public void removeProjectile(Projectile projectile) { projectiles.remove(projectile); }
    public void clearProjectiles() { projectiles.clear(); }

    public void addTurret(Turret turret) { turrets.add(turret); }
    public void removeTurret(Turret turret) { turrets.remove(turret); }

    // Cleanup dead entities (dipanggil tiap frame di GamePresenter)
    public void cleanupDeadTroops() { playerTroops.removeIf(t -> !t.isActive()); }
    public void cleanupDeadEnemies() { enemies.removeIf(e -> !e.isActive()); }
    public void cleanupDeadHazards() { hazards.removeIf(h -> !h.isActive()); }
    public void cleanupDeadProjectiles() { projectiles.removeIf(p -> !p.isActive()); }
    public void cleanupAllDead() {
        cleanupDeadTroops();
        cleanupDeadEnemies();
        cleanupDeadHazards();
        cleanupDeadProjectiles();
        timRedamResponders.removeIf(TimRedamResponder::isFinished);
    }

    // ========== ID GENERATORS ==========

    public int getNextEnemyId() { return nextEnemyId.getAndIncrement(); }
    public int getNextTroopId() { return nextTroopId.getAndIncrement(); }
    public int getNextProjectileId() { return nextProjectileId.getAndIncrement(); }

    // ========== SPAWN TIMING ==========

    public long getLastEnemySpawnTime(String enemyType) {
        return lastEnemySpawnTime.getOrDefault(enemyType, 0L);
    }
    public void setLastEnemySpawnTime(String enemyType, long time) {
        lastEnemySpawnTime.put(enemyType, time);
    }

    public int getEnemySpawnCount(String enemyType) {
        return enemySpawnCounts.getOrDefault(enemyType, 0);
    }
    public void incrementEnemySpawnCount(String enemyType) {
        enemySpawnCounts.merge(enemyType, 1, Integer::sum);
    }

    // ========== TIME & ECONOMY ==========

    /**
     * Update elapsed time (dipanggil tiap frame saat running & not paused).
     */
    public void updateElapsedTime() {
        if (running && !paused) {
            elapsedTime = System.currentTimeMillis() - gameStartTime;
        }
    }

    /**
     * Passive income +2 poin/detik agar ekonomi aksi adil & seimbang.
     * 
     * @param deltaTime ms since last frame
     */
    public void updatePassiveIncome(long deltaTime) {
        if (running && !paused) {
            passiveIncomeTimer += deltaTime;
            if (passiveIncomeTimer >= 1000) {
                solidarityPoints += 2;
                passiveIncomeTimer = 0;
            }
        }
    }

    // ========== CAMERA CONTROL ==========

    /**
     * Scroll kamera manual (mouse wheel, keyboard).
     * 
     * @param deltaY pixel scroll (positif = ke bawah)
     */
    public void scrollCamera(double deltaY) {
        cameraTargetY = Math.max(0, Math.min(WORLD_HEIGHT - VIEWPORT_HEIGHT, cameraTargetY + deltaY));
        lastManualCameraTime = System.currentTimeMillis();
        manualCameraActive = true;
    }

    /**
     * Jump kamera ke Y target instan (klik minimap, hotkey).
     * 
     * @param targetY target Y dunia
     */
    public void jumpCameraTo(double targetY) {
        double clamped = Math.max(0, Math.min(WORLD_HEIGHT - VIEWPORT_HEIGHT, targetY));
        this.cameraY = clamped;
        this.cameraTargetY = clamped;
        lastManualCameraTime = System.currentTimeMillis();
        manualCameraActive = true;
    }

    /**
     * Reset kamera ke mode auto-follow frontline.
     */
    public void resetCameraToFrontline() {
        manualCameraActive = false;
        lastManualCameraTime = 0;
    }

    public boolean isManualCameraActive() { return manualCameraActive; }

    /**
     * Update camera position (smooth follow frontline atau manual).
     * Dipanggil tiap frame dari GamePresenter.update().
     */
    public void updateCamera() {
        long now = System.currentTimeMillis();
        if (manualCameraActive) {
            // Setelah 5 detik tidak ada scroll manual, kembali otomatis mengikuti frontline
            if (now - lastManualCameraTime > 5000) {
                manualCameraActive = false;
            }
        }

        if (!manualCameraActive) {
            double frontlineY = findFrontlineY();
            cameraTargetY = Math.max(0, Math.min(WORLD_HEIGHT - VIEWPORT_HEIGHT, frontlineY - VIEWPORT_HEIGHT / 2));
        }

        double diff = cameraTargetY - cameraY;
        cameraY += diff * 0.15; // Smooth spring dampening
    }

    /**
     * Cari Y frontline (pasukan terdepan = Y terkecil).
     * 
     * @return Y frontline atau default bottom
     */
    private double findFrontlineY() {
        double minY = WORLD_HEIGHT;
        for (Troop troop : playerTroops) {
            if (troop.isActive() && troop.getY() < minY) {
                minY = troop.getY();
            }
        }
        return minY == WORLD_HEIGHT ? WORLD_HEIGHT - VIEWPORT_HEIGHT : minY;
    }

    // ========== VICTORY / DEFEAT ==========

    /**
     * Cek kondisi kemenangan: pasukan mencapai VICTORY_Y (dekat Gerbang Istana).
     * Trigger victory sequence dengan chance based on troops at gate.
     */
    public void checkVictoryCondition() {
        for (Troop troop : playerTroops) {
            if (troop.isActive() && troop.getY() <= VICTORY_Y) {
                triggerVictorySequence();
                return;
            }
        }
    }

    /**
     * Cek kondisi kekalahan: musuh mencapai pangkal jalan (WORLD_HEIGHT - 50).
     */
    public void checkDefeatCondition() {
        for (Enemy enemy : enemies) {
            if (enemy.isActive() && enemy.getY() >= WORLD_HEIGHT - 50) {
                triggerDefeat();
                return;
            }
        }
    }

    private void triggerVictorySequence() {
        int troopsAtGate = countTroopsAtGate();
        double successChance = Math.min(0.9, troopsAtGate * 0.1);

        boolean success = Math.random() < successChance;
        if (success) {
            addAchievement(1000);
        }
        endGame(success);
    }

    private void triggerDefeat() {
        endGame(false);
    }

    private int countTroopsAtGate() {
        int count = 0;
        for (Troop troop : playerTroops) {
            if (troop.isActive() && troop.getY() <= VICTORY_Y + 100) {
                count++;
            }
        }
        return count;
    }

    private void endGame(boolean victory) {
        running = false;
        gameEndTime = System.currentTimeMillis();
        // Catatan: playerDestroyerCount dan playerFireCount sudah diakumulasi
        // secara real-time di GamePresenter saat entity dikalahkan/dipadamkan.
        // Hitung achievement final dari akumulasi run ini.
        // Formula PRD: Σ(poin_lawan) + (jumlah_kabut × 2)
        // playerDestroyerCount = raw count; poin per lawan sudah ditambah ke
        // playerAchievement di GamePresenter. Tidak perlu hitung ulang di sini.
    }

    // ========== LEVEL CONFIG ACCESS ==========

    public LevelConfig getLevelConfig(int level) {
        return levelConfigs.get(level);
    }

    // ========== AWC EASY EVENT ==========

    public boolean isAwcEasyTriggered() { return awcEasyTriggered; }
    public void setAwcEasyTriggered(boolean triggered) { this.awcEasyTriggered = triggered; }

    // ========== ACHIEVEMENT BANNER POPUP ==========

    /**
     * Trigger popup banner gelar/achievement di tengah layar.
     * 
     * @param title   judul banner
     * @param subtitle subtitle banner
     * @param icon    emoji/icon (default ⭐)
     */
    public void triggerAchievementBanner(String title, String subtitle, String icon) {
        this.activeBannerTitle = title;
        this.activeBannerSubtitle = subtitle;
        this.activeBannerIcon = (icon != null ? icon : "⭐");
        this.bannerStartTime = System.currentTimeMillis();
    }

    public boolean isAchievementBannerActive() {
        if (activeBannerTitle == null) return false;
        return (System.currentTimeMillis() - bannerStartTime) < BANNER_DURATION;
    }

    public String getActiveBannerTitle() { return activeBannerTitle; }
    public String getActiveBannerSubtitle() { return activeBannerSubtitle; }
    public String getActiveBannerIcon() { return activeBannerIcon; }

    /**
     * Alpha banner untuk fade in/out animation.
     * 
     * @return 0.0 - 1.0
     */
    public float getBannerAlpha() {
        if (!isAchievementBannerActive()) return 0.0f;
        long elapsed = System.currentTimeMillis() - bannerStartTime;
        if (elapsed < 400) {
            return (float) elapsed / 400.0f; // fade in 400ms
        } else if (elapsed > BANNER_DURATION - 600) {
            return Math.max(0.0f, (float) (BANNER_DURATION - elapsed) / 600.0f); // fade out 600ms
        }
        return 1.0f; // full opacity
    }

    // ========== LEVEL CONFIG INNER CLASS ==========

    /**
     * Konfigurasi per level: enemy types, spawn intervals, max enemies, special rules.
     */
    public static class LevelConfig {
        public int level;
        public String name;
        public List<String> enemyTypes;
        public Map<String, Long> spawnIntervals;
        public int maxEnemies;
        public double fogSpawnRate;
        public boolean hasPenyamar;
        public boolean hasPenembak;
        public boolean hasMobilSemprot;
        public List<String> specialRules;
        public long jammerInterval;
        public long jammerDuration;
        public long jammerCooldown;
        public double fogWindSpeed;
    }
}