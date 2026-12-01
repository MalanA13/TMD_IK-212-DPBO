package com.ecowarrior.model.entity;

import java.awt.Graphics2D;
import java.awt.AlphaComposite;
import java.awt.image.BufferedImage;

/**
 * Kabut Pedih — menghambat pergerakan pion yang melewatinya.
 * Dipadamkan oleh Tim Redam atau klik mouse (via GamePresenter).
 *
 * Catatan: tidak mendefinisikan ulang field {@code active}; memakai milik Entity.
 */
public class HazardFog extends Entity {
    private int    intensity;         // Intensitas kabut (0-10), 0 = padam
    private int    maxIntensity;      // Max intensitas (10)
    private long   spreadTimer;       // Timer spread ke tile tetangga
    private long   spreadInterval;    // Interval spread (ms)
    private double slowFactor;        // Slow factor (0.6 = 40% slow)
    private int    damagePerSecond;   // Damage per detik (0 = murni visual/disorientasi)
    private long   lastDamageTime;    // Timestamp last damage tick
    private int    gridX;             // Grid X untuk spread logic
    private int    gridY;             // Grid Y untuk spread logic

    // Frame animasi asap (diisi oleh GamePresenter via setAnimFrames)
    private BufferedImage[] animFrames;
    private int             animFrame;
    private long            animTimer;
    private static final int FRAME_DELAY = 200;

    /**
     * Konstruktor HazardFog.
     * @param x      world X
     * @param y      world Y
     * @param gridX  grid X coordinate
     * @param gridY  grid Y coordinate
     */
    public HazardFog(double x, double y, int gridX, int gridY) {
        super(x, y, 110, 76);
        this.intensity      = 6;
        this.maxIntensity   = 10;
        this.spreadTimer    = 0;
        this.spreadInterval = 6000;
        this.active         = true;
        this.slowFactor     = 0.6; // Perlambatan 40% (jalan di kecepatan 60%)
        this.damagePerSecond = 0;   // ZERO DAMAGE: Murni efek disorientasi & tabir asap
        this.lastDamageTime = 0;
        this.gridX          = gridX;
        this.gridY          = gridY;
    }

    /**
     * Kurangi intensitas (dipadamkan air).
     * @param amount jumlah pengurangan
     */
    public void reduceIntensity(int amount) {
        intensity = Math.max(0, intensity - amount);
        if (intensity <= 0) active = false;
    }

    /**
     * Tambah intensitas (spread dari kabut lain).
     * @param amount jumlah penambahan
     */
    public void increaseIntensity(int amount) {
        intensity = Math.min(maxIntensity, intensity + amount);
    }

    /**
     * Set animation frames dari AssetManager.
     * @param frames array BufferedImage frames
     */
    public void setAnimFrames(BufferedImage[] frames) {
        this.animFrames = frames;
        if (frames != null && frames.length > 0 && frames[0] != null) {
            setSprite(frames[0]);
        }
    }

    /**
     * Get current animation frame.
     * @return current frame BufferedImage
     */
    @Override
    public BufferedImage getCurrentSprite() {
        if (animFrames != null && animFrames.length > 0) {
            return animFrames[animFrame % animFrames.length];
        }
        return super.getCurrentSprite();
    }

    /**
     * Update fog - spread timer, animation.
     * Spread dikelola oleh GamePresenter.
     * @param deltaTime ms
     */
    @Override
    public void update(long deltaTime) {
        if (!active) return;
        spreadTimer += deltaTime;
        // Spread dikelola oleh GamePresenter

        if (animFrames != null && animFrames.length > 1) {
            animTimer += deltaTime;
            if (animTimer >= FRAME_DELAY) {
                animFrame = (animFrame + 1) % animFrames.length;
                animTimer = 0;
            }
        }
    }

    /**
     * Render fog dengan alpha berdasarkan intensitas.
     * Fallback ke oval semi-transparan jika sprite tidak ada.
     * @param g2d graphics context
     */
    @Override
    public void render(Graphics2D g2d) {
        if (!active) return;
        int dx = (int) Math.round(x);
        int dy = (int) Math.round(y);
        float alpha = 0.3f + 0.7f * intensity / (float) maxIntensity;

        if (animFrames != null && animFrames[animFrame] != null) {
            Graphics2D tmp = (Graphics2D) g2d.create();
            tmp.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
            tmp.drawImage(animFrames[animFrame], dx, dy, width, height, null);
            tmp.dispose();
        } else {
            // Fallback: lingkaran abu semi-transparan
            Graphics2D tmp = (Graphics2D) g2d.create();
            tmp.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha * 0.6f));
            tmp.setColor(new java.awt.Color(120, 120, 80));
            tmp.fillOval(dx, dy, width, height);
            tmp.dispose();
        }
    }

    // ========== GETTERS ==========

    public double getSlowFactor()     { return slowFactor; }
    public int    getDamagePerSecond(){ return damagePerSecond; }
    public int    getIntensity()      { return intensity; }
    public int    getGridX()          { return gridX; }
    public int    getGridY()          { return gridY; }
    public boolean getSpreadReady()   { return spreadTimer >= spreadInterval; }
    public void   resetSpreadTimer()  { spreadTimer = 0; }
}