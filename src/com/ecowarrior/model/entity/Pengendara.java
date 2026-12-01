package com.ecowarrior.model.entity;

import com.ecowarrior.engine.AssetManager;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/**
 * Pengendara - Bergerak cepat dengan sepeda motor/sepeda, daya dorong kejut awal tinggi.
 * Cost: 25 poin kebersamaan
 * Role: Fast response, flanking, high burst push
 * Special: Boost ability (2 detik, 2x speed, high damage on collision)
 */
public class Pengendara extends Troop {
    private double boostSpeed;      // Speed saat boost aktif
    private long boostEndTime;      // Timestamp boost berakhir
    private boolean boosting;       // Flag boosting aktif

    public Pengendara(double x, double y) {
        super(x, y, 48, 64, 25, 75, 300);
        this.maxHealth = 24;
        this.health = 24;
        this.pushPower = 75;
        this.speed = 300;
        this.cost = 25;
        this.attackDamage = 6;
        this.damage = 6;
        this.attackCooldown = 600;
        this.boostSpeed = 600;
        this.boostEndTime = 0;
        this.boosting = false;
        loadSprites();
    }

    private void loadSprites() {
        BufferedImage[] upFrames = AssetManager.getInstance().getAnimationFrames("pengendara_up", 3);
        BufferedImage[] downFrames = AssetManager.getInstance().getAnimationFrames("pengendara_down", 3);
        setSprites(upFrames, downFrames);
    }

    @Override
    public void update(long deltaTime) {
        super.update(deltaTime);

        if (boosting) {
            if (System.currentTimeMillis() > boostEndTime) {
                boosting = false;
                this.maxSpeed = this.speed;
                this.attackDamage = 6;
                this.damage = 6;
            }
        }
    }

    /**
     * Aktifkan boost: 2x speed, high collision damage, durasi 2 detik.
     * Dipanggil saat deploy atau manual trigger.
     */
    public void activateBoost() {
        if (!boosting) {
            boosting = true;
            boostEndTime = System.currentTimeMillis() + 2000;
            this.maxSpeed = boostSpeed;
            this.attackDamage = 10; // Tabrakan kecepatan tinggi memberi damage kejut besar
            this.damage = 10;
        }
    }

    @Override
    public String getTroopType() {
        return "PENGENDARA";
    }
}