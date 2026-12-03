package com.ecowarrior.presenter;

import com.ecowarrior.audio.SoundManager;
import com.ecowarrior.engine.AssetManager;
import com.ecowarrior.engine.CollisionEngine;
import com.ecowarrior.model.GameStateModel;
import com.ecowarrior.model.RoadProfile;
import com.ecowarrior.model.database.AchievementDao;
import com.ecowarrior.model.database.AchievementData;
import com.ecowarrior.model.entity.*;
import com.ecowarrior.model.entity.EnemyState;
import com.ecowarrior.view.GamePlayView;
import com.ecowarrior.view.NegotiationModalView;
import com.ecowarrior.view.WorldProjection;

import javax.swing.*;
import java.awt.*;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * GamePresenter — menghubungkan GameLoop, input mouse/keyboard, dan Model.
 * 
 * Insight 1: Presenter ini adalah satu-satunya kelas yang boleh memanggil
 *   soundManager, achievementDao, dan memodifikasi GameStateModel sekaligus.
 *   View hanya membaca Model; GameLoop hanya memanggil presenter.update().
 * 
 * Insight 2: Semua daftar entity dibaca lewat CopyOnWriteArrayList sehingga
 *   iterasi dari thread game-loop aman, tapi add/remove tetap terjadi di
 *   thread yang sama (game-loop), jadi tidak ada race condition nyata.
 * 
 * Arsitektur MVC:
 * - Model (GameStateModel): State game, entity lists, config, rules
 * - View (GamePlayView): Rendering 60 FPS, input capture, UI
 * - Presenter (GamePresenter): Game logic, collision, spawn, AI, scoring, audio
 * - GameLoop: Fixed timestep 60 FPS thread, calls presenter.update(16ms)
 */
public class GamePresenter {
    // ========== DEPENDENCIES ==========
    
    private GamePlayView  view;                    // View untuk repaint & input
    private final GameStateModel gameStateModel;   // Model state game (data)
    private final AchievementDao achievementDao;   // DAO untuk DB skor/progress
    private SoundManager soundManager;             // Audio manager (SFX & BGM)

    // Callback ke Main untuk kembali ke menu
    private Runnable onReturnToMenu;

    // ========== INPUT STATE ==========
    
    private int mouseWorldX, mouseWorldY;          // Posisi mouse di world coordinates

    // Spawn timers (System.currentTimeMillis) - key: enemy type string
    private final Map<String, Long> enemySpawnTimers = new HashMap<>();

    // Troop selection & deployment
    private int selectedTroopType = -1; // -1 = none, 0-3 = troop, 4 = turret

    // Fog spawn
    private long lastFogSpawnTime = 0;
    private static final long FOG_SPAWN_INTERVAL = 24_000; // ms (hembusan teratur tiap 24 detik)

    // Milestone "ke-50 lawan" bonus
    private boolean milestone50Done = false;

    // Jammer (Level 3 WNK)
    private long lastJammerTime = 0;
    private boolean jammerActive = false;
    private long jammerEndTime   = 0;

    private final Random random = new Random();
    private final CollisionEngine collisionEngine;
    private static final int ROAD_ENEMY_MARGIN = 8;
    private static final int FLANK_SPAWN_DEPTH = 48;

    /**
     * Konstruktor utama (dipanggil dari Main setelah view exists).
     * 
     * @param view            GamePlayView
     * @param gameStateModel  Model state game
     * @param achievementDao  DAO untuk skor & progress
     */
    public GamePresenter(GamePlayView view, GameStateModel gameStateModel, AchievementDao achievementDao) {
        this.view            = view;
        this.gameStateModel  = gameStateModel;
        this.achievementDao  = achievementDao;
        this.collisionEngine = gameStateModel == null ? null : new CollisionEngine(gameStateModel);
        try {
            soundManager = SoundManager.getInstance();
        } catch (Exception e) {
            System.err.println("[GamePresenter] SoundManager init: " + e.getMessage());
        }
    }

    /**
     * Legacy constructor (dipanggil dari Main sebelum view exists).
     * View di-set nanti via setView().
     */
    public GamePresenter(GamePlayView view, GameStateModel gameStateModel) {
        this(view, gameStateModel, new AchievementDao());
    }

    public void setView(GamePlayView view) { this.view = view; }
    public void setOnReturnToMenu(Runnable cb) { this.onReturnToMenu = cb; }

    // ========== BOOT ==========

    /** 
     * Dipanggil oleh Main setelah startNewGame() agar spawn timers tahu level config.
     * Clear timers, init fog timer, load gelar dari DB (async), mulai BGM (async).
     */
    public void initSpawnTimers() {
        enemySpawnTimers.clear();
        if (gameStateModel.getCurrentLevelConfig() != null) {
            for (String t : gameStateModel.getCurrentLevelConfig().enemyTypes) {
                enemySpawnTimers.put(t, System.currentTimeMillis());
            }
        }
        lastFogSpawnTime = System.currentTimeMillis();
        milestone50Done  = false;
        lastJammerTime   = System.currentTimeMillis();
        jammerActive     = false;

        // Load gelar & BGM ASYNC (off EDT) untuk avoid freeze UI
        CompletableFuture.runAsync(() -> {
            loadPlayerGelarAsync();
        });
    }

    /**
     * Load gelar pemain dari DB via AchievementDao (ASYNC).
     * Hitung gelar berdasarkan achievement total:
     *   0: Pejuang Baru (<100), 1: Suara Kecil (100-499), 2: Barisan Panjang (500-1499), 3: Sampai Gerbang (1500+)
     * Tambahkan solidarityPoints bonus gelar (Lv1:+50, Lv2:+100, Lv3:+150).
     */
    private void loadPlayerGelarAsync() {
        String username = gameStateModel.getCurrentUsername();
        if (username == null || username.isBlank()) return;
        
        // Use async DAO with proper chaining - NO .get() blocking
        achievementDao.getUserDataAsync(username).thenAccept(data -> {
            if (data == null) return;
            int ach = data.getAchievement();
            int gelar;
            if      (ach >= 1500) gelar = 3;
            else if (ach >= 500)  gelar = 2;
            else if (ach >= 100)  gelar = 1;
            else                   gelar = 0;
            
            // Update on EDT
            SwingUtilities.invokeLater(() -> {
                gameStateModel.setCurrentGelar(gelar);
                int bonus = switch (gelar) { case 1 -> 50; case 2 -> 100; case 3 -> 150; default -> 0; };
                gameStateModel.addSolidarityPoints(bonus);
            });
        }).exceptionally(ex -> {
            System.err.println("[GamePresenter] Error loading gelar: " + ex.getMessage());
            return null;
        });
        
        // Mulai BGM
        playBGM("paulyudin-game-game-music-573991");
    }

    // ========== MAIN LOOP (dipanggil GameLoop tiap 16ms) ==========

    /**
     * Update game logic per frame (16ms fixed timestep).
     * Urutan: time & economy -> camera -> jammer -> spawn -> entities -> collisions -> buffs -> milestones -> events -> victory/defeat -> cleanup.
     * 
     * @param deltaTime ms since last frame (selalu 16 dari GameLoop)
     */
    public void update(long deltaTime) {
        if (!gameStateModel.isRunning() || gameStateModel.isPaused()) return;

        // Time & Economy
        gameStateModel.updateElapsedTime();
        gameStateModel.updatePassiveIncome(deltaTime);
        gameStateModel.updateCamera();

        // Systems
        updateJammer();
        spawnEnemies();
        spawnFog();
        updateEntities(deltaTime);
        handleCollisions();
        applySuaraTajamBuff();
        checkMilestone50();

        // Event Mobil AWC di Easy jika pertandingan sudah berjalan 45 detik
        if (gameStateModel.getCurrentLevel() == 1 && gameStateModel.getElapsedTime() >= 45_000 && !gameStateModel.isAwcEasyTriggered()) {
            triggerAwcEasyEvent();
        }

        checkVictory();
        checkDefeat();
        gameStateModel.cleanupAllDead();
    }

    /** Dipanggil oleh GameLoop untuk meminta repaint pada EDT. */
    public void requestRepaint() {
        if (view != null) view.repaint();
    }

    // ========== ENTITIES UPDATE ==========

    private void updateEntities(long deltaTime) {
        updateEnemyInterception();
        for (Troop  t : gameStateModel.getPlayerTroops()) t.update(deltaTime);
        for (Enemy e : gameStateModel.getEnemies()) {
            e.update(deltaTime);
            clampEnemyToRoad(e);
        }
        for (HazardFog h : gameStateModel.getHazards())   h.update(deltaTime);
        for (Turret tu : gameStateModel.getTurrets())      tu.update(deltaTime);
        gameStateModel.updateTimRedamResponders(deltaTime, this::onFogExtinguished);

        // Proyektil — salin ke list baru karena CopyOnWriteArrayList tidak
        // mendukung Iterator.remove(); kita hapus via model setelah iterasi
        List<Projectile> toRemove = new ArrayList<>();
        for (Projectile p : gameStateModel.getProjectiles()) {
            p.update(deltaTime);
            if (!p.isActive()) toRemove.add(p);
        }
        for (Projectile p : toRemove) gameStateModel.removeProjectile(p);
    }

    /**
     * Enemy Interception AI: Musuh aktif mencari troop terdekat dalam range untuk dihadang.
     * Jika troop di depan (dy >= -40 && dy <= 380) dan horizontal dekat (dx <= 280),
     * musuh steer ke arah troop (bisa dari trotoar ke tengah jalan).
     * Jika tidak ada target dekat, musuh bertahan di sisi lajurnya.
     * Clamp seluruh badan ke aspal agar musuh tidak keluar jalan.
     */
    private void updateEnemyInterception() {
        List<Enemy> enemies = gameStateModel.getEnemies();
        List<Troop> troops = gameStateModel.getPlayerTroops();

        for (Enemy e : enemies) {
            if (!e.isActive()) continue;
            if (e.isBlocked()) continue; // Sedang tertahan adu dorong, jangan paksa laju maju

            // Cari troop terdekat dalam jangkauan deteksi untuk dihadang
            Troop targetTroop = null;
            double minDist = Double.MAX_VALUE;

            for (Troop t : troops) {
                if (!t.isActive()) continue;
                // Pasukan player yang berada di depan musuh (arah ke bawah atau samping)
                double dy = t.getY() - e.getY();
                if (dy >= -40 && dy <= 380) {
                    double dx = Math.abs(t.getX() - e.getX());
                    if (dx <= 280) {
                        double dist = Math.hypot(dx, dy);
                        if (dist < minDist) {
                            minDist = dist;
                            targetTroop = t;
                        }
                    }
                }
            }

            if (targetTroop != null) {
                double dx = targetTroop.getX() - e.getX();
                if (Math.abs(dx) > 12) {
                    // Musuh geser jalur secara aktif menuju pasukan player untuk menghadang (bisa dari trotoar ke tengah)
                    double steerSpeed = 64.0;
                    e.setVelocity(Math.signum(dx) * steerSpeed, e.getPatrolSpeed());
                } else {
                    e.setVelocity(0, e.getPatrolSpeed());
                }
            } else {
                // Jika musuh berada di trotoar luar jalur dan belum ada target dekat, perlahan merapat ke arah jalan
                if (e.getX() < GameStateModel.WORLD_WIDTH / 2.0) {
                    e.setVelocity(24.0, e.getPatrolSpeed());
                } else if (e.getX() > GameStateModel.WORLD_WIDTH / 2.0) {
                    e.setVelocity(-24.0, e.getPatrolSpeed());
                } else {
                    e.setVelocity(0, e.getPatrolSpeed());
                }
            }

            clampEnemyToRoad(e);
        }
    }

    private void clampEnemyToRoad(Enemy enemy) {
        if (!enemy.isActive()) return;
        if (collisionEngine == null) return;
        try {
            collisionEngine.clampToRoad(enemy, ROAD_ENEMY_MARGIN);
        } catch (IllegalArgumentException tooWide) {
            throw new IllegalStateException("Enemy wider than road: " + enemy.getClass().getSimpleName(), tooWide);
        }
    }

    // ========== COLLISION SYSTEM ==========

    private void handleCollisions() {
        List<Troop>      troops    = gameStateModel.getPlayerTroops();
        List<Enemy>      enemies   = gameStateModel.getEnemies();
        List<HazardFog>  hazards   = gameStateModel.getHazards();
        List<Projectile> projs     = gameStateModel.getProjectiles();
        List<Turret>     turrets   = gameStateModel.getTurrets();

        // 1. Troop ↔ Enemy (Tug-of-War Push & Solid Blocking)
        Set<Troop> engagedTroops = new HashSet<>();
        Set<Enemy> engagedEnemies = new HashSet<>();

        for (Troop troop : troops) {
            if (!troop.isActive()) continue;
            for (Enemy enemy : enemies) {
                if (!enemy.isActive()) continue;
                if (troop.intersects(enemy)) {
                    engagedTroops.add(troop);
                    engagedEnemies.add(enemy);
                    resolveTugOfWar(troop, enemy);
                }
            }
        }

        // 2. Troop ↔ Troop (Formasi Barisan Mahasiswa: Pasukan di belakang menahan jika kawan di depannya tertahan)
        for (int i = 0; i < troops.size(); i++) {
            Troop tFront = troops.get(i);
            if (!tFront.isActive()) continue;
            for (int j = 0; j < troops.size(); j++) {
                if (i == j) continue;
                Troop tBack = troops.get(j);
                if (!tBack.isActive()) continue;

                // Jika berada di lajur yang sama (selisih X dekat)
                if (Math.abs(tBack.getX() - tFront.getX()) < 38) {
                    // tBack berada tepat di belakang tFront (Y lebih besar)
                    double frontTailY = tFront.getY() + tFront.getHeight() - 6;
                    if (tBack.getY() > tFront.getY() && tBack.getY() < frontTailY) {
                        tBack.setY(frontTailY);
                        if (tFront.isBlocked()) {
                            tBack.setBlocked(true);
                            engagedTroops.add(tBack);
                            tBack.setVelocity(0, 0);
                        }
                    }
                }
            }
        }

        // 3. Enemy ↔ Enemy (Barikade Lawan: Musuh di belakang menahan jika kawan di depannya tertahan)
        for (int i = 0; i < enemies.size(); i++) {
            Enemy eFront = enemies.get(i);
            if (!eFront.isActive()) continue;
            for (int j = 0; j < enemies.size(); j++) {
                if (i == j) continue;
                Enemy eBack = enemies.get(j);
                if (!eBack.isActive()) continue;

                if (Math.abs(eBack.getX() - eFront.getX()) < 38) {
                    // eBack berada tepat di belakang eFront (Y lebih kecil)
                    double frontHeadY = eFront.getY() - eBack.getHeight() + 6;
                    if (eBack.getY() < eFront.getY() && eBack.getY() > frontHeadY) {
                        eBack.setY(frontHeadY);
                        if (eFront.isBlocked()) {
                            eBack.setBlocked(true);
                            engagedEnemies.add(eBack);
                            eBack.setVelocity(0, 0);
                        }
                    }
                }
            }
        }

        // Lepaskan status blocked bagi unit yang tidak sedang bertarung atau berbaris tertahan
        for (Troop t : troops) {
            if (!engagedTroops.contains(t) && t.isBlocked()) {
                t.setBlocked(false);
            }
        }
        for (Enemy e : enemies) {
            if (!engagedEnemies.contains(e) && e.isBlocked()) {
                e.setBlocked(false);
            }
        }

        // 4. Troop ↔ HazardFog
        for (Troop troop : troops) {
            if (!troop.isActive()) continue;
            for (HazardFog fog : hazards) {
                if (!fog.isActive()) continue;
                if (troop.intersects(fog)) {
                    if (!(troop instanceof TimRedam) && !troop.hasSiPemberaniBuff()) {
                        troop.setVelocity(
                            troop.getVelocityX() * fog.getSlowFactor(),
                            troop.getVelocityY() * fog.getSlowFactor());
                    }
                    if (troop instanceof TimRedam td) {
                        td.extinguishFog(fog);
                        if (!fog.isActive()) onFogExtinguished();
                    }
                }
            }
        }

        // Enemy ↔ HazardFog (juga melambat)
        for (Enemy enemy : enemies) {
            if (!enemy.isActive()) continue;
            for (HazardFog fog : hazards) {
                if (fog.isActive() && enemy.intersects(fog)) {
                    enemy.setVelocity(
                        enemy.getVelocityX() * fog.getSlowFactor(),
                        enemy.getVelocityY() * fog.getSlowFactor());
                }
            }
        }

        // Projectile ↔ Enemy
        for (Projectile p : projs) {
            if (!p.isActive()) continue;
            for (Enemy enemy : enemies) {
                if (!enemy.isActive()) continue;
                if (p.getOwner() == enemy) continue;
                if (p.intersects(enemy)) {
                    enemy.takeDamage((int) p.getDamage());
                    p.onHit(enemy);
                    if (!enemy.isActive()) onEnemyDefeated(enemy);
                    if (!p.isActive()) break;
                }
            }
        }

        // Projectile (EXTINGUISH/WATER) ↔ HazardFog
        for (Projectile p : projs) {
            if (!p.isActive()) continue;
            if (p.getType() != Projectile.ProjectileType.EXTINGUISH_SPRAY &&
                p.getType() != Projectile.ProjectileType.WATER_SPRAY) continue;
            for (HazardFog fog : hazards) {
                if (!fog.isActive()) continue;
                if (p.intersects(fog)) {
                    fog.reduceIntensity((int) p.getDamage());
                    p.onHit(fog);
                    if (!fog.isActive()) onFogExtinguished();
                    if (!p.isActive()) break;
                }
            }
        }

        // Projectile (WATER_SPRAY Mobil Semprot) ↔ Troop
        for (Projectile p : projs) {
            if (!p.isActive()) continue;
            if (p.getType() != Projectile.ProjectileType.WATER_SPRAY) continue;
            for (Troop troop : troops) {
                if (!troop.isActive()) continue;
                if (p.getOwner() == troop) continue;
                if (p.intersects(troop)) {
                    troop.takeDamage((int) p.getDamage());
                    p.onHit(troop);
                    if (!p.isActive()) break;
                }
            }
        }

        // Gelombang Orasi Pos Suara (Akustik Orasi Kuat & Berdampak Signifikan)
        long now = System.currentTimeMillis();
        for (Turret turret : turrets) {
            if (!turret.isActive()) continue;
            if (!turret.canFire(now)) continue;
            turret.triggerWave(now);

            double wr = turret.getWaveRadius();
            double wrSq = wr * wr;
            boolean hitAny = false;

            // 1. Menghantam Musuh: Memperlambat, Mendorong Mundur, dan Memberikan Tekanan Moral
            for (Enemy enemy : enemies) {
                if (!enemy.isActive()) continue;
                double dx = enemy.getX() - turret.getX();
                double dy = enemy.getY() - turret.getY();
                if (dx * dx + dy * dy <= wrSq) {
                    hitAny = true;
                    // Perlambat kecepatan musuh sebesar 50%
                    enemy.setVelocity(enemy.getVelocityX() * 0.5, enemy.getVelocityY() * 0.5);
                    // Dorong musuh mundur ke atas (menjauh dari rakyat)
                    enemy.setY(enemy.getY() - 14.0);
                    // Beri damage akustik orasi
                    enemy.takeDamage(4);
                    if (!enemy.isActive()) {
                        onEnemyDefeated(enemy);
                    }
                }
            }

            // 2. Mengobarkan Semangat Pasukan Mahasiswa dalam Jangkauan Suara
            for (Troop troop : gameStateModel.getPlayerTroops()) {
                if (!troop.isActive()) continue;
                double dx = troop.getX() - turret.getX();
                double dy = troop.getY() - turret.getY();
                if (dx * dx + dy * dy <= wrSq) {
                    // Regenerasi solidaritas mahasiswa
                    troop.setHealth(troop.getHealth() + 2);
                }
            }

            if (hitAny) {
                gameStateModel.addSolidarityPoints(2);
            }
        }
    }

    /**
     * Resolve Tug-of-War antara Troop dan Enemy.
     * 1. KOREKSI POSISI & SOLID BODY BLOCKING (Anti-Menembus):
     *    Mahasiswa bergerak dari bawah ke atas (Y mengecil), Musuh dari atas ke bawah (Y membesar).
     *    Batas kontak fisik di mana garis depan mahasiswa menahan bagian bawah musuh:
     *    minOverlap = 8px agar terlihat benturan badan/tameng yang kokoh.
     * 2. DINAMIKA ADU DORONG (TUG-OF-WAR DRIFT):
     *    Selisih daya dorong menentukan pergeseran garis depan secara dramatis.
     *    driftSpeed = (tp - ep) / (tp + ep) * 35.0; positif = mahasiswa mendorong mundur musuh ke atas.
     * 3. COMBAT DAMAGE TICK berdasarkan attack cooldown masing-masing.
     */
    private void resolveTugOfWar(Troop troop, Enemy enemy) {
        if (!troop.isActive() || !enemy.isActive()) return;

        double tp  = troop.getPushPower();
        double ep  = enemy.getPushPower();
        double tot = tp + ep;
        if (tot <= 0) return;

        // Keduanya terkunci dalam benturan fisik: hentikan laju patrol & laju bebas mereka
        troop.setBlocked(true);
        enemy.setBlocked(true);

        // 1. KOREKSI POSISI & SOLID BODY BLOCKING (Anti-Menembus):
        double minOverlap = 8.0; // Overlap visual 8px agar terlihat benturan badan/tameng yang kokoh
        double contactY = enemy.getY() + enemy.getHeight() - minOverlap;

        if (troop.getY() < contactY) {
            // Mahasiswa tertahan keras oleh barikade musuh, tidak boleh menembus lewat!
            troop.setY(contactY);
        }

        // 2. DINAMIKA ADU DORONG (TUG-OF-WAR DRIFT):
        double netPush = tp - ep;
        // Kecepatan pergeseran garis benturan (nominal 16ms frame step)
        double driftSpeed = (netPush / tot) * 35.0; // positif = mahasiswa mendorong mundur musuh ke atas
        double dt = 0.016;

        if (driftSpeed > 0) {
            // Pasukan mahasiswa lebih kuat: Musuh terdorong mundur ke atas, pasukan mengiringi
            enemy.setY(enemy.getY() - (driftSpeed * dt));
            troop.setY(enemy.getY() + enemy.getHeight() - minOverlap);
        } else if (driftSpeed < 0) {
            // Musuh lebih kuat: Pasukan mahasiswa terdorong mundur ke bawah
            double pushDown = Math.abs(driftSpeed) * dt;
            troop.setY(troop.getY() + pushDown);
            enemy.setY(troop.getY() - enemy.getHeight() + minOverlap);
        }

        // Kunci kecepatan gerak bebas menjadi 0 saat kontak
        troop.setVelocity(0, 0);
        enemy.setVelocity(0, 0);

        // 3. COMBAT DAMAGE TICK (Berdasarkan Attack Cooldown masing-masing)
        long now = System.currentTimeMillis();
        boolean didCombatHit = false;

        // Serangan Pasukan Mahasiswa (Tergantung attack cooldown & persona masing-masing)
        if (troop.canAttack(now)) {
            int dmg = troop.getAttackDamage();
            enemy.takeDamage(dmg);
            troop.recordAttack(now);
            didCombatHit = true;
        }

        // Serangan Musuh (Tergantung attack cooldown & senjata masing-masing)
        if (enemy.canAttack(now)) {
            int dmg = enemy.getAttackDamage();
            troop.takeDamage(dmg);
            enemy.recordAttack(now);
            didCombatHit = true;
        }

        if (didCombatHit) {
            playSound("collision");
        }

        if (!enemy.isActive()) onEnemyDefeated(enemy);
    }

    // ========== SCORE & BUFF EVENTS ==========

    private void onEnemyDefeated(Enemy enemy) {
        int pts = enemy.getDestroyValue();     // poin untuk resource
        if (enemy instanceof com.ecowarrior.model.entity.MobilSemprot && pts == 0) {
            pts = 50; // Hadiah besar untuk menumbangkan mobil water cannon
            gameStateModel.triggerAchievementBanner(
                "🌊 GELAR: PENAKLUK WATER CANNON!",
                "Armada semprot air aparat berhasil dipukul mundur! (+50 Poin)",
                "🏆"
            );
            playSound("undian_menang");
        }
        int ach = enemy.getAchievementValue(); // poin untuk achievement
        gameStateModel.addSolidarityPoints(pts);
        gameStateModel.addAchievement(ach);
        gameStateModel.incrementDestroyerCount();
        gameStateModel.incrementEnemiesDefeated();
        playSound("enemy_defeat");
    }

    private void onFogExtinguished() {
        gameStateModel.addSolidarityPoints(15);
        gameStateModel.addAchievement(2); // ×2 per PRD
        gameStateModel.incrementFireCount();
        gameStateModel.incrementFogExtinguished();
        // Si Pemberani buff aktif pada kabut pertama yang dipadamkan
        if (!gameStateModel.isSiPemberaniActivated()
                && gameStateModel.getFogExtinguishedThisRun() == 1) {
            activateSiPemberani();
        } else {
            gameStateModel.triggerAchievementBanner(
                "💨 KABUT PEDIH DIPADAMKAN!",
                "Titik api gas air mata berhasil dinetralkan! (Fire +1, Poin +15)",
                "💧"
            );
        }
        playSound("extinguish");
    }

    private void activateSiPemberani() {
        for (Troop t : gameStateModel.getPlayerTroops()) t.applySiPemberaniBuff();
        gameStateModel.setSiPemberaniActivated(true);
        gameStateModel.triggerAchievementBanner(
            "🏆 GELAR DIRAIH: SI PEMBERANI!",
            "Seluruh barisan kini kebal perlambatan gas & bergerak lebih cepat!",
            "⭐"
        );
        playSound("buff_activate");
    }

    private void applySuaraTajamBuff() {
        for (Troop t : gameStateModel.getPlayerTroops()) {
            if (t instanceof SuaraTajam st) {
                st.applyBuff(gameStateModel.getPlayerTroops());
            }
        }
    }

    private void checkMilestone50() {
        if (!milestone50Done && gameStateModel.getPlayerDestroyerCount() >= 50) {
            milestone50Done = true;
            gameStateModel.addSolidarityPoints(100);
            gameStateModel.triggerAchievementBanner(
                "✊ PRESTASI: PENGGERAK MASSA!",
                "Berhasil melumpuhkan 50 lawan! (+100 Modal Kebersamaan)",
                "🎖️"
            );
            playSound("undian_menang");
        }
    }

    // ========== SPAWN SYSTEM ==========

    private void spawnEnemies() {
        GameStateModel.LevelConfig cfg = gameStateModel.getCurrentLevelConfig();
        if (cfg == null) return;
        long now = System.currentTimeMillis();

        for (String type : cfg.enemyTypes) {
            if ("PENEMBAK".equals(type) && !hasSuaraTajamDeployed()) continue;
            if ("MOBIL_SEMPROT".equals(type)
                && gameStateModel.getEnemies().stream().anyMatch(en -> en.isActive() && en instanceof MobilSemprot)) {
                continue;
            }

            long last     = enemySpawnTimers.getOrDefault(type, 0L);
            long interval = cfg.spawnIntervals.getOrDefault(type, 5000L);
            if (jammerActive) interval = (long)(interval * 1.2); // +20% saat jammer aktif

            if (now - last < interval) continue;
            if (gameStateModel.getEnemies().size() >= cfg.maxEnemies) continue;

            int spawnY = 50 + random.nextInt(40);
            Enemy e = createEnemy(type, 0, spawnY);
            if (e != null) {
                int minX = (int)Math.ceil(RoadProfile.leftEdgeAt(0) + ROAD_ENEMY_MARGIN);
                int maxX = (int)Math.floor(RoadProfile.rightEdgeAt(0) - e.getWidth() - ROAD_ENEMY_MARGIN);
                if (maxX < minX) {
                    throw new IllegalStateException("Enemy wider than road: " + e.getClass().getSimpleName());
                }
                boolean flanker = "PREMAN".equals(type) || "PENYAMAR".equals(type);
                int spawnX;
                if (flanker) {
                    int flankDepth = Math.min(FLANK_SPAWN_DEPTH, maxX - minX);
                    spawnX = random.nextBoolean()
                        ? minX + random.nextInt(flankDepth + 1)
                        : maxX - random.nextInt(flankDepth + 1);
                } else {
                    spawnX = minX + random.nextInt(maxX - minX + 1);
                }
                e.setX(spawnX);
                gameStateModel.addEnemy(e);
                gameStateModel.incrementEnemySpawnCount(type);
                enemySpawnTimers.put(type, now);
            }
        }
    }

    private void spawnFog() {
        GameStateModel.LevelConfig cfg = gameStateModel.getCurrentLevelConfig();
        if (cfg == null) return;
        long now = System.currentTimeMillis();
        if (now - lastFogSpawnTime < FOG_SPAWN_INTERVAL) return;
        lastFogSpawnTime = now;
        if (random.nextDouble() > cfg.fogSpawnRate) return;

        // Cek agar tidak ada lebih dari 2 kabut aktif bersamaan di layar
        long activeFogCount = gameStateModel.getHazards().stream().filter(HazardFog::isActive).count();
        if (activeFogCount >= 2) return;

        int roadLeft = (GameStateModel.WORLD_WIDTH - 400) / 2;
        int fogX = roadLeft + 20 + random.nextInt(260);

        // Spawn di depan barisan mahasiswa terdepan
        double frontY = 1500;
        for (Troop t : gameStateModel.getPlayerTroops()) {
            if (t.isActive() && t.getY() < frontY) frontY = t.getY();
        }
        int fogY = (int) Math.max(350, frontY - 220 - random.nextInt(200));

        HazardFog fog = new HazardFog(fogX, fogY, fogX / 48, fogY / 48);
        fog.setAnimFrames(AssetManager.getInstance().getAnimationFrames("kabut_pedih", 3));
        gameStateModel.addHazard(fog);

        gameStateModel.triggerAchievementBanner(
            "💨 GAS AIR MATA BERHEMBUS!",
            "Pandangan terhalang kabut! Klik kabut untuk memadamkan (+Fire)!",
            "⚠️"
        );
        playSound("extinguish");
    }

    private boolean hasSuaraTajamDeployed() {
        return gameStateModel.getPlayerTroops().stream()
            .anyMatch(t -> t instanceof SuaraTajam && t.isActive());
    }

    // ========== JAMMER (LEVEL 3) ==========

    private void updateJammer() {
        GameStateModel.LevelConfig cfg = gameStateModel.getCurrentLevelConfig();
        if (cfg == null || cfg.specialRules == null) return;
        if (!cfg.specialRules.contains("JAMMER_SINYAL")) return;

        long now = System.currentTimeMillis();
        if (jammerActive) {
            if (now >= jammerEndTime) {
                jammerActive = false;
                lastJammerTime = now;
                // Pulihkan Turrets
                // (Turrets sudah distop via isJammerActive() yang dicek di render)
            }
        } else {
            if (now - lastJammerTime >= cfg.jammerInterval) {
                jammerActive   = true;
                jammerEndTime  = now + cfg.jammerDuration;
            }
        }
    }

    public boolean isJammerActive() { return jammerActive; }

    // ========== VICTORY / DEFEAT ==========

    private void checkVictory() {
        for (Troop t : gameStateModel.getPlayerTroops()) {
            if (t.isActive() && t.getY() <= GameStateModel.VICTORY_Y + 40) {
                // Delegasi pejuang berhasil menembus barikade dan masuk gedung sidang
                t.setActive(false);
                gameStateModel.incrementTroopsBreached();
                gameStateModel.addSolidarityPoints(40);
                gameStateModel.addAchievement(60);
                playSound("undian_menang");

                // Cek event AWC di Level Easy:
                // Begitu delegasi ke-2 atau ke-3 berhasil tembus (dan AWC belum keluar),
                // aparat langsung menurunkan armada Mobil Semprot AWC!
                int breached = gameStateModel.getTroopsBreachedCount();
                if (gameStateModel.getCurrentLevel() == 1 && breached >= 2 && !gameStateModel.isAwcEasyTriggered()) {
                    triggerAwcEasyEvent();
                }

                // Cek kuorum tuntutan sidang rakyat
                if (gameStateModel.isKuorumAchieved()) {
                    triggerNegotiation();
                    return;
                }
            }
        }
    }

    private void triggerAwcEasyEvent() {
        if (gameStateModel.isAwcEasyTriggered()) return;
        gameStateModel.setAwcEasyTriggered(true);
        // Spawn Mobil Semprot AWC di jalan depan Gedung Sidang (Y = 220, X = 360)
        Enemy awc = createEnemy("MOBIL_SEMPROT", 360, 220);
        if (awc != null) {
            awc.setVelocity(0, 50.0);
            gameStateModel.addEnemy(awc);
            gameStateModel.triggerAchievementBanner(
                "🚨 DARURAT: APARAT MENGERAHKAN WATER CANNON!",
                "Mobil semprot air turun menghadang di depan Gedung Sidang!",
                "🌊"
            );
            playSound("buff_activate");
        }
    }

    private void checkDefeat() {
        for (Enemy e : gameStateModel.getEnemies()) {
            if (e.isActive() && e.getY() >= GameStateModel.WORLD_HEIGHT - 50) {
                endGame(false);
                return;
            }
        }
    }

    private void triggerNegotiation() {
        gameStateModel.setRunning(false); // pause loop
        SwingUtilities.invokeLater(() -> {
            Window owner = view != null ? SwingUtilities.getWindowAncestor(view) : null;
            Frame frame  = (owner instanceof Frame f) ? f : new Frame();
            NegotiationModalView modal = new NegotiationModalView(frame, this, gameStateModel);
            int troopsAtGate = (int) gameStateModel.getPlayerTroops().stream()
                .filter(t -> t.isActive() && t.getY() <= GameStateModel.VICTORY_Y + 100)
                .count();
            modal.startNegotiation(troopsAtGate);
            modal.setVisible(true);
        });
    }

    public void onNegotiationResult(boolean success) {
        endGame(success);
    }

    private void endGame(boolean victory) {
        gameStateModel.setRunning(false);
        stopBGM();

        // Snapshot nilai sebelum async (hindari race condition saat model di-reset)
        final String username  = gameStateModel.getCurrentUsername();
        final int destroyer    = gameStateModel.getPlayerDestroyerCount();
        final int fire         = gameStateModel.getPlayerFireCount();
        final int achievement  = gameStateModel.getPlayerAchievement();
        final int level        = gameStateModel.getCurrentLevel();

        // Simpan skor ASYNC (tidak blocking EDT) lalu tampilkan dialog di EDT
        achievementDao.updateScoreAsync(username, destroyer, fire, achievement)
            .thenCompose(ok -> {
                // Simpan level tertinggi jika menang, skip jika kalah
                if (victory && username != null && !username.isBlank()) {
                    return achievementDao.saveUserHighestLevelAsync(username, level);
                }
                return java.util.concurrent.CompletableFuture.completedFuture(false);
            })
            .whenComplete((ok, ex) -> {
                // whenComplete dijalankan baik sukses maupun gagal — dialog selalu muncul
                if (ex != null) {
                    System.err.println("[GamePresenter] DB save error: " + ex.getMessage());
                }
                SwingUtilities.invokeLater(() -> {
                    String sound = victory ? "menang" : "kalah";
                    playSound(sound);

                    String msg = victory
                        ? "🎉 6 AGENDA REFORMASI DISAHKAN!\n\nSkor Achievement run ini: " + achievement
                        : "Negosiasi Buntu — Massa Mundur Teratur.\n\nSkor Achievement run ini: " + achievement;
                    String title = victory ? "KEMENANGAN MUTLAK!" : "NEGOSIASI BUNTU";
                    int type  = victory ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.WARNING_MESSAGE;

                    JOptionPane.showMessageDialog(view, msg, title, type);

                    if (onReturnToMenu != null) onReturnToMenu.run();
                });
            });
    }

    // ========== INPUT HANDLERS ==========

    public int getSelectedTroopType() { return selectedTroopType; }
    public void setSelectedTroopType(int type) {
        this.selectedTroopType = type;
        if (view != null) view.setSelectedTroopIndex(type);
    }

    /**
     * Handle mouse click (kiri) - dispatch ke aksi berdasarkan target:
     * 1. Klik kabut -> padamkan + spawn Tim Redam
     * 2. Klik musuh -> command marker (pasukan terdekat fokus ke musuh)
     * 3. Klik dengan troop terpilih -> deploy troop/turret
     * 4. Default -> rally point untuk pasukan terdekat
     */
    public void onMouseClick(int screenX, int screenY, int worldX, int worldY) {
        if (!gameStateModel.isRunning() || gameStateModel.isPaused()) return;
        mouseWorldX = worldX;
        mouseWorldY = worldY;

        // 1. Klik pada kabut pedih -> semprot air padamkan kabut langsung (Fire +1)
        for (HazardFog fog : gameStateModel.getHazards()) {
            if (fog.isActive() && fog.contains(worldX, worldY)) {
                fog.reduceIntensity(3); // 2 kali klik langsung padam
                gameStateModel.spawnTimRedamResponder(fog.getX() + 24, fog.getY() + 24);
                if (!fog.isActive()) {
                    onFogExtinguished();
                } else {
                    playSound("extinguish");
                }
                return;
            }
        }

        // 2. Klik pada musuh -> Command Marker (pasukan terdekat fokus ke musuh ini)
        for (Enemy enemy : gameStateModel.getEnemies()) {
            if (enemy.isActive() && enemy.contains(worldX, worldY)) {
                Troop nearest = findNearestTroop(worldX, worldY);
                if (nearest != null) nearest.setTarget(worldX, worldY);
                playSound("click");
                return;
            }
        }

        // 3. Jika ada kartu pasukan terpilih dan klik di area pelepasan (bawah layar)
        if (selectedTroopType >= 0) {
            if (selectedTroopType == 5) {
                // Turret Pos Suara
                deployTurretAt(worldX, worldY);
            } else if (selectedTroopType >= 0 && selectedTroopType < 5) {
                // Troop pejuang
                deployTroopAt(selectedTroopType, worldX, worldY);
            }
            selectedTroopType = -1;
            if (view != null) view.setSelectedTroopIndex(-1);
            return;
        }

        // 4. Default: pasang command rally point untuk pasukan terdekat
        Troop nearest = findNearestTroop(worldX, worldY);
        if (nearest != null) {
            nearest.setTarget(worldX, worldY);
        }
    }

    // Overload untuk kompatibilitas
    public void onMouseClick(int worldX, int worldY) {
        int screenY = worldY - (int) gameStateModel.getCameraY();
        onMouseClick(worldX, screenY, worldX, worldY);
    }

    public void onRightClick(int worldX, int worldY) {
        selectedTroopType = -1;
        if (view != null) view.setSelectedTroopIndex(-1);
    }

    public void onMouseMove(int sx, int sy) { /* posisi mouse */ }

    /**
     * Deploy troop via hotkey (1-4) - spawn di pangkal jalan (anti-cheat).
     * Validasi cost & cooldown.
     */
    public void deployTroop(int index) {
        if (!gameStateModel.isRunning() || gameStateModel.isPaused()) return;
        if (index == 5) {
            deployTurret();
            return;
        }
        if (index < 0 || index > 4) return;
        int[] baseCosts = {10, 25, 40, 50, 90};
        int cost = (int) Math.round(baseCosts[index] * (jammerActive ? 1.2 : 1.0));
        if (gameStateModel.getSolidarityPoints() < cost) {
            playSound("gavel_fail");
            return;
        }

        // Spawn di pangkal jalan mahasiswa (Anti-cheat)
        int spawnX = (int)(RoadProfile.leftEdgeAt(0) + 32)
            + random.nextInt((int)(RoadProfile.rightEdgeAt(0) - RoadProfile.leftEdgeAt(0) - 64));
        int spawnFootY = GameStateModel.DROP_ZONE_MIN_Y + 64
            + random.nextInt(GameStateModel.DROP_ZONE_MAX_Y - GameStateModel.DROP_ZONE_MIN_Y - 64 + 1);
        deployTroopAt(index, spawnX, spawnFootY);
    }

    /**
     * Deploy troop at world coordinates (dari klik mouse atau drag-drop).
     * Mekanisme Adil & Fleksibel:
     * Pemain bebas drop di mana saja di layar/jalan saat memantau musuh,
     * namun pasukan SELALU berangkat dari pangkal jalan (area konsolidasi mahasiswa).
     */
    public void deployTroopAt(int index, int worldX, int worldY) {
        if (!gameStateModel.isRunning() || gameStateModel.isPaused()) return;
        if (index == 5) {
            deployTurretAt(worldX, worldY);
            return;
        }
        int[] baseCosts = {10, 25, 40, 50, 90};
        if (index < 0 || index >= baseCosts.length) return;
        // Clamp Y to Muster Zone so player can click anywhere on the road while troops still march from Pangkal Pasukan
        int clampedY = Math.max(GameStateModel.DROP_ZONE_MIN_Y + 64, Math.min(GameStateModel.DROP_ZONE_MAX_Y, worldY));
        int clampedX = (int) Math.max(RoadProfile.leftEdgeAt(0) + 32, Math.min(RoadProfile.rightEdgeAt(0) - 32, worldX));
        if (!isInsideMusterZone(clampedX, clampedY, 48, 64)) return;
        int cost = (int) Math.round(baseCosts[index] * (jammerActive ? 1.2 : 1.0));
        if (gameStateModel.getSolidarityPoints() < cost) {
            playSound("gavel_fail");
            return;
        }

        // worldX marks unit center; worldY marks projected foot anchor.
        Troop t = createTroop(index, clampedX - 24, clampedY - 64);
        if (t == null) return;
        t.setDeployed();
        if (gameStateModel.isSiPemberaniActivated()) t.applySiPemberaniBuff();
        gameStateModel.addTroop(t);
        gameStateModel.spendSolidarityPoints(cost);
        t.setVelocity(0, -t.getSpeed());
        playSound("deploy");
    }

    public void deployTurret() {
        int x = (int)(RoadProfile.leftEdgeAt(0) + 32)
            + random.nextInt((int)(RoadProfile.rightEdgeAt(0) - RoadProfile.leftEdgeAt(0) - 64));
        int footY = GameStateModel.DROP_ZONE_MIN_Y + 60
            + random.nextInt(GameStateModel.DROP_ZONE_MAX_Y - GameStateModel.DROP_ZONE_MIN_Y - 60 + 1);
        deployTurretAt(x, footY);
    }

    public void deployTurretAt(int worldX, int worldY) {
        if (!gameStateModel.isRunning() || gameStateModel.isPaused()) return;
        if (jammerActive) {
            playSound("gavel_fail");
            return; // Jammer memblokir turret baru
        }
        int cost = 140;
        if (gameStateModel.getSolidarityPoints() < cost) {
            playSound("gavel_fail");
            return;
        }
        int clampedY = Math.max(GameStateModel.DROP_ZONE_MIN_Y + 60, Math.min(GameStateModel.DROP_ZONE_MAX_Y, worldY));
        int clampedX = (int) Math.max(RoadProfile.leftEdgeAt(0) + 32, Math.min(RoadProfile.rightEdgeAt(0) - 32, worldX));
        if (!isInsideMusterZone(clampedX, clampedY, 48, 60)) return;
        // Pos Suara shares clicked foot anchor with its ghost preview.
        Turret turret = new Turret(clampedX - 24, clampedY - 60);
        turret.setAnimFrames(AssetManager.getInstance().getAnimationFrames("pos_suara", 3));
        BufferedImage frame0 = AssetManager.getInstance().getImage("pos_suara_0");
        if (frame0 != null) turret.setSprite(frame0);
        gameStateModel.addTurret(turret);
        gameStateModel.spendSolidarityPoints(cost);
        playSound("deploy");
    }

    public void togglePause() {
        if (!gameStateModel.isRunning()) return;
        gameStateModel.setPaused(!gameStateModel.isPaused());
    }

    public void onSpacePressed() {
        // Space = simpan skor lalu kembali ke menu (ASYNC agar tidak blocking EDT)
        gameStateModel.setRunning(false);
        stopBGM();
        final String username  = gameStateModel.getCurrentUsername();
        final int destroyer    = gameStateModel.getPlayerDestroyerCount();
        final int fire         = gameStateModel.getPlayerFireCount();
        final int achievement  = gameStateModel.getPlayerAchievement();
        achievementDao.updateScoreAsync(username, destroyer, fire, achievement)
            .whenComplete((ok, ex) -> {
                if (ex != null) System.err.println("[GamePresenter] Space-save error: " + ex.getMessage());
                SwingUtilities.invokeLater(() -> { if (onReturnToMenu != null) onReturnToMenu.run(); });
            });
    }

    public void onEscapePressed() { togglePause(); }

    // ========== FACTORY HELPERS ==========

    private boolean isInsideMusterZone(int centerX, int footY, int width, int height) {
        return centerX >= RoadProfile.leftEdgeAt(0) + width / 2.0 + ROAD_ENEMY_MARGIN
            && centerX <= RoadProfile.rightEdgeAt(0) - width / 2.0 - ROAD_ENEMY_MARGIN
            && footY >= GameStateModel.DROP_ZONE_MIN_Y + height
            && footY <= GameStateModel.DROP_ZONE_MAX_Y;
    }

    private Troop createTroop(int idx, double x, double y) {
        Troop t = switch (idx) {
            case 0 -> new BarisanMuda(x, y);
            case 1 -> new Pengendara(x, y);
            case 2 -> new TimRedam(x, y);
            case 3 -> new BarisanKampus(x, y);
            case 4 -> new SuaraTajam(x, y);
            default -> null;
        };
        if (t != null) {
            String[] baseNames = {
                "barisan_muda", "pengendara", "tim_redam", "barisan_kampus", "suara_tajam"
            };
            if (idx >= 0 && idx < baseNames.length) wireSprites(t, baseNames[idx]);
        }
        return t;
    }

    private Enemy createEnemy(String type, double x, double y) {
        Enemy e = switch (type) {
            case "TAMENG"        -> new Tameng(x, y);
            case "TONGKAT"       -> new Tongkat(x, y);
            case "PREMAN"        -> new Preman(x, y);
            case "MOBIL_SEMPROT" -> new MobilSemprot(x, y);
            case "PENYAMAR"      -> new Penyamar(x, y);
            case "PENEMBAK"      -> new Penembak(x, y);
            default              -> null;
        };
        if (e != null) {
            String baseName = switch (type) {
                case "TAMENG"        -> "tameng";
                case "TONGKAT"       -> "tongkat";
                case "PREMAN"        -> "preman";
                case "MOBIL_SEMPROT" -> "mobil_semprot";
                case "PENYAMAR"      -> "penyamar";
                case "PENEMBAK"      -> "penembak";
                default              -> null;
            };
            if (baseName != null) wireEnemySprites(e, baseName);
        }
        return e;
    }

    /**
     * Memasang spritesUp dan spritesDown ke troop, plus sprite tunggal frame-0
     * sebagai fallback saat animasi belum dimulai.
     * 
     * Insight: frame-0 disetel sebagai sprite biasa sehingga Entity.render() —
     * yang hanya membaca 'sprite' langsung — tetap menampilkan gambar bahkan
     * sebelum getCurrentSprite() dipanggil oleh GamePlayView.
     */
    private void wireSprites(Troop t, String baseName) {
        AssetManager am = AssetManager.getInstance();
        t.setSprites(
            am.getAnimationFrames(baseName + "_up",   3),
            am.getAnimationFrames(baseName + "_down", 3)
        );
        BufferedImage frame0 = am.getImage(baseName + "_up_0");
        if (frame0 != null) t.setSprite(frame0);
    }

    /**
     * Memasang sprite animasi untuk lawan. Lawan bergerak ke bawah (down)
     * sehingga frame-0 diambil dari varian _down sebagai initial sprite.
     * 
     * TODO(human): Implementasi wireEnemySprites sudah benar untuk sebagian
     * besar musuh, tapi MobilSemprot seharusnya memakai lebar/tinggi berbeda.
     * Pelajari konstruktor MobilSemprot, lalu tentukan: apakah wireEnemySprites
     * perlu menerima parameter skala, atau cukup diset di MobilSemprot sendiri?
     * 
     * Learn by Doing — Enemy Sprite Scaling
     * Context: Entity menyimpan 'width' dan 'height' yang dipakai saat render
     *   (g2d.drawImage(..., width, height, null)). Tiap subclass Enemy menetapkan
     *   ukurannya sendiri di konstruktornya.
     * Your Task: Buka MobilSemprot.java, lihat ukuran yang diset di super().
     *   Lalu buka Tameng.java untuk pembanding. Apakah MobilSemprot sudah punya
     *   ukuran yang proporsional dengan sprite PNG-nya di eco_assets/eco_assets/lawan/?
     *   Jika belum, perbaiki nilai width/height di konstruktor MobilSemprot.
     * Guidance: Ukuran PNG bisa dicek dengan `file` atau ImageIO.read() sederhana.
     *   Tidak perlu mengubah wireEnemySprites — cukup sesuaikan konstruktor entity.
     */
    private void wireEnemySprites(Enemy e, String baseName) {
        AssetManager am = AssetManager.getInstance();
        e.setSprites(
            am.getAnimationFrames(baseName + "_up",   3),
            am.getAnimationFrames(baseName + "_down", 3)
        );
        BufferedImage frame0 = am.getImage(baseName + "_down_0");
        if (frame0 != null) e.setSprite(frame0);
    }

    private Troop findNearestTroop(double wx, double wy) {
        Troop nearest = null;
        double minD   = Double.MAX_VALUE;
        for (Troop t : gameStateModel.getPlayerTroops()) {
            if (!t.isActive()) continue;
            double d = Point2D.distance(t.getX() + t.getWidth()/2.0,
                                        t.getY() + t.getHeight()/2.0, wx, wy);
            if (d < minD) { minD = d; nearest = t; }
        }
        return nearest;
    }

    // ========== CAMERA NAVIGATION ==========

    public void scrollCamera(double deltaY) {
        if (gameStateModel != null) {
            gameStateModel.scrollCamera(deltaY);
        }
    }

    public void jumpCameraTo(double targetY) {
        if (gameStateModel != null) {
            gameStateModel.jumpCameraTo(targetY);
        }
    }

    public void resetCameraToFrontline() {
        if (gameStateModel != null) {
            gameStateModel.resetCameraToFrontline();
        }
    }

    // ========== AUDIO HELPERS ==========

    private void playSound(String name) {
        if (soundManager != null) {
            try { soundManager.playSFX(name); } catch (Exception ignored) {}
        }
    }

    public void playBGM(String name) {
        if (soundManager != null) {
            try { soundManager.playBGM(name); } catch (Exception ignored) {}
        }
    }

    public void stopBGM() {
        if (soundManager != null) soundManager.stopBGM();
    }

    public void setBGMVolume(float v)  { if (soundManager != null) soundManager.setBGMGain(v); }
    public void setSFXVolume(float v)  { if (soundManager != null) soundManager.setSFXVolume(v); }
    public void setMuted(boolean m)    { if (soundManager != null) soundManager.setMuted(m); }
    public void muteAll(boolean m)     { setMuted(m); }
    public boolean isMuted()           { return soundManager != null && soundManager.isMuted(); }
    public float getBGMVolume()        { return soundManager != null ? soundManager.getBGMVolume() : 0.7f; }
    public float getSFXVolume()        { return soundManager != null ? soundManager.getSFXVolume() : 0.8f; }
}