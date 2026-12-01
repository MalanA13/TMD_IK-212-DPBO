package com.ecowarrior.engine;

import com.ecowarrior.model.GameStateModel;
import com.ecowarrior.presenter.GamePresenter;

/**
 * Game Loop - Thread Runnable 60 FPS (Fixed Timestep).
 * Berjalan di thread latar belakang terpisah dari EDT Swing.
 *
 * Pola fixed-timestep: accumulate sisa waktu di delta, lakukan update logika
 * satu slot 16 ms per iterasi, lalu minta repaint setiap frame render.
 * 
 * Keuntungan fixed timestep:
 * - Deterministik: game logic konsisten di semua hardware
 * - Mencegah "spiral of death" dengan MAX_UPDATES guard
 * - Decouple logic update (16ms) dari render (variable)
 */
public class GameLoop implements Runnable {
    // ========== DEPENDENCIES ==========
    
    // Presenter untuk memanggil update logika game (collision, spawn, AI, dll)
    private final GamePresenter presenter;
    // Model state game untuk akses kondisi running/paused
    private final GameStateModel gameStateModel;

    // ========== THREAD CONTROL ==========
    
    // Flag kontrol loop (volatile untuk visibility antar thread main & game loop)
    private volatile boolean running;
    // Referensi thread game loop (untuk join/interrupt saat stop)
    private Thread gameThread;

    // ========== TIMING CONSTANTS ==========
    
    // Target nanodetik per frame @ 60 FPS = 1_000_000_000 / 60 ≈ 16.67ms
    private static final long NS_PER_FRAME  = 1_000_000_000L / 60;
    // Fixed logic step dalam milidetik (untuk presenter.update())
    private static final long MS_PER_UPDATE = 16L;
    // Skip guard: max update per frame untuk mencegah spiral of death
    // Jika lag > 5 frames, reset lag agar game tidak freeze total
    private static final int  MAX_UPDATES   = 5;

    /**
     * Konstruktor GameLoop.
     * 
     * @param presenter      GamePresenter untuk memanggil update() tiap logic step
     * @param gameStateModel Model state untuk cek running/paused flag
     */
    public GameLoop(GamePresenter presenter, GameStateModel gameStateModel) {
        this.presenter      = presenter;
        this.gameStateModel = gameStateModel;
    }

    /**
     * Memulai game loop di thread baru (daemon).
     * Jika sudah running, tidak melakukan apa-apa (idempotent).
     * Thread daemon agar tidak mencegah JVM exit saat main thread selesai.
     */
    public void start() {
        if (running) return; // Sudah running, skip
        running = true;
        gameThread = new Thread(this, "GameLoop"); // Named thread untuk debugging
        gameThread.setDaemon(true); // Daemon: tidak block JVM exit
        gameThread.start(); // Mulai thread -> panggil run()
    }

    /**
     * Menghentikan game loop dengan aman.
     * Set flag running=false, interrupt thread, dan join dengan timeout 1 detik.
     * Preserve interrupt status jika di-interrupt saat join.
     */
    public void stop() {
        running = false; // Signal loop untuk keluar
        if (gameThread != null) {
            gameThread.interrupt(); // Interrupt sleep jika sedang tidur
            try { gameThread.join(1000); } catch (InterruptedException e) {
                Thread.currentThread().interrupt(); // Preserve interrupt status
            }
        }
    }

    /**
     * Main loop thread - dijalankan oleh thread "GameLoop".
     * Fixed timestep pattern:
     * 1. Accumulate lag (delta time) dalam nanodetik
     * 2. Konsumsi lag per slice 16ms (MS_PER_UPDATE) memanggil presenter.update()
     * 3. Render: minta view repaint di EDT
     * 4. Sleep sisa waktu frame untuk cap 60 FPS
     */
    @Override
    public void run() {
        long previous = System.nanoTime(); // Waktu frame sebelumnya (nanodetik)
        long lag      = 0L;                // Akumulasi nanodetik yang belum dikonsumsi

        while (running) {
            // ---------- CALCULATE DELTA TIME ----------
            long current = System.nanoTime();
            long elapsed = current - previous; // Delta time frame ini (ns)
            previous = current;
            lag += elapsed;                    // Tambah ke lag accumulator

            // ---------- FIXED-STEP UPDATES ----------
            // Konsumsi lag per slice 16ms (MS_PER_UPDATE)
            int updates = 0;
            while (lag >= NS_PER_FRAME && updates < MAX_UPDATES) {
                presenter.update(MS_PER_UPDATE); // Update logika game (16ms step)
                lag -= NS_PER_FRAME;
                updates++;
            }
            
            // Spiral of death guard: jika lag terlalu besar, reset agar tidak freeze
            // Terjadi saat game terlalu lambat (lag > 5 frames = 80ms)
            if (lag > MAX_UPDATES * NS_PER_FRAME) {
                lag = 0L; // Hindari akumulasi lag spiral-of-death saat beban tinggi
            }

            // ---------- RENDER ----------
            // Minta view repaint di EDT (Event Dispatch Thread) via SwingUtilities.invokeLater
            presenter.requestRepaint();

            // ---------- SLEEP FOR 60 FPS CAP ----------
            // Sleep sisa waktu frame untuk cap 60 FPS
            long frameEnd  = System.nanoTime();
            long sleepNs   = NS_PER_FRAME - (frameEnd - current); // Sisa budget frame (ns)
            if (sleepNs > 1_000_000L) { // Hanya sleep jika > 1 ms (hindari busy-wait)
                try {
                    Thread.sleep(sleepNs / 1_000_000L); // Sleep dalam milidetik
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt(); // Preserve interrupt
                    break; // Keluar loop jika di-interrupt (shutdown)
                }
            }
        }
    }

    /**
     * Cek apakah game loop sedang berjalan.
     * 
     * @return true jika running, false jika stopped
     */
    public boolean isRunning() { return running; }
}