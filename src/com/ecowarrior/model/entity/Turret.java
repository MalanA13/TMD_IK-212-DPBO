package com.ecowarrior.model.entity;

import com.ecowarrior.engine.AssetManager;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/**
 * Pos Suara (Turret) - Dapat dibangun di area batas bawah.
 * Menembakkan gelombang orasi audio yang memperlambat musuh mendekati garis akhir.
 * Upgradeable: level 1-3, range/cooldown/waveRadius bertambah.
 */
public class Turret extends Entity {
    private double range;              // Detection/attack range
    private long fireCooldown;         // Cooldown antar gelombang orasi (ms)
    private long lastFireTime;         // Timestamp last fire
    private double waveSpeed;          // Wave expansion speed (visual)
    private double waveRadius;         // Radius efektif gelombang orasi
    private long waveDuration;         // Durasi visual wave
    private long lastWaveTime;         // Timestamp last wave visual
    private int level;                 // Level turret (1-3)
    private long upgradeCost;          // Biaya upgrade ke level berikutnya

    // Animasi sprite pos_suara_{0,1,2}.png; spriteMati = pos_suara_mati.png
    private BufferedImage[] animFrames;
    private BufferedImage spriteMati;

    /**
     * Konstruktor Turret.
     * @param x world X
     * @param y world Y
     */
    public Turret(double x, double y) {
        super(x, y, 48, 60);
        this.range = 220;
        this.fireCooldown = 1200; // Frekuensi pulsa orasi cepat & berdampak nyata (1.2 detik)
        this.lastFireTime = 0;
        this.waveSpeed = 120;
        this.waveRadius = 180;    // Jangkauan suara luas melindungi koridor jalan
        this.waveDuration = 2000;
        this.lastWaveTime = 0;
        this.level = 1;
        this.upgradeCost = 100;
        this.active = true;
        this.maxHealth = 35;
        this.health = 35;
        this.frameCount = 3;
        this.frameDelay = 150;
        loadSprites();
    }

    /**
     * Load sprites dari AssetManager.
     */
    private void loadSprites() {
        animFrames = AssetManager.getInstance().getAnimationFrames("pos_suara", 3);
        spriteMati = AssetManager.getInstance().getImage("pos_suara_mati");
        if (animFrames != null && animFrames[0] != null) setSprite(animFrames[0]);
    }

    /** Setter agar GamePresenter bisa meng-inject frame setelah konstruksi. */
    public void setAnimFrames(BufferedImage[] frames) { this.animFrames = frames; }

    /** Kembalikan frame mati jika diperlukan (misal saat jammer aktif). */
    public BufferedImage getSpriteMati() { return spriteMati; }

    @Override
    public void update(long deltaTime) {
        super.update(deltaTime);
    }

    /**
     * Cek apakah turret bisa fire (cooldown ready).
     * @param now current timestamp
     * @return true jika ready
     */
    public boolean canFire(long now) {
        return active && (now - lastFireTime >= fireCooldown);
    }

    public boolean canFire() {
        return canFire(System.currentTimeMillis());
    }

    /**
     * Trigger wave - update timestamps.
     * @param now current timestamp
     */
    public void triggerWave(long now) {
        this.lastFireTime = now;
        this.lastWaveTime = now;
    }

    public double getRange() { return range; }
    public double getWaveRadius() { return waveRadius; }
    public int getLevel() { return level; }
    public long getUpgradeCost() { return upgradeCost; }

    /**
     * Rotasi frame animasi pos_suara selama turret aktif.
     * currentFrame diinkremen oleh Entity.update() sesuai frameDelay=200ms.
     * @return current animation frame
     */
    @Override
    public BufferedImage getCurrentSprite() {
        if (animFrames != null && animFrames.length > 0) {
            return animFrames[currentFrame % animFrames.length];
        }
        return sprite;
    }

    /**
     * Upgrade turret ke level berikutnya (max 3).
     * @return true jika upgrade berhasil
     */
    public boolean upgrade() {
        if (level >= 3) return false;
        level++;
        range += 50;
        fireCooldown -= 500;
        waveRadius += 25;
        waveDuration += 1000;
        upgradeCost = (long) (upgradeCost * 1.5);
        maxHealth += 5;
        health = maxHealth;
        return true;
    }

    @Override
    public void render(Graphics2D g2d) {
        if (!active || sprite == null) return;
        g2d.drawImage(sprite, (int) x, (int) y, width, height, null);
    }
}