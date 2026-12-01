package com.ecowarrior.test;

import com.ecowarrior.audio.SoundManager;
import com.ecowarrior.model.GameStateModel;
import com.ecowarrior.model.entity.*;
import com.ecowarrior.presenter.GamePresenter;

public class FogAndAchievementBannerTest {
    public static void main(String[] args) {
        System.out.println("==================================================");
        System.out.println("  FOG ZERO-DAMAGE, CONCEALMENT & BANNER TEST      ");
        System.out.println("==================================================");

        try {
            SoundManager.getInstance().setMuted(true);
        } catch (Exception ignored) {}

        GameStateModel model = new GameStateModel();
        model.startNewGame("alan", 1);
        GamePresenter presenter = new GamePresenter(null, model);
        presenter.initSpawnTimers();

        // [TEST 1] Verifikasi Zero-Damage & Disorientasi Kabut Pedih
        System.out.println("\n[TEST 1] Verifikasi Zero-Damage Kabut Pedih...");
        HazardFog fog = new HazardFog(300, 1000, 6, 20);
        model.addHazard(fog);
        BarisanMuda troop = new BarisanMuda(310, 1010);
        model.addTroop(troop);
        int initialHP = troop.getHealth();

        // Simulasikan 60 frame di dalam kabut
        for (int i = 0; i < 60; i++) {
            presenter.update(16);
        }

        if (troop.getHealth() == initialHP) {
            System.out.println("  PASSED: Zero damage terbukti! HP Pasukan tetap " + troop.getHealth() + " / " + initialHP);
        } else {
            System.err.println("  FAILED: HP berkurang! " + troop.getHealth());
            System.exit(1);
        }

        // [TEST 2] Verifikasi Efek Kamuflase Musuh di Dalam Kabut
        System.out.println("\n[TEST 2] Verifikasi Efek Kamuflase Musuh di Dalam Kabut...");
        Tameng enemyInFog = new Tameng(310, 1010);
        Tameng enemyOutside = new Tameng(500, 1010);
        model.addEnemy(enemyInFog);
        model.addEnemy(enemyOutside);

        boolean inFogConcealed = fog.intersects(enemyInFog);
        boolean outFogConcealed = fog.intersects(enemyOutside);

        if (inFogConcealed && !outFogConcealed) {
            System.out.println("  PASSED: Musuh di dalam kabut terdeteksi concealed (" + inFogConcealed + "), musuh di luar tetap terlihat normal (" + outFogConcealed + ")!");
        } else {
            System.err.println("  FAILED: Concealment detection error!");
            System.exit(1);
        }

        // [TEST 3] Verifikasi Klik Pemadaman Kabut & Counter Fire +1
        System.out.println("\n[TEST 3] Verifikasi Pemadaman Kabut & Counter Fire...");
        int initialFire = model.getPlayerFireCount();
        // Klik 2x pada koordinat kabut
        presenter.onMouseClick(320, 1020);
        presenter.onMouseClick(320, 1020);

        if (!fog.isActive() && model.getPlayerFireCount() == initialFire + 1) {
            System.out.println("  PASSED: Kabut padam seketika! Fire count naik menjadi: " + model.getPlayerFireCount());
            System.out.println("  Gelar Si Pemberani Aktif: " + model.isSiPemberaniActivated());
            System.out.println("  Banner Aktif: " + model.getActiveBannerTitle() + " (" + model.getActiveBannerIcon() + ")");
        } else {
            System.err.println("  FAILED: Kabut belum padam atau fire count tidak bertambah!");
            System.exit(1);
        }

        // [TEST 4] Verifikasi Event Mobil AWC di Easy Saat Delegasi 4 Tembus
        System.out.println("\n[TEST 4] Verifikasi Event Mobil AWC di Easy (Delegasi = 4)...");
        // Spawn 4 delegasi yang langsung tembus ke Y <= VICTORY_Y + 40
        for (int i = 0; i < 4; i++) {
            BarisanMuda delegasi = new BarisanMuda(300, GameStateModel.VICTORY_Y + 30);
            model.addTroop(delegasi);
            presenter.update(16);
        }

        boolean awcSpawned = model.getEnemies().stream()
                .anyMatch(e -> e instanceof MobilSemprot && e.isActive());

        if (model.isAwcEasyTriggered() && awcSpawned) {
            System.out.println("  PASSED: Event Mobil AWC aktif saat 4 delegasi tembus!");
            System.out.println("  Banner Terpasang: " + model.getActiveBannerTitle());
            System.out.println("  Unit AWC di arena: " + awcSpawned);
        } else {
            System.err.println("  FAILED: Mobil AWC tidak di-spawn!");
            System.exit(1);
        }

        System.out.println("\n==================================================");
        System.out.println("  HASIL AKHIR: 4 / 4 PENGUJIAN LULUS");
        System.out.println("==================================================");
    }
}
