package com.ecowarrior.test;

import com.ecowarrior.audio.SoundManager;
import com.ecowarrior.model.GameStateModel;
import com.ecowarrior.model.database.AchievementDao;
import com.ecowarrior.view.MainMenuView;

import javax.swing.JButton;
import java.lang.reflect.Field;

public class MenuUserLevelSwitchTest {
    public static void main(String[] args) {
        System.out.println("==================================================");
        System.out.println("  MENU VIEW LEVEL BUTTON SWITCH TEST              ");
        System.out.println("==================================================");

        try {
            SoundManager.getInstance().setMuted(true);
        } catch (Exception ignored) {}

        AchievementDao dao = new AchievementDao();
        GameStateModel model = new GameStateModel();
        MainMenuView menu = new MainMenuView(null, model, dao);

        try {
            Field levelButtonsField = MainMenuView.class.getDeclaredField("levelButtons");
            levelButtonsField.setAccessible(true);
            JButton[] buttons = (JButton[]) levelButtonsField.get(menu);

            // 1. Uji Akun 'tes' (sudah menyelesaikan level Easy: level = 1)
            System.out.println("\n[UJI 1] Load Akun 'tes'...");
            menu.loadUserProgress("tes");
            boolean tesLvl1Unlocked = !buttons[0].getText().contains("TERKUNCI");
            boolean tesLvl2Unlocked = !buttons[1].getText().contains("TERKUNCI");
            boolean tesLvl3Unlocked = !buttons[2].getText().contains("TERKUNCI");

            System.out.println("  Level 1 (Easy): " + buttons[0].getText() + " -> Unlocked: " + tesLvl1Unlocked);
            System.out.println("  Level 2 (Normal): " + buttons[1].getText() + " -> Unlocked: " + tesLvl2Unlocked);
            System.out.println("  Level 3 (Hard): " + buttons[2].getText() + " -> Unlocked: " + tesLvl3Unlocked);

            if (tesLvl1Unlocked && tesLvl2Unlocked && !tesLvl3Unlocked) {
                System.out.println("  PASSED: Akun 'tes' membuka Level 1 & Level 2 (Normal), Level 3 terkunci!");
            } else {
                System.err.println("  FAILED: Tombol Level untuk 'tes' tidak sesuai!");
                System.exit(1);
            }

            // 2. Uji Akun 'alan' (belum menyelesaikan level Easy: level = 0)
            System.out.println("\n[UJI 2] Switch ke Akun 'alan'...");
            menu.loadUserProgress("alan");
            boolean alanLvl1Unlocked = !buttons[0].getText().contains("TERKUNCI");
            boolean alanLvl2Unlocked = !buttons[1].getText().contains("TERKUNCI");
            boolean alanLvl3Unlocked = !buttons[2].getText().contains("TERKUNCI");

            System.out.println("  Level 1 (Easy): " + buttons[0].getText() + " -> Unlocked: " + alanLvl1Unlocked);
            System.out.println("  Level 2 (Normal): " + buttons[1].getText() + " -> Unlocked: " + alanLvl2Unlocked);
            System.out.println("  Level 3 (Hard): " + buttons[2].getText() + " -> Unlocked: " + alanLvl3Unlocked);

            if (alanLvl1Unlocked && !alanLvl2Unlocked && !alanLvl3Unlocked) {
                System.out.println("  PASSED: Akun 'alan' HANYA bisa main Level 1 (Easy), Level 2 & 3 terkunci!");
            } else {
                System.err.println("  FAILED: Tombol Level untuk 'alan' tidak terkunci!");
                System.exit(1);
            }

            // 3. Switch balik ke 'tes'
            System.out.println("\n[UJI 3] Switch balik ke Akun 'tes'...");
            menu.loadUserProgress("tes");
            System.out.println("  Level 2 text: " + buttons[1].getText());
            tesLvl2Unlocked = !buttons[1].getText().contains("TERKUNCI");
            if (tesLvl2Unlocked) {
                System.out.println("  PASSED: Akun 'tes' kembali membuka Level 2!");
            } else {
                System.err.println("  FAILED: Switch balik ke 'tes' gagal! text=" + buttons[1].getText());
                System.exit(1);
            }

            System.out.println("\n==================================================");
            System.out.println("  HASIL AKHIR: SEMUA UJI LEVEL SWITCH BERHASIL!   ");
            System.out.println("==================================================");
            System.exit(0);

        } catch (Exception e) {
            e.printStackTrace();
            System.exit(1);
        }
    }
}
