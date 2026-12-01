package com.ecowarrior.test;

import com.ecowarrior.view.render.RoadRenderer;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/** Visual invariants, motion direction and sustained headless road throughput. */
public final class RoadRendererTest {
    public static void main(String[] args) {
        RoadRenderer renderer = new RoadRenderer();
        double far = renderer.screenHalfWidthAtRow(330);
        double near = renderer.screenHalfWidthAtRow(600);
        if (!(far > 0 && far < near)) {
            throw new AssertionError("road must widen toward viewer: far=" + far + ", near=" + near);
        }
        double worldY = 800.0;
        double before = renderer.screenYForWorld(worldY, 1800.0);
        double after = renderer.screenYForWorld(worldY, 1500.0);
        if (!(after > before)) {
            throw new AssertionError("fixed world road marker must move toward bottom as camera advances");
        }

        BufferedImage frame = new BufferedImage(800, 700, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = frame.createGraphics();
        renderer.render(graphics, 1500.0, 800, 700);
        int centerRoad = frame.getRGB(350, 400);
        if (centerRoad == 0) throw new AssertionError("road interior remained unpainted");
        int farRoad = frame.getRGB(400, 360);
        if (farRoad == 0) throw new AssertionError("far scanline did not paint road interior");

        for (int i = 0; i < 120; i++) renderer.render(graphics, 1500.0 - i, 800, 700);
        long start = System.nanoTime();
        int frames = 600;
        for (int i = 0; i < frames; i++) renderer.render(graphics, 1500.0 - i, 800, 700);
        long elapsed = System.nanoTime() - start;
        graphics.dispose();
        double fps = frames * 1_000_000_000.0 / elapsed;
        if (fps < 55.0) throw new AssertionError("road renderer throughput below 55 FPS: " + fps);
        System.out.printf("PASS: far half-width %.1fpx, near %.1fpx, marker %.1f→%.1f, throughput %.1f FPS%n",
            far, near, before, after, fps);
    }
}
