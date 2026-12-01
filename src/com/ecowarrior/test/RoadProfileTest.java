package com.ecowarrior.test;

import com.ecowarrior.engine.CollisionEngine;
import com.ecowarrior.model.GameStateModel;
import com.ecowarrior.model.entity.Tameng;

import java.lang.reflect.Method;

/** Contract tests for the model-owned road boundary and collision clamp. */
public final class RoadProfileTest {
    public static void main(String[] args) throws Exception {
        Class<?> profile = Class.forName("com.ecowarrior.model.RoadProfile");
        double halfWidth = (double) profile.getMethod("halfWidthAt", double.class).invoke(null, 1200.0);
        double left = (double) profile.getMethod("leftEdgeAt", double.class).invoke(null, 1200.0);
        double right = (double) profile.getMethod("rightEdgeAt", double.class).invoke(null, 1200.0);
        if (halfWidth != 200.0 || left != 200.0 || right != 600.0) {
            throw new AssertionError("road profile must be centered at 400 with 400-unit width");
        }
        Method contains = profile.getMethod("contains", double.class, double.class);
        if (!(boolean) contains.invoke(null, 200.0, 0.0)
            || !(boolean) contains.invoke(null, 600.0, 2400.0)
            || (boolean) contains.invoke(null, 199.99, 1200.0)
            || (boolean) contains.invoke(null, 600.01, 1200.0)
            || (boolean) contains.invoke(null, 400.0, -1.0)
            || (boolean) contains.invoke(null, 400.0, 2401.0)) {
            throw new AssertionError("road profile must include edges and reject outside world/road");
        }

        CollisionEngine collision = new CollisionEngine(new GameStateModel());
        Method clampToRoad = CollisionEngine.class.getMethod("clampToRoad",
            com.ecowarrior.model.entity.Entity.class, double.class);
        Tameng enemy = new Tameng(180, 300);
        enemy.setVelocity(-50, 0);
        clampToRoad.invoke(collision, enemy, 8.0);
        if (enemy.getX() != 208.0 || enemy.getVelocityX() != 0.0) {
            throw new AssertionError("left road clamp must preserve 8-unit margin and stop outward velocity");
        }
        enemy.setX(700);
        enemy.setVelocity(50, 0);
        clampToRoad.invoke(collision, enemy, 8.0);
        if (enemy.getX() != 592.0 - enemy.getWidth() || enemy.getVelocityX() != 0.0) {
            throw new AssertionError("right road clamp must fit full entity and stop outward velocity");
        }
        System.out.println("PASS: model road bounds and collision clamp");
    }
}
