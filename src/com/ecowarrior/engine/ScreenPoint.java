package com.ecowarrior.engine;

import com.ecowarrior.view.render.RenderConfig;

/** Immutable screen-space foot point, including depth and perspective scale. */
public final class ScreenPoint {
    private final double x;
    private final double y;
    private final double z;
    private final double scale;

    public ScreenPoint(double x, double y, double z, double scale) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.scale = scale;
    }

    public double getX() { return x; }
    public double getY() { return y; }
    public double getZ() { return z; }
    public double getScale() { return scale; }
    public boolean isWithinDepthRange() {
        return z >= RenderConfig.Z_NEAR && z <= RenderConfig.Z_FAR;
    }
}
