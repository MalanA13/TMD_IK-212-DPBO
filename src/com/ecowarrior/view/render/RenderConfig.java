package com.ecowarrior.view.render;

/** Tunable viewport and perspective constants shared by rendering code. */
public final class RenderConfig {
    public static final int VIEW_W = 800;
    public static final int VIEW_H = 700;
    public static final int HORIZON_Y = 210;
    public static final double FOCAL = 700.0;
    public static final double GROUND_PX = 390.0;
    public static final double Z_FAR = 1800.0;
    public static final double Z_NEAR = -120.0;
    public static final double LEAD = 350.0;
    public static final double CAM_Y_MAX = 2480.0;
    public static final double CAM_Y_MIN = 300.0;
    public static final double CAM_X = VIEW_W / 2.0;

    private RenderConfig() {}
}
