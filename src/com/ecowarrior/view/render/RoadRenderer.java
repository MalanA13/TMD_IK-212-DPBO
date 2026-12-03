package com.ecowarrior.view.render;

import com.ecowarrior.model.GameStateModel;
import com.ecowarrior.model.RoadProfile;

import java.awt.Color;
import java.awt.Graphics2D;

/** Flat pseudo-3D road drawn as one inexpensive horizontal scanline per screen row. */
public final class RoadRenderer {
    public static final Color ROAD_COLOR = new Color(0x30343C);
    public static final Color ROAD_ALTERNATE_COLOR = new Color(0x343841);
    public static final Color FOG_COLOR = new Color(0x525A66);

    private static final Color SIDEWALK_COLOR = new Color(0x9C988B);
    private static final Color CURB_COLOR = new Color(0xD5C897);
    private static final Color LANE_COLOR = new Color(0xC8C8BC);
    private static final Color ZEBRA_COLOR = new Color(0xD7D6CC);
    private static final double SIDEWALK_WORLD_WIDTH = 50.0;
    private static final double WORLD_HEIGHT = com.ecowarrior.model.GameStateModel.WORLD_HEIGHT;
    private static final int[] CROSSWALK_Y = {420, 850, 1320, 1860};
    private static final int MAX_ROWS = RenderConfig.VIEW_H;
    private static final double[] SCALE_ROW = new double[MAX_ROWS];
    private static final double[] Z_ROW = new double[MAX_ROWS];
    private static final boolean[] PROJECTABLE_ROW = new boolean[MAX_ROWS];
    private static final Color[] FOGGED_ROAD = new Color[256];
    private static final Color[] FOGGED_ROAD_ALT = new Color[256];
    private static final Color[] FOGGED_SIDEWALK = new Color[256];
    private static final Color[] FOGGED_CURB = new Color[256];
    private static final Color[] FOGGED_LANE = new Color[256];
    private static final Color[] FOGGED_ZEBRA = new Color[256];

    static {
        for (int row = RenderConfig.HORIZON_Y + 1; row < MAX_ROWS; row++) {
            double scale = (row - RenderConfig.HORIZON_Y) / RenderConfig.GROUND_PX;
            SCALE_ROW[row] = scale;
            Z_ROW[row] = RenderConfig.FOCAL * (1.0 / scale - 1.0);
            // Allow rendering all the way to the horizon so the road never cuts off mid-screen
            PROJECTABLE_ROW[row] = Z_ROW[row] >= RenderConfig.Z_NEAR;
        }
        fillFogTable(ROAD_COLOR, FOGGED_ROAD);
        fillFogTable(ROAD_ALTERNATE_COLOR, FOGGED_ROAD_ALT);
        fillFogTable(SIDEWALK_COLOR, FOGGED_SIDEWALK);
        fillFogTable(CURB_COLOR, FOGGED_CURB);
        fillFogTable(LANE_COLOR, FOGGED_LANE);
        fillFogTable(ZEBRA_COLOR, FOGGED_ZEBRA);
    }

    /** Render fixed 800x700 ground using cameraY in world coordinates. */
    public void render(Graphics2D g, double cameraY, int width, int height) {
        if (!Double.isFinite(cameraY)) throw new IllegalArgumentException("cameraY must be finite");
        int rows = Math.min(height, MAX_ROWS);
        for (int row = RenderConfig.HORIZON_Y + 1; row < rows; row++) {
            if (!PROJECTABLE_ROW[row]) continue;

            double z = Z_ROW[row];
            double worldY = cameraY - z;
            if (worldY < 0.0 || worldY > GameStateModel.WORLD_HEIGHT) continue;
            double scale = SCALE_ROW[row];
            double fog = fogAmount(z);
            int fogBucket = (int)Math.round(fog * 255.0);
            double halfRoad = RoadProfile.halfWidthAt(worldY) * scale;
            double sidewalk = SIDEWALK_WORLD_WIDTH * scale;
            double center = width / 2.0;
            int roadLeft = (int)Math.round(center - halfRoad);
            int roadRight = (int)Math.round(center + halfRoad);
            int sidewalkPixels = Math.max(1, (int)Math.round(sidewalk));

            // Sidewalk with subtle paving bands every 48 world units
            boolean sidewalkBand = isAlternateBand(worldY);
            int swBucket = sidewalkBand ? Math.min(255, fogBucket + 14) : fogBucket;
            g.setColor(FOGGED_SIDEWALK[swBucket]);
            g.fillRect(roadLeft - sidewalkPixels, row, sidewalkPixels, 1);
            g.fillRect(roadRight, row, sidewalkPixels, 1);

            g.setColor(isAlternateBand(worldY)
                ? FOGGED_ROAD_ALT[fogBucket]
                : FOGGED_ROAD[fogBucket]);
            g.fillRect(roadLeft, row, Math.max(1, roadRight - roadLeft), 1);

            // Alternating retro-urban curb blocks (warm stone / dark slate)
            int curbWidth = Math.max(1, (int)Math.round(3.0 * scale));
            boolean curbAlt = Math.floorMod((long)Math.floor(worldY / 28.0), 2L) == 0L;
            g.setColor(curbAlt ? FOGGED_CURB[fogBucket] : FOGGED_ROAD[Math.min(255, fogBucket + 20)]);
            g.fillRect(roadLeft, row, curbWidth, 1);
            g.fillRect(roadRight - curbWidth, row, curbWidth, 1);

            drawCrosswalk(g, row, worldY, scale, roadLeft, roadRight, fogBucket);
            if (isCenterDash(worldY)) {
                int dashWidth = Math.max(1, (int)Math.round(4.0 * scale));
                g.setColor(FOGGED_LANE[fogBucket]);
                g.fillRect((int)Math.round(center) - dashWidth / 2, row, dashWidth, 1);

                // Subtle secondary lane dividers at 1/3 and 2/3 road width
                int subDashW = Math.max(1, (int)Math.round(2.0 * scale));
                int laneOffset = (int)Math.round(halfRoad * 0.52);
                g.setColor(FOGGED_LANE[Math.min(255, fogBucket + 55)]);
                g.fillRect((int)Math.round(center) - laneOffset - subDashW / 2, row, subDashW, 1);
                g.fillRect((int)Math.round(center) + laneOffset - subDashW / 2, row, subDashW, 1);
            }
        }
    }

    public double screenHalfWidthAtRow(int row) {
        if (row < 0 || row >= MAX_ROWS) return Double.NaN;
        return RoadProfile.HALF_WIDTH * SCALE_ROW[row];
    }

    /** Project world Y to its scanline; NaN means point is outside near/far clipping. */
    public double screenYForWorld(double worldY, double cameraY) {
        double z = cameraY - worldY;
        if (!Double.isFinite(z) || z < RenderConfig.Z_NEAR || z > RenderConfig.Z_FAR
            || RenderConfig.FOCAL + z <= 0.0) return Double.NaN;
        double scale = RenderConfig.FOCAL / (RenderConfig.FOCAL + z);
        return RenderConfig.HORIZON_Y + RenderConfig.GROUND_PX * scale;
    }

    public static boolean isCenterDash(double worldY) {
        return Math.floorMod((long)Math.floor(worldY / 40.0), 4L) == 0L;
    }

    private static boolean isAlternateBand(double worldY) {
        return Math.floorMod((long)Math.floor(worldY / 48.0), 2L) != 0L;
    }

    private static void drawCrosswalk(Graphics2D g, int row, double worldY, double scale,
                                      int roadLeft, int roadRight, int fogBucket) {
        for (int crossingY : CROSSWALK_Y) {
            if (Math.abs(worldY - crossingY) > 24.0) continue;
            int stripeWidth = Math.max(1, (int)Math.round(16.0 * scale));
            int gap = Math.max(1, (int)Math.round(12.0 * scale));
            int stripeStep = stripeWidth + gap;
            int stripeIndex = 0;
            g.setColor(FOGGED_ZEBRA[fogBucket]);
            for (int x = roadLeft + 2; x < roadRight - 2; x += stripeStep) {
                if ((stripeIndex++ & 1) == 0) g.fillRect(x, row, Math.min(stripeWidth, roadRight - x), 1);
            }
        }
    }

    private static double fogAmount(double z) {
        double t = Math.max(0.0, Math.min(1.0, z / RenderConfig.Z_FAR));
        return t * Math.sqrt(t);
    }

    private static void fillFogTable(Color source, Color[] target) {
        Color fog = FOG_COLOR;
        for (int i = 0; i < target.length; i++) {
            float amount = i / 255.0f;
            int red = Math.round(source.getRed() * (1.0f - amount) + fog.getRed() * amount);
            int green = Math.round(source.getGreen() * (1.0f - amount) + fog.getGreen() * amount);
            int blue = Math.round(source.getBlue() * (1.0f - amount) + fog.getBlue() * amount);
            target[i] = new Color(red, green, blue);
        }
    }
}
