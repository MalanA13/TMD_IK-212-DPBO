package com.ecowarrior.model.entity;

import com.ecowarrior.engine.AssetManager;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/**
 * Preman - Musuh penyergap dari trotoar, kecepatan tinggi, HP sedang.
 * Spawn di trotoar kiri/kanan, maneuver ke jalan untuk menghadang.
 * Destroy Value: 12, Fire Value: 0, Achievement Value: 12
 * Role: Flanker / harasser
 * Special: Dash ability saat attack (burst speed 300 untuk 500ms)
 */
public class Preman extends Enemy {
    private boolean dashing;        // Flag dash aktif
    private long dashEndTime;       // Timestamp dash berakhir
    private double dashSpeed;       // Speed saat dash

    public Preman(double x, double y) {
        super(x, y, 44, 60, 12, 0, 12);
        this.maxHealth = 22;
        this.health = 35;
        this.patrolSpeed = 70;
        this.chaseSpeed = 130;
        this.detectionRange = 250;
        this.attackRange = 36;
        this.attackDamage = 4;
        this.attackCooldown = 850;
        this.dashSpeed = 300;
        this.dashing = false;
        loadSprites();
    }

    private void loadSprites() {
        BufferedImage[] upFrames = AssetManager.getInstance().getAnimationFrames("preman_up", 3);
        BufferedImage[] downFrames = AssetManager.getInstance().getAnimationFrames("preman_down", 3);
        setSprites(upFrames, downFrames);
    }

    @Override
    public void update(long deltaTime) {
        super.update(deltaTime);

        // Handle dash expiry
        if (dashing) {
            if (System.currentTimeMillis() > dashEndTime) {
                dashing = false;
                this.maxSpeed = this.chaseSpeed;
            }
        }

        if (state == EnemyState.PATROL) {
            // Preman tries to flank - move diagonally (random left/right)
            setVelocity(Math.random() > 0.5 ? 20 : -20, patrolSpeed);
        }
    }

    /**
     * Aktifkan dash: burst speed 300 untuk 500ms.
     * Dipanggil saat attack.
     */
    public void startDash() {
        if (!dashing) {
            dashing = true;
            dashEndTime = System.currentTimeMillis() + 500;
            this.maxSpeed = dashSpeed;
        }
    }

    @Override
    public void attack(long deltaTime) {
        long now = System.currentTimeMillis();
        if (now - lastAttackTime >= attackCooldown) {
            startDash();
            lastAttackTime = System.currentTimeMillis();
        }
    }

    @Override
    public String getEnemyType() {
        return "PREMAN";
    }
}