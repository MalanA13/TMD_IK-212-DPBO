package com.ecowarrior.test;

import com.ecowarrior.engine.Camera;
import com.ecowarrior.engine.ScreenPoint;
import com.ecowarrior.view.render.RenderConfig;

import java.util.Locale;

/** Checks the approved perspective equations and camera follow behavior. */
public final class CameraProjectionTest {
    public static void main(String[] args) {
        checkRenderConfig();
        checkProjectionRoundTripAndDepthRows();
        checkFollowIsTimeBasedAndManualModeWins();
        checkNoFrontlineReturnsCameraToMusterEnd();
        System.out.println("PASS: camera projection, inverse, depth range, follow smoothing, manual mode");
    }

    private static void checkRenderConfig() {
        if (RenderConfig.VIEW_W != 800 || RenderConfig.VIEW_H != 700
            || RenderConfig.HORIZON_Y != 210 || RenderConfig.FOCAL != 700
            || RenderConfig.GROUND_PX != 390 || RenderConfig.Z_FAR != 1800
            || RenderConfig.Z_NEAR != -120 || RenderConfig.LEAD != 350
            || RenderConfig.CAM_Y_MAX != 2480 || RenderConfig.CAM_Y_MIN != 300) {
            throw new AssertionError("RenderConfig must match the approved tunable values");
        }
    }

    private static void checkProjectionRoundTripAndDepthRows() {
        Camera camera = new Camera();
        camera.setManualY(2000);
        int[] depths = {0, 350, 1000, 1800};
        for (int z : depths) {
            double worldY = camera.getCamY() - z;
            ScreenPoint screen = camera.project(400, worldY);
            double[] world = camera.unproject(screen.getX(), screen.getY());
            if (Math.abs(world[0] - 400) > 1e-9 || Math.abs(world[1] - worldY) > 1e-9) {
                throw new AssertionError("project/unproject round-trip failed at z=" + z
                    + ": restored=" + world[0] + "," + world[1]);
            }
            if (screen.isWithinDepthRange() != (z >= RenderConfig.Z_NEAR && z <= RenderConfig.Z_FAR)) {
                throw new AssertionError("depth culling range wrong at z=" + z);
            }
            System.out.printf(Locale.ROOT, "z=%d scale=%.4f screenY=%.2f%n",
                z, screen.getScale(), screen.getY());
        }
        for (double x : new double[]{200, 320, 400, 600}) {
            for (double z : new double[]{-80, 0, 125, 350, 999, 1800}) {
                double worldY = camera.getCamY() - z;
                ScreenPoint screen = camera.project(x, worldY);
                double[] world = camera.unproject(screen.getX(), screen.getY());
                if (Math.abs(world[0] - x) > 1e-9 || Math.abs(world[1] - worldY) > 1e-9) {
                    throw new AssertionError("round-trip failed at x=" + x + ", z=" + z);
                }
            }
        }
    }

    private static void checkFollowIsTimeBasedAndManualModeWins() {
        Camera quarterSteps = new Camera();
        Camera halfSteps = new Camera();
        for (int i = 0; i < 4; i++) quarterSteps.follow(1500, true, 0.25);
        for (int i = 0; i < 8; i++) halfSteps.follow(1500, true, 0.125);
        if (Math.abs(quarterSteps.getCamY() - halfSteps.getCamY()) > 1e-9) {
            throw new AssertionError("follow smoothing must be independent of update frequency");
        }
        double expected = RenderConfig.CAM_Y_MAX
            + (1500 + RenderConfig.LEAD - RenderConfig.CAM_Y_MAX) * (1 - Math.exp(-4));
        if (Math.abs(quarterSteps.getCamY() - expected) > 1e-9) {
            throw new AssertionError("follow must use exponential smoothing and LEAD offset");
        }

        quarterSteps.setManualY(900);
        quarterSteps.follow(400, true, 1.0);
        if (!quarterSteps.isManual() || quarterSteps.getCamY() != 900) {
            throw new AssertionError("manual camera must ignore follow updates");
        }
    }

    private static void checkNoFrontlineReturnsCameraToMusterEnd() {
        Camera camera = new Camera();
        camera.setManualY(900);
        camera.resumeFollowing();
        camera.follow(0, false, 0.016);
        if (camera.isManual() || camera.getCamY() != RenderConfig.CAM_Y_MAX) {
            throw new AssertionError("no frontline must place follow camera at CAM_Y_MAX");
        }
    }
}
