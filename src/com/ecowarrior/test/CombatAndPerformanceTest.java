package com.ecowarrior.test;

import com.ecowarrior.audio.SoundManager;
import com.ecowarrior.engine.AssetManager;
import com.ecowarrior.model.GameStateModel;
import com.ecowarrior.model.entity.*;
import com.ecowarrior.presenter.GamePresenter;

import java.awt.image.BufferedImage;

public class CombatAndPerformanceTest {
    public static void main(String[] args) {
        System.out.println("==================================================");
        System.out.println("  ECO WARRIOR: COMBAT & PERFORMANCE BENCHMARK     ");
        System.out.println("==================================================");

        try {
            SoundManager.getInstance().setMuted(true);
        } catch (Exception ignored) {}

        int passed = 0;
        int total = 4;

        // Test 1: Damage & Attack Cooldown System
        System.out.println("\n[TEST 1] Verifikasi Sistem Damage & Attack Cooldown...");
        BarisanKampus kampus = new BarisanKampus(200, 500);
        Tameng tameng = new Tameng(200, 500); // Bertabrakan langsung di posisi sama

        long t0 = System.currentTimeMillis();
        int initialKampusHp = kampus.getHealth();
        int initialTamengHp = tameng.getHealth();

        System.out.println("  Initial Barisan Kampus HP: " + initialKampusHp + " (Cost: " + kampus.getCost() + ", Atk: " + kampus.getAttackDamage() + ")");
        System.out.println("  Initial Tameng Musuh HP: " + initialTamengHp + " (Atk: " + tameng.getAttackDamage() + ")");

        // Simulasikan benturan pada t0 (pertama kali ketemu)
        boolean hit1_kampus = kampus.canAttack(t0);
        boolean hit1_tameng = tameng.canAttack(t0);

        if (hit1_kampus) {
            tameng.takeDamage(kampus.getAttackDamage());
            kampus.recordAttack(t0);
        }
        if (hit1_tameng) {
            kampus.takeDamage(tameng.getAttackDamage());
            tameng.recordAttack(t0);
        }

        System.out.println("  After 1st Hit -> Kampus HP: " + kampus.getHealth() + ", Tameng HP: " + tameng.getHealth());

        // Simulasikan benturan di frame berikutnya (+16 ms, masih dalam cooldown)
        long t1 = t0 + 16;
        boolean hit2_kampus = kampus.canAttack(t1);
        boolean hit2_tameng = tameng.canAttack(t1);

        if (hit2_kampus || hit2_tameng) {
            System.err.println("  FAILED: Serangan terjadi sebelum cooldown habis!");
        } else {
            System.out.println("  PASSED: Cooldown aktif! Frame kedua (+16ms) tidak menyerang secara instan.");
        }

        // Simulasikan benturan setelah cooldown lewat (+900 ms)
        long t2 = t0 + 950;
        boolean hit3_kampus = kampus.canAttack(t2);
        boolean hit3_tameng = tameng.canAttack(t2);

        if (hit3_kampus && hit3_tameng) {
            tameng.takeDamage(kampus.getAttackDamage());
            kampus.recordAttack(t2);
            kampus.takeDamage(tameng.getAttackDamage());
            tameng.recordAttack(t2);
            System.out.println("  After 2nd Hit (+950ms) -> Kampus HP: " + kampus.getHealth() + ", Tameng HP: " + tameng.getHealth());
            System.out.println("  PASSED: Ritme combat adil, proporsional, dan teratur!");
            passed++;
        } else {
            System.err.println("  FAILED: Unit gagal menyerang setelah cooldown lewat!");
        }

        // Test 2: Perbandingan Persona & Cost Point
        System.out.println("\n[TEST 2] Verifikasi Rasio Persona & Nilai Cost Point...");
        BarisanMuda muda = new BarisanMuda(100, 100);
        Pengendara motor = new Pengendara(100, 100);
        SuaraTajam suara = new SuaraTajam(100, 100);

        System.out.println("  1. Barisan Muda  (Cost " + muda.getCost() + "✊) -> HP: " + muda.getMaxHealth() + ", DMG: " + muda.getAttackDamage() + ", Push: " + muda.getPushPower());
        System.out.println("  2. Pengendara    (Cost " + motor.getCost() + "✊) -> HP: " + motor.getMaxHealth() + ", DMG: " + motor.getAttackDamage() + ", Push: " + motor.getPushPower());
        System.out.println("  3. Barisan Kampus(Cost " + kampus.getCost() + "✊) -> HP: " + kampus.getMaxHealth() + ", DMG: " + kampus.getAttackDamage() + ", Armor: " + kampus.getArmor() + ", Push: " + kampus.getPushPower());
        System.out.println("  4. Suara Tajam   (Cost " + suara.getCost() + "✊) -> HP: " + suara.getMaxHealth() + ", DMG: " + suara.getAttackDamage() + ", BuffRadius: " + suara.getBuffRadius());

        boolean statsValid = (muda.getMaxHealth() >= 15) &&
                             (kampus.getMaxHealth() > muda.getMaxHealth() * 2) &&
                             (kampus.getAttackDamage() > muda.getAttackDamage()) &&
                             (motor.getPushPower() > muda.getPushPower());

        if (statsValid) {
            System.out.println("  PASSED: Semua unit terkalibrasi proporsional sesuai perannya!");
            passed++;
        } else {
            System.err.println("  FAILED: Stats unit tidak konsisten dengan cost!");
        }

        // Test 3: Pre-Scaled Image Caching di AssetManager
        System.out.println("\n[TEST 3] Verifikasi Pre-Scaled Bitmap Caching...");
        AssetManager am = AssetManager.getInstance();
        BufferedImage s1 = am.getScaledImage("baliho_reformasi", 40, 50);
        BufferedImage s2 = am.getScaledImage("baliho_reformasi", 40, 50);

        if (s1 != null && s1 == s2) {
            System.out.println("  PASSED: getScaledImage mengembalikan referensi objek yang sama persis (Zero Runtime Scaling Overhead)!");
            passed++;
        } else {
            System.err.println("  FAILED: Caching pre-scaled image tidak bekerja!");
        }

        // Test 4: Benchmark Loop Performa Ekstrem (Update Simulation)
        System.out.println("\n[TEST 4] Benchmark 100 Ticks Game Update Simulation...");
        GameStateModel model = new GameStateModel();
        model.startNewGame("alan", 1);
        GamePresenter presenter = new GamePresenter(null, model);
        presenter.initSpawnTimers();

        // Tambahkan 20 pasukan dan 20 musuh di tengah peta (Y=1200 - 1400)
        for (int i = 0; i < 20; i++) {
            model.addTroop(new BarisanKampus(200 + (i % 5) * 60, 1300 + i * 5));
            model.addEnemy(new Tameng(200 + (i % 5) * 60, 1280 + i * 5));
        }

        long startBench = System.nanoTime();
        int ticks = 100;
        for (int i = 0; i < ticks; i++) {
            if (!model.isRunning()) break;
            presenter.update(16);
        }
        long durationNs = System.nanoTime() - startBench;
        double durationMs = durationNs / 1_000_000.0;
        double avgMsPerFrame = durationMs / ticks;

        System.out.printf("  Total durasi %d update: %.2f ms (Rata-rata: %.3f ms/update)%n", ticks, durationMs, avgMsPerFrame);

        // Ambang batas 60 FPS: update logic harus selesai jauh di bawah 16.6 ms (target < 2 ms)
        if (avgMsPerFrame < 2.0) {
            System.out.println("  PASSED: Game berjalan super kencang! Logic update hanya memakan ~" + String.format("%.3f", avgMsPerFrame) + " ms per frame (Buffer overhead tersisa 90%+ untuk render 60 FPS mulus)!");
            passed++;
        } else {
            System.err.println("  FAILED: Update logic terlalu lambat!");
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
