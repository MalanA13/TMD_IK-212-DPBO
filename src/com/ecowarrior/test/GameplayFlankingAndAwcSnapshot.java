package com.ecowarrior.test;

import com.ecowarrior.audio.SoundManager;
import com.ecowarrior.model.GameStateModel;
import com.ecowarrior.model.entity.*;
import com.ecowarrior.presenter.GamePresenter;
import com.ecowarrior.view.GamePlayView;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;

public class GameplayFlankingAndAwcSnapshot {
    public static void main(String[] args) {
        try {
            SoundManager.getInstance().setMuted(true);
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

            // 1. Preman menyergap dari trotoar kiri (X = 160) menuju tengah jalan
            Preman premanFlanker = new Preman(160, 1420);
            model.addEnemy(premanFlanker);

            // 2. Barisan Kampus & Muda di jalan aspal (X = 330 & 420)
            BarisanKampus kampus = new BarisanKampus(330, 1500);
            BarisanMuda muda = new BarisanMuda(420, 1500);
            model.addTroop(kampus);
            model.addTroop(muda);

            // 3. Aparat Tameng di aspal
            Tameng tameng = new Tameng(330, 1440);
            model.addEnemy(tameng);

            // 4. Mobil AWC melaju di depan (Y = 1260)
            MobilSemprot awc = new MobilSemprot(350, 1260);
            model.addEnemy(awc);

            // 5. Trigger Banner AWC Darurat
            model.triggerAchievementBanner(
                "🚨 DARURAT: APARAT MENGERAHKAN WATER CANNON!",
                "Mobil semprot air turun menghadang di depan Gedung Sidang!",
                "🌊"
            );

            // Simulasikan 15 tick agar manuver menyergap dari trotoar terlihat nyata
            for (int i = 0; i < 15; i++) {
                presenter.update(16);
            }

            // Kunci kamera
            model.jumpCameraTo(1150);

            // Render ke BufferedImage
            BufferedImage snapshot = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g2 = snapshot.createGraphics();
            view.paint(g2);
            g2.dispose();

            File outDir = new File(System.getProperty("artifact.dir", "snapshots"));
            if (!outDir.exists()) outDir.mkdirs();
            File out = new File(outDir, "snapshot_flanking_awc_verified.png");
            ImageIO.write(snapshot, "png", out);
            System.out.println("Snapshot successfully saved: " + out.getAbsolutePath());

            System.exit(0);
        } catch (Exception e) {
            e.printStackTrace();
            System.exit(1);
        }
    }
}
