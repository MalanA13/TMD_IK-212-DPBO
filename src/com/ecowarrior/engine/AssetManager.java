package com.ecowarrior.engine;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/**
 * Memuat gambar dari folder assets. Cache menyimpan satu objek per file
 * supaya banyak entity memakai gambar yang sama (flyweight pattern).
 *
 * Mendukung animasi frame-based (nama_0, nama_1, nama_2) dan single image.
 * Scaling cache menghindari resize berulang di render loop.
 */
public final class AssetManager {
    // Singleton instance (double-checked locking)
    private static volatile AssetManager instance;
    // Direktori base assets/images (diresolusi dinamis)
    private static File baseImagesDir = null;
    // Cache gambar asli: key -> BufferedImage
    private final Map<String, BufferedImage> images = new HashMap<>();
    // Cache gambar yang sudah di-scale: key_widthxheight -> BufferedImage
    private final Map<String, BufferedImage> scaledCache = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Menyelesaikan direktori gambar secara dinamis dan portabel di berbagai OS (Linux, Windows, macOS).
     * Tidak mengandalkan hardcoded path, mencari di current dir, parent dir, dan lokasi code source.
     * @return File direktori assets/images yang valid
     */
    public static File getImagesDirectory() {
        // Return cached jika sudah resolve
        if (baseImagesDir != null && baseImagesDir.isDirectory()) {
            return baseImagesDir;
        }

        // Kandidat path relatif umum
        String[] candidates = {
            "assets" + File.separator + "images",
            "assets/images",
            ".." + File.separator + "assets" + File.separator + "images",
            "../assets/images"
        };

        // Cek kandidat relatif ke current working directory
        for (String c : candidates) {
            File f = new File(c);
            if (f.isDirectory()) {
                baseImagesDir = f;
                return baseImagesDir;
            }
            // Juga cek dari user.dir (working directory JVM)
            File fromUserDir = new File(System.getProperty("user.dir", "."), c);
            if (fromUserDir.isDirectory()) {
                baseImagesDir = fromUserDir;
                return baseImagesDir;
            }
        }

        // Fallback: resolve dari lokasi class file (untuk JAR/IDE)
        try {
            File codeLoc = new File(AssetManager.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            File parent = codeLoc.isDirectory() ? codeLoc : codeLoc.getParentFile();
            File f = new File(parent, "assets" + File.separator + "images");
            if (f.isDirectory()) {
                baseImagesDir = f;
                return baseImagesDir;
            }
            // Coba parent of parent (target/classes -> project root)
            File parentParent = parent.getParentFile();
            if (parentParent != null) {
                File f2 = new File(parentParent, "assets" + File.separator + "images");
                if (f2.isDirectory()) {
                    baseImagesDir = f2;
                    return baseImagesDir;
                }
            }
        } catch (Exception ignored) {}

        // Last resort: default path (akan return null di read jika tidak ada)
        baseImagesDir = new File("assets" + File.separator + "images");
        return baseImagesDir;
    }

    /**
     * Private constructor - preload semua assets game saat instance pertama dibuat.
     * Memuat sprite pasukan, musuh, efek, bangunan, props, UI, markas.
     */
    private AssetManager() {
        // === PASUKAN MAHASISWA (4 tipe x 2 arah x 3 frame) ===
        loadFrames("barisan_muda_up",   "pasukan/barisan_muda_up",   3);
        loadFrames("barisan_muda_down", "pasukan/barisan_muda_down", 3);
        loadFrames("pengendara_up",     "pasukan/pengendara_up",     3);
        loadFrames("pengendara_down",   "pasukan/pengendara_down",   3);
        loadFrames("tim_redam_up",      "pasukan/tim_redam_up",      3);
        loadFrames("tim_redam_down",    "pasukan/tim_redam_down",    3);
        loadFrames("barisan_kampus_up", "pasukan/barisan_kampus_up", 3);
        loadFrames("barisan_kampus_down","pasukan/barisan_kampus_down",3);
        loadFrames("suara_tajam_up",    "pasukan/suara_tajam_up",    3);
        loadFrames("suara_tajam_down",  "pasukan/suara_tajam_down",  3);

        // === MUSUH / LAWAN (7 tipe x 2 arah x 3 frame) ===
        loadFrames("tameng_up",       "lawan/tameng_up",       3);
        loadFrames("tameng_down",     "lawan/tameng_down",     3);
        loadFrames("tongkat_up",      "lawan/tongkat_up",      3);
        loadFrames("tongkat_down",    "lawan/tongkat_down",    3);
        loadFrames("preman_up",       "lawan/preman_up",       3);
        loadFrames("preman_down",     "lawan/preman_down",     3);
        loadFrames("penyamar_up",     "lawan/penyamar_up",     3);
        loadFrames("penyamar_down",   "lawan/penyamar_down",   3);
        loadFrames("penembak_up",     "lawan/penembak_up",     3);
        loadFrames("penembak_down",   "lawan/penembak_down",   3);
        loadFrames("mobil_semprot_up","lawan/mobil_semprot_up",3);
        loadFrames("mobil_semprot_down","lawan/mobil_semprot_down",3);

        // === EFEK VISUAL ===
        loadFrames("kabut_pedih",     "efek/kabut_pedih",     3);
        loadFrames("gelombang_orasi", "efek/gelombang_orasi", 3);
        loadSingle("debu",            "efek/debu");
        // Effect frames untuk ledakan/damage
        String[] effects = {
            "effect_01", "effect_02", "effect_03_a", "effect_03_b",
            "effect_04", "effect_05", "effect_06", "effect_07", "effect_08"
        };
        for (String eff : effects) loadSingle(eff, "efek/" + eff);

        // === PERTahanan / TURRET ===
        loadFrames("pos_suara",       "pertahanan/pos_suara",       3);
        loadSingle("pos_suara_mati",  "pertahanan/pos_suara_mati");

        // === BANGUNAN KOTA (7 tipe x 3 variasi: kiri, kanan, depan) ===
        String[] buildings = {
            "ruko_toko", "ruko_apotek", "rumah_warga", "balai_kota",
            "gedung_sidang_besar", "musala", "warung"
        };
        for (String building : buildings) {
            loadSingle(building + "_kiri",  "bangunan/" + building + "_kiri");
            loadSingle(building + "_kanan", "bangunan/" + building + "_kanan");
            loadSingle(building + "_depan", "bangunan/" + building + "_depan");
        }

        // === MARKAS / GERBANG ===
        loadSingle("gerbang_istana",  "markas/gerbang_istana");
        loadSingle("markas_level1",   "markas/level1_simpang_kampus");
        loadSingle("markas_level2",   "markas/level2_gedung_sidang");

        // === PROPS PERKOTAAN ===
        String[] props = {
            "pohon_kelapa", "pohon_pisang", "pohon_rindang", "tiang_listrik",
            "baliho_reformasi", "gapura_konoha", "lampu_jalan", "barikade_kawat",
            "karung_pasir", "prop_01", "prop_02", "prop_03", "prop_04", "prop_05",
            "prop_06", "prop_07"
        };
        for (String prop : props) loadSingle(prop, "prop/" + prop);

        // === WORLD ART: distant architectural silhouettes and environment dressing ===
        for (int i = 1; i <= 5; i++) {
            String id = String.format("%02d", i);
            loadSingle("world_building_" + id, "world/buildings/building_" + id);
        }
        for (int i = 1; i <= 9; i++) {
            String id = String.format("%02d", i);
            loadSingle("world_environment_" + id, "world/environment/environment_" + id);
        }
        for (int i = 1; i <= 7; i++) {
            String id = String.format("%02d", i);
            loadSingle("world_prop_" + id, "world/props/prop_" + id);
        }

        // === UI ASSETS (menu, HUD, badges, ornamen) ===
        String[] ui = {
            "frame_main", "title_banner", "panel_cream", "bar_dark", "rank_row_1",
            "rank_row_2", "rank_row_3", "badge_1", "badge_2", "badge_3",
            "badge_empty", "icon_trophy", "icon_star", "icon_globe", "icon_friends",
            "btn_prev", "btn_next", "btn_close", "orn_wing_gold", "orn_crown_gold",
            "orn_diamond_red", "orn_flourish_gold", "cloud_large", "cloud_small",
            "roof_piece", "slot_small_a", "slot_small_b", "panel_header_body"
        };
        for (String name : ui) loadSingle(name, "ui/" + name);
    }

    /**
     * Get singleton instance (thread-safe double-checked locking).
     * @return AssetManager instance
     */
    public static AssetManager getInstance() {
        if (instance == null) {
            synchronized (AssetManager.class) {
                if (instance == null) instance = new AssetManager();
            }
        }
        return instance;
    }

    /**
     * Ambil gambar asli dari cache by key.
     * @param key nama asset (mis: "barisan_muda_up_0")
     * @return BufferedImage atau null jika tidak ditemukan
     */
    public BufferedImage getImage(String key) {
        return images.get(key);
    }

    /**
     * Ambil array frame animasi dari cache.
     * Key format: baseName_0, baseName_1, ..., baseName_{frameCount-1}
     * @param baseName nama dasar (mis: "barisan_muda_up")
     * @param frameCount jumlah frame (biasanya 3)
     * @return array BufferedImage[frameCount], elemen bisa null jika file tidak ada
     */
    public BufferedImage[] getAnimationFrames(String baseName, int frameCount) {
        BufferedImage[] frames = new BufferedImage[frameCount];
        for (int i = 0; i < frameCount; i++) frames[i] = images.get(baseName + "_" + i);
        return frames;
    }

    /**
     * Ambil gambar versi scaled (cached).
     * Jika ukuran sama dengan asli, return asli tanpa copy.
     * Menggunakan NEAREST_NEIGHBOR untuk pixel art crisp.
     * @param key    nama asset
     * @param width  target width
     * @param height target height
     * @return scaled BufferedImage atau null
     */
    public BufferedImage getScaledImage(String key, int width, int height) {
        if (key == null || width <= 0 || height <= 0) return null;
        String cacheKey = key + "_" + width + "x" + height;
        BufferedImage cached = scaledCache.get(cacheKey);
        if (cached != null) return cached;

        BufferedImage source = images.get(key);
        if (source == null) return null;

        // Jika ukuran sumber sudah sama persis dengan target, hindari alokasi dan resize
        if (source.getWidth() == width && source.getHeight() == height) {
            scaledCache.put(cacheKey, source);
            return source;
        }

        BufferedImage result = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = result.createGraphics();
        // NEAREST_NEIGHBOR = crisp pixel art, no blur
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
            RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.drawImage(source, 0, 0, width, height, null);
        g.dispose();
        scaledCache.put(cacheKey, result);
        return result;
    }

    /** Shortcut alias untuk getScaledImage. */
    public BufferedImage scaled(String key, int width, int height) {
        return getScaledImage(key, width, height);
    }

    /**
     * Load multiple frame files: basePath_0.png, basePath_1.png, ...
     * @param baseName key di cache (mis: "barisan_muda_up")
     * @param basePath path relatif tanpa ekstensi dan index (mis: "pasukan/barisan_muda_up")
     * @param frameCount jumlah frame
     */
    private void loadFrames(String baseName, String basePath, int frameCount) {
        for (int i = 0; i < frameCount; i++) {
            images.put(baseName + "_" + i, read(basePath + "_" + i + ".png"));
        }
    }

    /**
     * Load single image file: path.png
     * @param name key di cache
     * @param path path relatif tanpa ekstensi
     */
    private void loadSingle(String name, String path) {
        images.put(name, read(path + ".png"));
    }

    /**
     * Baca file gambar dari disk atau resource stream (fallback untuk JAR).
     * Konversi ke TYPE_INT_ARGB untuk rendering konsisten.
     * @param relativePath path relatif dari assets/images/
     * @return BufferedImage ARGB atau null jika gagal
     */
    private BufferedImage read(String relativePath) {
        // Normalisasi separator path untuk OS
        String cleanPath = relativePath.replace('/', File.separatorChar);
        File file = new File(getImagesDirectory(), cleanPath);
        if (!file.isFile()) {
            // Fallback resource stream jika dikemas ke JAR
            try {
                String resourcePath = "/assets/images/" + relativePath.replace('\\', '/');
                java.io.InputStream stream = getClass().getResourceAsStream(resourcePath);
                if (stream != null) {
                    BufferedImage image = ImageIO.read(stream);
                    stream.close();
                    if (image != null) {
                        BufferedImage argb = new BufferedImage(
                            image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);
                        Graphics2D g = argb.createGraphics();
                        g.drawImage(image, 0, 0, null);
                        g.dispose();
                        return argb;
                    }
                }
            } catch (Exception ignored) {}

            System.err.println("[AssetManager] Not found: " + file.getPath());
            return null;
        }
        try {
            BufferedImage image = ImageIO.read(file);
            if (image == null) return null;
            // Konversi ke ARGB untuk konsistensi rendering
            BufferedImage argb = new BufferedImage(
                image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = argb.createGraphics();
            g.drawImage(image, 0, 0, null);
            g.dispose();
            return argb;
        } catch (IOException e) {
            System.err.println("[AssetManager] Failed to read: " + file.getPath());
            return null;
        }
    }
}