package com.ecowarrior.model.entity;

import com.ecowarrior.engine.AssetManager;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/**
 * Penyamar - Infiltrator, spawn di trotoar, stealth/ambush behavior.
 * HP rendah tapi damage tinggi, bisa bypass frontline.
 * Destroy Value: 15, Fire Value: 0, Achievement Value: 15
 * Role: Assassin / backline diver
 * Special: Disguise mechanic (tidak bisa di-target saat disguised), kidnapping
 */
public class Penyamar extends Enemy {
    private boolean disguised;            // Flag disguised (stealth)
    private long disguiseEndTime;         // Timestamp disguise berakhir
    private double revealRange;           // Range auto-reveal saat dekat pasukan
    private boolean kidnapping;           // Flag sedang kidnap
    private Troop kidnappingTarget;       // Target yang di-kidnap

    public Penyamar(double x, double y) {
        super(x, y, 40, 56, 15, 0, 15);
        this.maxHealth = 25;
        this.health = 25;
        this.patrolSpeed = 80;
        this.chaseSpeed = 150;
        this.detectionRange = 280;
        this.attackRange = 40;
        this.attackDamage = 15;
        this.attackCooldown = 1200;
        this.disguised = true;
        this.disguiseEndTime = 0;
        this.revealRange = 80;
        this.kidnapping = false;
        loadSprites();
    }

    private void loadSprites() {
        BufferedImage[] upFrames = AssetManager.getInstance().getAnimationFrames("penyamar_up", 3);
        BufferedImage[] downFrames = AssetManager.getInstance().getAnimationFrames("penyamar_down", 3);
        setSprites(upFrames, downFrames);
    }

    @Override
    public void update(long deltaTime) {
        super.update(deltaTime);

        if (disguised) {
            // Move like a normal troop but faster
            if (state == EnemyState.PATROL) {
                setVelocity(0, patrolSpeed);
            }

            // Check if should reveal (handled by game logic when player clicks)
        }

        if (kidnapping && kidnappingTarget != null) {
            // Drag target towards enemy base
            double dx = x - kidnappingTarget.x;
            double dy = y - kidnappingTarget.y;
            double dist = Math.sqrt(dx * dx + dy * dy);
            if (dist > 0) {
                kidnappingTarget.setVelocity(dx / dist * 50, dy / dist * 50);
            }
        }
    }

    /**
     * Reveal penyamar - bisa di-target & diserang.
     * Auto re-disguise setelah 10 detik.
     */
    public void reveal() {
        disguised = false;
        disguiseEndTime = System.currentTimeMillis() + 10000; // 10 seconds to re-disguise
    }

    public boolean isDisguised() {
        return disguised;
    }

    /**
     * Mulai kidnapping target troop.
     * @param target troop target
     */
    public void startKidnapping(Troop target) {
        if (!kidnapping && target != null) {
            kidnapping = true;
            kidnappingTarget = target;
        }
    }

    /**
     * Stop kidnapping.
     */
    public void stopKidnapping() {
        kidnapping = false;
        kidnappingTarget = null;
    }

    public boolean isKidnapping() {
        return kidnapping;
    }

    public double getRevealRange() {
        return revealRange;
    }

    @Override
    public void attack(long deltaTime) {
        // Penyamar kidnaps instead of attacking
        long now = System.currentTimeMillis();
        if (now - lastAttackTime >= attackCooldown && !kidnapping) {
            // Kidnap logic handled elsewhere
            lastAttackTime = System.currentTimeMillis();
        }
    }

    @Override
    public String getEnemyType() {
        return "PENYAMAR";
    }
}