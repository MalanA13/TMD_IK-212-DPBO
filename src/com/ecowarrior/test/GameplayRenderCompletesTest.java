package com.ecowarrior.test;

import com.ecowarrior.model.GameStateModel;
import com.ecowarrior.presenter.GamePresenter;
import com.ecowarrior.view.GamePlayView;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.concurrent.atomic.AtomicReference;

/** Memastikan satu frame gameplay selesai dirender, bukan mengunci EDT. */
public final class GameplayRenderCompletesTest {
    public static void main(String[] args) throws InterruptedException {
        GameStateModel model = new GameStateModel();
        model.startNewGame("render-test", 1);
        GamePlayView view = new GamePlayView(new GamePresenter(null, model), model);
        view.setSize(GameStateModel.VIEWPORT_WIDTH, GameStateModel.VIEWPORT_HEIGHT);

        BufferedImage target = new BufferedImage(
            GameStateModel.VIEWPORT_WIDTH,
            GameStateModel.VIEWPORT_HEIGHT,
            BufferedImage.TYPE_INT_ARGB
        );
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread renderThread = new Thread(() -> {
            Graphics2D graphics = target.createGraphics();
            try {
                view.paint(graphics);
            } catch (Throwable t) {
                failure.set(t);
            } finally {
                graphics.dispose();
            }
        }, "gameplay-render-smoke-test");
        renderThread.setDaemon(true);
        renderThread.start();
        renderThread.join(3_000);

        if (renderThread.isAlive()) {
            throw new AssertionError("Gameplay render did not finish within 3 seconds");
        }
        if (failure.get() != null) {
            throw new AssertionError("Gameplay render threw an exception", failure.get());
        }
        System.out.println("PASS: gameplay frame rendered and returned");
    }
}
