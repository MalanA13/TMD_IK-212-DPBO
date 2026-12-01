package com.ecowarrior.model.entity;

import com.ecowarrior.engine.AssetManager;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/**
 * Tongkat - Barikade berat, HP tinggi, push power besar, patrol lambat.
 * Destroy Value: 8, Fire Value: 0, Achievement Value: 8
 * Role: Heavy barricade / frontline anchor
 * Perilaku: Gerak lurus ke bawah, prioritaskan blocking formasi
 */
public class Tongkat extends Enemy {
    public Tongkat(double x, double y) {
        super(x, y, 48, 64, 8, 0, 8);
        this.maxHealth = 70;
        this.health = 70;
        this.patrolSpeed = 35;
        this.chaseSpeed = 50;
        this.detectionRange = 180;
        this.attackRange = 48;
        this.attackDamage = 8;
        this.attackCooldown = 1100;
        loadSprites();
    }

    private void loadSprites() {
        BufferedImage[] upFrames = AssetManager.getInstance().getAnimationFrames("tongkat_up", 3);
        BufferedImage[] downFrames = AssetManager.getInstance().getAnimationFrames("tongkat_down", 3);
        setSprites(upFrames, downFrames);
    }

    @Override
    public void update(long deltaTime) {
        super.update(deltaTime);

        // Tongkat prioritizes blocking - moves to block path
        if (state == EnemyState.PATROL) {
            setVelocity(0, patrolSpeed);
        }
    }

    @Override
    public void attack(long deltaTime) {
        long now = System.currentTimeMillis();
        if (now - lastAttackTime >= attackCooldown) {
            lastAttackTime = now;
        }
    }

    @Override
    public String getEnemyType() {
        return "TONGKAT";
    }
}