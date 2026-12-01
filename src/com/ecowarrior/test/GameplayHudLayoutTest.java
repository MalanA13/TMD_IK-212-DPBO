package com.ecowarrior.test;

import com.ecowarrior.model.GameStateModel;
import com.ecowarrior.presenter.GamePresenter;
import com.ecowarrior.view.GamePlayView;

import java.awt.Font;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;

/** Prevents HUD labels and camera controls from clipping or crowding the viewport. */
public final class GameplayHudLayoutTest {
    public static void main(String[] args) throws Exception {
        GameStateModel model = new GameStateModel();
        model.startNewGame("hud-layout-test", 1);
        model.jumpCameraTo(850);
        GamePlayView view = new GamePlayView(new GamePresenter(null, model), model);
        view.setSize(GameStateModel.VIEWPORT_WIDTH, GameStateModel.VIEWPORT_HEIGHT);

        String label = (String) staticField("CAMERA_PILL_LABEL");
        int pillX = (int) staticField("CAMERA_PILL_X");
        int pillY = (int) staticField("CAMERA_PILL_Y");
        int pillWidth = (int) staticField("CAMERA_PILL_W");
        int pillHeight = (int) staticField("CAMERA_PILL_H");
        int gaugeX = (int) staticField("CAMERA_GAUGE_X");
        int gaugeY = (int) staticField("CAMERA_GAUGE_Y");
        int gaugeWidth = (int) staticField("CAMERA_GAUGE_W");
        int gaugeHeight = (int) staticField("CAMERA_GAUGE_H");
        int buttonX = (int) staticField("CAMERA_BUTTON_X");
        int buttonWidth = (int) staticField("CAMERA_BUTTON_W");
        int bottomButtonY = (int) staticField("CAMERA_BOTTOM_BUTTON_Y");
        int deckY = (int) staticField("DECK_Y");
        int quorumX = 170;

        BufferedImage frame = new BufferedImage(800, 700, BufferedImage.TYPE_INT_ARGB);
        var graphics = frame.createGraphics();
        int textWidth = graphics.getFontMetrics(new Font("Segoe UI", Font.BOLD, 10)).stringWidth(label);
        graphics.dispose();
        if (textWidth + 16 > pillWidth) {
            throw new AssertionError("camera pill label clips: text=" + textWidth + ", pill=" + pillWidth);
        }
        if (pillX < 0 || pillY < 50 || pillX + pillWidth + 8 > quorumX || pillY + pillHeight > 80) {
            throw new AssertionError("camera pill must fit left HUD lane without touching quorum bar");
        }
        if (gaugeWidth < 44 || gaugeX + gaugeWidth > 790 || buttonX < 730
            || buttonX + buttonWidth > 792 || bottomButtonY + 20 >= deckY) {
            throw new AssertionError("camera gauge/buttons must be wider and stay inside viewport above deck");
        }

        view.paint(frame.createGraphics());
        System.out.println("PASS: camera label fits pill; gauge and controls stay within HUD bounds");
    }

    private static Object staticField(String name) throws Exception {
        Field field = GamePlayView.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(null);
    }
}
