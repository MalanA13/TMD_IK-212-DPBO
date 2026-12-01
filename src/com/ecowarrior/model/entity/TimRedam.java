package com.ecowarrior.model.entity;

import com.ecowarrior.engine.AssetManager;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/**
 * Tim Redam - Membawa basahan kain & semprotan air, bertugas utama memadamkan kabut pedih
 * dan kebal efek perlambatan gas air mata.
 * Cost: 40 poin kebersamaan
 */
public class TimRedam extends Troop {
    private int extinguishPower;
    private boolean immuneToGas;

    public TimRedam(double x, double y) {
        super(x, y, 48, 64, 40, 30, 150);
        this.maxHealth = 30;
        this.health = 30;
        this.pushPower = 30;
        this.speed = 150;
        this.cost = 40;
        this.attackDamage = 5;
        this.damage = 5;
        this.attackCooldown = 700;
        this.extinguishPower = 8;
        this.immuneToGas = true;
        loadSprites();
    }

    private void loadSprites() {
        BufferedImage[] upFrames = AssetManager.getInstance().getAnimationFrames("tim_redam_up", 3);
        BufferedImage[] downFrames = AssetManager.getInstance().getAnimationFrames("tim_redam_down", 3);
        setSprites(upFrames, downFrames);
    }

    public int getExtinguishPower() { return extinguishPower; }
    public boolean isImmuneToGas() { return immuneToGas; }

    public void extinguishFog(HazardFog fog) {
        if (fog != null && fog.isActive()) {
            fog.reduceIntensity(extinguishPower);
        }
    }

    @Override
    public String getTroopType() { return "TIM_REDAM"; }
}