package com.ecowarrior.model.entity;

import com.ecowarrior.engine.AssetManager;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/**
 * Projectile - Proyektil (peluru, gelombang orasi, semprotan air, dll).
 * Memiliki lifetime, damage, piercing, maxHits, owner tracking.
 */
public class Projectile extends Entity {
    public enum ProjectileType {
        BULLET,           // Penembak bullet
        SONIC_WAVE,       // Pos Suara gelombang orasi
        WATER_SPRAY,      // Mobil Semprot semprotan air
        EXTINGUISH_SPRAY, // Tim Redam semprotan air
        GAS_CLOUD         // Kabut pedih spread
    }

    private ProjectileType type;         // Tipe proyektil
    private double damage;               // Damage amount
    private double lifetime;             // Lifetime ms sebelum auto-destroy
    private long spawnTime;              // Spawn timestamp
    private double angle;                // Arah gerak (radian)
    private boolean piercing;            // Bisa menembus multiple target
    private int maxHits;                 // Max targets sebelum destroy
    private int hitsCount;               // Counter target yang sudah kena
    private Entity owner;                // Entity yang menembak (untuk friendly fire check)
    private BufferedImage[] animationFrames; // Frames animasi (jika ada)
    private int currentFrame;            // Current frame
    private int frameCount;              // Total frames
    private long lastFrameTime;          // Last frame advance time
    private int frameDelay;              // Frame delay ms

    /**
     * Konstruktor Projectile.
     * @param x      spawn X
     * @param y      spawn Y
     * @param type   tipe proyektil
     * @param damage damage value
     * @param lifetime lifetime ms
     * @param angle  arah gerak (radian)
     * @param owner  entity pemilik (untuk friendly fire prevention)
     */
    public Projectile(double x, double y, ProjectileType type, double damage,
                      double lifetime, double angle, Entity owner) {
        super(x, y, 32, 32);
        this.type = type;
        this.damage = damage;
        this.lifetime = lifetime;
        this.angle = angle;
        this.owner = owner;
        this.piercing = false;
        this.maxHits = 1;
        this.hitsCount = 0;
        this.spawnTime = System.currentTimeMillis();
        this.active = true;

        // Set velocity based on angle and type
        double speed = getSpeedForType(type);
        this.velocityX = Math.cos(angle) * speed;
        this.velocityY = Math.sin(angle) * speed;

        loadSprites();
    }

    /**
     * Load sprite dari AssetManager berdasarkan tipe.
     * Fallback ke single frame jika animasi tidak ada.
     */
    private void loadSprites() {
        switch (type) {
            case BULLET -> {
                BufferedImage[] frames = AssetManager.getInstance().getAnimationFrames("bullet", 1);
                if (frames[0] != null) setSprite(frames[0]);
            }
            case SONIC_WAVE -> {
                BufferedImage[] frames = AssetManager.getInstance().getAnimationFrames("sonic_wave", 1);
                if (frames[0] != null) setSprite(frames[0]);
            }
            case WATER_SPRAY -> {
                BufferedImage[] frames = AssetManager.getInstance().getAnimationFrames("water_spray", 1);
                if (frames[0] != null) setSprite(frames[0]);
            }
            case EXTINGUISH_SPRAY -> {
                BufferedImage[] frames = AssetManager.getInstance().getAnimationFrames("water_spray", 1);
                if (frames[0] != null) setSprite(frames[0]);
            }
            case GAS_CLOUD -> {
                BufferedImage[] frames = AssetManager.getInstance().getAnimationFrames("fog", 1);
                if (frames[0] != null) setSprite(frames[0]);
            }
        }
    }

    /**
     * Get base speed untuk setiap tipe proyektil.
     * @param type projectile type
     * @return speed pixel/detik
     */
    private double getSpeedForType(ProjectileType type) {
        switch (type) {
            case BULLET: return 500;
            case SONIC_WAVE: return 150;
            case WATER_SPRAY: return 300;
            case EXTINGUISH_SPRAY: return 250;
            case GAS_CLOUD: return 50;
            default: return 200;
        }
    }

    /**
     * Update projectile - check lifetime, update position, animation.
     * @param deltaTime ms
     */
    @Override
    public void update(long deltaTime) {
        if (!active) return;

        // Check lifetime expiry
        if (System.currentTimeMillis() - spawnTime > lifetime) {
            active = false;
            return;
        }

        super.update(deltaTime);

        // Update animation
        if (frameCount > 1) {
            lastFrameTime += deltaTime;
            if (lastFrameTime >= frameDelay) {
                currentFrame = (currentFrame + 1) % frameCount;
                lastFrameTime = 0;
            }
        }
    }

    /**
     * Dipanggil saat projectile hit target.
     * Increment hitsCount, deactivate jika maxHits reached (non-piercing).
     * @param target entity yang terkena
     */
    public void onHit(Entity target) {
        hitsCount++;
        if (hitsCount >= maxHits && !piercing) {
            active = false;
        }
    }

    // ========== GETTERS & SETTERS ==========

    public double getDamage() { return damage; }
    public ProjectileType getType() { return type; }
    public Entity getOwner() { return owner; }
    public boolean isPiercing() { return piercing; }
    public void setPiercing(boolean piercing) { this.piercing = piercing; }
    public void setMaxHits(int maxHits) { this.maxHits = maxHits; }
    public void setDamage(double damage) { this.damage = damage; }
    public int getHitsCount() { return hitsCount; }
    public int getMaxHits() { return maxHits; }

    /**
     * Render projectile - simple drawImage.
     * @param g2d graphics context
     */
    @Override
    public void render(Graphics2D g2d) {
        if (!active || sprite == null) return;
        g2d.drawImage(sprite, (int) x, (int) y, width, height, null);
    }
}