package com.ecowarrior.test;

import com.ecowarrior.model.GameStateModel;
import com.ecowarrior.model.entity.Enemy;
import com.ecowarrior.model.entity.MobilSemprot;
import com.ecowarrior.model.entity.Preman;
import com.ecowarrior.model.entity.Penyamar;
import com.ecowarrior.model.entity.Tameng;
import com.ecowarrior.model.entity.Troop;
import com.ecowarrior.model.entity.BarisanMuda;
import com.ecowarrior.presenter.GamePresenter;
import com.ecowarrior.view.WorldProjection;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.Random;


/** Guards enemy spawns and movement against the asphalt boundary. */
public final class EnemyRoadBoundaryTest {
    private static final double ROAD_LEFT = WorldProjection.ROAD_WORLD_LEFT;
    private static final double ROAD_RIGHT = WorldProjection.ROAD_WORLD_RIGHT;
    private static final double ROAD_MARGIN = 8.0;

    public static void main(String[] args) throws Exception {
        assertSpawnsStayOnRoad("PREMAN", 1, Preman.class, true);
        assertSpawnsStayOnRoad("PENYAMAR", 2, Penyamar.class, true);
        assertSpawnsStayOnRoad("MOBIL_SEMPROT", 2, MobilSemprot.class, false);
        assertSpawnsStayOnRoad("TAMENG", 1, Tameng.class, false);
        assertInterceptionCannotPushEnemyOffRoad();
        System.out.println("PASS: flankers, widest enemy, regular spawn, and interception stay on asphalt");
    }

    private static void assertSpawnsStayOnRoad(String type, int level, Class<? extends Enemy> expectedType,
                                                boolean flanker) throws Exception {
        GameStateModel model = new GameStateModel();
        model.startNewGame("enemy-road-boundary-test", level);
        GamePresenter presenter = new GamePresenter(null, model, null);
        Field timersField = GamePresenter.class.getDeclaredField("enemySpawnTimers");
        timersField.setAccessible(true);
        @SuppressWarnings("unchecked")
        Map<String, Long> timers = (Map<String, Long>) timersField.get(presenter);
        Field randomField = GamePresenter.class.getDeclaredField("random");
        randomField.setAccessible(true);
        Random random = (Random) randomField.get(presenter);
        Method spawnEnemies = GamePresenter.class.getDeclaredMethod("spawnEnemies");
        spawnEnemies.setAccessible(true);

        boolean leftFlankerSeen = false;
        boolean rightFlankerSeen = false;
        for (int sample = 0; sample < 32; sample++) {
            model.clearEnemies();
            long now = System.currentTimeMillis();
            for (String configuredType : model.getCurrentLevelConfig().enemyTypes) {
                timers.put(configuredType, now);
            }
            timers.put(type, 0L);
            random.setSeed(sample);
            spawnEnemies.invoke(presenter);

            Enemy enemy = model.getEnemies().stream()
                .filter(expectedType::isInstance)
                .findFirst()
                .orElseThrow(() -> new AssertionError(type + " did not spawn"));
            double x = enemy.getX();
            if (x < ROAD_LEFT + ROAD_MARGIN || x + enemy.getWidth() > ROAD_RIGHT - ROAD_MARGIN) {
                throw new AssertionError(type + " sample=" + sample + " outside asphalt: x=" + x
                    + ", width=" + enemy.getWidth());
            }
            if (flanker) {
                if (x < GameStateModel.WORLD_WIDTH / 2.0) {
                    leftFlankerSeen = true;
                    if (x + enemy.getWidth() > GameStateModel.WORLD_WIDTH / 2.0 - ROAD_MARGIN) {
                        throw new AssertionError(type + " left flank crossed road center: x=" + x);
                    }
                } else {
                    rightFlankerSeen = true;
                    if (x < GameStateModel.WORLD_WIDTH / 2.0 + ROAD_MARGIN) {
                        throw new AssertionError(type + " right flank crossed road center: x=" + x);
                    }
                }
            }
        }
        if (flanker && (!leftFlankerSeen || !rightFlankerSeen)) {
            throw new AssertionError(type + " must spawn from both flanks during seeded coverage");
        }
    }

    private static void assertInterceptionCannotPushEnemyOffRoad() throws Exception {
        GameStateModel model = new GameStateModel();
        model.startNewGame("enemy-road-boundary-test", 1);
        GamePresenter presenter = new GamePresenter(null, model, null);
        Preman enemy = new Preman(ROAD_RIGHT + 24, 300);
        model.addEnemy(enemy);

        for (int frame = 0; frame < 120; frame++) {
            presenter.update(16);
            if (enemy.getX() < ROAD_LEFT + ROAD_MARGIN - 0.001
                || enemy.getX() + enemy.getWidth() > ROAD_RIGHT - ROAD_MARGIN + 0.001) {
                throw new AssertionError("interception pushed enemy off asphalt at frame " + frame
                    + ": x=" + enemy.getX() + ", width=" + enemy.getWidth());
            }
        }
    }
}
