package com.ecowarrior.test;

import com.ecowarrior.model.GameStateModel;
import com.ecowarrior.presenter.GamePresenter;
import com.ecowarrior.view.GamePlayView;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

/** Captures first-frame auto-follow HUD plus manual-camera pill state. */
public final class GameplayHudSnapshotTest {
    public static void main(String[] args) throws IOException {
        GameStateModel model = new GameStateModel();
        model.startNewGame("hud-snapshot-test", 1);
        model.updateCamera();
        GamePlayView view = new GamePlayView(new GamePresenter(null, model), model);
        view.setSize(GameStateModel.VIEWPORT_WIDTH, GameStateModel.VIEWPORT_HEIGHT);
        render(view, output("gameplay-hud-auto.png"));
        model.jumpCameraTo(850);
        render(view, output("gameplay-hud-manual.png"));
        System.out.println("PASS: captured auto-follow and manual HUD frames");
    }

    private static void render(GamePlayView view, File target) throws IOException {
        BufferedImage frame = new BufferedImage(GameStateModel.VIEWPORT_WIDTH,
            GameStateModel.VIEWPORT_HEIGHT, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = frame.createGraphics();
        view.paint(graphics);
        graphics.dispose();
        if (target != null) ImageIO.write(frame, "png", target);
    }

    private static File output(String fileName) throws IOException {
        String directory = System.getProperty("artifact.dir");
        if (directory == null || directory.isBlank()) return null;
        File folder = new File(directory);
        if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("cannot create " + folder);
        return new File(folder, fileName);
    }
}
