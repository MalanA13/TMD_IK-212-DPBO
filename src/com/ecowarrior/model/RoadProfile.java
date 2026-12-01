package com.ecowarrior.model;

/** Straight, level-independent roadway in world coordinates. */
public final class RoadProfile {
    public static final double CENTER_X = GameStateModel.WORLD_WIDTH / 2.0;
    public static final double HALF_WIDTH = 200.0;

    private RoadProfile() {}

    public static double halfWidthAt(double worldY) { return HALF_WIDTH; }
    public static double leftEdgeAt(double worldY) { return CENTER_X - HALF_WIDTH; }
    public static double rightEdgeAt(double worldY) { return CENTER_X + HALF_WIDTH; }

    public static boolean contains(double worldX, double worldY) {
        return worldX >= leftEdgeAt(worldY) && worldX <= rightEdgeAt(worldY)
            && worldY >= 0.0 && worldY <= GameStateModel.WORLD_HEIGHT;
    }
}
