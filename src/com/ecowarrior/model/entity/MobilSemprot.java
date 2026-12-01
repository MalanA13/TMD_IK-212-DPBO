package com.ecowarrior.model.entity;

import com.ecowarrior.engine.AssetManager;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/**
 * MobilSemprot (Water Cannon) - Aparat water cannon, HP sangat tinggi, semprot area damage.
 * Spawn di jalan, attack: WATER_SPRAY projectile (damage troop + extinguish fog).
 * Destroy Value: 50, Fire Value: 5, Achievement Value: 50
 * Role: Boss-like / area denial
 * Behavior: Patrol -> Spray (3 detik, stop) -> Retreat -> Patrol
 * Special: Water spray projectiles yang damage troop & padamkan kabut
 */
public class MobilSemprot extends Enemy {
    private boolean spraying;         // Flag sedang semprot
    private long sprayEndTime;        // Timestamp spray berakhir
    private long sprayDuration;       // Durasi spray (ms)
    private long sprayCooldown;       // Cooldown antar spray (ms)
    private long lastSprayTime;       // Timestamp spray terakhir
    private int sprayDamage;          // Damage per spray tick
    private boolean retreating;       // Flag mundur setelah spray

    public MobilSemprot(double x, double y) {
        super(x, y, 64, 48, 50, 5, 50);
        this.maxHealth = 120;
        this.health = 120;
        this.patrolSpeed = 45;
        this.chaseSpeed = 70;
        this.detectionRange = 300;
        this.attackRange = 200;
        this.attackDamage = 12;
        this.attackCooldown = 2000;
        this.sprayDuration = 3000;
        this.sprayCooldown = 8000;
        this.lastSprayTime = 0;
        this.sprayDamage = 8;
        this.retreating = false;
        loadSprites();
    }

    private void loadSprites() {
        BufferedImage[] upFrames = AssetManager.getInstance().getAnimationFrames("mobil_semprot_up", 3);
        BufferedImage[] downFrames = AssetManager.getInstance().getAnimationFrames("mobil_semprot_down", 3);
        setSprites(upFrames, downFrames);
    }

    @Override
    public void update(long deltaTime) {
        super.update(deltaTime);

        if (spraying) {
            if (System.currentTimeMillis() > sprayEndTime) {
                spraying = false;
                retreating = true;
            }
        }

        if (retreating) {
            // Move back up (retreat)
            setVelocity(0, -chaseSpeed);
            if (y < 100) { // Reached top area
                retreating = false;
                setState(EnemyState.PATROL);
            }
        } else if (state == EnemyState.PATROL) {
            // Move down slowly
            setVelocity(0, patrolSpeed);

            // Check if should spray
            long now = System.currentTimeMillis();
            if (now - lastSprayTime >= sprayCooldown) {
                startSpraying();
            }
        }
    }

    /**
     * Mulai spray: stop gerak, set spraying=true, record timestamps.
     */
    private void startSpraying() {
        spraying = true;
        sprayEndTime = System.currentTimeMillis() + sprayDuration;
        lastSprayTime = System.currentTimeMillis();
        setVelocity(0, 0); // Stop while spraying
    }

    @Override
    public void attack(long deltaTime) {
        // Spray attack handled in update (state machine)
    }

    public boolean isSpraying() {
        return spraying;
    }

    public int getSprayDamage() {
        return sprayDamage;
    }

    @Override
    public String getEnemyType() {
        return "MOBIL_SEMPROT";
    }
}