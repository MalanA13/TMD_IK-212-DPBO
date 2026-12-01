package com.ecowarrior.model.entity;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.awt.AlphaComposite;

/**
 * Abstract base class untuk semua entity dalam game.
 * Menggunakan koordinat dunia (world coordinates) untuk posisi.
 * Menyediakan: physics movement, animation, health, collision bounds, rendering.
 */
public abstract class Entity {
    // ========== POSITION & PHYSICS ==========
    protected double x;              // World X position
    protected double y;              // World Y position
    protected int width;             // Entity width (pixel)
    protected int height;            // Entity height (pixel)
    protected double velocityX;      // Velocity X (pixel/detik)
    protected double velocityY;      // Velocity Y (pixel/detik)
    protected double maxSpeed;       // Max speed cap
    protected double acceleration;   // Acceleration rate
    protected double deceleration;   // Deceleration rate (friction)

    // ========== STATE ==========
    protected boolean active;        // Entity aktif (true) atau dead/removed (false)
    protected BufferedImage sprite;  // Single sprite fallback (frame 0)
    protected int currentFrame;      // Current animation frame index
    protected int frameCount;        // Total frames in animation
    protected long lastFrameTime;    // Timestamp last frame advance
    protected int frameDelay;        // Delay antar frame (ms)
    protected boolean facingRight;   // Facing direction (true=right/kanan)
    protected boolean moving;        // Sedang bergerak (untuk deceleration)

    // ========== HEALTH & COMBAT ==========
    protected int health;            // Current HP
    protected int maxHealth;         // Max HP
    protected boolean invulnerable;  // Invulnerability frames flag
    protected long invulnerableTime; // Remaining invulnerability time (ms)
    protected long invulnerableDuration; // Invulnerability duration (ms)

    /**
     * Konstruktor base entity.
     * @param x      world X
     * @param y      world Y
     * @param width  entity width
     * @param height entity height
     */
    public Entity(double x, double y, int width, int height) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.velocityX = 0;
        this.velocityY = 0;
        this.maxSpeed = 200;
        this.acceleration = 800;
        this.deceleration = 1200;
        this.active = true;
        this.currentFrame = 0;
        this.frameCount = 1;
        this.lastFrameTime = 0;
        this.frameDelay = 150;
        this.facingRight = true;
        this.moving = false;
        this.health = 1;
        this.maxHealth = 1;
        this.invulnerable = false;
        this.invulnerableDuration = 1000;
    }

    /**
     * Update entity per frame - physics, animation, invulnerability.
     * Dipanggil dari GamePresenter.updateEntities() tiap 16ms.
     * @param deltaTime milliseconds since last frame
     */
    public void update(long deltaTime) {
        if (!active) return;

        double dt = deltaTime / 1000.0; // Convert ms to seconds

        // Update invulnerability timer
        if (invulnerable) {
            invulnerableTime -= deltaTime;
            if (invulnerableTime <= 0) {
                invulnerable = false;
            }
        }

        // Apply deceleration when not moving (friction)
        if (!moving) {
            if (velocityX > 0) {
                velocityX = Math.max(0, velocityX - deceleration * dt);
            } else if (velocityX < 0) {
                velocityX = Math.min(0, velocityX + deceleration * dt);
            }
            if (velocityY > 0) {
                velocityY = Math.max(0, velocityY - deceleration * dt);
            } else if (velocityY < 0) {
                velocityY = Math.min(0, velocityY + deceleration * dt);
            }
        }

        // Update position based on velocity
        x += velocityX * dt;
        y += velocityY * dt;

        // Update animation frame
        if (frameCount > 1) {
            lastFrameTime += deltaTime;
            if (lastFrameTime >= frameDelay) {
                currentFrame = (currentFrame + 1) % frameCount;
                lastFrameTime = 0;
            }
        }

        // Reset moving flag untuk frame depan
        moving = false;
    }

    /**
     * Render entity ke Graphics2D.
     * Menggunakan NEAREST_NEIGHBOR interpolation untuk pixel art crisp.
     * @param g2d Graphics2D context
     */
    public void render(Graphics2D g2d) {
        if (!active || sprite == null) return;

        int drawX = (int) Math.round(x);
        int drawY = (int) Math.round(y);

        // Render with NEAREST_NEIGHBOR for pixel art
        g2d.drawImage(sprite, drawX, drawY, width, height, null);
    }

    /**
     * Terima damage - kurangi health, trigger invulnerability, atau die().
     * @param damage amount damage
     */
    public void takeDamage(int damage) {
        if (invulnerable || !active) return;
        health -= damage;
        if (health <= 0) {
            health = 0;
            die();
        } else {
            invulnerable = true;
            invulnerableTime = invulnerableDuration;
        }
    }

    /**
     * Hook saat entity mati (health <= 0).
     * Default: set active=false. Subclass bisa override untuk efek tambahan.
     */
    protected void die() {
        active = false;
    }

    /**
     * Set velocity langsung dengan clamping ke maxSpeed.
     * Update facingRight berdasarkan vx sign.
     * @param vx velocity X
     * @param vy velocity Y
     */
    public void setVelocity(double vx, double vy) {
        double speed = Math.sqrt(vx * vx + vy * vy);
        if (speed > maxSpeed) {
            velocityX = (vx / speed) * maxSpeed;
            velocityY = (vy / speed) * maxSpeed;
        } else {
            velocityX = vx;
            velocityY = vy;
        }
        moving = true;
        if (vx > 0) facingRight = true;
        else if (vx < 0) facingRight = false;
    }

    /**
     * Accelerate (tambah velocity) dengan clamping ke maxSpeed.
     * @param ax acceleration X
     * @param ay acceleration Y
     */
    public void accelerate(double ax, double ay) {
        velocityX += ax;
        velocityY += ay;
        double speed = Math.sqrt(velocityX * velocityX + velocityY * velocityY);
        if (speed > maxSpeed) {
            velocityX = (velocityX / speed) * maxSpeed;
            velocityY = (velocityY / speed) * maxSpeed;
        }
        moving = true;
    }

    /**
     * Stop movement - set velocity ke 0.
     */
    public void stop() {
        velocityX = 0;
        velocityY = 0;
        moving = false;
    }

    /**
     * Set target position (override di subclass untuk AI/behavior).
     * @param targetX target X
     * @param targetY target Y
     */
    public void setTarget(double targetX, double targetY) {
        // Base implementation - overridden by subclasses
    }

    // ========== GETTERS & SETTERS ==========

    public double getX() { return x; }
    public double getY() { return y; }
    public void setX(double x) { this.x = x; }
    public void setY(double y) { this.y = y; }
    public int getWidth() { return width; }
    public int getHeight() { return height; }
    public double getVelocityX() { return velocityX; }
    public double getVelocityY() { return velocityY; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public int getHealth() { return health; }
    public int getMaxHealth() { return maxHealth; }
    public void setHealth(int health) { this.health = Math.min(health, maxHealth); }
    public void setMaxHealth(int maxHealth) { this.maxHealth = maxHealth; this.health = maxHealth; }
    public void setSprite(BufferedImage sprite) { this.sprite = sprite; }
    public BufferedImage getSprite() { return sprite; }
    /** Base fallback; subclass override untuk animasi per-frame. */
    public BufferedImage getCurrentSprite() { return sprite; }
    public void setFrameCount(int frameCount) { this.frameCount = frameCount; }
    public void setFrameDelay(int frameDelay) { this.frameDelay = frameDelay; }
    public boolean isFacingRight() { return facingRight; }
    public void setFacingRight(boolean facingRight) { this.facingRight = facingRight; }
    public boolean isInvulnerable() { return invulnerable; }
    public void setInvulnerable(boolean invulnerable, long duration) {
        this.invulnerable = invulnerable;
        this.invulnerableDuration = duration;
        this.invulnerableTime = duration;
    }

    // Cached rectangle untuk avoid allocation di getBounds()
    private final java.awt.Rectangle cachedBounds = new java.awt.Rectangle();

    /**
     * Cek intersection AABB dengan entity lain.
     * @param other entity lain
     * @return true jika bounds overlap
     */
    public boolean intersects(Entity other) {
        if (other == null) return false;
        return this.x < other.x + other.width &&
               this.x + this.width > other.x &&
               this.y < other.y + other.height &&
               this.y + this.height > other.y;
    }

    /**
     * Cek apakah point (px, py) berada di dalam bounds entity.
     * @param px point X
     * @param py point Y
     * @return true jika inside
     */
    public boolean contains(double px, double py) {
        return px >= this.x && px <= this.x + this.width &&
               py >= this.y && py <= this.y + this.height;
    }

    /**
     * Get collision bounds (AABB) - reused cached Rectangle.
     * @return Rectangle bounds
     */
    public java.awt.Rectangle getBounds() {
        cachedBounds.setBounds((int) x, (int) y, width, height);
        return cachedBounds;
    }

    // Default implementation untuk combat stats (override di subclass)
    public int getPushPower() { return 0; }
    public int getAttackDamage() { return 0; }
}