package com.ecowarrior.model.entity;

import com.ecowarrior.engine.AssetManager;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.List;

/**
 * Suara Tajam - Membawa megafon orasi, memberi buff kecepatan gerak pasukan di sekitarnya
 * dan memicu kemunculan musuh penembak.
 * Cost: 90 poin kebersamaan (updated dari 100)
 * Role: Support/buffer, force multiplier
 * Special: Aura buff speed 1.5x radius 110px, cooldown 3 detik
 */
public class SuaraTajam extends Troop {
    private double buffRadius;        // Radius aura buff (pixel)
    private long   buffDuration;      // Durasi buff (ms)
    private long   lastBuffTime;      // Timestamp buff terakhir
    private long   buffCooldown;      // Cooldown antar buff (ms)

    public SuaraTajam(double x, double y) {
        super(x, y, 48, 64, 90, 25, 100);
        this.maxHealth = 28;
        this.health = 28;
        this.pushPower = 25;
        this.speed = 100;
        this.cost = 90;
        this.attackDamage = 12;
        this.damage = 12;
        this.attackCooldown = 900;
        this.buffRadius          = 110;
        this.speedBuffMultiplier = 1.5;
        this.buffDuration        = 5000;
        this.buffCooldown        = 3000;
        this.lastBuffTime        = 0;
        loadSprites();
    }

    private void loadSprites() {
        BufferedImage[] upFrames = AssetManager.getInstance().getAnimationFrames("suara_tajam_up", 3);
        BufferedImage[] downFrames = AssetManager.getInstance().getAnimationFrames("suara_tajam_down", 3);
        setSprites(upFrames, downFrames);
    }

    /**
     * Apply speed buff ke pasukan terdekat dalam radius.
     * Dipanggil tiap frame dari GamePresenter.applySuaraTajamBuff().
     * @param nearbyTroops list pasukan dalam radius
     */
    public void applyBuff(List<Troop> nearbyTroops) {
        long now = System.currentTimeMillis();
        if (now - lastBuffTime >= 3000) {
            for (Troop troop : nearbyTroops) {
                if (troop != this && distanceTo(troop) <= buffRadius) {
                    troop.activateSpeedBuff(speedBuffMultiplier, buffDuration);
                }
            }
            lastBuffTime = System.currentTimeMillis();
        }
    }

    /**
     * Hitung jarak Euclidean ke troop lain.
     * @param other target troop
     * @return distance in pixels
     */
    private double distanceTo(Troop other) {
        double dx = this.x - other.x;
        double dy = this.y - other.y;
        return Math.sqrt(dx * dx + dy * dy);
    }

    public double getBuffRadius() { return buffRadius; }
    public double getSpeedBuffMultiplier() { return speedBuffMultiplier; }

    @Override
    public String getTroopType() { return "SUARA_TAJAM"; }
}