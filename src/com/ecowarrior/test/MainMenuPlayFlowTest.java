package com.ecowarrior.test;

import com.ecowarrior.model.GameStateModel;
import com.ecowarrior.model.database.AchievementDao;
import com.ecowarrior.presenter.MainMenuPresenter;
import com.ecowarrior.view.MainMenuView;

import javax.swing.SwingUtilities;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Ensures PLAY completes async DB check and routes gameStart on Swing EDT. */
public final class MainMenuPlayFlowTest {
    public static void main(String[] args) throws Exception {
        AtomicReference<MainMenuPresenter.GameStartEvent> event = new AtomicReference<>();
        CountDownLatch started = new CountDownLatch(1);
        SwingUtilities.invokeAndWait(() -> {
            GameStateModel model = new GameStateModel();
            AchievementDao dao = new AchievementDao();
            MainMenuView view = new MainMenuView(null, model, dao);
            MainMenuPresenter presenter = new MainMenuPresenter(view, model, dao);
            view.setPresenter(presenter);
            presenter.addPropertyChangeListener(change -> {
                if ("gameStart".equals(change.getPropertyName())) {
                    event.set((MainMenuPresenter.GameStartEvent)change.getNewValue());
                    started.countDown();
                }
            });
            presenter.onPlayClicked("tes", 2);
        });
        if (!started.await(4, TimeUnit.SECONDS)) throw new AssertionError("PLAY did not complete async database check");
        MainMenuPresenter.GameStartEvent result = event.get();
        if (result == null || !"tes".equals(result.username()) || result.level() != 2) {
            throw new AssertionError("PLAY routed incorrect username/level: " + result);
        }
        System.out.println("PASS: PLAY async DB check emitted gameStart(username=tes, level=2)");
    }
}
