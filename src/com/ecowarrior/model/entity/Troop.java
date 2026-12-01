package com.ecowarrior.model.entity;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/**
 * Abstract base class untuk pasukan mahasiswa (Eco Warrior).
 * Semua subclass troop memiliki buff Si Pemberani capability.
 * Extends Entity dengan properti troop-specific: cost, pushPower, speed, attack, deployment cooldown.
 */
public abstract class Troop extends Entity {
    // ========== TROOP STATS ==========
    protected int cost;                  // Biaya deploy (solidarity points)
    protected int pushPower;             // Daya dorong adu dorong (tug-of-war)
    protected int speed;                 // Base movement speed (pixel/detik)
    protected int damage;                // Damage per attack (legacy)
    protected int attackDamage;          // Damage per attack (current)
    protected long attackCooldown;       // Cooldown antar attack (ms)
    protected long lastAttackTime;       // Timestamp attack terakhir
    protected boolean blocked;           // Tertahan adu dorong (tidak bisa gerak maju)
    protected int deployCooldown;        // Cooldown deploy (ms)
    protected long lastDeployTime;       // Timestamp deploy terakhir

    // ========== BUFFS ==========
    protected boolean siPemberaniBuff;   // Buff Si Pemberani (immune slow, extra hit protection)
    protected int extraHitProtection;    // Extra hit yang bisa di-tank (1 saat Si Pemberani aktif)
    protected double speedBuffMultiplier; // Speed multiplier dari Suara Tajam buff
    protected long speedBuffEndTime;     // Timestamp buff speed berakhir

    // ========== ANIMATION ==========
    protected BufferedImage[] spritesUp;   // Frame animasi gerak ke atas (menuju markas)
    protected BufferedImage[] spritesDown; // Frame animasi gerak ke bawah (mundur)

    /**
     * Konstruktor base troop.
     * @param x         world X
     * @param y         world Y
     * @param width     entity width
     * @param height    entity height
     * @param cost      deploy cost
     * @param pushPower push power untuk tug-of-war
     * @param speed     base speed
     */
    public Troop(double x, double y, int width, int height, int cost, int pushPower, int speed) {
        super(x, y, width, height);
        this.cost = cost;
        this.pushPower = pushPower;
        this.speed = speed;
        this.damage = 4;
        this.attackDamage = 4;
        this.attackCooldown = 700;
        this.lastAttackTime = 0;
        this.blocked = false;
        this.deployCooldown = 2000;
        this.lastDeployTime = 0;
        this.siPemberaniBuff = false;
        this.extraHitProtection = 0;
        this.maxHealth = 3;
        this.health = 3;
        this.frameCount = 3;
        this.frameDelay = 200;
        this.maxSpeed = speed;
    }

    /**
     * Update troop per frame - handle buffs, movement, blocked state.
     * Dipanggil tiap 16ms dari GamePresenter.
     * @param deltaTime ms since last frame
     */
    @Override
    public void update(long deltaTime) {
        // Si Pemberani buff: extra hit protection = 1
        if (siPemberaniBuff) {
            extraHitProtection = 1;
        }

        // Speed buff dari Suara Tajam: check expiry
        if (speedBuffMultiplier > 1) {
            if (System.currentTimeMillis() > speedBuffEndTime) {
                speedBuffMultiplier = 1.0;
                this.maxSpeed = this.speed;
            }
        }

        // Jika sedang tertahan (blocked) adu dorong, hentikan laju maju
        if (blocked) {
            setVelocity(0, 0);
        } else {
            // Default: gerak ke atas (menuju Gerbang Istana, Y mengecil)
            setVelocity(0, -speed);
        }

        super.update(deltaTime);
    }

    /**
     * Override takeDamage - consume extraHitProtection dulu sebelum health berkurang.
     * @param damage incoming damage
     */
    @Override
    public void takeDamage(int damage) {
        if (extraHitProtection > 0) {
            extraHitProtection--;
            return; // Tank hit tanpa health loss
        }
        super.takeDamage(damage);
    }

    /**
     * Aktifkan buff Si Pemberani (immune slow gas, extra hit protection).
     * Dipanggil saat kabut pertama dipadamkan.
     */
    public void applySiPemberaniBuff() {
        this.siPemberaniBuff = true;
        this.extraHitProtection = 1;
    }

    /**
     * Hapus buff Si Pemberani.
     */
    public void removeSiPemberaniBuff() {
        this.siPemberaniBuff = false;
        this.extraHitProtection = 0;
    }

    /**
     * Aktifkan speed buff (dari Suara Tajam orasi).
     * @param multiplier speed multiplier (e.g., 1.5x)
     * @param durationMs durasi buff dalam ms
     */
    public void activateSpeedBuff(double multiplier, long durationMs) {
        this.speedBuffMultiplier = multiplier;
        this.speedBuffEndTime = System.currentTimeMillis() + durationMs;
        this.maxSpeed = (int) (this.speed * multiplier);
    }

    /**
     * Cek apakah bisa deploy (cooldown).
     * @return true jika cooldown selesai
     */
    public boolean canDeploy() {
        return System.currentTimeMillis() - lastDeployTime >= deployCooldown;
    }

    /**
     * Set timestamp deploy sekarang.
     */
    public void setDeployed() {
        lastDeployTime = System.currentTimeMillis();
    }

    /**
     * Push horizontal (dari collision/tug-of-war).
     * @param pushForce force magnitude
     */
    public void push(double pushForce) {
        accelerate(pushForce, 0);
    }

    @Override
    public void setTarget(double targetX, double targetY) {
        // Base implementation - overridden by subclasses
    }

    // ========== GETTERS ==========

    public int getCost() { return cost; }
    public int getPushPower() { return pushPower; }
    public int getSpeed() { return speed; }
    public int getDamage() { return attackDamage; }
    public int getAttackDamage() { return attackDamage; }
    public void setAttackDamage(int attackDamage) { this.attackDamage = attackDamage; this.damage = attackDamage; }
    public long getAttackCooldown() { return attackCooldown; }
    public void setAttackCooldown(long attackCooldown) { this.attackCooldown = attackCooldown; }
    public boolean canAttack(long now) { return now - lastAttackTime >= attackCooldown; }
    public void recordAttack(long now) { this.lastAttackTime = now; }
    public boolean isBlocked() { return blocked; }
    public void setBlocked(boolean blocked) { this.blocked = blocked; }
    public boolean hasSiPemberaniBuff() { return siPemberaniBuff; }
    public int getExtraHitProtection() { return extraHitProtection; }

    // ========== ANIMATION HELPERS ==========

    /**
     * Set sprite arrays untuk animasi up/down.
     * @param spritesUp   frames gerak ke atas
     * @param spritesDown frames gerak ke bawah
     */
    public void setSprites(BufferedImage[] spritesUp, BufferedImage[] spritesDown) {
        this.spritesUp = spritesUp;
        this.spritesDown = spritesDown;
    }

    public BufferedImage[] getSpritesUp() { return spritesUp; }
    public BufferedImage[] getSpritesDown() { return spritesDown; }

    /**
     * Mengembalikan frame animasi yang sesuai arah gerak.
     * Ketika pasukan bergerak ke atas (vy ≤ 0) pakai spritesUp; turun pakai spritesDown.
     * currentFrame sudah dirotasi oleh Entity.update() sesuai frameDelay.
     * @return current animation frame
     */
    @Override
    public BufferedImage getCurrentSprite() {
        BufferedImage[] frames = (velocityY <= 0 && spritesUp != null) ? spritesUp : spritesDown;
        if (frames != null && frames.length > 0) {
            return frames[currentFrame % frames.length];
        }
        return sprite; // Fallback ke single sprite
    }

    /**
     * Abstract method - setiap troop subclass harus return type identifier.
     * @return troop type string (e.g., "BARISAN_MUDA")
     */
    public abstract String getTroopType();
}