package com.ecowarrior.audio;

import javax.sound.sampled.*;
import java.io.File;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * SoundManager — memuat dan memutar audio WAV via javax.sound.sampled.
 * Singleton thread-safe. BGM di-loop; SFX memakai Clip tersendiri.
 * 
 * Features:
 * - Preload SFX ke memory (byte[]) untuk latency nol saat diputar
 * - Procedural audio generation untuk SFX yang sangat sering dipicu (deploy, extinguish, enemy_defeat, gavel_tap)
 * - Volume control (BGM & SFX terpisah) via FloatControl.MASTER_GAIN
 * - Mute toggle
 * - Dynamic audio directory resolution (portable across OS & JAR)
 */
public class SoundManager {
    private static volatile SoundManager instance;

    // Cache SFX: name -> raw PCM bytes (44.1kHz, 16-bit, stereo)
    private final Map<String, byte[]> sfxCache = new ConcurrentHashMap<>();
    
    // BGM state
    private Clip bgmClip;
    private String currentBgmTrack = null;
    private float bgmVolume = 0.7f;
    private float sfxVolume = 0.8f;
    private boolean muted = false;

    private static File baseAudioDir = null;

    /**
     * Menyelesaikan direktori audio assets secara dinamis dan portabel di berbagai OS (Linux, Windows, macOS).
     * Mencari: ./assets/audio, ../assets/audio, dari user.dir, dari code source location.
     * @return File direktori audio
     */
    public static File getAudioDirectory() {
        if (baseAudioDir != null && baseAudioDir.isDirectory()) {
            return baseAudioDir;
        }

        String[] candidates = {
            "assets" + File.separator + "audio",
            "assets/audio",
            ".." + File.separator + "assets" + File.separator + "audio",
            "../assets/audio"
        };

        for (String c : candidates) {
            File f = new File(c);
            if (f.isDirectory()) {
                baseAudioDir = f;
                return baseAudioDir;
            }
            File fromUserDir = new File(System.getProperty("user.dir", "."), c);
            if (fromUserDir.isDirectory()) {
                baseAudioDir = fromUserDir;
                return baseAudioDir;
            }
        }

        try {
            File codeLoc = new File(SoundManager.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            File parent = codeLoc.isDirectory() ? codeLoc : codeLoc.getParentFile();
            File f = new File(parent, "assets" + File.separator + "audio");
            if (f.isDirectory()) {
                baseAudioDir = f;
                return baseAudioDir;
            }
            File parentParent = parent.getParentFile();
            if (parentParent != null) {
                File f2 = new File(parentParent, "assets" + File.separator + "audio");
                if (f2.isDirectory()) {
                    baseAudioDir = f2;
                    return baseAudioDir;
                }
            }
        } catch (Exception ignored) {}

        baseAudioDir = new File("assets" + File.separator + "audio");
        return baseAudioDir;
    }

    private SoundManager() {
        preloadAudioFiles();
    }

    public static SoundManager getInstance() {
        if (instance == null) {
            synchronized (SoundManager.class) {
                if (instance == null) instance = new SoundManager();
            }
        }
        return instance;
    }

    /**
     * Preload semua file audio WAV ke memory (byte[]).
     * File-file ini diputar sering & butuh latency minimal.
     * Procedural audio digenerate untuk SFX ultra-sering (deploy, extinguish, enemy_defeat, gavel_tap).
     */
    private void preloadAudioFiles() {
        preloadFile("menang",         "menang.wav");
        preloadFile("kalah",          "kalah.wav");
        preloadFile("dapat_gelar",    "dapat_gelar.wav");
        preloadFile("buff_activate",  "dapat_gelar.wav");
        preloadFile("undian_menang",  "undian_setelah_menang.wav");
        preloadFile("undian_gagal",   "gagal_setelah_undian.wav");
        preloadFile("gavel_success",  "undian_setelah_menang.wav");
        preloadFile("gavel_fail",     "gagal_setelah_undian.wav");
        preloadFile("rusuh",          "rusuh.wav");
        preloadFile("collision",      "rusuh.wav");
        preloadFile("click",          "suara_click.wav");

        // Procedural audio untuk efek yang sangat sering dipicu agar responsif & tanpa delay file I/O
        addProceduralDeploy("deploy");
        addProceduralExtinguish("extinguish");
        addProceduralDefeat("enemy_defeat");
        addProceduralGavel("gavel_tap");
    }

    /**
     * Load single WAV file, konversi ke PCM 44.1kHz 16-bit stereo, simpan ke cache.
     * @param name        key di cache (e.g., "click")
     * @param relativePath path relatif dari audio directory (e.g., "suara_click.wav")
     */
    private void preloadFile(String name, String relativePath) {
        String cleanPath = relativePath.replace('/', File.separatorChar);
        File f = new File(getAudioDirectory(), cleanPath);
        if (!f.exists()) {
            f = new File(relativePath);
        }
        if (!f.exists()) return;
        try {
            AudioInputStream raw = AudioSystem.getAudioInputStream(f);
            AudioFormat pcm = new AudioFormat(
                AudioFormat.Encoding.PCM_SIGNED, 44100, 16, 2, 4, 44100, false);
            AudioInputStream converted = AudioSystem.getAudioInputStream(pcm, raw);
            byte[] data = converted.readAllBytes();
            sfxCache.put(name, data);
            converted.close();
            raw.close();
        } catch (Exception e) {
            System.err.println("[SoundManager] Warning loading " + relativePath + ": " + e.getMessage());
        }
    }

    /**
     * Procedural: Nada orasi/trompet pelepasan (chord naik).
     * Pitch sweep 350->750Hz, envelope exp decay.
     */
    private void addProceduralDeploy(String name) {
        int rate = 44100;
        int durationMs = 180;
        int samples = rate * durationMs / 1000;
        byte[] buf = new byte[samples * 4]; // 16-bit stereo = 4 bytes/sample
        for (int i = 0; i < samples; i++) {
            double t = (double) i / rate;
            double freq = 350 + (t * 400); // pitch sweep up
            double env = Math.exp(-t * 8);
            double v = Math.sin(2 * Math.PI * freq * t) * env * 0.35;
            short s = (short) (v * Short.MAX_VALUE);
            int off = i * 4;
            buf[off] = (byte) (s & 0xFF);
            buf[off + 1] = (byte) ((s >> 8) & 0xFF);
            buf[off + 2] = buf[off];
            buf[off + 3] = buf[off + 1];
        }
        sfxCache.put(name, buf);
    }

    /**
     * Procedural: Desisan air memadamkan gas (noise + filtered hiss).
     * White noise dengan envelope sine-shaped.
     */
    private void addProceduralExtinguish(String name) {
        int rate = 44100;
        int durationMs = 250;
        int samples = rate * durationMs / 1000;
        byte[] buf = new byte[samples * 4];
        java.util.Random rnd = new java.util.Random(42); // Fixed seed untuk deterministik
        for (int i = 0; i < samples; i++) {
            double t = (double) i / rate;
            double env = (1.0 - (double) i / samples) * Math.sin(Math.PI * i / samples);
            double noise = (rnd.nextDouble() * 2.0 - 1.0) * env * 0.3;
            short s = (short) (noise * Short.MAX_VALUE);
            int off = i * 4;
            buf[off] = (byte) (s & 0xFF);
            buf[off + 1] = (byte) ((s >> 8) & 0xFF);
            buf[off + 2] = buf[off];
            buf[off + 3] = buf[off + 1];
        }
        sfxCache.put(name, buf);
    }

    /**
     * Procedural: Efek ketukan mundur musuh (thud punch).
     * Sine wave freq turun eksponensial 180Hz->0, envelope cepat.
     */
    private void addProceduralDefeat(String name) {
        int rate = 44100;
        int durationMs = 200;
        int samples = rate * durationMs / 1000;
        byte[] buf = new byte[samples * 4];
        for (int i = 0; i < samples; i++) {
            double t = (double) i / rate;
            double freq = 180 * Math.exp(-t * 15);
            double env = Math.exp(-t * 12);
            double v = Math.sin(2 * Math.PI * freq * t) * env * 0.45;
            short s = (short) (v * Short.MAX_VALUE);
            int off = i * 4;
            buf[off] = (byte) (s & 0xFF);
            buf[off + 1] = (byte) ((s >> 8) & 0xFF);
            buf[off + 2] = buf[off];
            buf[off + 3] = buf[off + 1];
        }
        sfxCache.put(name, buf);
    }

    /**
     * Procedural: Ketukan palu sidang (gavel).
     * Dual sine 220Hz + 440Hz dengan envelope sangat cepat.
     */
    private void addProceduralGavel(String name) {
        int rate = 44100;
        int durationMs = 300;
        int samples = rate * durationMs / 1000;
        byte[] buf = new byte[samples * 4];
        for (int i = 0; i < samples; i++) {
            double t = (double) i / rate;
            double v = (Math.sin(2 * Math.PI * 220 * t) * 0.5 + Math.sin(2 * Math.PI * 440 * t) * 0.3) * Math.exp(-t * 20);
            short s = (short) (v * Short.MAX_VALUE);
            int off = i * 4;
            buf[off] = (byte) (s & 0xFF);
            buf[off + 1] = (byte) ((s >> 8) & 0xFF);
            buf[off + 2] = buf[off];
            buf[off + 3] = buf[off + 1];
        }
        sfxCache.put(name, buf);
    }

    /**
     * Putar SFX dari cache (non-blocking, auto-close on STOP).
     * Menciptakan Clip baru tiap play untuk overlapping sounds.
     * @param name key di sfxCache
     */
    public void playSFX(String name) {
        if (muted) return;
        byte[] data = sfxCache.get(name);
        if (data == null) return;
        try {
            AudioFormat fmt = new AudioFormat(
                AudioFormat.Encoding.PCM_SIGNED, 44100, 16, 2, 4, 44100, false);
            DataLine.Info info = new DataLine.Info(Clip.class, fmt);
            Clip clip = (Clip) AudioSystem.getLine(info);
            clip.open(fmt, data, 0, data.length);
            applyGain(clip, sfxVolume);
            clip.addLineListener(e -> {
                if (e.getType() == LineEvent.Type.STOP) clip.close();
            });
            clip.start();
        } catch (Exception ignored) {}
    }

    /**
     * Putar BGM (looping). Hanya 1 BGM clip aktif sekaligus.
     * Jika track sama sudah diputar, skip (no restart).
     * @param filename nama file di assets/audio/bgm/ atau assets/audio/
     */
    public synchronized void playBGM(String filename) {
        if (muted) return;
        if (bgmClip != null && bgmClip.isRunning() && filename.equals(currentBgmTrack)) {
            return; // Sedang memainkan track yang sama, jangan interupsi
        }
        stopBGM();
        currentBgmTrack = filename;

        File base = getAudioDirectory();
        File f = new File(base, "bgm" + File.separator + filename + ".wav");
        if (!f.exists()) f = new File(base, filename + ".wav");
        if (!f.exists()) return;

        try {
            AudioInputStream raw = AudioSystem.getAudioInputStream(f);
            AudioFormat pcm = new AudioFormat(
                AudioFormat.Encoding.PCM_SIGNED, 44100, 16, 2, 4, 44100, false);
            AudioInputStream conv = AudioSystem.getAudioInputStream(pcm, raw);
            bgmClip = AudioSystem.getClip();
            bgmClip.open(conv);
            applyGain(bgmClip, bgmVolume);
            bgmClip.loop(Clip.LOOP_CONTINUOUSLY);
            bgmClip.start();
        } catch (Exception e) {
            System.err.println("[SoundManager] BGM error: " + e.getMessage());
        }
    }

    public synchronized void stopBGM() {
        if (bgmClip != null) {
            try {
                bgmClip.stop();
                bgmClip.close();
            } catch (Exception ignored) {}
            bgmClip = null;
        }
        currentBgmTrack = null;
    }

    public void setBGMGain(float volume) {
        bgmVolume = clamp(volume);
        if (bgmClip != null) applyGain(bgmClip, bgmVolume);
    }

    public void setSFXVolume(float volume) {
        sfxVolume = clamp(volume);
    }

    public void setMuted(boolean m) {
        muted = m;
        if (m) stopBGM();
        else if (currentBgmTrack != null) playBGM(currentBgmTrack);
    }

    public boolean isMuted()    { return muted; }
    public float getBGMVolume() { return bgmVolume; }
    public float getSFXVolume() { return sfxVolume; }

    public void shutdown() {
        stopBGM();
        sfxCache.clear();
    }

    /**
     * Apply volume gain ke Clip via FloatControl.MASTER_GAIN (decibel).
     * Linear volume 0.0-1.0 dikonversi ke dB: 20 * log10(volume).
     * Clamp ke range control (min/max dB).
     */
    private void applyGain(Clip clip, float linearVolume) {
        if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
            FloatControl gain = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
            float dB = (linearVolume > 0.0001f)
                ? (float) (20.0 * Math.log10(linearVolume))
                : gain.getMinimum();
            gain.setValue(Math.max(gain.getMinimum(), Math.min(gain.getMaximum(), dB)));
        }
    }

    private float clamp(float v) {
        return Math.max(0f, Math.min(1f, v));
    }
}