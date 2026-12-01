package com.ecowarrior.model.entity;

import com.ecowarrior.engine.AssetManager;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/**
 * Barisan Kampus - Unit berjaket almamater tebal dengan daya tahan tinggi,
 * menahan dorongan musuh kuat.
 * Cost: 50 poin kebersamaan
 * Role: Tank / frontline anchor
 * Special: Armor 2 (damage reduction)
 */
public class BarisanKampus extends Troop {
    private int armor; // Damage reduction flat

    public BarisanKampus(double x, double y) {
        super(x, y, 48, 64, 50, 60, 120);
        this.maxHealth = 55;
        this.health = 55;
        this.pushPower = 60;
        this.speed = 120;
        this.cost = 50;
        this.attackDamage = 9;
        this.damage = 9;
        this.attackCooldown = 800;
        this.armor = 2;
        loadSprites();
    }

    private void loadSprites() {
        BufferedImage[] upFrames = AssetManager.getInstance().getAnimationFrames("barisan_kampus_up", 3);
        BufferedImage[] downFrames = AssetManager.getInstance().getAnimationFrames("barisan_kampus_down", 3);
        setSprites(upFrames, downFrames);
    }

    /**
     * Override takeDamage - apply armor reduction.
     * Minimum damage = 1 (armor tidak bisa nullify damage total).
     * @param damage incoming damage
     */
    @Override
    public void takeDamage(int damage) {
        int reducedDamage = Math.max(1, damage - armor);
        super.takeDamage(reducedDamage);
    }

    public int getArmor() { return armor; }

    @Override
    public String getTroopType() { return "BARISAN_KAMPUS"; }
}