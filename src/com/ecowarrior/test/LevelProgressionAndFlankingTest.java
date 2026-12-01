package com.ecowarrior.test;

import com.ecowarrior.audio.SoundManager;
import com.ecowarrior.model.GameStateModel;
import com.ecowarrior.model.database.AchievementDao;
import com.ecowarrior.model.entity.*;
import com.ecowarrior.presenter.GamePresenter;

import java.util.prefs.Preferences;

public class LevelProgressionAndFlankingTest {
    public static void main(String[] args) {
        System.out.println("==================================================");
        System.out.println("  LEVEL UNLOCK, AWC EVENT & FLANKING TEST         ");
        System.out.println("==================================================");

        try {
            SoundManager.getInstance().setMuted(true);
        } catch (Exception ignored) {}

        // [TEST 1] Verifikasi Unlock Level Bersifat Per-User Langsung di Tabel tachievement
        System.out.println("\n[TEST 1] Verifikasi Unlock Level Bersifat Per-User di tachievement...");
        AchievementDao dao = new AchievementDao();

        // Pastikan pejuang 'tes' memiliki index level 1 (selesai Easy)
        dao.saveUserHighestLevel("tes", 1);
        // Pastikan pejuang 'alan' memiliki index level 0 (belum selesai Easy)
        dao.saveUserHighestLevel("alan", 0);

        int tesLevel = dao.getUserHighestLevel("tes");
        int alanLevel = dao.getUserHighestLevel("alan");

        System.out.println("  Pejuang 'tes' Level di DB: " + tesLevel + " (Level 2 Normal Terbuka)");
        System.out.println("  Pejuang 'alan' Level di DB: " + alanLevel + " (Level 2 Normal Terkunci)");

        if (tesLevel >= 1 && alanLevel == 0) {
            System.out.println("  PASSED: Index level di DB terverifikasi! Pejuang 'tes' membuka Normal, sedangkan 'alan' terkunci!");
        } else {
            System.err.println("  FAILED: User isolation level unlock gagal! tes=" + tesLevel + ", alan=" + alanLevel);
            System.exit(1);
        }

        // [TEST 2] Verifikasi Event Mobil AWC di Easy saat Delegasi >= 2
        System.out.println("\n[TEST 2] Verifikasi Event Mobil AWC di Easy...");
        GameStateModel model2 = new GameStateModel();
        model2.startNewGame("alan", 1);
        GamePresenter presenter2 = new GamePresenter(null, model2);
        presenter2.initSpawnTimers();

        // Spawn 2 delegasi yang langsung menembus garis
        for (int i = 0; i < 2; i++) {
            BarisanMuda delegasi = new BarisanMuda(320, GameStateModel.VICTORY_Y + 20);
            model2.addTroop(delegasi);
            presenter2.update(16);
        }

        boolean awcPresent = model2.getEnemies().stream()
                .anyMatch(e -> e instanceof MobilSemprot && e.isActive());

        if (model2.isAwcEasyTriggered() && awcPresent) {
            System.out.println("  PASSED: Mobil AWC aktif dan spawn di arena! (breached: " + model2.getTroopsBreachedCount() + ")");
            System.out.println("  Banner Terpasang: " + model2.getActiveBannerTitle());
        } else {
            System.err.println("  FAILED: Mobil AWC tidak muncul saat delegasi = 2!");
            System.exit(1);
        }

        // [TEST 3] Verifikasi Musuh Menghadang dari Luar Jalur / Trotoar
        System.out.println("\n[TEST 3] Verifikasi Manuver Musuh Menghadang dari Luar Jalur...");
        GameStateModel model3 = new GameStateModel();
        model3.startNewGame("alan", 1);
        GamePresenter presenter3 = new GamePresenter(null, model3);
        presenter3.initSpawnTimers();

        // Preman di trotoar kiri (X = 150, Y = 1000)
        Preman premanTrotoar = new Preman(150, 1000);
        model3.addEnemy(premanTrotoar);

        // Mahasiswa berjalan di aspal tengah (X = 350, Y = 1200)
        BarisanKampus mahasiswaAspal = new BarisanKampus(350, 1200);
        model3.addTroop(mahasiswaAspal);

        double initialX = premanTrotoar.getX();

        // Simulasikan 30 frame
        for (int frame = 0; frame < 30; frame++) {
            presenter3.update(16);
        }

        double finalX = premanTrotoar.getX();
        System.out.println("  Preman X Awal (Trotoar): " + initialX + " -> X Akhir: " + finalX);

        if (finalX > initialX + 5.0) {
            System.out.println("  PASSED: Preman bergerak menyergap dari trotoar masuk ke tengah jalur untuk menghadang mahasiswa! (Geser +" + (finalX - initialX) + " px)");
        } else {
            System.err.println("  FAILED: Preman tidak bermanuver menghadang dari trotoar!");
            System.exit(1);
        }

        System.out.println("\n==================================================");
        System.out.println("  HASIL AKHIR: 3 / 3 PENGUJIAN LULUS");
        System.out.println("==================================================");
        System.exit(0);
    }
}
