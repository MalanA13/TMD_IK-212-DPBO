package com.ecowarrior.model.entity;

import com.ecowarrior.engine.AssetManager;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/**
 * Penembak (Sniper) - Ranged attacker, hanya spawn Level 3 setelah Suara Tajam deployed.
 * Attack: BULLET projectile (high speed, piercing).
 * Destroy Value: 20, Fire Value: 0, Achievement Value: 20
 * Role: Ranged DPS / backline threat
 * Condition: Hanya spawn jika Suara Tajam sudah di-deploy
 * Behavior: Stay at optimal range, shoot from afar
 */
public class Penembak extends Enemy {
    private long shootCooldown;     // Cooldown tembak (ms)
    private long lastShotTime;      // Timestamp tembak terakhir
    private double bulletSpeed;     // Kecepatan peluru
    private double accuracy;        // Akurasi (0.0-1.0)

    public Penembak(double x, double y) {
        super(x, y, 40, 56, 20, 0, 20);
        this.maxHealth = 30;
        this.health = 30;
        this.patrolSpeed = 30;
        this.chaseSpeed = 60;
        this.detectionRange = 400;
        this.attackRange = 350;
        this.attackDamage = 18;
        this.attackCooldown = 2500;
        this.shootCooldown = 2000;
        this.lastShotTime = 0;
        this.bulletSpeed = 400;
        this.accuracy = 0.8;
        loadSprites();
    }

    private void loadSprites() {
        BufferedImage[] upFrames = AssetManager.getInstance().getAnimationFrames("penembak_up", 3);
        BufferedImage[] downFrames = AssetManager.getInstance().getAnimationFrames("penembak_down", 3);
        setSprites(upFrames, downFrames);
    }

    @Override
    public void update(long deltaTime) {
        super.update(deltaTime);

        if (state == EnemyState.PATROL) {
            // Stay at distance, shoot from afar
            setVelocity(0, 0);
        } else if (state == EnemyState.CHASE) {
            // Move to maintain optimal range
            double dy = targetY - y;
            if (Math.abs(dy) > attackRange - 50) {
                setVelocity(0, dy > 0 ? patrolSpeed : -patrolSpeed);
            } else {
                setVelocity(0, 0);
            }
        }
    }

    @Override
    public void attack(long deltaTime) {
        // Override to use shootCooldown
        long now = System.currentTimeMillis();
        if (now - lastShotTime >= shootCooldown) {
            lastShotTime = now;
        }
    }

    @Override
    public String getEnemyType() {
        return "PENEMBAK";
    }
}