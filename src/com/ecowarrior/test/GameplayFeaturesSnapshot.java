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

public class GameplayFeaturesSnapshot {
    public static void main(String[] args) {
        try {
            SoundManager.getInstance().setMuted(true);
            int width = 800;
            int height = 700;

            GameStateModel model = new GameStateModel();
            model.startNewGame("alan", 1);
            model.setSolidarityPoints(180);

            GamePresenter presenter = new GamePresenter(null, model);
            GamePlayView view = new GamePlayView(presenter, model);
            presenter.setView(view);
            view.setSize(width, height);
            view.doLayout();

            // 1. Pasang Kabut Pedih di Y = 1380 dengan sprite animasi asap
            HazardFog fog = new HazardFog(280, 1380, 6, 20);
            fog.setAnimFrames(com.ecowarrior.engine.AssetManager.getInstance().getAnimationFrames("kabut_pedih", 3));
            model.addHazard(fog);

            // 2. Pasang musuh di dalam kabut (akan terkamuflase dengan 💨❓)
            Tameng enemyInFog = new Tameng(320, 1390);
            model.addEnemy(enemyInFog);

            // 3. Pasang musuh di luar kabut (terlihat normal dengan sprite ChatGPT)
            Preman enemyOutside = new Preman(440, 1420);
            model.addEnemy(enemyOutside);

            // 4. Pasang Barisan Mahasiswa
            BarisanKampus kampus = new BarisanKampus(330, 1490);
            BarisanMuda muda = new BarisanMuda(440, 1490);
            model.addTroop(kampus);
            model.addTroop(muda);

            // 5. Trigger Pop-up Banner Gelar "Si Pemberani"
            model.triggerAchievementBanner(
                "🏆 GELAR DIRAIH: SI PEMBERANI!",
                "Seluruh barisan kebal perlambatan gas & bergerak lebih cepat!",
                "⭐"
            );

            // 6. Pasang Mobil AWC di area atas
            MobilSemprot awc = new MobilSemprot(360, 1150);
            model.addEnemy(awc);

            // Set kamera fokus di area pertempuran
            model.jumpCameraTo(1100);

            // Render ke BufferedImage
            BufferedImage snapshot = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g2 = snapshot.createGraphics();
            view.paint(g2);
            g2.dispose();

            File outDir = new File(System.getProperty("artifact.dir", "snapshots"));
            if (!outDir.exists()) outDir.mkdirs();
            File out = new File(outDir, "snapshot_features_verified.png");
            ImageIO.write(snapshot, "png", out);
            System.out.println("Snapshot successfully saved: " + out.getAbsolutePath());

            System.exit(0);
        } catch (Exception e) {
            e.printStackTrace();
            System.exit(1);
        }
    }
}
