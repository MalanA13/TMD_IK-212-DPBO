package com.ecowarrior.model.entity;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/**
 * Abstract base class untuk semua satuan lawan (Destroyer).
 * Musuh bergerak ke bawah (patrol menuju garis pertahanan pemain),
 * memiliki state machine: PATROL, CHASE, ATTACK, RETREAT.
 */
public abstract class Enemy extends Entity {
    // Base push power untuk tug-of-war
    public int getPushPower() { return 50; }

    // ========== REWARD VALUES ==========
    protected int destroyValue;      // Poin solidarity saat dikalahkan
    protected int fireValue;         // Poin fire saat dikalahkan (biasanya 0)
    protected int achievementValue;  // Poin achievement saat dikalahkan

    // ========== MOVEMENT & AI ==========
    protected double patrolSpeed;    // Speed patrol/default
    protected double chaseSpeed;     // Speed saat chase target
    protected double detectionRange; // Jarak deteksi target
    protected double attackRange;    // Jarak attack
    protected int attackDamage;      // Damage per attack
    protected long attackCooldown;   // Attack cooldown ms
    protected long lastAttackTime;   // Timestamp attack terakhir
    protected boolean blocked;       // Tertahan adu dorong
    protected EnemyState state;      // Current AI state
    protected double targetX;        // Target X untuk chase
    protected double targetY;        // Target Y untuk chase

    // ========== ANIMATION ==========
    protected BufferedImage[] spritesUp;   // Frame gerak ke atas (mundur)
    protected BufferedImage[] spritesDown; // Frame gerak ke bawah (patrol/attack)

    /**
     * Konstruktor base enemy.
     * @param x               world X
     * @param y               world Y
     * @param width           entity width
     * @param height          entity height
     * @param destroyValue    solidarity points reward
     * @param fireValue       fire points reward
     * @param achievementValue achievement points reward
     */
    public Enemy(double x, double y, int width, int height, int destroyValue, int fireValue, int achievementValue) {
        super(x, y, width, height);
        this.destroyValue = destroyValue;
        this.fireValue = fireValue;
        this.achievementValue = achievementValue;
        this.patrolSpeed = 50;
        this.chaseSpeed = 100;
        this.detectionRange = 200;
        this.attackRange = 32;
        this.attackDamage = 1;
        this.attackCooldown = 1000;
        this.lastAttackTime = 0;
        this.state = EnemyState.PATROL;
        this.maxHealth = 3;
        this.health = 3;
    }

    /**
     * Update enemy per frame - state machine behavior.
     * Dipanggil tiap 16ms dari GamePresenter.
     * @param deltaTime ms since last frame
     */
    @Override
    public void update(long deltaTime) {
        if (!active) return;

        // Jika sedang tertahan (blocked) adu dorong dengan pasukan, hentikan gerak patrol bebas
        if (blocked) {
            setVelocity(0, 0);
        } else {
            // State machine behavior
            switch (state) {
                case PATROL:
                    patrol(deltaTime);
                    break;
                case CHASE:
                    chase(deltaTime);
                    break;
                case ATTACK:
                    attack(deltaTime);
                    break;
                case RETREAT:
                    retreat(deltaTime);
                    break;
            }
        }

        super.update(deltaTime);
    }

    /**
     * State PATROL: gerak ke bawah menuju garis pertahanan pemain.
     * Maintain horizontal steering velocity agar musuh bisa maneuver menghadang dari luar jalur.
     * @param deltaTime ms
     */
    protected void patrol(long deltaTime) {
        // Pertahankan horizontal steering velocity (agar musuh bisa bermanuver menghadang dari luar jalur)
        setVelocity(velocityX, patrolSpeed);
    }

    /**
     * State CHASE: gerak menuju target (pasukan terdekat).
     * @param deltaTime ms
     */
    protected void chase(long deltaTime) {
        // Move towards target
        double dx = targetX - x;
        double dy = targetY - y;
        double dist = Math.sqrt(dx * dx + dy * dy);
        if (dist > 0) {
            double vx = (dx / dist) * chaseSpeed;
            double vy = (dy / dist) * chaseSpeed;
            setVelocity(vx, vy);
        }
    }

    /**
     * State ATTACK: berhenti & attack jika cooldown ready.
     * Actual attack logic di subclass.
     * @param deltaTime ms
     */
    protected void attack(long deltaTime) {
        stop();
        long now = System.currentTimeMillis();
        if (now - lastAttackTime >= attackCooldown) {
            // Attack logic implemented in subclasses
            lastAttackTime = now;
        }
    }

    /**
     * State RETREAT: mundur ke atas (menjauhi base pemain).
     * @param deltaTime ms
     */
    protected void retreat(long deltaTime) {
        // Move away from player's base
        setVelocity(0, -patrolSpeed);
    }

    /**
     * Set target position untuk chase state.
     * @param x target X
     * @param y target Y
     */
    public void setTarget(double x, double y) {
        this.targetX = x;
        this.targetY = y;
    }

    public void setState(EnemyState state) {
        this.state = state;
    }

    public EnemyState getState() {
        return state;
    }

    /**
     * Override takeDamage - check invulnerable dulu.
     * @param damage incoming damage
     */
    @Override
    public void takeDamage(int damage) {
        if (invulnerable) return;
        super.takeDamage(damage);
    }

    /**
     * Override die - set state DEAD.
     */
    @Override
    protected void die() {
        active = false;
        state = EnemyState.DEAD;
    }

    // ========== GETTERS ==========

    public boolean isBlocked() { return blocked; }
    public void setBlocked(boolean blocked) { this.blocked = blocked; }
    public int getDestroyValue() { return destroyValue; }
    public int getFireValue() { return fireValue; }
    public int getAchievementValue() { return achievementValue; }
    public double getPatrolSpeed() { return patrolSpeed; }
    public double getChaseSpeed() { return chaseSpeed; }
    public double getDetectionRange() { return detectionRange; }
    public double getAttackRange() { return attackRange; }
    public boolean canAttack(long now) { return now - lastAttackTime >= attackCooldown; }
    public void recordAttack(long now) { this.lastAttackTime = now; }
    public int getAttackDamage() { return attackDamage; }
    public void setAttackDamage(int attackDamage) { this.attackDamage = attackDamage; }
    public long getAttackCooldown() { return attackCooldown; }
    public void setAttackCooldown(long attackCooldown) { this.attackCooldown = attackCooldown; }
    public EnemyState getEnemyState() { return state; }

    /**
     * Set sprite arrays untuk animasi up/down.
     * @param spritesUp   frames gerak ke atas
     * @param spritesDown frames gerak ke bawah
     */
    public void setSprites(BufferedImage[] spritesUp, BufferedImage[] spritesDown) {
        this.spritesUp = spritesUp;
        this.spritesDown = spritesDown;
    }

    /**
     * Lawan bergerak ke bawah (patrol menuju garis pertahanan pemain),
     * sehingga spritesDown adalah frame utama; spritesUp sebagai fallback.
     * @return current animation frame
     */
    @Override
    public BufferedImage getCurrentSprite() {
        BufferedImage[] frames = (spritesDown != null) ? spritesDown : spritesUp;
        if (frames != null && frames.length > 0) {
            return frames[currentFrame % frames.length];
        }
        return sprite;
    }

    /**
     * Abstract method - setiap enemy subclass harus return type identifier.
     * @return enemy type string (e.g., "TAMENG")
     */
    public abstract String getEnemyType();
}