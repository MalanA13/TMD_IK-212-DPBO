package com.ecowarrior.view;

import com.ecowarrior.audio.SoundManager;
import com.ecowarrior.engine.AssetManager;
import com.ecowarrior.model.database.AchievementDao;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.function.Consumer;

/**
 * UserLoginDialog — Dialog modal popup retro untuk autentikasi/registrasi nama pejuang.
 * Alur:
 * 1. Pemain memasukkan nama pejuang.
 * 2. Jika nama sudah ada di database -> lanjutkan data poin & prestasinya.
 * 3. Jika nama belum ada di database -> otomatis registrasi pejuang baru ke database.
 * 4. Klik DONE -> masuk ke Menu Utama dengan profil aktif.
 */
public class UserLoginDialog extends JDialog {
    private final AchievementDao achievementDao;
    private final SoundManager soundManager;
    private final AssetManager assetManager;
    private final Consumer<String> onLoginSuccess;

    private JTextField usernameField;
    private JLabel statusFeedbackLabel;
    private JButton doneButton;

    public UserLoginDialog(Frame owner, AchievementDao achievementDao, String initialUsername, Consumer<String> onLoginSuccess) {
        super(owner, "Identitas Pejuang Reformasi", true);
        this.achievementDao = achievementDao;
        SoundManager sm = null;
        try { sm = SoundManager.getInstance(); } catch (Exception ignored) {}
        this.soundManager = sm;
        this.assetManager = AssetManager.getInstance();
        this.onLoginSuccess = onLoginSuccess;

        setUndecorated(true);
        setSize(480, 300);
        setLocationRelativeTo(owner);
        setShape(new RoundRectangle2D.Double(0, 0, 480, 300, 16, 16));
        setLayout(null);
        getContentPane().setBackground(new Color(0x13, 0x16, 0x1C));

        initComponents(initialUsername);
    }

    private void initComponents(String initialUsername) {
        // 1. Text Field Input Nama
        usernameField = new JTextField(initialUsername != null ? initialUsername : "");
        usernameField.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
        usernameField.setBackground(new Color(0x0C, 0x0E, 0x12));
        usernameField.setForeground(new Color(0xFF, 0xEA, 0xA7));
        usernameField.setCaretColor(new Color(0xDD, 0xA9, 0x46));
        usernameField.setHorizontalAlignment(SwingConstants.CENTER);
        usernameField.setBounds(40, 130, 400, 44);
        usernameField.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(0xDD, 0xA9, 0x46), 2),
            new EmptyBorder(4, 12, 4, 12)
        ));
        usernameField.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    processDone();
                }
            }
        });
        add(usernameField);

        // 2. Label Feedback Status
        statusFeedbackLabel = new JLabel("Masukkan nama panggilan atau kode pejuang", SwingConstants.CENTER);
        statusFeedbackLabel.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        statusFeedbackLabel.setForeground(new Color(0x94, 0xA3, 0xB8));
        statusFeedbackLabel.setBounds(40, 180, 400, 24);
        add(statusFeedbackLabel);

        // 3. Tombol DONE / MASUK
        doneButton = new JButton("MASUK KE PERJUANGAN (DONE)");
        doneButton.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 14));
        doneButton.setBackground(new Color(0x88, 0x22, 0x30));
        doneButton.setForeground(Color.WHITE);
        doneButton.setFocusPainted(false);
        doneButton.setCursor(new Cursor(Cursor.HAND_CURSOR));
        doneButton.setBounds(60, 218, 360, 46);
        doneButton.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(0xFF, 0xD7, 0x00), 1),
            new EmptyBorder(8, 16, 8, 16)
        ));
        doneButton.addActionListener(e -> processDone());
        add(doneButton);
    }

    private void processDone() {
        String u = usernameField.getText().trim();
        if (u.isEmpty()) {
            if (soundManager != null) soundManager.playSFX("undian_gagal");
            statusFeedbackLabel.setForeground(new Color(0xFC, 0x81, 0x81));
            statusFeedbackLabel.setText("Nama pejuang tidak boleh kosong!");
            usernameField.requestFocus();
            return;
        }

        if (u.length() > 50) {
            if (soundManager != null) soundManager.playSFX("undian_gagal");
            statusFeedbackLabel.setForeground(new Color(0xFC, 0x81, 0x81));
            statusFeedbackLabel.setText("Nama maksimal 50 karakter!");
            return;
        }

        // Cek database ASYNC — gunakan metode async langsung (bukan supplyAsync(dao.sync))
        statusFeedbackLabel.setForeground(new Color(0xDD, 0xA9, 0x46));
        statusFeedbackLabel.setText("🔍 Memeriksa database...");
        doneButton.setEnabled(false);

        achievementDao.userExistsAsync(u)
            .thenCompose(exists -> {
                if (exists) {
                    return achievementDao.getUserDataAsync(u).thenApply(d -> {
                        int ach = (d != null) ? d.getAchievement() : 0;
                        return new LoginResult(true, ach, "✅ Selamat datang kembali! Poin tersimpan: " + ach + " pts");
                    });
                } else {
                    return achievementDao.insertUserAsync(u).thenApply(success ->
                        new LoginResult(false, 0, "✨ Pejuang baru terdaftar! Siap mengukir sejarah!")
                    );
                }
            })
            .thenAccept(result -> {
                // Update UI on EDT
                SwingUtilities.invokeLater(() -> {
                    if (result.isExistingUser) {
                        statusFeedbackLabel.setForeground(new Color(0x68, 0xD3, 0x91));
                        statusFeedbackLabel.setText(result.message);
                        if (soundManager != null) soundManager.playSFX("click");
                    } else {
                        statusFeedbackLabel.setForeground(new Color(0xFF, 0xEA, 0xA7));
                        statusFeedbackLabel.setText(result.message);
                        if (soundManager != null) soundManager.playSFX("dapat_gelar");
                    }
                    
                    // Jalankan callback dan tutup modal
                    Timer t = new Timer(350, evt -> {
                        if (onLoginSuccess != null) onLoginSuccess.accept(usernameField.getText().trim());
                        dispose();
                    });
                    t.setRepeats(false);
                    t.start();
                });
            })
            .exceptionally(ex -> {
                SwingUtilities.invokeLater(() -> {
                    statusFeedbackLabel.setForeground(new Color(0xFC, 0x81, 0x81));
                    statusFeedbackLabel.setText("❌ Error database: " + ex.getMessage());
                    doneButton.setEnabled(true);
                    if (soundManager != null) soundManager.playSFX("undian_gagal");
                });
                return null;
            });
    }

    // Helper class for login result
    private static class LoginResult {
        final boolean isExistingUser;
        final int achievement;
        final String message;
        LoginResult(boolean existing, int ach, String msg) {
            this.isExistingUser = existing;
            this.achievement = ach;
            this.message = msg;
        }
    }

    @Override
    public void paint(Graphics g) {
        super.paint(g);
        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        // Bingkai Emas Luar
        g2.setColor(new Color(0xDD, 0xA9, 0x46));
        g2.setStroke(new BasicStroke(2.5f));
        g2.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, 16, 16);

        // Ornamen Mahkota Emas di Header Atas
        BufferedImage crown = assetManager.getImage("orn_crown_gold");
        if (crown != null) {
            g2.drawImage(crown, (getWidth() - 90) / 2, 10, 90, 30, null);
        }

        // Header Title
        g2.setFont(new Font("Georgia", Font.BOLD, 18));
        g2.setColor(Color.BLACK);
        String header = "REGISTRASI IDENTITAS PEJUANG";
        int hw = g2.getFontMetrics().stringWidth(header);
        g2.drawString(header, (getWidth() - hw) / 2 + 1, 65);
        g2.setColor(new Color(0xFF, 0xEA, 0xA7));
        g2.drawString(header, (getWidth() - hw) / 2, 64);

        // Subtitle
        g2.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        g2.setColor(new Color(0xCF, 0xBD, 0xA7));
        String sub = "Sistem Pendataan Delegasi Rakyat & Mahasiswa '98";
        int sw = g2.getFontMetrics().stringWidth(sub);
        g2.drawString(sub, (getWidth() - sw) / 2, 88);

        // Label Form
        g2.setFont(new Font("Segoe UI", Font.BOLD, 11));
        g2.setColor(new Color(0xDD, 0xA9, 0x46));
        g2.drawString("KODE / NAMA PEJUANG REFORMASI:", 42, 122);
    }
}
