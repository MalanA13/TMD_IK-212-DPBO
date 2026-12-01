package com.ecowarrior;

/*
 * Janji Evaluasi Tugas Masa Depan IK-212 DPBO:
 * Saya Muhammad Alan Andika sebagai manusia yang berTuhan, saya mengerjakan evaluasi
 * Tugas Masa Depan dalam mata kuliah Desain dan Pemrograman Berorientasi
 * Objek untuk keberkahanNya maka saya tidak melakukan kecurangan seperti
 * yang telah dispesifikasikan. Aamiin.
 */

import com.ecowarrior.engine.GameLoop;
import com.ecowarrior.model.GameStateModel;
import com.ecowarrior.model.database.AchievementDao;
import com.ecowarrior.model.database.DatabaseConnection;
import com.ecowarrior.presenter.GamePresenter;
import com.ecowarrior.presenter.MainMenuPresenter;
import com.ecowarrior.view.GamePlayView;
import com.ecowarrior.view.MainMenuView;
import com.ecowarrior.view.SettingsDialog;

import javax.swing.*;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;

/**
 * Entry point — Eco Warrior: Aksi Aspirasi Konoha '98.
 *
 * Urutan inisialisasi yang benar (harus diikuti agar tidak error):
 *   1. Database singleton (koneksi SQLite)
 *   2. GameStateModel (model state game)
 *   3. View (dengan presenter null sementara)
 *   4. Presenter (view sudah ada, bisa di-wire)
 *   5. Wire presenter ke view (set two-way reference)
 *   6. GameLoop (belum start, start di startGame)
 *   7. Tampilkan main menu
 */
public class Main {
    // ========== STATIC FIELDS (Singleton-like untuk akses global) ==========
    
    // Frame utama aplikasi (JFrame utama)
    private static JFrame mainFrame;
    // CardLayout untuk switch antar panel (menu utama <-> gameplay)
    private static CardLayout cardLayout;
    // Panel container yang menampung MainMenuView dan GamePlayView
    private static JPanel cardPanel;

    // Model state game yang aktif (data game: poin, entity, level, dll)
    private static GameStateModel gameStateModel;
    // DAO untuk akses database achievement (insert, update, query skor)
    private static AchievementDao achievementDao;

    // View menu utama (UI Swing)
    private static MainMenuView mainMenuView;
    // Presenter menu utama (logic menu: login, leaderboard, start game)
    private static MainMenuPresenter mainMenuPresenter;
    // View gameplay (canvas rendering 60 FPS)
    private static GamePlayView gamePlayView;
    // Presenter gameplay (logic game: spawn, collision, input, AI)
    private static GamePresenter gamePresenter;
    // Game loop thread (60 FPS fixed timestep, terpisah dari EDT Swing)
    private static GameLoop gameLoop;

    /**
     * Method utama - dijalankan saat aplikasi dimulai.
     * Setup look & feel, font default, lalu inisialisasi komponen di EDT (Event Dispatch Thread).
     */
    public static void main(String[] args) {
        // Set system look & feel agar tampilan native per OS (Windows/Linux/Mac)
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {} // Fallback ke default look & feel

        // Font default untuk semua komponen Swing (konsisten di seluruh app)
        Font def = new Font("Segoe UI", Font.PLAIN, 14);
        UIManager.put("Label.font",       def);
        UIManager.put("Button.font",      def);
        UIManager.put("TextField.font",   def);
        UIManager.put("ComboBox.font",    def);
        UIManager.put("Table.font",       def);
        UIManager.put("TableHeader.font", new Font("Segoe UI", Font.BOLD, 14));

        // Jalankan inisialisasi UI di Event Dispatch Thread (EDT) - thread-safe untuk Swing
        SwingUtilities.invokeLater(() -> {
            try {
                initialize(); // Inisialisasi semua komponen
            } catch (Exception e) {
                e.printStackTrace();
                JOptionPane.showMessageDialog(null,
                    "Gagal memulai aplikasi:\n" + e.getMessage(),
                    "Error", JOptionPane.ERROR_MESSAGE);
                System.exit(1); // Exit dengan error code
            }
        });
    }

    /**
     * Inisialisasi semua komponen aplikasi:
     * Database, Model, Frame, View, Presenter, GameLoop, Event wiring.
     * Dipanggil sekali di EDT saat startup.
     */
    private static void initialize() {
        // ========== 1. DATABASE SINGLETON ==========
        // Inisialisasi koneksi SQLite (singleton pattern)
        DatabaseConnection.getInstance();
        achievementDao = new AchievementDao(); // DAO untuk query achievement

        // ========== 2. MODEL STATE GAME ==========
        // Model data game (poin, entity lists, level config, camera, dll)
        gameStateModel = new GameStateModel();

        // ========== 3. MAIN FRAME SETUP ==========
        mainFrame = new JFrame("Eco Warrior: Aksi Aspirasi Konoha '98'");
        // Jangan close otomatis - handle manual via windowClosing (konfirmasi exit)
        mainFrame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        // Ukuran fixed sesuai viewport game (800x700)
        mainFrame.setSize(GameStateModel.VIEWPORT_WIDTH, GameStateModel.VIEWPORT_HEIGHT);
        mainFrame.setMinimumSize(new Dimension(GameStateModel.VIEWPORT_WIDTH, GameStateModel.VIEWPORT_HEIGHT));
        mainFrame.setResizable(false); // Fixed size game
        mainFrame.setLocationRelativeTo(null); // Center screen
        mainFrame.setIconImage(createAppIcon()); // Custom icon EW
        // Handler tombol close (X) - tampilkan konfirmasi
        mainFrame.addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) { onWindowClosing(); }
        });

        // CardLayout untuk navigasi antar screen (menu <-> gameplay)
        cardLayout = new CardLayout();
        cardPanel  = new JPanel(cardLayout);
        mainFrame.setContentPane(cardPanel);

        // ========== 4. VIEWS & PRESENTERS - MVC WIRING ==========
        // MainMenuView butuh presenter null dulu, lalu di-set setelah presenter dibuat
        mainMenuView      = new MainMenuView(null, gameStateModel, achievementDao);
        mainMenuPresenter = new MainMenuPresenter(mainMenuView, gameStateModel, achievementDao);
        mainMenuView.setPresenter(mainMenuPresenter); // Two-way wiring

        // GamePresenter dibuat dulu dengan view=null, lalu view dibuat dan di-wire
        gamePresenter = new GamePresenter(null, gameStateModel, achievementDao);
        gamePlayView  = new GamePlayView(gamePresenter, gameStateModel);
        gamePresenter.setView(gamePlayView); // Two-way wiring

        // GameLoop dibuat tapi belum start (start di startGame())
        gameLoop = new GameLoop(gamePresenter, gameStateModel);

        // ========== 5. EVENT ROUTING ==========
        // Route event "gameStart" dari MainMenuPresenter ke Main.startGame()
        mainMenuPresenter.addPropertyChangeListener(evt -> {
            if ("gameStart".equals(evt.getPropertyName())) {
                MainMenuPresenter.GameStartEvent ev =
                    (MainMenuPresenter.GameStartEvent) evt.getNewValue();
                startGame(ev.username(), ev.level());
            }
        });

        // ========== 6. CARD LAYOUT SETUP ==========
        cardPanel.add(mainMenuView, "mainMenu");
        cardPanel.add(gamePlayView, "gamePlay");
        cardLayout.show(cardPanel, "mainMenu"); // Tampilkan menu utama pertama kali

        // Putar musik legal di menu utama sesuai kriteria bonus (+20)
        try {
            com.ecowarrior.audio.SoundManager.getInstance().playBGM("paulyudin-game-game-music-573991");
        } catch (Exception ignored) {} // Fail silently jika audio tidak ada

        mainFrame.setVisible(true); // Show frame

        // Alur pembuka: Muncul popup modal untuk mengisi username -> Done -> Masuk ke menu
        SwingUtilities.invokeLater(() -> {
            mainMenuView.showUserLoginDialog();
        });
    }

    /**
     * Memulai game baru dengan username dan level tertentu.
     * Dipanggil saat user klik PLAY di menu utama (via event gameStart).
     * 
     * @param username nama pemain (dari input dialog login)
     * @param level    level yang dipilih (1=Easy, 2=Normal, 3=Hard/WNK)
     */
    static void startGame(String username, int level) {
        // Stop loop sebelumnya jika ada (misal restart game)
        gameLoop.stop();

        // Configure state DULU agar initSpawnTimers() menemukan level config
        gameStateModel.setCurrentUsername(username);
        gameStateModel.setCurrentLevel(level);
        gameStateModel.startNewGame(username, level); // Reset semua state, clear entities

        // Wire callback kembali ke menu (dipanggil saat game selesai: menang/kalah/space)
        gamePresenter.setOnReturnToMenu(Main::returnToMenu);

        // Init spawn timers (bergantung pada level config yang sudah di-set di atas)
        gamePresenter.initSpawnTimers();

        // Tampilkan game screen dan start loop
        cardLayout.show(cardPanel, "gamePlay"); // Switch ke panel gameplay
        gameLoop = new GameLoop(gamePresenter, gameStateModel); // Fresh loop instance
        gameLoop.start(); // Mulai thread game loop (60 FPS)
        gamePlayView.requestFocusInWindow(); // Fokus untuk keyboard input (WASD, 1-5, dll)
    }

    /**
     * Kembali ke menu utama setelah game selesai (menang/kalah/space).
     * Cek kuorum achievement, load leaderboard, putar BGM menu.
     */
    static void returnToMenu() {
        gameLoop.stop(); // Hentikan game loop thread
        
        // Cek apakah kuorum tercapai untuk unlock level berikutnya
        if (gameStateModel.isKuorumAchieved()) {
            mainMenuView.checkAndUnlockNextLevel(gameStateModel.getCurrentUsername(), gameStateModel.getCurrentLevel());
        }
        mainMenuView.loadLeaderboard(); // Refresh leaderboard dari DB
        cardLayout.show(cardPanel, "mainMenu"); // Switch ke panel menu
        mainMenuView.setPlayButtonEnabled(true); // Enable tombol PLAY
        
        // Putar BGM menu utama
        try {
            com.ecowarrior.audio.SoundManager.getInstance().playBGM("paulyudin-game-game-music-573991");
        } catch (Exception ignored) {}
    }

    /**
     * Tampilkan dialog pengaturan audio (BGM/SFX volume, mute).
     * Dipanggil dari SettingsDialog via MainMenuPresenter.
     */
    public static void showSettingsDialog() {
        SettingsDialog dlg = new SettingsDialog(mainFrame, gamePresenter, gameStateModel);
        dlg.setVisible(true);
    }

    /**
     * Handler saat user klik tombol close (X) di JFrame.
     * Tampilkan konfirmasi, lalu shutdown bersih: stop loop, audio, DB, exit.
     */
    private static void onWindowClosing() {
        int r = JOptionPane.showConfirmDialog(mainFrame,
            "Yakin ingin keluar?", "Keluar", JOptionPane.YES_NO_OPTION);
        if (r == JOptionPane.YES_OPTION) {
            gameLoop.stop(); // Hentikan game loop thread
            try { com.ecowarrior.audio.SoundManager.getInstance().shutdown(); } catch (Exception ignored) {}
            DatabaseConnection.getInstance().close(); // Tutup koneksi SQLite
            mainFrame.dispose(); // Dispose frame resources
            System.exit(0); // Exit aplikasi
        }
    }

    /**
     * Membuat icon aplikasi custom (32x32) berwarna ungu dengan teks "EW".
     * Digunakan untuk JFrame.setIconImage().
     * 
     * @return Image icon custom
     */
    private static Image createAppIcon() {
        BufferedImage icon = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = icon.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        // Background ungu bulat
        g.setColor(new Color(0x884052)); g.fillRoundRect(2, 2, 28, 28, 6, 6);
        // Teks "EW" putih
        g.setColor(Color.WHITE); g.setFont(new Font("SansSerif", Font.BOLD, 16));
        g.drawString("EW", 5, 22);
        g.dispose(); // Cleanup graphics resources
        return icon;
    }
}