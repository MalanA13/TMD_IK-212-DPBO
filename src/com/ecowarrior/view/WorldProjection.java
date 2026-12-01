package com.ecowarrior.view;

import com.ecowarrior.model.GameStateModel;
import com.ecowarrior.model.RoadProfile;

/** Shared world-to-screen projection for the 2D city road scene. */
public final class WorldProjection {
    public static final int HORIZON_Y = 205;
    public static final int BOTTOM_Y = 680;
    public static final double VISIBLE_WORLD_DEPTH = GameStateModel.VIEWPORT_HEIGHT;
    public static final double ROAD_BASE_WIDTH = RoadProfile.HALF_WIDTH * 2.0;
    public static final double ROAD_WORLD_LEFT = RoadProfile.leftEdgeAt(0.0);
    public static final double ROAD_WORLD_RIGHT = RoadProfile.rightEdgeAt(0.0);
    private static final double MIN_DEPTH_SCALE = 0.18;
    private static final double MIN_ROAD_SCALE = 0.44;
    private static final double CURVE_MID_OFFSET = 36.0;
    private static final double DEPTH_EXPONENT = 1.18;

    private WorldProjection() {}

    public static double depthAt(double worldY, double cameraY) {
        return clamp((worldY - boundedCameraY(cameraY)) / VISIBLE_WORLD_DEPTH, 0.0, 1.0);
    }

    private static double boundedCameraY(double cameraY) {
        return clamp(cameraY, 0.0, GameStateModel.WORLD_HEIGHT - VISIBLE_WORLD_DEPTH);
    }

    public static double scaleAt(double worldY, double cameraY) {
        double depth = depthAt(worldY, cameraY);
        return MIN_DEPTH_SCALE + (1.0 - MIN_DEPTH_SCALE) * Math.pow(depth, 1.32);
    }

    public static double projectY(double worldY, double cameraY) {
        double safeCameraY = boundedCameraY(cameraY);
        double depth = clamp((worldY - safeCameraY) / VISIBLE_WORLD_DEPTH, 0.0, 1.0);
        return HORIZON_Y + (BOTTOM_Y - HORIZON_Y) * Math.pow(depth, DEPTH_EXPONENT);
    }

    public static double unprojectY(double screenY, double cameraY) {
        double projectedDepth = clamp((screenY - HORIZON_Y) / (BOTTOM_Y - HORIZON_Y), 0.0, 1.0);
        return boundedCameraY(cameraY) + Math.pow(projectedDepth, 1.0 / DEPTH_EXPONENT) * VISIBLE_WORLD_DEPTH;
    }

    public static double roadCenterAt(double worldY, double cameraY) {
        double safeCameraY = boundedCameraY(cameraY);
        double depth = depthAt(worldY, safeCameraY);
        return GameStateModel.WORLD_WIDTH / 2.0
            + CURVE_MID_OFFSET * Math.sin(Math.PI * depth);
    }

    public static boolean isWorldYVisible(double worldY, double cameraY) {
        double camera = boundedCameraY(cameraY);
        return worldY >= camera && worldY <= camera + VISIBLE_WORLD_DEPTH;
    }

    public static double roadWidthAt(double worldY, double cameraY) {
        return ROAD_BASE_WIDTH * roadScaleAt(worldY, cameraY);
    }

    private static double roadScaleAt(double worldY, double cameraY) {
        double depth = depthAt(worldY, cameraY);
        return MIN_ROAD_SCALE + (1.0 - MIN_ROAD_SCALE) * Math.pow(depth, 1.25);
    }

    public static double projectX(double worldX, double worldY, double cameraY) {
        return roadCenterAt(worldY, cameraY)
            + (worldX - GameStateModel.WORLD_WIDTH / 2.0) * roadScaleAt(worldY, cameraY);
    }

    public static double unprojectX(double screenX, double screenY, double cameraY) {
        double worldY = unprojectY(screenY, cameraY);
        return GameStateModel.WORLD_WIDTH / 2.0
            + (screenX - roadCenterAt(worldY, cameraY)) / roadScaleAt(worldY, cameraY);
    }

    /** Bounds for world objects. Input x/y mark object's top-left; output edges share road projection. */
    public static int[] projectBounds(double worldX, double worldY, double width, double height, double cameraY) {
        double footY = worldY + height;
        int left = (int)Math.round(projectX(worldX, footY, cameraY));
        int right = (int)Math.round(projectX(worldX + width, footY, cameraY));
        int top = (int)Math.round(projectY(worldY, cameraY));
        int bottom = (int)Math.round(projectY(footY, cameraY));
        return new int[]{left, top, Math.max(1, right - left), Math.max(1, bottom - top)};
    }

    public static double[] project(double worldX, double worldY, double cameraY) {
        return new double[]{projectX(worldX, worldY, cameraY), projectY(worldY, cameraY)};
    }

    public static double[] unproject(double screenX, double screenY, double cameraY) {
        double worldY = unprojectY(screenY, cameraY);
        return new double[]{unprojectX(screenX, screenY, cameraY), worldY};
    }

    public static boolean isInsideRoad(double worldX, double worldY) {
        return worldX >= ROAD_WORLD_LEFT && worldX <= ROAD_WORLD_RIGHT
            && worldY >= 0.0 && worldY <= GameStateModel.WORLD_HEIGHT;
    }

    public static boolean isInsideRoadScreen(double screenX, double screenY, double cameraY) {
        if (screenY < HORIZON_Y || screenY > BOTTOM_Y) return false;
        double worldY = unprojectY(screenY, cameraY);
        double halfWidth = roadWidthAt(worldY, cameraY) / 2.0;
        double center = roadCenterAt(worldY, cameraY);
        return screenX >= center - halfWidth && screenX <= center + halfWidth;
    }

    public static boolean isInsidePlacementLaneScreen(double screenX, double screenY, double cameraY) {
        return isInsidePlacementLaneScreen(screenX, screenY, cameraY, 32.0,
            GameStateModel.DROP_ZONE_MIN_Y + 64);
    }

    public static boolean isInsidePlacementLaneScreen(double screenX, double screenY, double cameraY,
                                                       double roadInset, double minimumFootY) {
        if (screenY < HORIZON_Y || screenY > BOTTOM_Y) return false;
        double worldY = unprojectY(screenY, cameraY);
        double worldX = unprojectX(screenX, screenY, cameraY);
        return isWorldYVisible(worldY, cameraY)
            && worldY >= minimumFootY
            && worldY <= GameStateModel.DROP_ZONE_MAX_Y
            && worldX >= ROAD_WORLD_LEFT + roadInset
            && worldX <= ROAD_WORLD_RIGHT - roadInset;
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
