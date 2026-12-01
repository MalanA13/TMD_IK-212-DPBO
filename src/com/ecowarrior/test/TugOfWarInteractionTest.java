package com.ecowarrior.test;

import com.ecowarrior.audio.SoundManager;
import com.ecowarrior.model.GameStateModel;
import com.ecowarrior.model.entity.*;
import com.ecowarrior.presenter.GamePresenter;

public class TugOfWarInteractionTest {
    public static void main(String[] args) {
        System.out.println("==================================================");
        System.out.println("  TUG-OF-WAR & BLOCKING INTERACTION TEST         ");
        System.out.println("==================================================");

        try {
            SoundManager.getInstance().setMuted(true);
        } catch (Exception ignored) {}

        int passed = 0;
        int total = 3;

        // TEST 1: Pasukan tertahan dan TIDAK BISA LEWAT musuh saat bertabrakan
        System.out.println("\n[TEST 1] Verifikasi Pasukan Tertahan & Anti-Tembus...");
        GameStateModel model = new GameStateModel();
        model.startNewGame("alan", 1);
        GamePresenter presenter = new GamePresenter(null, model);
        presenter.initSpawnTimers();

        // Spawn musuh Tameng di Y = 1000, Pasukan Barisan Kampus di Y = 1050 (berjalan ke atas)
        Tameng enemyTameng = new Tameng(200, 1000);
        BarisanKampus troopKampus = new BarisanKampus(200, 1050);

        model.addEnemy(enemyTameng);
        model.addTroop(troopKampus);

        System.out.println("  Initial Y - Musuh Tameng: " + enemyTameng.getY() + " (Tinggi: " + enemyTameng.getHeight() + ")");
        System.out.println("  Initial Y - Barisan Kampus: " + troopKampus.getY());

        // Jalankan simulasi selama 60 tick (~1 detik)
        boolean passedThrough = false;
        double minAllowedTroopY = enemyTameng.getY() + enemyTameng.getHeight() - 10.0;

        for (int frame = 0; frame < 60; frame++) {
            presenter.update(16);
            if (troopKampus.getY() < enemyTameng.getY()) {
                passedThrough = true;
                break;
            }
        }

        System.out.println("  Final Y setelah 60 tick:");
        System.out.println("    Musuh Tameng Y: " + enemyTameng.getY() + " (HP: " + enemyTameng.getHealth() + ")");
        System.out.println("    Barisan Kampus Y: " + troopKampus.getY() + " (HP: " + troopKampus.getHealth() + ")");
        System.out.println("    Batas Kontak Minimal: " + minAllowedTroopY);

        if (!passedThrough && troopKampus.getY() >= enemyTameng.getY()) {
            System.out.println("  PASSED: Pasukan TERTAHAN SECARA FISIK! Tidak lewat atau menembus musuh!");
            passed++;
        } else {
            System.err.println("  FAILED: Pasukan masih menembus dan lewat musuh!");
        }

        // TEST 2: Adu Dorong (Tug-of-War Push Power)
        // Barisan Kampus (Push 60) vs Preman (Push 25): Barisan Kampus HARUS mendorong Preman mundur ke atas!
        System.out.println("\n[TEST 2] Verifikasi Adu Dorong Berdasarkan Push Power...");
        GameStateModel model2 = new GameStateModel();
        model2.startNewGame("alan", 1);
        GamePresenter presenter2 = new GamePresenter(null, model2);
        presenter2.initSpawnTimers();

        Preman weakEnemy = new Preman(300, 1000); // Push 25, HP 100 untuk tes dorong
        weakEnemy.setMaxHealth(100);
        weakEnemy.setHealth(100);

        BarisanKampus strongTroop = new BarisanKampus(300, 1050); // Push 60
        strongTroop.setMaxHealth(100);
        strongTroop.setHealth(100);

        model2.addEnemy(weakEnemy);
        model2.addTroop(strongTroop);

        double initialEnemyY = weakEnemy.getY();
        for (int frame = 0; frame < 40; frame++) {
            presenter2.update(16);
        }

        System.out.println("  Preman Y Awal: " + initialEnemyY + " -> Y Akhir: " + weakEnemy.getY());
        if (weakEnemy.getY() < initialEnemyY) {
            System.out.println("  PASSED: Preman terdorong mundur ke atas sebesar " + String.format("%.2f", initialEnemyY - weakEnemy.getY()) + " px!");
            passed++;
        } else {
            System.err.println("  FAILED: Dorongan mundur tidak terjadi!");
        }

        // TEST 3: Pelepasan Gerak Setelah Musuh Ditumpas
        System.out.println("\n[TEST 3] Verifikasi Pasukan Kembali Maju Setelah Lawan Tumbang...");
        // Bunuh preman
        weakEnemy.takeDamage(100);
        presenter2.update(16); // Cleanup dead & update

        double troopYBeforeMarch = strongTroop.getY();
        for (int frame = 0; frame < 20; frame++) {
            presenter2.update(16);
        }

        System.out.println("  Troop Y setelah lawan mati: " + troopYBeforeMarch + " -> Y maju: " + strongTroop.getY());
        if (strongTroop.getY() < troopYBeforeMarch) {
            System.out.println("  PASSED: Kuncian lepas! Pasukan kembali bergerak maju ke atas menyusuri jalan!");
            passed++;
        } else {
            System.err.println("  FAILED: Pasukan tetap beku meski musuh sudah mati!");
        }

        System.out.println("\n==================================================");
        System.out.println("  HASIL AKHIR: " + passed + " / " + total + " PENGUJIAN LULUS");
        System.out.println("==================================================");

        if (passed == total) {
            System.exit(0);
        } else {
            System.exit(1);
        }
    }
}
