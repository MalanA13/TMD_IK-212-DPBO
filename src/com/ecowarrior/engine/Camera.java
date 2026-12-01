package com.ecowarrior.engine;

import com.ecowarrior.view.render.RenderConfig;

/** Perspective camera. z is cameraY - worldY; only this class projects game coordinates. */
public final class Camera {
    private double camX = RenderConfig.CAM_X;
    private double camY = RenderConfig.CAM_Y_MAX;
    private boolean manual;

    public double getCamX() { return camX; }
    public double getCamY() { return camY; }
    public boolean isManual() { return manual; }

    /** Screen-space ground foot: scale=FOCAL/(FOCAL+z), then project around the horizon. */
    public ScreenPoint project(double worldX, double worldY) {
        double z = camY - worldY;
        double denominator = RenderConfig.FOCAL + z;
        if (!(denominator > 0.0) || !Double.isFinite(worldX) || !Double.isFinite(worldY)) {
            throw new IllegalArgumentException("world point outside projectable camera space");
        }
        double scale = RenderConfig.FOCAL / denominator;
        double screenX = RenderConfig.CAM_X + (worldX - camX) * scale;
        double screenY = RenderConfig.HORIZON_Y + RenderConfig.GROUND_PX * scale;
        return new ScreenPoint(screenX, screenY, z, scale);
    }

    /** Inverts a screen ground point; the horizon itself has no finite world coordinate. */
    public double[] unproject(double screenX, double screenY) {
        double scale = (screenY - RenderConfig.HORIZON_Y) / RenderConfig.GROUND_PX;
        if (!(scale > 0.0) || !Double.isFinite(screenX) || !Double.isFinite(screenY)) {
            throw new IllegalArgumentException("screen point must lie below the horizon");
        }
        double z = RenderConfig.FOCAL * (1.0 / scale - 1.0);
        double worldY = camY - z;
        double worldX = camX + (screenX - RenderConfig.CAM_X) / scale;
        return new double[]{worldX, worldY};
    }

    /** Follow leading troop with FPS-independent exponential easing. */
    public void follow(double frontlineY, boolean hasFrontline, double deltaSeconds) {
        if (manual) return;
        if (!Double.isFinite(deltaSeconds) || deltaSeconds < 0.0) {
            throw new IllegalArgumentException("deltaSeconds must be finite and non-negative");
        }
        if (!hasFrontline) {
            camY = RenderConfig.CAM_Y_MAX;
            return;
        }
        double target = clamp(frontlineY + RenderConfig.LEAD,
            RenderConfig.CAM_Y_MIN, RenderConfig.CAM_Y_MAX);
        camY += (target - camY) * (1.0 - Math.exp(-4.0 * deltaSeconds));
        camY = clamp(camY, RenderConfig.CAM_Y_MIN, RenderConfig.CAM_Y_MAX);
    }

    /** Manual camera position; camera Y remains clamped to approved follow bounds. */
    public void setManualY(double worldY) {
        if (!Double.isFinite(worldY)) throw new IllegalArgumentException("cameraY must be finite");
        camY = clamp(worldY, RenderConfig.CAM_Y_MIN, RenderConfig.CAM_Y_MAX);
        manual = true;
    }

    public void scrollManual(double deltaY) {
        if (!Double.isFinite(deltaY)) throw new IllegalArgumentException("deltaY must be finite");
        setManualY(camY + deltaY);
    }

    public void resumeFollowing() { manual = false; }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
