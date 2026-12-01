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

public class GameplayBlockingSnapshot {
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

            // Setup barisan pasukan mahasiswa di Y = 1500 (menghadap & bergerak ke atas)
            BarisanKampus kampus = new BarisanKampus(240, 1500);
            BarisanMuda muda = new BarisanMuda(320, 1510);
            Pengendara motor = new Pengendara(400, 1520);
            SuaraTajam orasi = new SuaraTajam(280, 1580);
            TimRedam pos = new TimRedam(320, 1650);

            // Setup barisan musuh di Y = 1440 - 1460 (menghadap & bergerak ke bawah)
            Tameng tameng = new Tameng(240, 1450);
            Tongkat tongkat = new Tongkat(320, 1460);
            Preman preman = new Preman(400, 1470);

            model.addTroop(kampus);
            model.addTroop(muda);
            model.addTroop(motor);
            model.addTroop(orasi);
            model.addTroop(pos);

            model.addEnemy(tameng);
            model.addEnemy(tongkat);
            model.addEnemy(preman);

            // Simulasikan 30 tick pertempuran (sekitar 0.5 detik kontak fisik saling menahan)
            for (int i = 0; i < 30; i++) {
                presenter.update(16);
            }

            // Kunci kamera tepat di atas garis depan pertempuran
            model.jumpCameraTo(1150);

            // Render ke BufferedImage
            BufferedImage snapshot = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g2 = snapshot.createGraphics();
            view.paint(g2);
            g2.dispose();

            File outDir = new File(System.getProperty("artifact.dir", "snapshots"));
            if (!outDir.exists()) outDir.mkdirs();
            File out = new File(outDir, "snapshot_gameplay_blocking_verified.png");
            ImageIO.write(snapshot, "png", out);
            System.out.println("Snapshot successfully generated: " + out.getAbsolutePath());

            System.exit(0);
        } catch (Exception e) {
            e.printStackTrace();
            System.exit(1);
        }
    }
}
