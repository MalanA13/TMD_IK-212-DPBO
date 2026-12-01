package com.ecowarrior.test;

import com.ecowarrior.model.GameStateModel;
import com.ecowarrior.presenter.GamePresenter;
import com.ecowarrior.view.GamePlayView;
import com.ecowarrior.view.render.RoadRenderer;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

/** Renders top, middle and muster-end camera frames for perspective review. */
public final class GameplayCameraSnapshotTest {
    private static final int[] CAMERA_POSITIONS = {0, 850, 1700};
    private static final String[] NAMES = {"top", "middle", "muster"};

    public static void main(String[] args) throws IOException {
        GameStateModel model = new GameStateModel();
        model.startNewGame("camera-snapshot-test", 1);
        GamePlayView view = new GamePlayView(new GamePresenter(null, model), model);
        view.setSize(GameStateModel.VIEWPORT_WIDTH, GameStateModel.VIEWPORT_HEIGHT);

        String artifactDir = System.getProperty("artifact.dir");
        File directory = artifactDir == null || artifactDir.isBlank() ? null : new File(artifactDir);
        if (directory != null && !directory.isDirectory() && !directory.mkdirs()) {
            throw new IOException("cannot create camera snapshot directory: " + directory);
        }

        for (int i = 0; i < CAMERA_POSITIONS.length; i++) {
            model.jumpCameraTo(CAMERA_POSITIONS[i]);
            BufferedImage frame = new BufferedImage(GameStateModel.VIEWPORT_WIDTH,
                GameStateModel.VIEWPORT_HEIGHT, BufferedImage.TYPE_INT_ARGB);
            Graphics2D graphics = frame.createGraphics();
            view.paint(graphics);
            graphics.dispose();
            double roadCameraY = CAMERA_POSITIONS[i] + GameStateModel.VIEWPORT_HEIGHT;
            double sampleWorldY = Math.min(1000.0, Math.max(200.0, roadCameraY - 500.0));
            double sampleScreenY = new RoadRenderer().screenYForWorld(sampleWorldY, roadCameraY);
            int row = (int)Math.round(sampleScreenY);
            int expectedRoadPixels = countExpectedAsphalt(frame, row, roadCameraY);
            if (expectedRoadPixels < 100) {
                throw new AssertionError(NAMES[i] + " camera scanline missing asphalt: pixels="
                    + expectedRoadPixels + ", row=" + row);
            }
            double farWidth = new RoadRenderer().screenHalfWidthAtRow(330);
            double nearWidth = new RoadRenderer().screenHalfWidthAtRow(520);
            if (!(farWidth < nearWidth)) {
                throw new AssertionError(NAMES[i] + " camera road perspective inverted");
            }
            if (directory != null) ImageIO.write(frame, "png", new File(directory, "camera-" + NAMES[i] + ".png"));
            System.out.printf("PASS: camera %s y=%d, road far=%.1fpx near=%.1fpx, asphalt pixels=%d%n",
                NAMES[i], CAMERA_POSITIONS[i], farWidth, nearWidth, expectedRoadPixels);
        }
    }

    private static int countExpectedAsphalt(BufferedImage frame, int row, double cameraY) {
        double scale = (row - 210.0) / 390.0;
        if (scale <= 0.0) return 0;
        double z = 700.0 * (1.0 / scale - 1.0);
        double worldY = cameraY - z;
        if (worldY < 0.0 || worldY > GameStateModel.WORLD_HEIGHT) return 0;
        double t = Math.max(0.0, Math.min(1.0, z / 1800.0));
        float fog = (float)Math.pow(t, 1.5);
        int band = (int)Math.floor(worldY / 48.0);
        java.awt.Color base = Math.floorMod(band, 2) == 0
            ? RoadRenderer.ROAD_COLOR : RoadRenderer.ROAD_ALTERNATE_COLOR;
        int red = Math.round(base.getRed() * (1.0f - fog) + RoadRenderer.FOG_COLOR.getRed() * fog);
        int green = Math.round(base.getGreen() * (1.0f - fog) + RoadRenderer.FOG_COLOR.getGreen() * fog);
        int blue = Math.round(base.getBlue() * (1.0f - fog) + RoadRenderer.FOG_COLOR.getBlue() * fog);
        int expected = new java.awt.Color(red, green, blue).getRGB();
        int count = 0;
        for (int x = 0; x < frame.getWidth(); x++) {
            if (frame.getRGB(x, row) == expected) count++;
        }
        return count;
    }
}
