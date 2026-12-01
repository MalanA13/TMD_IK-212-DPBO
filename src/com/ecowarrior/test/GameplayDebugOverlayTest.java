package com.ecowarrior.test;

import com.ecowarrior.model.GameStateModel;
import com.ecowarrior.model.entity.Preman;
import com.ecowarrior.presenter.GamePresenter;
import com.ecowarrior.view.GamePlayView;
import com.ecowarrior.view.WorldProjection;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Checks F3 diagnostics and off-road markers on a rendered gameplay frame. */
public final class GameplayDebugOverlayTest {
    private static final Color OFF_ROAD = new Color(255, 76, 86);

    public static void main(String[] args) throws java.io.IOException {
        GameStateModel model = new GameStateModel();
        model.startNewGame("debug-overlay-test", 1);
        model.jumpCameraTo(1700);
        Preman offRoad = new Preman(150, 2064);
        model.addEnemy(offRoad);

        GamePresenter presenter = new GamePresenter(null, model, null);
        GamePlayView view = new GamePlayView(presenter, model);
        presenter.setView(view);
        view.setSize(GameStateModel.VIEWPORT_WIDTH, GameStateModel.VIEWPORT_HEIGHT);
        java.awt.Rectangle card = view.getCardBounds(0);
        int cardX = card.x + card.width / 2;
        int cardY = card.y + card.height / 2;
        double[] target = WorldProjection.project(400, 2064, model.getCameraY());
        int targetX = (int)Math.round(target[0]);
        int targetY = (int)Math.round(target[1]);
        view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_PRESSED, 1L,
            MouseEvent.BUTTON1_DOWN_MASK, cardX, cardY, 1, false, MouseEvent.BUTTON1));
        view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_RELEASED, 2L,
            0, cardX, cardY, 1, false, MouseEvent.BUTTON1));
        view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_MOVED, 3L,
            0, targetX, targetY, 0, false, MouseEvent.NOBUTTON));
        if (!view.isDropZoneValid(targetX, targetY)) throw new AssertionError("debug target must be legal muster point");

        BufferedImage normal = render(view);
        int pointsBefore = model.getSolidarityPoints();
        int troopsBefore = model.getPlayerTroops().size();
        int enemiesBefore = model.getEnemies().size();
        double cameraBefore = model.getCameraY();
        boolean pausedBefore = model.isPaused();
        int selectionBefore = presenter.getSelectedTroopType();
        pressF3(view);
        BufferedImage debug = render(view);
        assertGameStateUnchanged(model, pointsBefore, troopsBefore, enemiesBefore, cameraBefore, pausedBefore, selectionBefore, presenter);
        String artifactDir = System.getProperty("artifact.dir");
        if (artifactDir != null && !artifactDir.isBlank()) {
            File directory = new File(artifactDir);
            if (!directory.isDirectory() && !directory.mkdirs()) {
                throw new AssertionError("cannot create debug snapshot directory: " + directory);
            }
            ImageIO.write(debug, "png", new File(directory, "gameplay-debug-overlay.png"));
        }
        int[] bounds = WorldProjection.projectBounds(offRoad.getX(), offRoad.getY(),
            offRoad.getWidth(), offRoad.getHeight(), model.getCameraY());
        if (!contains(debug, bounds, OFF_ROAD)) {
            throw new AssertionError("F3 must draw red outline around off-road enemy; projected bounds="
                + java.util.Arrays.toString(bounds));
        }
        if (!contains(debug, new int[]{targetX - 12, targetY - 12, 24, 24}, new Color(92, 255, 153))) {
            throw new AssertionError("F3 should draw a green crosshair at the legal placement cursor");
        }
        if (countDifferentPixels(normal, debug) < 100) {
            throw new AssertionError("debug overlay should add visible diagnostics to the gameplay frame");
        }

        pressF3(view);
        BufferedImage hidden = render(view);
        assertGameStateUnchanged(model, pointsBefore, troopsBefore, enemiesBefore, cameraBefore, pausedBefore, selectionBefore, presenter);
        if (contains(hidden, bounds, OFF_ROAD)) {
            throw new AssertionError("second F3 press must hide diagnostic markers");
        }
        System.out.println("PASS: F3 toggles overlay and flags off-road enemy bounds in red");
    }

    private static void assertGameStateUnchanged(GameStateModel model, int points, int troops,
                                                  int enemies, double camera, boolean paused,
                                                  int selection, GamePresenter presenter) {
        if (model.getSolidarityPoints() != points || model.getPlayerTroops().size() != troops
            || model.getEnemies().size() != enemies || model.getCameraY() != camera
            || model.isPaused() != paused || presenter.getSelectedTroopType() != selection) {
            throw new AssertionError("F3 diagnostics must not mutate gameplay state");
        }
    }

    private static void pressF3(GamePlayView view) {
        KeyEvent event = new KeyEvent(view, KeyEvent.KEY_PRESSED, System.currentTimeMillis(),
            0, KeyEvent.VK_F3, KeyEvent.CHAR_UNDEFINED);
        for (KeyListener listener : view.getKeyListeners()) listener.keyPressed(event);
    }

    private static BufferedImage render(GamePlayView view) {
        BufferedImage image = new BufferedImage(view.getWidth(), view.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        view.paint(graphics);
        graphics.dispose();
        return image;
    }

    private static boolean contains(BufferedImage image, int[] bounds, Color color) {
        int left = Math.max(0, bounds[0] - 2);
        int top = Math.max(WorldProjection.HORIZON_Y, bounds[1] - 2);
        int right = Math.min(image.getWidth() - 1, bounds[0] + bounds[2] + 2);
        int bottom = Math.min(565, bounds[1] + bounds[3] + 2);
        for (int y = top; y <= bottom; y++) {
            for (int x = left; x <= right; x++) {
                if (image.getRGB(x, y) == color.getRGB()) return true;
            }
        }
        return false;
    }

    private static int countDifferentPixels(BufferedImage first, BufferedImage second) {
        int count = 0;
        for (int y = WorldProjection.HORIZON_Y; y < 565; y += 2) {
            for (int x = 0; x < first.getWidth(); x += 2) {
                if (first.getRGB(x, y) != second.getRGB(x, y)) count++;
            }
        }
        return count;
    }
}
