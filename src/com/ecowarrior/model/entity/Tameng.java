package com.ecowarrior.model.entity;

import com.ecowarrior.engine.AssetManager;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/**
 * Tameng - Berdaya tahan tinggi, menahan laju barisan mahasiswa.
 * Destroy Value: 5, Fire Value: 0, Achievement Value: 5
 */
public class Tameng extends Enemy {
    public Tameng(double x, double y) {
        super(x, y, 48, 64, 5, 0, 5);
        this.maxHealth = 52;
        this.health = 52;
        this.patrolSpeed = 40;
        this.chaseSpeed = 60;
        this.detectionRange = 150;
        this.attackRange = 40;
        this.attackDamage = 5;
        this.attackCooldown = 900;
        loadSprites();
    }

    private void loadSprites() {
        BufferedImage[] upFrames = AssetManager.getInstance().getAnimationFrames("tameng_up", 3);
        BufferedImage[] downFrames = AssetManager.getInstance().getAnimationFrames("tameng_down", 3);
        setSprites(upFrames, downFrames);
    }

    @Override
    public void update(long deltaTime) {
        super.update(deltaTime);

        // Tameng prioritizes blocking - moves to block path
        if (state == EnemyState.PATROL) {
            // Move down to intercept
            setVelocity(0, patrolSpeed);
        }
    }

    @Override
    public void attack(long deltaTime) {
        long now = System.currentTimeMillis();
        if (now - lastAttackTime >= attackCooldown) {
            // Tameng pushes back with high force
            // The actual push is handled by CollisionEngine
            lastAttackTime = System.currentTimeMillis();
        }
    }

    @Override
    public String getEnemyType() {
        return "TAMENG";
    }

    @Override
    public void render(Graphics2D g2d) {
        super.render(g2d);
    }
}