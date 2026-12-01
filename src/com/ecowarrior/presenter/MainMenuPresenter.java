package com.ecowarrior.presenter;

import com.ecowarrior.Main;
import com.ecowarrior.audio.SoundManager;
import com.ecowarrior.model.GameStateModel;
import com.ecowarrior.model.database.AchievementDao;
import com.ecowarrior.model.database.AchievementData;
import com.ecowarrior.model.database.DatabaseConnection;
import com.ecowarrior.view.MainMenuView;

import javax.swing.*;
import java.beans.PropertyChangeListener;
import java.beans.PropertyChangeSupport;
import java.util.concurrent.CompletableFuture;

/**
 * MainMenuPresenter — menangani input username, load data DB, routing ke game.
 * 
 * Flow:
 * 1. User klik PLAY -> onPlayClicked(username, level)
 * 2. Validasi username, insert user baru ke DB jika belum ada (ASYNC)
 * 3. Fire PropertyChangeEvent "gameStart" -> Main.startGame()
 * 4. Settings -> delegate ke Main.showSettingsDialog()
 * 5. Quit -> close DB, shutdown audio, System.exit(0)
 */
public class MainMenuPresenter {
    private final MainMenuView  view;
    private final GameStateModel model;
    private final AchievementDao dao;
    private SoundManager soundManager;

    private final PropertyChangeSupport pcs = new PropertyChangeSupport(this);

    public MainMenuPresenter(MainMenuView view, GameStateModel model, AchievementDao dao) {
        this.view  = view;
        this.model = model;
        this.dao   = dao;
        try { soundManager = SoundManager.getInstance(); } catch (Exception ignored) {}
    }

    /**
     * Handler klik PLAY dari MainMenuView.
     * Validasi username (trim, tidak kosong, max 100 chars).
     * Insert user baru ke DB jika belum exists (ASYNC).
     * Disable play button, fire "gameStart" event dengan GameStartEvent record.
     */
    public void onPlayClicked(String username, int level) {
        // Trim & validasi
        final String finalUsername = username.trim();
        final int finalLevel = level;
        if (finalUsername.isEmpty()) {
            view.showStatus("Username tidak boleh kosong!", true);
            return;
        }
        if (finalUsername.length() > 100) {
            view.showStatus("Username maksimal 100 karakter!", true);
            return;
        }

        // Buat user baru jika belum ada (ASYNC)
        view.setPlayButtonEnabled(false);
        view.showStatus("Memeriksa database...", false);
        playSound("click");

        // Check user exists ASYNC — gunakan metode async langsung (bukan .get() di dalam supplyAsync)
        // supplyAsync(dao.sync) memblokir thread ForkJoinPool sambil menunggu DB-Executor
        // sehingga freeze/deadlock saat common pool habis. Pakai userExistsAsync() langsung.
        dao.userExistsAsync(finalUsername)
            .thenCompose(exists -> {
                if (!exists) {
                    return dao.insertUserAsync(finalUsername).thenApply(v -> true);
                }
                return CompletableFuture.completedFuture(false);
            })
            .thenAccept(created -> {
                // Fire event on EDT
                SwingUtilities.invokeLater(() -> {
                    view.setPlayButtonEnabled(false);
                    view.showStatus("Memulai game...", false);
                    pcs.firePropertyChange("gameStart", null, new GameStartEvent(finalUsername, finalLevel));
                });
            })
            .exceptionally(ex -> {
                SwingUtilities.invokeLater(() -> {
                    view.setPlayButtonEnabled(true);
                    view.showStatus("Error database: " + ex.getMessage(), true);
                });
                return null;
            });
    }

    /**
     * Handler klik Settings -> delegate ke Main.showSettingsDialog().
     * Main punya referensi JFrame untuk parent dialog.
     */
    public void onSettingsClicked(MainMenuView view) {
        playSound("click");
        Main.showSettingsDialog();
    }

    /**
     * Handler klik Quit -> close DB, shutdown audio, exit.
     */
    public void onQuitClicked() {
        playSound("click");
        DatabaseConnection.getInstance().close();
        if (soundManager != null) soundManager.shutdown();
        System.exit(0);
    }

    private void playSound(String name) {
        if (soundManager != null) {
            try { soundManager.playSFX(name); } catch (Exception ignored) {}
        }
    }

    // Passthrough audio settings untuk SettingsDialog yang belum ada GamePresenter
    public float getBGMVolume() { return soundManager != null ? soundManager.getBGMVolume() : 0.7f; }
    public float getSFXVolume() { return soundManager != null ? soundManager.getSFXVolume() : 0.8f; }
    public boolean isMuted()    { return soundManager != null && soundManager.isMuted(); }
    public void setBGMVolume(float v) { if (soundManager != null) soundManager.setBGMGain(v); }
    public void setSFXVolume(float v) { if (soundManager != null) soundManager.setSFXVolume(v); }
    public void setMuted(boolean m)   { if (soundManager != null) soundManager.setMuted(m); }
    public void muteAll(boolean m)    { setMuted(m); }

    public void addPropertyChangeListener(PropertyChangeListener l)    { pcs.addPropertyChangeListener(l); }
    public void removePropertyChangeListener(PropertyChangeListener l) { pcs.removePropertyChangeListener(l); }

    /** Event membawa username + level pilihan pemain. */
    public record GameStartEvent(String username, int level) {}
}