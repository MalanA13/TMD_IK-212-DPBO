package com.ecowarrior.model.entity;

import com.ecowarrior.engine.AssetManager;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/**
 * Barisan Muda - Unit barisan depan murah, kecepatan sedang, daya dorong standar.
 * Cost: 10 poin kebersamaan
 * Role: Cannon fodder / frontline filler
 */
public class BarisanMuda extends Troop {
    public BarisanMuda(double x, double y) {
        super(x, y, 48, 64, 10, 45, 180);
        this.maxHealth = 18;
        this.health = 18;
        this.pushPower = 45;
        this.speed = 180;
        this.cost = 10;
        this.attackDamage = 4;
        this.damage = 4;
        this.attackCooldown = 650;
        loadSprites();
    }

    private void loadSprites() {
        BufferedImage[] upFrames = AssetManager.getInstance().getAnimationFrames("barisan_muda_up", 3);
        BufferedImage[] downFrames = AssetManager.getInstance().getAnimationFrames("barisan_muda_down", 3);
        setSprites(upFrames, downFrames);
    }

    @Override
    public String getTroopType() {
        return "BARISAN_MUDA";
    }
}