package com.ecowarrior.test;

import com.ecowarrior.engine.AssetManager;
import com.ecowarrior.model.GameStateModel;
import com.ecowarrior.presenter.GamePresenter;
import com.ecowarrior.view.GamePlayView;
import com.ecowarrior.view.WorldProjection;
import com.ecowarrior.view.render.RoadRenderer;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/** Memastikan jalan 3D perspektif, sisi kota, dan aset lokal tetap tampil. */
public final class GameplayRoadGeometryTest {
    public static void main(String[] args) {
        GameStateModel model = new GameStateModel();
        model.startNewGame("road-geometry-test", 1);
        GamePlayView view = new GamePlayView(new GamePresenter(null, model), model);
        view.setSize(GameStateModel.VIEWPORT_WIDTH, GameStateModel.VIEWPORT_HEIGHT);

        BufferedImage frame = new BufferedImage(
            GameStateModel.VIEWPORT_WIDTH,
            GameStateModel.VIEWPORT_HEIGHT,
            BufferedImage.TYPE_INT_ARGB
        );
        Graphics2D graphics = frame.createGraphics();
        view.paint(graphics);
        graphics.dispose();

        double farRoad = new RoadRenderer().screenHalfWidthAtRow(330);
        double nearRoad = new RoadRenderer().screenHalfWidthAtRow(520);
        if (!(farRoad < nearRoad * 0.82)) {
            throw new AssertionError("scanline road must widen toward player: far=" + farRoad + ", near=" + nearRoad);
        }
        assertRoadPixel(frame, 400, 360, 2480.0);
        assertCityVisible(frame, 100, 300, "kota kiri");
        assertCityVisible(frame, 700, 300, "kota kanan");
        assertGroundPlane(frame, 24, 500, "lahan kota kiri");
        assertGroundPlane(frame, 776, 500, "lahan kota kanan");
        assertTroopStagingZone(frame, model.getCameraY());
        if (AssetManager.getInstance().getImage("ruko_toko_kanan") == null
            || AssetManager.getInstance().getImage("pohon_kelapa") == null
            || AssetManager.getInstance().getImage("world_environment_04") == null) {
            throw new AssertionError("required city sprites should load from assets");
        }

        System.out.printf("PASS: scanline half-width %.1f→%.1fpx; city assets loaded%n", farRoad, nearRoad);
    }

    private static void assertRoadPixel(BufferedImage frame, int x, int y, double cameraY) {
        double scale = (y - 210.0) / 390.0;
        double z = 700.0 * (1.0 / scale - 1.0);
        double worldY = cameraY - z;
        double t = Math.max(0.0, Math.min(1.0, z / 1800.0));
        float fog = (float)Math.pow(t, 1.5);
        int band = (int)Math.floor(worldY / 48.0);
        Color base = Math.floorMod(band, 2) == 0
            ? RoadRenderer.ROAD_COLOR : RoadRenderer.ROAD_ALTERNATE_COLOR;
        int red = Math.round(base.getRed() * (1.0f - fog) + RoadRenderer.FOG_COLOR.getRed() * fog);
        int green = Math.round(base.getGreen() * (1.0f - fog) + RoadRenderer.FOG_COLOR.getGreen() * fog);
        int blue = Math.round(base.getBlue() * (1.0f - fog) + RoadRenderer.FOG_COLOR.getBlue() * fog);
        Color expected = new Color(red, green, blue);
        Color actual = new Color(frame.getRGB(x, y), true);
        if (!actual.equals(expected)) {
            throw new AssertionError("scanline asphalt at (" + x + "," + y + "): expected "
                + expected + ", got " + actual);
        }
    }

    private static void assertTroopStagingZone(BufferedImage frame, double cameraY) {
        double worldY = 2100;
        double screenY = WorldProjection.projectY(worldY, cameraY);
        double x = WorldProjection.roadCenterAt(worldY, cameraY)
            + WorldProjection.roadWidthAt(worldY, cameraY) * 0.20;
        Color pixel = new Color(frame.getRGB((int)Math.round(x), (int)Math.round(screenY)), true);
        if (pixel.getGreen() < pixel.getRed() + 8) {
            throw new AssertionError("troop staging zone must be visible inside road, got " + pixel);
        }
    }

    private static void assertGroundPlane(BufferedImage frame, int x, int y, String area) {
        Color actual = new Color(frame.getRGB(x, y), true);
        if (Math.abs(actual.getRed() - actual.getGreen()) > 30 || Math.abs(actual.getGreen() - actual.getBlue()) > 30) {
            throw new AssertionError(area + " should use neutral ground palette, got " + actual);
        }
    }

    private static void assertCityVisible(BufferedImage frame, int x, int y, String area) {
        Color actual = new Color(frame.getRGB(x, y), true);
        if (actual.equals(new Color(0x282B32)) || actual.equals(new Color(0x1F242C))) {
            throw new AssertionError(area + " was covered by road/sidewalk fill: " + actual);
        }
    }

    private static void assertPixel(BufferedImage frame, int x, int y, Color expected, String area) {
        Color actual = new Color(frame.getRGB(x, y), true);
        if (!expected.equals(actual)) {
            throw new AssertionError(area + " at (" + x + "," + y + "): expected "
                + expected + ", got " + actual);
        }
    }
}
