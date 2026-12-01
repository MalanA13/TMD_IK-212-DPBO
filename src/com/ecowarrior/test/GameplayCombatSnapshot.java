package com.ecowarrior.test;

import com.ecowarrior.engine.AssetManager;
import com.ecowarrior.model.GameStateModel;
import com.ecowarrior.model.entity.*;
import com.ecowarrior.presenter.GamePresenter;
import com.ecowarrior.view.GamePlayView;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;

public class GameplayCombatSnapshot {
    public static void main(String[] args) {
        try {
            int width = 800;
            int height = 700;

            GameStateModel model = new GameStateModel();
            model.startNewGame("alan", 1);
            model.setSolidarityPoints(150);

            GamePresenter presenter = new GamePresenter(null, model);
            GamePlayView view = new GamePlayView(presenter, model);
            presenter.setView(view);
            view.setSize(width, height);
            view.doLayout();

            // Spawn pertempuran di jalan raya (Troops vs Enemies)
            BarisanKampus k1 = new BarisanKampus(240, 2000);
            BarisanMuda m1 = new BarisanMuda(320, 2020);
            Pengendara p1 = new Pengendara(400, 2040);
            SuaraTajam s1 = new SuaraTajam(280, 2100);

            Tameng t1 = new Tameng(240, 1970);
            Tongkat to1 = new Tongkat(320, 1990);
            Preman pr1 = new Preman(400, 2010);

            model.addTroop(k1);
            model.addTroop(m1);
            model.addTroop(p1);
            model.addTroop(s1);

            model.addEnemy(t1);
            model.addEnemy(to1);
            model.addEnemy(pr1);

            // Tampilkan pangkal pasukan dan staging holder di foreground.
            model.jumpCameraTo(1700);

            // Render ke BufferedImage
            BufferedImage snapshot = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g2 = snapshot.createGraphics();
            view.paint(g2);
            g2.dispose();

            File outDir = new File(System.getProperty("artifact.dir", "snapshots"));
            if (!outDir.exists()) outDir.mkdirs();
            File out = new File(outDir, "snapshot_gameplay_combat_smooth.png");
            ImageIO.write(snapshot, "png", out);
            System.out.println("Snapshot saved: " + out.getAbsolutePath());

            System.exit(0);
        } catch (Exception e) {
            e.printStackTrace();
            System.exit(1);
        }
    }
}
