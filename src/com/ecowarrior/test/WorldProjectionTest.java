package com.ecowarrior.test;

import com.ecowarrior.model.GameStateModel;
import com.ecowarrior.view.WorldProjection;

public final class WorldProjectionTest {
    public static void main(String[] args) {
        double camY = 1700;
        double farWorldY = camY + 4;
        double nearWorldY = camY + WorldProjection.VISIBLE_WORLD_DEPTH - 4;
        double farWidth = WorldProjection.roadWidthAt(farWorldY, camY);
        double nearWidth = WorldProjection.roadWidthAt(nearWorldY, camY);
        if (farWidth < 170) throw new AssertionError("far road must meet campus gate driveway: " + farWidth);
        double farLeftEdge = WorldProjection.projectX(200, farWorldY, camY);
        double expectedFarLeftEdge = WorldProjection.roadCenterAt(farWorldY, camY) - farWidth / 2.0;
        if (Math.abs(farLeftEdge - expectedFarLeftEdge) > 1e-6) {
            throw new AssertionError("projected world curb must align with road edge");
        }
        if (Math.abs(WorldProjection.roadCenterAt(0, camY) - GameStateModel.WORLD_WIDTH / 2.0) > 1e-6) {
            throw new AssertionError("road must align with centered campus entrance");
        }
        if (!(farWidth < nearWidth)) throw new AssertionError("road must widen toward player: " + farWidth + " >= " + nearWidth);
        if (WorldProjection.isWorldYVisible(1050, 1200)) throw new AssertionError("crosswalk behind camera must be culled");
        if (!WorldProjection.isWorldYVisible(1280, 1200)) throw new AssertionError("crosswalk ahead of camera should remain visible");
        if (WorldProjection.projectY(camY + 80, camY) >= WorldProjection.projectY(camY + 650, camY)) {
            throw new AssertionError("road must recede toward horizon");
        }
        double nearCenter = WorldProjection.roadCenterAt(nearWorldY, camY);
        double farCenter = WorldProjection.roadCenterAt(farWorldY, camY);
        double midCenter = WorldProjection.roadCenterAt(camY + WorldProjection.VISIBLE_WORLD_DEPTH / 2.0, camY);
        double curveAmplitude = Math.abs(midCenter - farCenter);
        if (curveAmplitude < 25 || curveAmplitude > 40 || Math.abs(midCenter - nearCenter) < 25) {
            throw new AssertionError("road curve should stay gentle and readable: " + curveAmplitude);
        }
        for (double q : new double[]{0, .08, .4, .8, .999}) {
            double worldY = camY + q * WorldProjection.VISIBLE_WORLD_DEPTH;
            double screenY = WorldProjection.projectY(worldY, camY);
            double restoredY = WorldProjection.unprojectY(screenY, camY);
            if (!Double.isFinite(screenY) || Math.abs(restoredY - worldY) > 1e-6) {
                throw new AssertionError("Y projection round-trip at " + worldY);
            }
            double worldX = 320;
            double screenX = WorldProjection.projectX(worldX, worldY, camY);
            double restoredX = WorldProjection.unprojectX(screenX, screenY, camY);
            if (!Double.isFinite(screenX) || Math.abs(restoredX - worldX) > 1e-6) {
                throw new AssertionError("X projection round-trip at " + worldY);
            }
        }
        if (!Double.isFinite(WorldProjection.projectY(0, camY))) throw new AssertionError("far-world Y must stay finite");
        if (!Double.isFinite(WorldProjection.projectY(2400, camY))) throw new AssertionError("near-world Y must stay finite");
        if (WorldProjection.projectY(0, -100) != WorldProjection.HORIZON_Y) throw new AssertionError("camera below world must clamp to top");
        if (WorldProjection.projectY(2400, 5000) != WorldProjection.BOTTOM_Y) throw new AssertionError("camera beyond world must clamp to bottom");
        if (WorldProjection.unprojectY(WorldProjection.BOTTOM_Y, 5000) != 2400) throw new AssertionError("inverse camera clamp must stay inside world");
        double middleY = WorldProjection.projectY(camY + 400, camY);
        double middleX = WorldProjection.roadCenterAt(camY + 400, camY);
        double halfRoad = WorldProjection.roadWidthAt(camY + 400, camY) / 2.0;
        if (!WorldProjection.isInsideRoadScreen(middleX, middleY, camY)) throw new AssertionError("road center rejected");
        if (!WorldProjection.isInsidePlacementLaneScreen(
            WorldProjection.projectX(400, camY + 400, camY), middleY, camY)) {
            throw new AssertionError("rally lane center rejected");
        }
        if (WorldProjection.isInsidePlacementLaneScreen(
            WorldProjection.projectX(600, camY + 400, camY), middleY, camY)) {
            throw new AssertionError("road edge outside rally lane accepted");
        }
        if (WorldProjection.isInsideRoadScreen(middleX + halfRoad + 1, middleY, camY)) throw new AssertionError("sidewalk accepted as road");
        if (WorldProjection.isInsideRoadScreen(middleX, WorldProjection.HORIZON_Y - 1, camY)) throw new AssertionError("outside viewport accepted as road");
        if (WorldProjection.isInsidePlacementLaneScreen(
            WorldProjection.projectX(400, camY + 400, camY), WorldProjection.HORIZON_Y - 1, camY)) {
            throw new AssertionError("placement lane outside viewport accepted");
        }
        
        int[] nearRect = WorldProjection.projectBounds(360, 2200, 40, 52, camY);
        int[] farRect = WorldProjection.projectBounds(360, 1750, 40, 52, camY);
        if (nearRect[2] <= farRect[2] || nearRect[3] <= farRect[3]) throw new AssertionError("near objects must be larger");
        for (double[] object : new double[][]{{260, 1750, 48, 64}, {320, 2000, 64, 48}, {360, 2200, 40, 52}}) {
            double x = object[0], y = object[1], width = object[2], height = object[3];
            int[] bounds = WorldProjection.projectBounds(x, y, width, height, camY);
            double footY = y + height;
            int expectedLeft = (int)Math.round(WorldProjection.projectX(x, footY, camY));
            int expectedRight = (int)Math.round(WorldProjection.projectX(x + width, footY, camY));
            int expectedTop = (int)Math.round(WorldProjection.projectY(y, camY));
            int expectedBottom = (int)Math.round(WorldProjection.projectY(footY, camY));
            if (bounds[0] != expectedLeft || bounds[0] + bounds[2] != expectedRight) {
                throw new AssertionError("sprite horizontal bounds must share road projection at y=" + y);
            }
            if (bounds[1] != expectedTop || bounds[1] + bounds[3] != expectedBottom) {
                throw new AssertionError("sprite feet/top must follow projected world depth at y=" + y
                    + ": bounds=" + java.util.Arrays.toString(bounds) + ", projected="
                    + expectedTop + ".." + expectedBottom);
            }
        }
        System.out.printf("PASS: far %.1fpx, near %.1fpx, curve %.1fpx, entity scales %dx%d → %dx%d%n",
            farWidth, nearWidth, midCenter - farCenter, farRect[2], farRect[3], nearRect[2], nearRect[3]);
    }
}
