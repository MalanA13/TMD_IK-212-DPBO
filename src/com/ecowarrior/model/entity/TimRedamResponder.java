package com.ecowarrior.model.entity;

import com.ecowarrior.engine.AssetManager;
import java.awt.image.BufferedImage;
import java.util.List;

/**
 * TimRedamResponder — Unit relawan reaksi cepat pemadam gas air mata.
 * Bukan pion yang dibeli di deck, melainkan animasi relawan yang otomatis melesat
 * dari pinggir trotoar saat ada kabut pedih, memadamkan gas air mata dengan kain basah & semprotan,
 * lalu berbalik mundur lewat pinggir jalan hingga keluar layar.
 */
public class TimRedamResponder {
    public enum State {
        RUNNING_TO_FOG,   // Berlari menuju kabut
        EXTINGUISHING,    // Berdiri memadamkan kabut
        RETREATING,       // Berlari mundur keluar lewat pinggir trotoar
        FINISHED          // Selesai, siap dihapus
    }

    private double x, y;                 // Current position
    private final double targetX, targetY; // Target kabut position
    private final double spawnX;         // Spawn X (untuk retreat path)
    private State state;                 // Current state
    private long stateStartTime;         // Timestamp enter current state
    private int currentFrame = 0;        // Animation frame
    private long lastFrameTime = 0;      // Last frame advance time

    private BufferedImage[] spritesUp;   // Frames lari ke atas (menuju kabut)
    private BufferedImage[] spritesDown; // Frames lari ke bawah (retreat)

    /**
     * Konstruktor TimRedamResponder.
     * @param spawnX   spawn X (trotoar kiri=40 atau kanan=760)
     * @param spawnY   spawn Y (dekat kabut + offset)
     * @param targetX  target kabut X
     * @param targetY  target kabut Y
     */
    public TimRedamResponder(double spawnX, double spawnY, double targetX, double targetY) {
        this.x = spawnX;
        this.y = spawnY;
        this.spawnX = spawnX;
        this.targetX = targetX;
        this.targetY = targetY;
        this.state = State.RUNNING_TO_FOG;
        this.stateStartTime = System.currentTimeMillis();

        AssetManager am = AssetManager.getInstance();
        this.spritesUp = am.getAnimationFrames("tim_redam_up", 3);
        this.spritesDown = am.getAnimationFrames("tim_redam_down", 3);
    }

    /**
     * Update responder - state machine: RUN -> EXTINGUISH -> RETREAT -> FINISHED.
     * @param deltaTime         ms since last frame
     * @param hazards           list kabut aktif (untuk cek intersection saat extinguishing)
     * @param onExtinguishCallback callback saat kabut dipadamkan
     */
    public void update(long deltaTime, List<HazardFog> hazards, Runnable onExtinguishCallback) {
        long now = System.currentTimeMillis();

        // Frame animation step (120ms per frame)
        if (now - lastFrameTime > 120) {
            currentFrame = (currentFrame + 1) % 3;
            lastFrameTime = now;
        }

        double speed = 300.0; // Berlari gesit tanggap darurat
        double dtSec = deltaTime / 1000.0;

        switch (state) {
            case RUNNING_TO_FOG -> {
                double dx = targetX - x;
                double dy = targetY - y;
                double dist = Math.hypot(dx, dy);

                if (dist <= 18 || dist < speed * dtSec) {
                    x = targetX;
                    y = targetY;
                    state = State.EXTINGUISHING;
                    stateStartTime = now;
                } else {
                    x += (dx / dist) * speed * dtSec;
                    y += (dy / dist) * speed * dtSec;
                }
            }
            case EXTINGUISHING -> {
                // Berdiri memadamkan kabut selama 550ms
                if (now - stateStartTime > 550) {
                    if (hazards != null) {
                        for (HazardFog fog : hazards) {
                            if (fog.isActive() && fog.getBounds().intersects(x - 24, y - 24, 48, 48)) {
                                fog.setActive(false);
                            }
                        }
                    }
                    if (onExtinguishCallback != null) {
                        onExtinguishCallback.run();
                    }
                    state = State.RETREATING;
                    stateStartTime = now;
                }
            }
            case RETREATING -> {
                // Berlari mundur keluar lewat pinggir trotoar terdekat
                double exitX = (spawnX < 400) ? -50 : 850;
                double dx = exitX - x;
                double dy = (targetY + 20) - y;
                double dist = Math.hypot(dx, dy);

                if (dist <= 18 || dist < speed * dtSec || (spawnX < 400 ? x < -30 : x > 830)) {
                    state = State.FINISHED;
                } else {
                    x += (dx / dist) * speed * dtSec;
                    y += (dy / dist) * speed * dtSec;
                }
            }
            case FINISHED -> {}
        }
    }

    /**
     * Get current sprite based on state.
     * RUNNING_TO_FOG pakai spritesUp, lain pakai spritesDown.
     * @return current animation frame
     */
    public BufferedImage getCurrentSprite() {
        if (state == State.RUNNING_TO_FOG) {
            return (spritesUp != null && spritesUp.length > 0) ? spritesUp[currentFrame] : null;
        } else {
            return (spritesDown != null && spritesDown.length > 0) ? spritesDown[currentFrame] : null;
        }
    }

    // ========== GETTERS ==========

    public boolean isFinished() { return state == State.FINISHED; }
    public boolean isExtinguishing() { return state == State.EXTINGUISHING; }
    public boolean isRetreating() { return state == State.RETREATING; }
    public double getX() { return x; }
    public double getY() { return y; }
    public double getTargetX() { return targetX; }
    public double getTargetY() { return targetY; }
    public State getState() { return state; }
}