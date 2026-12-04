package com.ecowarrior.view;

import com.ecowarrior.audio.SoundManager;
import com.ecowarrior.engine.AssetManager;
import com.ecowarrior.model.GameStateModel;
import com.ecowarrior.model.database.AchievementDao;
import com.ecowarrior.model.database.AchievementData;
import com.ecowarrior.presenter.MainMenuPresenter;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;
import java.util.concurrent.CompletableFuture;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.prefs.Preferences;

/**
 * MainMenuView — Tampilan Menu Utama berbalut aset visual '98 tingkat tinggi.
 * Menampilkan leaderboard tachievement dengan badge medali 3 besar,
 * identitas pejuang dengan kartu status profil, pemilihan 3 level medan aksi,
 * serta tombol aksi bergaya retro RPG/tactical strategy dengan estetika anti-slop.
 * 
 * Layout: Absolute positioning (null layout) untuk presisi pixel-perfect ala game retro.
 * Komponen kiri: Leaderboard table (475x535) dengan custom renderer medali emas/perak/perunggu.
 * Komponen kanan: Panel aksi (260px) dengan username display, level buttons, main action buttons.
 * Background: Gradient gelap + ornamen awan + banner "WARRIOR KONOHA" dengan mahkota & sayap emas.
 */
public class MainMenuView extends JPanel {
    private MainMenuPresenter presenter;
    private final GameStateModel gameStateModel;
    private final AchievementDao achievementDao;
    private final AssetManager assetManager;
    private final SoundManager soundManager;

    // UI Components
    private JTable achievementTable;
    private DefaultTableModel tableModel;
    private TableRowSorter<DefaultTableModel> tableSorter;
    private JLabel activeUserDisplayLabel;
    private JButton switchUserButton;
    private JLabel userStatusLabel;
    private JLabel summaryLabel;
    private JLabel statusLabel;

    private JButton playButton;
    private JButton settingsButton;
    private JButton quitButton;

    private static final String[] LEVEL_NAMES = {
        "1. Simpang Kampus (Easy)",
        "2. Gedung Sidang (Normal)",
        "3. Gerbang Istana (WNK)"
    };
    private JButton[] levelButtons;
    private int selectedLevel = 1;

    // State
    private String savedUsername = "";
    private int highestCompletedLevel = 0;
    private final Preferences prefs = Preferences.userNodeForPackage(MainMenuView.class);
    private static final String PREFS_USERNAME = "last_username";
    private static final String PREFS_HIGHEST_LEVEL = "highest_completed_level";

    // Pre-allocated Colors & Fonts for Zero-Allocation Rendering
    private static final Color COLOR_BG_TOP = new Color(0x13, 0x16, 0x1C);
    private static final Color COLOR_BG_BOT = new Color(0x0C, 0x0E, 0x12);
    private static final Color COLOR_PANEL_BG = new Color(20, 24, 32, 235);
    private static final Color COLOR_HEADER_BG = new Color(34, 40, 52);
    private static final Color COLOR_GOLD = new Color(0xDD, 0xA9, 0x46);
    private static final Color COLOR_GOLD_BRIGHT = new Color(0xFF, 0xEA, 0xA7);
    private static final Color COLOR_GOLD_PALE = new Color(0xE2, 0xD8, 0xC0);
    private static final Color COLOR_TEXT_CREAM = new Color(0xF0, 0xEA, 0xDB);
    private static final Color COLOR_BORDER = new Color(0x3B, 0x45, 0x56);

    private final Font titleFont = new Font(Font.SANS_SERIF, Font.BOLD, 28);
    private final Font subtitleFont = new Font(Font.MONOSPACED, Font.BOLD, 11);
    private final Font sectionFont = new Font(Font.SANS_SERIF, Font.BOLD, 13);
    private final Font regularFont = new Font(Font.SANS_SERIF, Font.PLAIN, 13);
    private final Font boldFont = new Font(Font.SANS_SERIF, Font.BOLD, 13);
    private final Font smFont = new Font(Font.MONOSPACED, Font.BOLD, 11);

    private ImageIcon iconBadge1;
    private ImageIcon iconBadge2;
    private ImageIcon iconBadge3;
    private ImageIcon iconBadgeEmpty;

    public MainMenuView(MainMenuPresenter presenter, GameStateModel gameStateModel, AchievementDao achievementDao) {
        this.presenter = presenter;
        this.gameStateModel = gameStateModel;
        this.achievementDao = achievementDao;
        this.assetManager = AssetManager.getInstance();
        SoundManager sm = null;
        try { sm = SoundManager.getInstance(); } catch (Exception ignored) {}
        this.soundManager = sm;

        setPreferredSize(new Dimension(GameStateModel.VIEWPORT_WIDTH, GameStateModel.VIEWPORT_HEIGHT));
        setLayout(null); // Absolute layout untuk peletakan presisi ala game retro

        loadPreferences();
        initBadgeIcons();
        initComponents();
        loadLeaderboard(); // loadLeaderboard() tidak lagi memanggil loadPreferences()
        updatePlayerStatus();
    }

    /**
     * Load badge icons dari AssetManager (badge_1, badge_2, badge_3, badge_empty).
     * Dipakai di table cell renderer untuk medali ranking 1, 2, 3.
     */
    private void initBadgeIcons() {
        BufferedImage b1 = assetManager.scaled("badge_1", 20, 22);
        BufferedImage b2 = assetManager.scaled("badge_2", 20, 22);
        BufferedImage b3 = assetManager.scaled("badge_3", 20, 22);
        BufferedImage be = assetManager.scaled("badge_empty", 18, 18);
        if (b1 != null) iconBadge1 = new ImageIcon(b1);
        if (b2 != null) iconBadge2 = new ImageIcon(b2);
        if (b3 != null) iconBadge3 = new ImageIcon(b3);
        if (be != null) iconBadgeEmpty = new ImageIcon(be);
    }

    public void setPresenter(MainMenuPresenter presenter) {
        this.presenter = presenter;
    }

    /**
     * Load preferences: last_username & highest_completed_level dari Java Preferences.
     * Lalu load user progress spesifik untuk username tersebut.
     */
    private void loadPreferences() {
        savedUsername = prefs.get(PREFS_USERNAME, "");
        loadUserProgress(savedUsername);
    }

    /**
     * Save preferences: last_username & sync highest level ke DB via DAO.
     * Hanya simpan jika username valid (hindari overwrite kosong).
     */
    private void savePreferences() {
        if (savedUsername != null && !savedUsername.isBlank()) {
            prefs.put(PREFS_USERNAME, savedUsername);
            if (achievementDao != null) {
                // Fire-and-forget async — tidak perlu tunggu hasil
                final int lvl = highestCompletedLevel;
                final String uname = savedUsername;
                achievementDao.saveUserHighestLevelAsync(uname, lvl)
                    .exceptionally(ex -> { System.err.println("[MainMenuView] savePreferences error: " + ex.getMessage()); return false; });
            }
        }
    }

    /**
     * Memuat progress level spesifik untuk username yang aktif.
     * Mencegah bug di mana user baru mewarisi unlock level dari user sebelumnya.
     * @param username username pemain
     */
    public void loadUserProgress(String username) {
        if (username != null && !username.isBlank()) {
            this.savedUsername = username.trim();
        }
        if (username == null || username.trim().isEmpty()) {
            this.highestCompletedLevel = 0;
            updateLevelButtonStates();
            return;
        }
        if (achievementDao != null) {
            // Async — update tombol level setelah data kembali
            final String uname = username.trim();
            achievementDao.getUserHighestLevelAsync(uname)
                .thenAccept(lvl -> SwingUtilities.invokeLater(() -> {
                    this.highestCompletedLevel = lvl;
                    if (selectedLevel > highestCompletedLevel + 1) selectedLevel = 1;
                    updateLevelButtonStates();
                }))
                .exceptionally(ex -> {
                    SwingUtilities.invokeLater(() -> {
                        String clean = uname.toLowerCase();
                        this.highestCompletedLevel = prefs.getInt("highest_level_" + clean, 0);
                        updateLevelButtonStates();
                    });
                    return null;
                });
        } else {
            String clean = username.trim().toLowerCase();
            this.highestCompletedLevel = prefs.getInt("highest_level_" + clean, 0);
            if (selectedLevel > highestCompletedLevel + 1) selectedLevel = 1;
            updateLevelButtonStates();
        }
    }

    /**
     * Cek & unlock level berikutnya setelah pemain menyelesaikan level.
     * Update DB (tachievement.level, tuser_progress, Preferences) atomically.
     * @param username username pemain
     * @param completedLevel level yang baru diselesaikan (1-3)
     */
    public void checkAndUnlockNextLevel(String username, int completedLevel) {
        if (username != null && !username.isBlank()) {
            this.savedUsername = username.trim();
        }
        if (achievementDao == null || savedUsername == null || savedUsername.isBlank()) {
            if (completedLevel > highestCompletedLevel && completedLevel <= 3) {
                this.highestCompletedLevel = completedLevel;
                updateLevelButtonStates();
            }
            return;
        }
        final String uname = savedUsername;
        // Baca progress dulu async, lalu simpan jika perlu
        achievementDao.getUserHighestLevelAsync(uname)
            .thenCompose(userProgress -> {
                if (completedLevel > userProgress && completedLevel <= 3) {
                    return achievementDao.saveUserHighestLevelAsync(uname, completedLevel)
                        .thenApply(ok -> completedLevel);
                }
                return CompletableFuture.completedFuture(userProgress);
            })
            .thenAccept(newLevel -> SwingUtilities.invokeLater(() -> {
                this.highestCompletedLevel = newLevel;
                prefs.put(PREFS_USERNAME, uname);
                updateLevelButtonStates();
            }))
            .exceptionally(ex -> { System.err.println("[MainMenuView] unlockLevel error: " + ex.getMessage()); return null; });
    }

    /** Overload tanpa username (pakai savedUsername). */
    public void checkAndUnlockNextLevel(int completedLevel) {
        checkAndUnlockNextLevel(this.savedUsername, completedLevel);
    }

    /**
     * Inisialisasi semua komponen UI: Leaderboard table (kiri), Panel aksi (kanan).
     * Menggunakan absolute positioning untuk layout presisi.
     */
    private void initComponents() {
        // ========== 1. KIRI: Leaderboard tachievement (X: 25, Y: 142, W: 475, H: 535) ==========
        String[] columns = {"Rank", "Username", "Achievement", "Destroyer", "Fire", "Level"};
        tableModel = new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int col) { return false; }
        };

        achievementTable = new JTable(tableModel);
        achievementTable.setRowHeight(34);
        achievementTable.setFont(regularFont);
        achievementTable.setBackground(new Color(0x18, 0x1B, 0x22));
        achievementTable.setForeground(COLOR_TEXT_CREAM);
        achievementTable.setGridColor(new Color(0x28, 0x2E, 0x39));
        achievementTable.setShowVerticalLines(false);
        achievementTable.setSelectionBackground(new Color(0x4A, 0x3B, 0x18));
        achievementTable.setSelectionForeground(new Color(0xFF, 0xD7, 0x00));

        // Styling Table Header
        achievementTable.getTableHeader().setFont(boldFont);
        achievementTable.getTableHeader().setBackground(new Color(0x12, 0x15, 0x1C));
        achievementTable.getTableHeader().setForeground(COLOR_GOLD);
        achievementTable.getTableHeader().setPreferredSize(new Dimension(0, 32));
        achievementTable.getTableHeader().setReorderingAllowed(false);

        // Lebar Kolom (Total 475px)
        achievementTable.getColumnModel().getColumn(0).setPreferredWidth(55);
        achievementTable.getColumnModel().getColumn(1).setPreferredWidth(125);
        achievementTable.getColumnModel().getColumn(2).setPreferredWidth(75);
        achievementTable.getColumnModel().getColumn(3).setPreferredWidth(75);
        achievementTable.getColumnModel().getColumn(4).setPreferredWidth(75);
        achievementTable.getColumnModel().getColumn(5).setPreferredWidth(70);

        // Custom Cell Renderer dengan Medali 3 Besar & Active Row Highlight
        achievementTable.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object val, boolean isSel, boolean hasFocus, int r, int c) {
                Component comp = super.getTableCellRendererComponent(t, val, isSel, hasFocus, r, c);
                setHorizontalAlignment(c == 1 ? SwingConstants.LEFT : SwingConstants.CENTER);

                String rowUser = (String) t.getValueAt(r, 1);
                boolean isCurrentUser = savedUsername != null && !savedUsername.isBlank() &&
                                        savedUsername.equalsIgnoreCase(rowUser);

                if (isSel) {
                    setBackground(new Color(0x5A, 0x47, 0x1C));
                    setForeground(new Color(0xFF, 0xE5, 0x7F));
                } else if (isCurrentUser) {
                    setBackground(new Color(0x3B, 0x32, 0x16));
                    setForeground(new Color(0xFF, 0xD7, 0x00));
                    setFont(boldFont);
                } else if (r == 0) {
                    setBackground(new Color(0x2E, 0x26, 0x14)); // Gold tint
                    setForeground(new Color(0xFF, 0xEA, 0xA7));
                } else if (r == 1) {
                    setBackground(new Color(0x22, 0x27, 0x30)); // Silver tint
                    setForeground(new Color(0xD0, 0xD7, 0xDE));
                } else if (r == 2) {
                    setBackground(new Color(0x2B, 0x20, 0x18)); // Bronze tint
                    setForeground(new Color(0xF6, 0xAD, 0x55));
                } else {
                    setBackground(r % 2 == 0 ? new Color(0x1A, 0x1D, 0x24) : new Color(0x16, 0x18, 0x1F));
                    setForeground(new Color(0xCB, 0xD5, 0xE1));
                }

                // Render Badge Medali Aset (badge_1..3) di Kolom 0
                if (c == 0) {
                    if (r == 0) {
                        setIcon(iconBadge1);
                        setText(" #1");
                        setForeground(new Color(0xFF, 0xD7, 0x00));
                        setFont(boldFont);
                    } else if (r == 1) {
                        setIcon(iconBadge2);
                        setText(" #2");
                        setForeground(new Color(0xD0, 0xD7, 0xDE));
                        setFont(boldFont);
                    } else if (r == 2) {
                        setIcon(iconBadge3);
                        setText(" #3");
                        setForeground(new Color(0xCD, 0x7F, 0x32));
                        setFont(boldFont);
                    } else {
                        setIcon(iconBadgeEmpty);
                        setText(" #" + (r + 1));
                    }
                } else {
                    setIcon(null);
                }
                return comp;
            }
        });

        tableSorter = new TableRowSorter<>(tableModel);
        achievementTable.setRowSorter(tableSorter);
        achievementTable.setFillsViewportHeight(true);

        JScrollPane scrollPane = new JScrollPane(achievementTable);
        scrollPane.setBounds(25, 180, 475, 442);
        scrollPane.setBorder(BorderFactory.createLineBorder(COLOR_BORDER, 1));
        scrollPane.setBackground(new Color(0x18, 0x1B, 0x22));
        scrollPane.getViewport().setBackground(new Color(0x18, 0x1B, 0x22));
        scrollPane.setOpaque(true);
        scrollPane.getViewport().setOpaque(true);
        add(scrollPane);

        summaryLabel = new JLabel("Memuat data pejuang...");
        summaryLabel.setFont(new Font("Segoe UI", Font.BOLD, 11));
        summaryLabel.setForeground(COLOR_GOLD);
        summaryLabel.setBounds(25, 630, 475, 26);
        add(summaryLabel);

        // ========== 2. KANAN: Panel Aksi & Input (X: 515, Y: 142, W: 260) ==========
        // 1. Tampilan Nama Pejuang Aktif & Tombol Ganti / Login
        activeUserDisplayLabel = new JLabel(savedUsername.isBlank() ? "-- Masukkan Nama --" : savedUsername, SwingConstants.LEFT);
        activeUserDisplayLabel.setFont(boldFont);
        activeUserDisplayLabel.setOpaque(true);
        activeUserDisplayLabel.setBackground(new Color(0x10, 0x12, 0x17));
        activeUserDisplayLabel.setForeground(new Color(0xFF, 0xEA, 0xA7));
        activeUserDisplayLabel.setBounds(515, 172, 175, 40);
        activeUserDisplayLabel.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(COLOR_BORDER, 1),
            BorderFactory.createEmptyBorder(4, 10, 4, 10)
        ));
        add(activeUserDisplayLabel);

        switchUserButton = new JButton("Ganti");
        switchUserButton.setFont(smFont);
        switchUserButton.setBackground(new Color(0x22, 0x28, 0x34));
        switchUserButton.setForeground(COLOR_TEXT_CREAM);
        switchUserButton.setFocusPainted(false);
        switchUserButton.setCursor(new Cursor(Cursor.HAND_CURSOR));
        switchUserButton.setBounds(695, 172, 80, 40);
        switchUserButton.setBorder(BorderFactory.createLineBorder(COLOR_BORDER, 1));
        switchUserButton.addActionListener(e -> showUserLoginDialog());
        add(switchUserButton);

        userStatusLabel = new JLabel(" ", SwingConstants.CENTER);
        userStatusLabel.setFont(smFont);
        userStatusLabel.setForeground(new Color(0x81, 0xC7, 0x84));
        userStatusLabel.setBounds(515, 216, 260, 48);
        add(userStatusLabel);

        // 2. Level Buttons (3 Pilihan Medan Perjuangan)
        levelButtons = new JButton[3];
        String[] lvlNames = {
            "1. Simpang Kampus (Easy)",
            "2. Gedung Sidang (Normal)",
            "3. Gerbang Istana (WNK)"
        };
        for (int i = 0; i < 3; i++) {
            final int lvl = i + 1;
            JButton btn = new JButton(lvlNames[i]);
            btn.setFont(boldFont);
            btn.setFocusPainted(false);
            btn.setCursor(new Cursor(Cursor.HAND_CURSOR));
            btn.setBounds(515, 285 + (i * 44), 260, 38);
            btn.addActionListener(e -> selectLevel(lvl));
            levelButtons[i] = btn;
            add(btn);
        }
        updateLevelButtonStates();

        // 3. Main Action Buttons
        playButton = new JButton("MULAI AKSI (PLAY)");
        playButton.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 15));
        playButton.setBackground(new Color(0x88, 0x40, 0x52));
        playButton.setForeground(Color.WHITE);
        playButton.setFocusPainted(false);
        playButton.setCursor(new Cursor(Cursor.HAND_CURSOR));
        playButton.setBounds(515, 442, 260, 52);
        playButton.setBorder(BorderFactory.createLineBorder(COLOR_GOLD, 2));
        playButton.addActionListener(e -> onPlay());
        add(playButton);

        settingsButton = new JButton("PENGATURAN AUDIO");
        settingsButton.setFont(boldFont);
        settingsButton.setBackground(new Color(0x20, 0x26, 0x32));
        settingsButton.setForeground(new Color(0xE2, 0xDC, 0xD0));
        settingsButton.setFocusPainted(false);
        settingsButton.setCursor(new Cursor(Cursor.HAND_CURSOR));
        settingsButton.setBounds(515, 508, 260, 42);
        settingsButton.setBorder(BorderFactory.createLineBorder(COLOR_BORDER, 1));
        settingsButton.addActionListener(e -> {
            if (soundManager != null) soundManager.playSFX("click");
            if (presenter != null) presenter.onSettingsClicked(this);
        });
        add(settingsButton);

        quitButton = new JButton("KELUAR");
        quitButton.setFont(boldFont);
        quitButton.setBackground(new Color(0x2B, 0x1A, 0x1F));
        quitButton.setForeground(new Color(0xE5, 0x73, 0x73));
        quitButton.setFocusPainted(false);
        quitButton.setCursor(new Cursor(Cursor.HAND_CURSOR));
        quitButton.setBounds(515, 562, 260, 40);
        quitButton.setBorder(BorderFactory.createLineBorder(new Color(0x5B, 0x30, 0x36), 1));
        quitButton.addActionListener(e -> {
            if (soundManager != null) soundManager.playSFX("click");
            if (presenter != null) presenter.onQuitClicked();
        });
        add(quitButton);

        statusLabel = new JLabel(" ", SwingConstants.CENTER);
        statusLabel.setFont(smFont);
        statusLabel.setForeground(new Color(0xE5, 0x73, 0x73));
        statusLabel.setBounds(515, 614, 260, 24);
        add(statusLabel);
    }

    /**
     * Handler klik level button.
     * Validasi: level harus <= highestCompletedLevel + 1 (unlock berurutan).
     * @param level level yang dipilih (1-3)
     */
    private void selectLevel(int level) {
        if (level > highestCompletedLevel + 1) {
            if (soundManager != null) soundManager.playSFX("undian_gagal");
            showStatus("Selesaikan level sebelumnya terlebih dahulu!", true);
            return;
        }
        if (soundManager != null) soundManager.playSFX("click");
        this.selectedLevel = level;
        updateLevelButtonStates();
    }

    /**
     * Update visual state 3 level buttons berdasarkan unlock status & selection.
     * Locked: abu-abu, text "🔒 TERKUNCI"
     * Selected: emas border 2px, background emas gelap
     * Unlocked/Unselected: slate background, gold border 1px
     */
    private void updateLevelButtonStates() {
        if (levelButtons == null) return;
        for (int i = 0; i < 3; i++) {
            int lvl = i + 1;
            JButton btn = levelButtons[i];
            boolean unlocked = lvl <= (highestCompletedLevel + 1);
            boolean isSel = (lvl == selectedLevel);

            if (!unlocked) {
                btn.setText((i + 1) + ". " + (i == 1 ? "Gedung Sidang" : "Gerbang Istana") + " [TERKUNCI]");
                btn.setBackground(new Color(0x1B, 0x1E, 0x24));
                btn.setForeground(new Color(0x60, 0x67, 0x73));
                btn.setBorder(BorderFactory.createLineBorder(new Color(0x2C, 0x32, 0x3D), 1));
            } else {
                btn.setText(LEVEL_NAMES[i]);
                if (isSel) {
                    btn.setBackground(new Color(0x5C, 0x46, 0x1C));
                    btn.setForeground(new Color(0xFF, 0xD7, 0x00));
                    btn.setBorder(BorderFactory.createLineBorder(new Color(0xFF, 0xD7, 0x00), 2));
                } else {
                    btn.setBackground(new Color(0x22, 0x27, 0x31));
                    btn.setForeground(new Color(0xD8, 0xE2, 0xDC));
                    btn.setBorder(BorderFactory.createLineBorder(new Color(0x3C, 0x47, 0x58), 1));
                }
            }
        }
    }

    /**
     * Tampilkan UserLoginDialog modal untuk input/ubah username.
     * Callback update savedUsername, reload leaderboard, update status.
     */
    public void showUserLoginDialog() {
        Frame parent = (Frame) SwingUtilities.getWindowAncestor(this);
        UserLoginDialog dialog = new UserLoginDialog(parent, achievementDao, savedUsername, u -> {
            this.savedUsername = u != null ? u.trim() : "";
            prefs.put(PREFS_USERNAME, this.savedUsername);
            loadUserProgress(this.savedUsername);
            if (activeUserDisplayLabel != null) {
                activeUserDisplayLabel.setText(this.savedUsername.isBlank() ? "-- Masukkan Nama --" : this.savedUsername);
            }
            loadLeaderboard();
            updatePlayerStatus();
            achievementTable.repaint();
        });
        dialog.setVisible(true);
    }

    /**
     * Update panel status pejuang (gelar, achievement points, level tertutup/terbuka).
     * Dikirim ke userStatusLabel (HTML formatted).
     */
    private void updatePlayerStatus() {
        if (savedUsername.isBlank()) {
            userStatusLabel.setText("<html><center><font color='#94A3B8'>Klik [Ganti] untuk masuk</font></center></html>");
            return;
        }
        final String uname = savedUsername;
        achievementDao.getUserDataAsync(uname)
            .thenAccept(d -> SwingUtilities.invokeLater(() -> {
                int ach = (d != null) ? d.getAchievement() : 0;
                int lvl = (d != null) ? d.getLevel() : highestCompletedLevel;
                String gelar = ach >= 1500 ? "Sampai Gerbang (+150 Poin)" :
                               ach >= 500  ? "Barisan Panjang (+100 Poin)" :
                               ach >= 100  ? "Suara Kecil (+50 Poin)" : "Pejuang Baru";
                String nextLvlStatus = lvl >= 3 ? "Tamat Semua Level" :
                                       lvl == 2 ? "Terbuka: Normal & WNK" :
                                       lvl == 1 ? "Terbuka: Normal" :
                                       "Kunci: Selesaikan Easy";
                userStatusLabel.setText("<html><center><font color='#F6AD55'>" + gelar + " (" + ach + " pts)</font><br><font color='#68D391'>Progres Lv. " + lvl + " · " + nextLvlStatus + "</font></center></html>");
            }))
            .exceptionally(ex -> null);
    }

    /**
     * Handler klik PLAY button.
     * Validasi: username tidak kosong, max 50 chars (DB limit VARCHAR(100) tapi UI limit 50).
     * Fire property change event "gameStart" ke Main untuk start game.
     */
    private void onPlay() {
        if (savedUsername == null || savedUsername.trim().isEmpty()) {
            if (soundManager != null) soundManager.playSFX("undian_gagal");
            showStatus("Silakan masukkan nama pejuang terlebih dahulu!", true);
            showUserLoginDialog();
            return;
        }
        String u = savedUsername.trim();
        if (u.length() > 50) {
            if (soundManager != null) soundManager.playSFX("undian_gagal");
            showStatus("Username maksimal 50 karakter!", true);
            return;
        }
        if (soundManager != null) soundManager.playSFX("click");
        if (presenter != null) {
            presenter.onPlayClicked(u, selectedLevel);
        }
    }

    /**
     * Load leaderboard dari DAO, populate table model.
     * Hitung total pejuang & achievement tertinggi untuk summary label.
     * Refresh level button states & player status.
     */
    public void loadLeaderboard() {
        // Tampilkan placeholder dulu agar UI tidak nampak kosong/freeze
        summaryLabel.setText("Memuat data pejuang...");
        achievementDao.getLeaderboardAsync()
            .thenAccept(list -> SwingUtilities.invokeLater(() -> {
                tableModel.setRowCount(0);
                int rank = 1;
                int maxAch = 0;
                for (AchievementData d : list) {
                    String lvlStr = d.getLevel() >= 3 ? "Lv. 3 [TAMAT]" :
                                    d.getLevel() == 2 ? "Lv. 2" :
                                    d.getLevel() == 1 ? "Lv. 1" : "Lv. 0";
                    tableModel.addRow(new Object[]{
                        rank++,
                        d.getUsername(),
                        d.getAchievement(),
                        d.getDestroyer(),
                        d.getFire(),
                        lvlStr
                    });
                    if (d.getAchievement() > maxAch) maxAch = d.getAchievement();
                }
                summaryLabel.setText("Total Pejuang Terdaftar: " + list.size() +
                    (maxAch > 0 ? " | Rekor Tertinggi: " + maxAch + " poin" : ""));
                updateLevelButtonStates();
                updatePlayerStatus();
            }))
            .exceptionally(ex -> {
                SwingUtilities.invokeLater(() -> summaryLabel.setText("Gagal memuat data."));
                return null;
            });
    }

    public void showStatus(String msg, boolean isError) {
        statusLabel.setForeground(isError ? new Color(0xFC, 0x81, 0x81) : new Color(0x68, 0xD3, 0x91));
        statusLabel.setText(msg);
    }

    public void setPlayButtonEnabled(boolean enabled) {
        playButton.setEnabled(enabled);
    }

    // ========== CUSTOM PAINT: Background, Banner, Ornamen ==========

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);

        int w = getWidth();
        int h = getHeight();

        // 1. Background Gradient + Subtle Urban Skyline Silhouette (R-07)
        GradientPaint bgGradient = new GradientPaint(
            0, 0, COLOR_BG_TOP,
            0, h, COLOR_BG_BOT
        );
        g2.setPaint(bgGradient);
        g2.fillRect(0, 0, w, h);

        g2.setColor(new Color(0x1B, 0x22, 0x30, 140));
        int[][] menuSkyline = {
            {0, 62, 110}, {60, 48, 155}, {106, 70, 95}, {174, 54, 140},
            {520, 58, 130}, {576, 46, 165}, {620, 68, 105}, {686, 54, 148}, {738, 66, 118}
        };
        for (int[] b : menuSkyline) {
            g2.fillRect(b[0], h - b[2], b[1], b[2]);
        }

        // 2. Gambar Ornamen Awan Latar Belakang (cloud_large & cloud_small)
        BufferedImage cloudLarge = assetManager.getImage("cloud_large");
        BufferedImage cloudSmall = assetManager.getImage("cloud_small");
        if (cloudLarge != null) {
            g2.drawImage(cloudLarge, 15, 20, 150, 56, null);
            g2.drawImage(cloudLarge, w - 165, 20, 150, 56, null);
        }
        if (cloudSmall != null) {
            g2.drawImage(cloudSmall, 145, 55, 75, 45, null);
            g2.drawImage(cloudSmall, w - 220, 55, 75, 45, null);
        }

        // 3. Header Title Banner Aset (title_banner.png) & Mahkota Emas (orn_crown_gold.png)
        int bannerW = 564;
        int bannerH = 116;
        int bannerX = (w - bannerW) / 2;
        int bannerY = 12;

        // Sayap Emas Kiri & Kanan (orn_wing_gold.png)
        BufferedImage wing = assetManager.getImage("orn_wing_gold");
        if (wing != null) {
            g2.drawImage(wing, bannerX - 32, bannerY + 28, 65, 52, null);
            g2.drawImage(wing, bannerX + bannerW - 33, bannerY + 28, 65, 52, null);
        }

        BufferedImage banner = assetManager.getImage("title_banner");
        if (banner != null) {
            g2.drawImage(banner, bannerX, bannerY, bannerW, bannerH, null);
        } else {
            g2.setColor(COLOR_GOLD);
            g2.fillRoundRect(bannerX, bannerY, bannerW, bannerH, 16, 16);
        }

        // Mahkota Emas di Puncak Tengah Banner (orn_crown_gold.png)
        BufferedImage crown = assetManager.getImage("orn_crown_gold");
        if (crown != null) {
            g2.drawImage(crown, (w - 110) / 2, bannerY - 12, 110, 36, null);
        }

        // TEKS JUDUL UTAMA — ECO WARRIOR Tepat di Tengah Papan Kayu Banner
        g2.setFont(titleFont);
        String titleText = "ECO WARRIOR";
        int strW = g2.getFontMetrics().stringWidth(titleText);
        int titleX = (w - strW) / 2;
        int titleY = bannerY + 68;

        // Drop shadow 4 arah pekat agar huruf tegak kokoh di atas latar kayu
        g2.setColor(Color.BLACK);
        g2.drawString(titleText, titleX + 2, titleY + 2);
        g2.drawString(titleText, titleX - 2, titleY - 1);
        g2.drawString(titleText, titleX + 2, titleY - 1);
        g2.drawString(titleText, titleX - 2, titleY + 2);
        g2.drawString(titleText, titleX, titleY + 3);

        // Teks Emas Bersinar Terang
        g2.setColor(COLOR_GOLD_BRIGHT);
        g2.drawString(titleText, titleX, titleY);

        g2.setFont(subtitleFont);
        String subTitle = "AKSI ASPIRASI KONOHA";
        int subW = g2.getFontMetrics().stringWidth(subTitle);
        g2.setColor(Color.BLACK);
        g2.drawString(subTitle, (w - subW) / 2 + 1, titleY + 19);
        g2.setColor(COLOR_GOLD_PALE);
        g2.drawString(subTitle, (w - subW) / 2, titleY + 18);

        // Flourish Ukiran Emas di Bawah Judul (orn_flourish_gold.png)
        BufferedImage flourish = assetManager.getImage("orn_flourish_gold");
        if (flourish != null) {
            g2.drawImage(flourish, (w - 220) / 2, bannerY + bannerH - 4, 220, 24, null);
        }

        // 4. Panel Header Kartu Kiri (Tabel tachievement - Quiet Chrome R-29)
        g2.setColor(COLOR_HEADER_BG);
        g2.fillRoundRect(25, 142, 475, 36, 10, 10);
        g2.setColor(COLOR_BORDER);
        g2.drawRoundRect(25, 142, 475, 36, 10, 10);

        BufferedImage trophy = assetManager.getImage("icon_trophy");
        if (trophy != null) {
            g2.drawImage(trophy, 35, 147, 24, 24, null);
        }
        g2.setFont(sectionFont);
        g2.setColor(COLOR_TEXT_CREAM);
        g2.drawString("PAPAN PRESTASI PEJUANG (TACHIEVEMENT)", 68, 165);

        // 5. Kontainer Kartu Kanan (Identitas & Misi - Terstruktur tanpa melayang)
        g2.setColor(new Color(18, 22, 30, 228));
        g2.fillRoundRect(508, 136, 274, 520, 12, 12);
        g2.setColor(COLOR_BORDER);
        g2.drawRoundRect(508, 136, 274, 520, 12, 12);

        g2.setColor(COLOR_HEADER_BG);
        g2.fillRoundRect(515, 142, 260, 28, 8, 8);
        g2.setColor(COLOR_BORDER);
        g2.drawRoundRect(515, 142, 260, 28, 8, 8);

        BufferedImage star = assetManager.getImage("icon_star");
        if (star != null) {
            g2.drawImage(star, 522, 146, 18, 18, null);
        }
        g2.setFont(smFont);
        g2.setColor(COLOR_GOLD_PALE);
        g2.drawString("IDENTITAS PEJUANG", 546, 161);

        g2.setColor(COLOR_HEADER_BG);
        g2.fillRoundRect(515, 252, 260, 28, 8, 8);
        g2.setColor(COLOR_BORDER);
        g2.drawRoundRect(515, 252, 260, 28, 8, 8);

        BufferedImage globe = assetManager.getImage("icon_globe");
        if (globe != null) {
            g2.drawImage(globe, 522, 256, 20, 18, null);
        } else {
            BufferedImage friends = assetManager.getImage("icon_friends");
            if (friends != null) g2.drawImage(friends, 522, 256, 20, 18, null);
        }
        g2.setColor(COLOR_GOLD_PALE);
        g2.drawString("PILIHAN MEDAN PERJUANGAN", 548, 271);
    }
}