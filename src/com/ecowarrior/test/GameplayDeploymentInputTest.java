package com.ecowarrior.test;

import com.ecowarrior.model.GameStateModel;
import com.ecowarrior.model.entity.BarisanKampus;
import com.ecowarrior.model.entity.SuaraTajam;
import com.ecowarrior.model.entity.TimRedam;
import com.ecowarrior.model.entity.Turret;
import com.ecowarrior.presenter.GamePresenter;
import com.ecowarrior.view.GamePlayView;
import com.ecowarrior.view.WorldProjection;

import javax.swing.SwingUtilities;
import javax.imageio.ImageIO;
import java.awt.event.MouseEvent;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.io.File;
import java.lang.reflect.Field;

/** Exercises real Swing mouse events for deck selection and road deployment. */
public final class GameplayDeploymentInputTest {
    public static void main(String[] args) throws Exception {
        GameStateModel model = new GameStateModel();
        model.startNewGame("deployment-input-test", 1);
        model.setSolidarityPoints(600);
        GamePresenter presenter = new GamePresenter(null, model);
        GamePlayView view = new GamePlayView(presenter, model);
        presenter.setView(view);
        view.setSize(GameStateModel.VIEWPORT_WIDTH, GameStateModel.VIEWPORT_HEIGHT);

        // Actual rendered camera gauge TOP click must move to campus, not just text area.
        SwingUtilities.invokeAndWait(() -> view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_PRESSED, 20L,
            MouseEvent.BUTTON1_DOWN_MASK, 770, 76, 1, false, MouseEvent.BUTTON1)));
        if (model.getCameraY() != 0) throw new AssertionError("camera rail top did not jump to campus");
        SwingUtilities.invokeAndWait(() -> view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_PRESSED, 21L,
            MouseEvent.BUTTON1_DOWN_MASK, 770, 452, 1, false, MouseEvent.BUTTON1)));
        if (model.getCameraY() != GameStateModel.WORLD_HEIGHT - GameStateModel.VIEWPORT_HEIGHT) {
            throw new AssertionError("camera rail bottom did not jump to troop end");
        }
        java.awt.Rectangle firstCard = view.getCardBounds(0);
        java.awt.Rectangle secondCard = view.getCardBounds(1);
        java.awt.Rectangle turretCard = view.getCardBounds(5);
        java.awt.Rectangle deckBounds = new java.awt.Rectangle(20, 565, view.getWidth() - 40, 135);
        if (!deckBounds.contains(firstCard) || !deckBounds.contains(turretCard)
            || firstCard.width != secondCard.width || secondCard.x - firstCard.x - firstCard.width != 8
            || Math.abs((firstCard.x - deckBounds.x) - (deckBounds.x + deckBounds.width - turretCard.x - turretCard.width)) > 1) {
            throw new AssertionError("six-card deck bounds, spacing, or side margins are inconsistent");
        }
        int deckStartX = firstCard.x;
        int cardX = firstCard.x + firstCard.width / 2;
        int cardY = firstCard.y + firstCard.height / 2;
        int initialPoints = model.getSolidarityPoints();
        pressKey(view, KeyEvent.VK_3);
        if (presenter.getSelectedTroopType() != 2 || !model.getPlayerTroops().isEmpty()
            || model.getSolidarityPoints() != initialPoints) {
            throw new AssertionError("unit hotkey must select only; must not deploy without road click");
        }
        pressKey(view, KeyEvent.VK_ESCAPE);
        if (presenter.getSelectedTroopType() != -1) throw new AssertionError("Escape must cancel keyboard selection");
        pressKey(view, KeyEvent.VK_T);
        if (presenter.getSelectedTroopType() != 5) throw new AssertionError("T hotkey must select Pos Suara card");
        pressKey(view, KeyEvent.VK_ESCAPE);
        SwingUtilities.invokeAndWait(() -> {
            view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_PRESSED, 1L,
                MouseEvent.BUTTON1_DOWN_MASK, cardX, cardY, 1, false, MouseEvent.BUTTON1));
            view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_RELEASED, 2L,
                0, cardX, cardY, 1, false, MouseEvent.BUTTON1));
        });
        if (presenter.getSelectedTroopType() != 0) throw new AssertionError("first unit card did not select");
        int renderedCardBottomY = firstCard.y + firstCard.height - 1;
        SwingUtilities.invokeAndWait(() -> view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_PRESSED, 22L,
            MouseEvent.BUTTON1_DOWN_MASK, cardX, renderedCardBottomY, 1, false, MouseEvent.BUTTON1)));
        if (presenter.getSelectedTroopType() != 0) throw new AssertionError("bottom edge of first card was not clickable");
        int firstCardGapX = firstCard.x + firstCard.width + 3;
        SwingUtilities.invokeAndWait(() -> view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_PRESSED, 32L,
            MouseEvent.BUTTON1_DOWN_MASK, firstCardGapX, cardY, 1, false, MouseEvent.BUTTON1)));
        if (presenter.getSelectedTroopType() != 0) throw new AssertionError("card gap should not select adjacent card or clear selection");

        double cameraY = model.getCameraY();
        double[] screen = WorldProjection.project(400, 2064, cameraY);
        int sx = (int)Math.round(screen[0]);
        int sy = (int)Math.round(screen[1]);
        if (!view.isDropZoneValid(sx, sy)) throw new AssertionError("projected road center rejected as drop zone");
        for (int index = 0; index < 6; index++) {
            view.setSelectedTroopIndex(index);
            java.awt.Rectangle card = view.getCardBounds(index);
            if (!card.contains(card.x, card.y) || !card.contains(card.x + card.width - 1, card.y + card.height - 1)
                || card.contains(card.x + card.width, card.y + card.height / 2)) {
                throw new AssertionError("card " + index + " hitbox does not match painted edges");
            }
            if (index == 5) {
                double turretMinY = GameStateModel.DROP_ZONE_MIN_Y + 60;
                double[] turretMin = WorldProjection.project(400, turretMinY, cameraY);
                if (!view.isDropZoneValid((int)Math.round(turretMin[0]), (int)Math.round(turretMin[1]))) {
                    throw new AssertionError("turret footprint minimum Y should be deployable");
                }
            }
        }
        presenter.setSelectedTroopType(0);
        double[] outsideMuster = WorldProjection.project(400, 1999, cameraY);
        if (view.isDropZoneValid((int)Math.round(outsideMuster[0]), (int)Math.round(outsideMuster[1]))) {
            throw new AssertionError("road above muster zone must not accept troop deployment");
        }
        SwingUtilities.invokeAndWait(() -> {
            view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_PRESSED, 3L,
                MouseEvent.BUTTON1_DOWN_MASK, 8, 400, 1, false, MouseEvent.BUTTON1));
            view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_RELEASED, 4L,
                0, 8, 400, 1, false, MouseEvent.BUTTON1));
        });
        if (!view.isDropZoneValid(sx, sy) || model.getPlayerTroops().size() != 0) {
            throw new AssertionError("invalid sidewalk click lost selection or deployed unit");
        }
        int pointsBeforeFirstDeploy = model.getSolidarityPoints();
        SwingUtilities.invokeAndWait(() -> view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_PRESSED, 5L,
            MouseEvent.BUTTON1_DOWN_MASK, sx, sy, 1, false, MouseEvent.BUTTON1)));
        if (model.getPlayerTroops().size() != 1) throw new AssertionError("road click did not deploy exactly one troop");
        if (model.getSolidarityPoints() != pointsBeforeFirstDeploy - 10) throw new AssertionError("deployment cost not deducted exactly once");
        double clickedWorldX = WorldProjection.unprojectX(sx, sy, cameraY);
        double clickedFootY = WorldProjection.unprojectY(sy, cameraY);
        if (Math.abs(model.getPlayerTroops().get(0).getY() - (clickedFootY - 64)) > 1) {
            throw new AssertionError("troop feet did not match clicked muster position");
        }
        if (Math.abs(model.getPlayerTroops().get(0).getX() + 24 - clickedWorldX) > 1) {
            throw new AssertionError("troop center did not match placement preview");
        }
        if (presenter.getSelectedTroopType() != -1) throw new AssertionError("selection not cleared after deployment");

        int secondCardX = secondCard.x + secondCard.width / 2;
        SwingUtilities.invokeAndWait(() -> {
            view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_PRESSED, 6L,
                MouseEvent.BUTTON1_DOWN_MASK, secondCardX, cardY, 1, false, MouseEvent.BUTTON1));
            view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_RELEASED, 7L,
                0, secondCardX, cardY, 1, false, MouseEvent.BUTTON1));
            view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_PRESSED, 8L,
                MouseEvent.BUTTON1_DOWN_MASK, secondCardX, cardY, 1, false, MouseEvent.BUTTON1));
            view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_DRAGGED, 9L,
                MouseEvent.BUTTON1_DOWN_MASK, sx, sy, 0, false, MouseEvent.BUTTON1));
            view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_RELEASED, 10L,
                0, sx, sy, 1, false, MouseEvent.BUTTON1));
        });
        if (model.getPlayerTroops().size() != 2 || presenter.getSelectedTroopType() != -1) {
            throw new AssertionError("drag-release on projected road failed");
        }

        int pointsBeforeTimRedam = model.getSolidarityPoints();
        java.awt.Rectangle timRedamCard = view.getCardBounds(2);
        int timRedamCardX = timRedamCard.x + timRedamCard.width / 2;
        SwingUtilities.invokeAndWait(() -> {
            view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_PRESSED, 23L,
                MouseEvent.BUTTON1_DOWN_MASK, timRedamCardX, cardY, 1, false, MouseEvent.BUTTON1));
            view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_RELEASED, 24L,
                0, timRedamCardX, cardY, 1, false, MouseEvent.BUTTON1));
            view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_PRESSED, 25L,
                MouseEvent.BUTTON1_DOWN_MASK, sx, sy, 1, false, MouseEvent.BUTTON1));
        });
        if (!(model.getPlayerTroops().get(2) instanceof TimRedam)
            || model.getSolidarityPoints() != pointsBeforeTimRedam - 40) {
            throw new AssertionError("Tim Redam card must deploy the correct unit at cost 40");
        }

        java.awt.Rectangle kampusCard = view.getCardBounds(3);
        int kampusCardX = kampusCard.x + kampusCard.width / 2;
        SwingUtilities.invokeAndWait(() -> {
            view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_PRESSED, 26L,
                MouseEvent.BUTTON1_DOWN_MASK, kampusCardX, cardY, 1, false, MouseEvent.BUTTON1));
            view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_RELEASED, 27L,
                0, kampusCardX, cardY, 1, false, MouseEvent.BUTTON1));
            view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_PRESSED, 28L,
                MouseEvent.BUTTON1_DOWN_MASK, sx, sy, 1, false, MouseEvent.BUTTON1));
        });
        if (!(model.getPlayerTroops().get(3) instanceof BarisanKampus)) {
            throw new AssertionError("Barisan Kampus card index changed or deployed wrong unit");
        }

        java.awt.Rectangle suaraCard = view.getCardBounds(4);
        int suaraCardX = suaraCard.x + suaraCard.width / 2;
        SwingUtilities.invokeAndWait(() -> {
            view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_PRESSED, 29L,
                MouseEvent.BUTTON1_DOWN_MASK, suaraCardX, cardY, 1, false, MouseEvent.BUTTON1));
            view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_RELEASED, 30L,
                0, suaraCardX, cardY, 1, false, MouseEvent.BUTTON1));
            view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_PRESSED, 31L,
                MouseEvent.BUTTON1_DOWN_MASK, sx, sy, 1, false, MouseEvent.BUTTON1));
        });
        if (!(model.getPlayerTroops().get(4) instanceof SuaraTajam)) {
            throw new AssertionError("Suara Tajam must remain available as fifth troop card");
        }

        int turretCardX = turretCard.x + turretCard.width / 2;
        int pointsBeforeTurret = model.getSolidarityPoints();
        SwingUtilities.invokeAndWait(() -> {
            view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_PRESSED, 11L,
                MouseEvent.BUTTON1_DOWN_MASK, turretCardX, cardY, 1, false, MouseEvent.BUTTON1));
            view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_RELEASED, 12L,
                0, turretCardX, cardY, 1, false, MouseEvent.BUTTON1));
            view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_PRESSED, 13L,
                MouseEvent.BUTTON1_DOWN_MASK, sx, sy, 1, false, MouseEvent.BUTTON1));
        });
        if (model.getTurrets().size() != 1
            || Math.abs(model.getTurrets().get(0).getY() + 60 - clickedFootY) > 1
            || Math.abs(model.getTurrets().get(0).getX() + 24 - clickedWorldX) > 1
            || model.getSolidarityPoints() != pointsBeforeTurret - 140) {
            throw new AssertionError("turret card did not deploy with correct cost");
        }
        if (presenter.getSelectedTroopType() != -1) throw new AssertionError("turret selection not cleared");

        // Verify active placement state is visible: selected card border + road target.
        int targetY = (int)Math.round(WorldProjection.projectY(2064, model.getCameraY()));
        int targetX = (int)Math.round(WorldProjection.roadCenterAt(2064, model.getCameraY()));
        SwingUtilities.invokeAndWait(() -> {
            view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_PRESSED, 17L,
                MouseEvent.BUTTON1_DOWN_MASK, cardX, cardY, 1, false, MouseEvent.BUTTON1));
            view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_RELEASED, 18L,
                0, cardX, cardY, 1, false, MouseEvent.BUTTON1));
            view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_MOVED, 19L,
                0, targetX, targetY, 0, false, MouseEvent.NOBUTTON));
        });
        if (presenter.getSelectedTroopType() != 0) throw new AssertionError("preview test failed to select troop");
        if (!view.isDropZoneValid(targetX, targetY)) throw new AssertionError("preview target outside placement lane");
        java.awt.image.BufferedImage preview = new java.awt.image.BufferedImage(800, 700, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D previewGraphics = preview.createGraphics();
        view.paint(previewGraphics);
        previewGraphics.dispose();
        String artifactDir = System.getProperty("artifact.dir");
        if (artifactDir != null && !artifactDir.isBlank()) {
            File directory = new File(artifactDir);
            if (!directory.isDirectory() && !directory.mkdirs()) {
                throw new AssertionError("cannot create preview snapshot directory: " + directory);
            }
            ImageIO.write(preview, "png", new File(directory, "gameplay-muster-preview.png"));
        }
        int cardTop = firstCard.y;
        int selectedBorder = preview.getRGB(firstCard.x + firstCard.width / 2, cardTop);
        if (((selectedBorder >> 16) & 0xff) < 180 || ((selectedBorder >> 8) & 0xff) < 120) {
            throw new AssertionError("selected troop card must show clear selection border");
        }
        int roadHint = preview.getRGB(targetX + 60, targetY);
        if (((roadHint >> 8) & 0xff) < ((roadHint >> 16) & 0xff) + 8) {
            throw new AssertionError("valid rally target must show green road placement hint");
        }

        Field dragging = GamePlayView.class.getDeclaredField("isDraggingTroop");
        dragging.setAccessible(true);
        if (dragging.getBoolean(view)) throw new AssertionError("drag state remained set after deployment");
        SwingUtilities.invokeAndWait(() -> {
            view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_PRESSED, 14L,
                MouseEvent.BUTTON1_DOWN_MASK, cardX, cardY, 1, false, MouseEvent.BUTTON1));
            view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_RELEASED, 15L,
                0, cardX, cardY, 1, false, MouseEvent.BUTTON1));
            view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_PRESSED, 16L,
                MouseEvent.BUTTON3_DOWN_MASK, 100, 300, 1, false, MouseEvent.BUTTON3));
        });
        if (presenter.getSelectedTroopType() != -1 || dragging.getBoolean(view)) {
            throw new AssertionError("right-click did not clear selection and drag state");
        }
        int bottomCardY = turretCard.y + turretCard.height - 1;
        SwingUtilities.invokeAndWait(() -> view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_PRESSED, 22L,
            MouseEvent.BUTTON1_DOWN_MASK, turretCardX, bottomCardY, 1, false, MouseEvent.BUTTON1)));
        if (presenter.getSelectedTroopType() != 5) throw new AssertionError("bottom edge of Pos Suara card was not clickable");
        System.out.println("PASS: camera gauge, card edge, sidewalk rejection, road click, drag deploy, turret cost, and cancel");
    }

    private static void pressKey(GamePlayView view, int keyCode) {
        KeyEvent event = new KeyEvent(view, KeyEvent.KEY_PRESSED, System.currentTimeMillis(),
            0, keyCode, KeyEvent.CHAR_UNDEFINED);
        for (KeyListener listener : view.getKeyListeners()) listener.keyPressed(event);
    }
}
