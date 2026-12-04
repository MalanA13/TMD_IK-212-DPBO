package com.ecowarrior.view;

import com.ecowarrior.engine.AssetManager;
import com.ecowarrior.model.GameStateModel;
import com.ecowarrior.model.entity.*;
import com.ecowarrior.presenter.GamePresenter;
import com.ecowarrior.view.render.RenderConfig;
import com.ecowarrior.view.render.RoadRenderer;
import com.ecowarrior.view.render.RenderConfig;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.util.List;

/**
 * GamePlayView — Canvas rendering 2D 60 FPS dengan viewport vertikal pseudo-3D,
 * aset jalan protokol Konoha '98, bangunan, markas gerbang istana, dan deck deploy taktis.
 * 
 * Arsitektur Render Pipeline (urutan layer back-to-front):
 * 1. City Background (Sky, planetary buildings, enemy base, atmospheric effects, street life)
 * 2. Road with Planetary Curvature (asphalt, curbs, lane markings, zebra crossings)
 * 3. Entitas Aktif (Turret, Enemy, Troop, TimRedam, Projectile, Hazard) - selalu di atas jalan
 * 4. Command Marker (klik target)
 * 5. Drop Zone Visualization & Ghost Preview (drag & drop)
 * 6. Top HUD (Stats Bar, Kuorum Gauge)
 * 7. Tactical Vertical Road Gauge (Minimap Jalan Memanjang)
 * 8. Floating Manual Camera Status Pill
 * 9. Bottom Deck Pelepasan Pasukan
 * 10. Level 3 WNK Jammer Indicator
 * 11. Achievement Banner Popup
 * 12. Pause Overlay
 * 
 * Zero-GC Optimization: Semua Font, Color, Stroke di-preallocate sebagai static final.
 * Rendering hints: ANTIALIAS_OFF untuk primitif (kecepatan), TEXT_ANTIALIAS_ON untuk teks,
 * INTERPOLATION_NEAREST_NEIGHBOR untuk pixel art crisp.
 */
public class GamePlayView extends JPanel {
    private final GamePresenter presenter;
    private final GameStateModel gameStateModel;
    private final AssetManager assetManager;
    private final CityBackgroundRenderer cityBackgroundRenderer;
    private final RoadRenderer roadRenderer = new RoadRenderer();

    // Fonts (Referencing static final cached fonts)
    private final Font titleFont  = FONT_TITLE;
    private final Font hudFont    = FONT_HUD;
    private final Font hudFontSm  = FONT_HUD_SM;
    private final Font badgeFont  = FONT_BADGE;
    private final Font numFont    = FONT_NUM;

    // Input State
    private int mouseX, mouseY;
    private int selectedTroopIndex = -1;
    private boolean mousePressed;
    private boolean isDraggingTroop;
    private boolean debugOverlayEnabled;
    private BufferedImage cachedVignette;
    private int cachedVignetteW = -1;
    private int cachedVignetteH = -1;

    // Juicy Visual Feedback (View-only ephemeral effects)
    private static final class FloatingText {
        final double worldX, worldY;
        final String text;
        final Color color;
        final long startTime;
        FloatingText(double worldX, double worldY, String text, Color color) {
            this.worldX = worldX; this.worldY = worldY; this.text = text; this.color = color;
            this.startTime = System.currentTimeMillis();
        }
    }
    private static final class DeployRipple {
        final double worldX, worldY;
        final long startTime;
        DeployRipple(double worldX, double worldY) {
            this.worldX = worldX; this.worldY = worldY;
            this.startTime = System.currentTimeMillis();
        }
    }
    private final List<FloatingText> floatingTexts = new java.util.concurrent.CopyOnWriteArrayList<>();
    private final List<DeployRipple> deployRipples = new java.util.concurrent.CopyOnWriteArrayList<>();
    private int lastDestroyerCount = 0;
    private int lastFireCount = 0;
    private int lastTroopCount = 0;

    // Command Marker State
    private Point commandTarget = null;
    private long commandMarkerTime = 0;

    // Layout Constants (Road & Deck geometry)
    private static final int ROAD_X = 180;
    private static final int ROAD_W = 440;
    private static final int DECK_Y = 565;
    private static final int DECK_H = 135;
    private static final int TROOP_CARD_COUNT = 4;
    private static final double PLACEMENT_ROAD_INSET = 32.0;
    private static final String[] CARD_NAMES = {
        "Barisan Muda", "Pengendara", "B. Kampus", "Suara Tajam", "Pos Suara"
    };
    private static final String[] CARD_ROLES = {
        "Garda Depan · Dorong Kuat",
        "Motor Cepat · Terobos Barisan",
        "Formasi Rapi · Tahan Lama",
        "Orasi Keras · Buff Pasukan",
        "Pos Suara · Perlambat Lawan"
    };
    private static final String[] CARD_KEYS = {"[1]", "[2]", "[3]", "[4]", "[T]"};
    private static final int[] CARD_COSTS = {10, 25, 50, 90, 140};
    private static final int[] CARD_TROOP_TYPES = {0, 1, 3, 4, 5};
    private static final String[] CARD_SPRITES = {
        "barisan_muda_down_0", "pengendara_down_0",
        "barisan_kampus_down_0", "suara_tajam_down_0", "pos_suara_0"
    };
    private static final int CARD_COUNT = CARD_NAMES.length;
    private static final int TURRET_CARD_INDEX = CARD_COUNT - 1;
    private static final int CARD_W = 100;
    private static final int CARD_H = 101;
    private static final int CARD_GAP = 8;
    private static final int CARD_TOP = DECK_Y + 29;
    private static final int CAMERA_GAUGE_X = 742;
    private static final int CAMERA_GAUGE_Y = 54;
    private static final int CAMERA_GAUGE_W = 48;
    private static final int CAMERA_GAUGE_H = 420;
    private static final int CAMERA_PILL_X = 14;
    private static final int CAMERA_PILL_Y = 56;
    private static final int CAMERA_PILL_W = 142;
    private static final int CAMERA_PILL_H = 22;
    private static final String CAMERA_PILL_LABEL = "MANUAL · [F] IKUT";
    private static final int CAMERA_RAIL_TOP = CAMERA_GAUGE_Y + 22;
    private static final int CAMERA_RAIL_BOTTOM = CAMERA_GAUGE_Y + CAMERA_GAUGE_H - 22;
    private static final int CAMERA_BUTTON_X = CAMERA_GAUGE_X - 2;
    private static final int CAMERA_BUTTON_W = CAMERA_GAUGE_W + 4;
    private static final int CAMERA_TOP_BUTTON_Y = CAMERA_GAUGE_Y + CAMERA_GAUGE_H + 6;
    private static final int CAMERA_BOTTOM_BUTTON_Y = CAMERA_GAUGE_Y + CAMERA_GAUGE_H + 30;

    // Planetary projection constants (shared with CityBackgroundRenderer)
    private static final float PLANET_RADIUS = 3200f;
    private static final float PLANET_CENTER_X = GameStateModel.WORLD_WIDTH / 2f;
    private static final float PLANET_CENTER_Y = GameStateModel.WORLD_HEIGHT + 3200f;
    private static final int VIEWPORT_W = GameStateModel.VIEWPORT_WIDTH;
    private static final int VIEWPORT_H = GameStateModel.VIEWPORT_HEIGHT;

    // ========== PRE-ALLOCATED FONTS (Zero GC Pressure, Cross-Platform Crisp) ==========
    private static final Font FONT_TITLE    = new Font(Font.SANS_SERIF, Font.BOLD, 20);
    private static final Font FONT_HUD      = new Font(Font.SANS_SERIF, Font.BOLD, 13);
    private static final Font FONT_HUD_SM   = new Font(Font.SANS_SERIF, Font.BOLD, 11);
    private static final Font FONT_HUD_10   = new Font(Font.SANS_SERIF, Font.BOLD, 10);
    private static final Font FONT_HUD_9    = new Font(Font.MONOSPACED, Font.BOLD, 10);
    private static final Font FONT_HUD_18   = new Font(Font.MONOSPACED, Font.BOLD, 17);
    private static final Font FONT_EMOJI_12 = new Font(Font.MONOSPACED, Font.BOLD, 10);
    private static final Font FONT_BADGE    = new Font(Font.SANS_SERIF, Font.BOLD, 11);
    private static final Font FONT_NUM      = new Font(Font.MONOSPACED, Font.BOLD, 15);

    // ========== PRE-ALLOCATED COLORS & STROKES (Zero-Allocation Lightweight 60 FPS Render) ==========
    private static final Color COLOR_BG = new Color(0x111317);
    private static final Color COLOR_SIDEWALK = new Color(0x1F242C);
    private static final Color COLOR_PAVING = new Color(0x272D37);
    private static final Color COLOR_ROAD_GRAD1 = new Color(0x282B32);
    private static final Color COLOR_ROAD_GRAD2 = new Color(0x22252B);
    private static final Color COLOR_CURB_GOLD = new Color(0xC69A3C);
    private static final Color COLOR_CURB_DARK = new Color(0x2E333D);
    private static final Color COLOR_CURB_LINE = new Color(0x565E6E);
    private static final Color COLOR_LANE_LINE = new Color(0xD8C28E);
    private static final Color COLOR_SIDE_LANE = new Color(0x565E6E);
    private static final Color COLOR_WIRE = new Color(0x111318);
    private static final Color COLOR_GOLD_BORDER = new Color(0xDDA946);
    private static final Color COLOR_RED_BANNER = new Color(0x884052);
    private static final Color COLOR_START_ZONE = new Color(0x3B4455);
    private static final Color COLOR_ZONE_TEXT = new Color(0x81C784);
    private static final Color COLOR_SHADOW = new Color(0, 0, 0, 110);
    private static final Color COLOR_HP_BG = new Color(0x181B20);
    private static final Color COLOR_HP_GREEN = new Color(0x48BB78);
    private static final Color COLOR_HP_RED = new Color(0xF56565);
    private static final Color COLOR_HP_ORANGE = new Color(0xED8936);
    private static final Color COLOR_TOP_BAR_BG = new Color(15, 18, 24, 235);
    private static final Color COLOR_DOCK_BG = new Color(15, 18, 24, 240);
    private static final Color COLOR_ZEBRA = new Color(0xD0, 0xD6, 0xE0, 210);
    private static final Color COLOR_STAGE_FILL = new Color(52, 211, 153, 72);
    private static final Color COLOR_STAGE_EDGE = new Color(250, 204, 21, 210);
    private static final Color COLOR_RALLY_LANE = new Color(74, 222, 128, 44);

    // Deck & UI HUD Pre-allocated Colors
    private static final Color COLOR_CARD_SELECTED_BG = new Color(0x4A3B18);
    private static final Color COLOR_CARD_AFFORD_BG   = new Color(0x1F2530);
    private static final Color COLOR_CARD_UNAFFORD_BG = new Color(0x181B22);
    private static final Color COLOR_CARD_AFFORD_BORDER = new Color(0x3B475A);
    private static final Color COLOR_CARD_UNAFFORD_BORDER = new Color(0x272D38);
    private static final Color COLOR_COST_AFFORD_BG   = new Color(0x234E52);
    private static final Color COLOR_COST_UNAFFORD_BG = new Color(0x4A2024);
    private static final Color COLOR_COST_AFFORD_TXT  = new Color(0x4FD1C5);
    private static final Color COLOR_COST_UNAFFORD_TXT= new Color(0xE53E3E);
    private static final Color COLOR_GOLD_TEXT        = new Color(0xFFD700);
    private static final Color COLOR_MUTED_TEXT       = new Color(0x718096);
    private static final Color COLOR_SUBTITLE_TEXT    = new Color(0x94A3B8);
    private static final Color COLOR_SLATE_TEXT       = new Color(0xCBD5E1);
    private static final Color COLOR_CREAM_TEXT       = new Color(0xF0EADB);
    private static final Color COLOR_GAUGE_BG         = new Color(18, 20, 26, 230);
    private static final Color COLOR_GAUGE_BORDER     = new Color(0x3B4354);
    private static final Color COLOR_GAUGE_RAIL       = new Color(0x2A303C);
    private static final Color COLOR_GAUGE_VIEW_BG    = new Color(221, 169, 70, 50);
    private static final Color COLOR_NAV_BTN_BG       = new Color(0x272B34);
    private static final Color COLOR_MANUAL_PILL_BG   = new Color(24, 27, 34, 235);
    private static final Color COLOR_HORIZON_LABEL_BG = new Color(17, 19, 23, 215);
    private static final Color COLOR_RESCUE_SPRAY     = new Color(56, 189, 248, 140);
    private static final Color COLOR_WHITE_200        = new Color(255, 255, 255, 200);
    private static final Color COLOR_EXTINGUISH_TXT   = new Color(0xBAE6FD);
    private static final Color COLOR_RETREAT_TXT      = new Color(0x86EFAC);
    private static final Color COLOR_VOLUNTEER_TXT    = new Color(0xFDE047);

    private static final Stroke STROKE_1 = new BasicStroke(1.0f);
    private static final Stroke STROKE_1_5 = new BasicStroke(1.5f);
    private static final Stroke STROKE_2 = new BasicStroke(2.0f);
    private static final Stroke STROKE_2_5 = new BasicStroke(2.5f);
    private static final Stroke STROKE_3 = new BasicStroke(3.0f);

    // Spesifikasi Bangunan Perkotaan Pseudo-3D Retro Konoha '98 (Miring, Padat Penuh, Megah Tanpa Celah)
    private static final String[] B_LEFT_KEYS = {
        "gedung_sidang_besar_kiri", "balai_kota_kiri", "ruko_toko_kiri",
        "warung_kiri", "ruko_apotek_kiri", "rumah_warga_kiri", "musala_kiri"
    };
    private static final int[][] B_LEFT_DIMS = {
        {216, 122}, {216, 136}, {210, 150},
        {210, 136}, {210, 150}, {210, 145}, {205, 160}
    };

    private static final String[] B_RIGHT_KEYS = {
        "balai_kota_kanan", "gedung_sidang_besar_kanan", "ruko_apotek_kanan",
        "ruko_toko_kanan",  "musala_kanan", "rumah_warga_kanan", "warung_kanan"
    };
    private static final int[][] B_RIGHT_DIMS = {
        {216, 136}, {216, 122}, {210, 150},
        {210, 150}, {205, 160}, {210, 145}, {210, 136}
    };

    private static final String[] PROP_KEYS = {
        "prop_01", "prop_02", "prop_03", "prop_04", "prop_05", "prop_06", "prop_07"
    };
    private static final String[] TREE_KEYS = {
        "pohon_rindang", "pohon_kelapa", "pohon_pisang"
    };

    public GamePlayView(GamePresenter presenter, GameStateModel gameStateModel) {
        this.presenter = presenter;
        this.gameStateModel = gameStateModel;
        this.assetManager = AssetManager.getInstance();
        this.cityBackgroundRenderer = new CityBackgroundRenderer(gameStateModel);

        setPreferredSize(new Dimension(GameStateModel.VIEWPORT_WIDTH, GameStateModel.VIEWPORT_HEIGHT));
        setBackground(COLOR_BG);
        setFocusable(true);
        setDoubleBuffered(true);

        setupInputListeners();
    }

    /**
     * Setup semua input listeners: mouse, mouse motion, mouse wheel, keyboard.
     * Semua input di-handle di sini, lalu delegate ke presenter untuk game logic.
     */
    private void setupInputListeners() {
        addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                mouseX = e.getX();
                mouseY = e.getY();
                mousePressed = true;
                requestFocusInWindow();

                // Right click = cancel selection
                if (SwingUtilities.isRightMouseButton(e)) {
                    selectedTroopIndex = -1;
                    isDraggingTroop = false;
                    if (presenter != null) presenter.setSelectedTroopType(-1);
                    return;
                }

                // Kartu deploy: klik memilih; drag ke jalan tetap didukung.
                int clickedCard = getCardIndexAt(mouseX, mouseY);
                if (clickedCard >= 0) {
                    selectOrDeploy(clickedCard);
                    isDraggingTroop = true;
                    return;
                }
                if (mouseY >= DECK_Y) return;

                // Cek klik tombol pause di top bar kanan
                if (mouseY <= 45 && mouseX >= getWidth() - 90 && mouseX <= getWidth() - 10) {
                    if (presenter != null) presenter.togglePause();
                    return;
                }

                // Cek klik pada Pill Kamera Manual (kiri atas)
                if (gameStateModel.isManualCameraActive()
                    && mouseY >= CAMERA_PILL_Y && mouseY <= CAMERA_PILL_Y + CAMERA_PILL_H
                    && mouseX >= CAMERA_PILL_X && mouseX <= CAMERA_PILL_X + CAMERA_PILL_W) {
                    if (presenter != null) presenter.resetCameraToFrontline();
                    return;
                }

                // Cek klik pada Tactical Road Gauge / Minimap (kanan)
                if (mouseX >= CAMERA_BUTTON_X && mouseX <= CAMERA_BUTTON_X + CAMERA_BUTTON_W) {
                    if (mouseY >= CAMERA_GAUGE_Y && mouseY <= CAMERA_GAUGE_Y + CAMERA_GAUGE_H) {
                        if (presenter != null) presenter.jumpCameraTo(cameraTargetYAt(mouseY));
                        return;
                    }
                    if (mouseY >= CAMERA_TOP_BUTTON_Y && mouseY <= CAMERA_TOP_BUTTON_Y + 20) {
                        if (presenter != null) presenter.jumpCameraTo(0);
                        return;
                    }
                    if (mouseY >= CAMERA_BOTTOM_BUTTON_Y && mouseY <= CAMERA_BOTTOM_BUTTON_Y + 20) {
                        if (presenter != null) presenter.resetCameraToFrontline();
                        return;
                    }
                }

                // Cek klik pada Horizon Vista Gedung Markas Kejauhan
                int curCamY = (int) Math.round(gameStateModel.getCameraY());
                if (curCamY > 180 && mouseY >= 48 && mouseY <= 140 && mouseX >= ROAD_X && mouseX <= ROAD_X + ROAD_W) {
                    if (presenter != null) presenter.jumpCameraTo(0);
                    return;
                }

                // Cek klik langsung pada Kabut Pedih (pakai proyeksi fokal agar 100% cocok dengan tampilan)
                if (selectedTroopIndex < 0) {
                    HazardFog clickedFog = findFogAtScreen(mouseX, mouseY, curCamY);
                    if (clickedFog != null && presenter != null) {
                        commandTarget = new Point(mouseX, mouseY);
                        commandMarkerTime = System.currentTimeMillis();
                        presenter.onMouseClick(mouseX, mouseY,
                            (int) Math.round(clickedFog.getX() + clickedFog.getWidth() / 2.0),
                            (int) Math.round(clickedFog.getY() + clickedFog.getHeight() / 2.0));
                        return;
                    }
                }

                // Konversi posisi layar ke dunia
                int camY = curCamY;
                double[] focalWorld = unprojectFocal(mouseX, mouseY, roadCameraY(camY));
                int worldX = (int) Math.round(WorldProjection.unprojectX(mouseX, mouseY, camY));
                int worldY = (int) Math.round(WorldProjection.unprojectY(mouseY, camY));

                // Pilihan unit bertahan sampai klik jalan yang valid.
                if (selectedTroopIndex >= 0) {
                    if (isDropZoneValid(mouseX, mouseY) && presenter != null) {
                        int unitH = selectedTroopIndex == TURRET_CARD_INDEX ? 60 : 64;
                        if (focalWorld != null && isInsideFocalDropZone(focalWorld[0], focalWorld[1], unitH)
                            && !WorldProjection.isInsidePlacementLaneScreen(mouseX, mouseY, camY,
                                PLACEMENT_ROAD_INSET, GameStateModel.DROP_ZONE_MIN_Y + unitH)) {
                            worldX = (int) Math.round(focalWorld[0]);
                            worldY = (int) Math.round(focalWorld[1]);
                        }
                        presenter.onMouseClick(mouseX, mouseY, worldX, worldY);
                    }
                    return;
                }

                // Aksi targeting mouse (Command / Extinguish)
                commandTarget = new Point(mouseX, mouseY);
                commandMarkerTime = System.currentTimeMillis();
                if (presenter != null) {
                    if (focalWorld != null) {
                        worldX = (int) Math.round(focalWorld[0]);
                        worldY = (int) Math.round(focalWorld[1]);
                    }
                    presenter.onMouseClick(mouseX, mouseY, worldX, worldY);
                }
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                mousePressed = false;

                // Handle Drag & Drop Pelepasan Pasukan
                if (isDraggingTroop && selectedTroopIndex >= 0) {
                    int releaseX = e.getX();
                    int releaseY = e.getY();
                    int curCamY = (int) Math.round(gameStateModel.getCameraY());
                    int releasedCard = getCardIndexAt(releaseX, releaseY);
                    if (releasedCard == selectedTroopIndex) {
                        isDraggingTroop = false;
                        return;
                    }
                    int worldX = (int)Math.round(WorldProjection.unprojectX(releaseX, releaseY, curCamY));
                    int worldY = (int)Math.round(WorldProjection.unprojectY(releaseY, curCamY));
                    if (isDropZoneValid(releaseX, releaseY) && presenter != null) {
                        presenter.onMouseClick(releaseX, releaseY, worldX, worldY);
                    }
                    isDraggingTroop = false;
                }
            }
        });

        addMouseMotionListener(new MouseMotionAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                mouseX = e.getX();
                mouseY = e.getY();
            }
            @Override
            public void mouseDragged(MouseEvent e) {
                mouseX = e.getX();
                mouseY = e.getY();

                // Dukungan drag pada Minimap
                if (mouseX >= CAMERA_BUTTON_X && mouseX <= CAMERA_BUTTON_X + CAMERA_BUTTON_W
                    && mouseY >= CAMERA_RAIL_TOP && mouseY <= CAMERA_RAIL_BOTTOM) {
                    if (presenter != null) presenter.jumpCameraTo(cameraTargetYAt(mouseY));
                }
            }
        });

        // Dukungan Mouse Wheel Scroll untuk eksplorasi jalan memanjang
        addMouseWheelListener(e -> {
            if (presenter != null) {
                presenter.scrollCamera(e.getWheelRotation() * 130.0);
            }
        });

        addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                switch (e.getKeyCode()) {
                    case KeyEvent.VK_1 -> selectOrDeploy(0);
                    case KeyEvent.VK_2 -> selectOrDeploy(1);
                    case KeyEvent.VK_3 -> selectOrDeploy(2);
                    case KeyEvent.VK_4 -> selectOrDeploy(3);
                    case KeyEvent.VK_5, KeyEvent.VK_T -> selectOrDeploy(4);
                    case KeyEvent.VK_F3 -> { debugOverlayEnabled = !debugOverlayEnabled; repaint(); }
                    case KeyEvent.VK_UP, KeyEvent.VK_W -> {
                        if (presenter != null) presenter.scrollCamera(-160);
                    }
                    case KeyEvent.VK_DOWN, KeyEvent.VK_S -> {
                        if (presenter != null) presenter.scrollCamera(160);
                    }
                    case KeyEvent.VK_F -> {
                        if (presenter != null) presenter.resetCameraToFrontline();
                    }
                    case KeyEvent.VK_M, KeyEvent.VK_HOME -> {
                        if (presenter != null) presenter.jumpCameraTo(0);
                    }
                    case KeyEvent.VK_B, KeyEvent.VK_END -> {
                        if (presenter != null) presenter.jumpCameraTo(GameStateModel.WORLD_HEIGHT - GameStateModel.VIEWPORT_HEIGHT);
                    }
                    case KeyEvent.VK_P -> {
                        if (presenter != null) presenter.togglePause();
                    }
                    case KeyEvent.VK_SPACE -> {
                        if (presenter != null) presenter.onSpacePressed();
                    }
                    case KeyEvent.VK_ESCAPE -> {
                        if (selectedTroopIndex >= 0) {
                            selectedTroopIndex = -1;
                            isDraggingTroop = false;
                            if (presenter != null) presenter.setSelectedTroopType(-1);
                        } else if (presenter != null) {
                            presenter.togglePause();
                        }
                    }
                }
            }
        });

        setFocusTraversalKeysEnabled(false);
    }

    /**
     * Select a card; deployment always needs a valid road click.
     * @param index unit-card index (0-4)
     */
    private void selectOrDeploy(int index) {
        if (presenter != null && index >= 0 && index < CARD_TROOP_TYPES.length) {
            presenter.setSelectedTroopType(CARD_TROOP_TYPES[index]);
        }
        selectedTroopIndex = index;
    }

    static double cameraTargetYAt(int y) {
        double ratio = Math.max(0.0, Math.min(1.0,
            (y - CAMERA_RAIL_TOP) / (double)(CAMERA_RAIL_BOTTOM - CAMERA_RAIL_TOP)));
        return ratio * (GameStateModel.WORLD_HEIGHT - GameStateModel.VIEWPORT_HEIGHT);
    }

    /**
     * Cek kartu deck mana yang diklik berdasarkan mouse position.
     * @param sx screen X
     * @param sy screen Y
     * @return card index (0-4) atau -1
     */
    private int getCardIndexAt(int sx, int sy) {
        for (int i = 0; i < CARD_COUNT; i++) {
            if (getCardBounds(i).contains(sx, sy)) return i;
        }
        return -1;
    }

    /** Card bounds shared by painting and mouse hit-testing. */
    public Rectangle getCardBounds(int index) {
        if (index < 0 || index >= CARD_COUNT) throw new IllegalArgumentException("card index: " + index);
        int totalDeckW = CARD_W * CARD_COUNT + CARD_GAP * (CARD_COUNT - 1);
        int startX = (getWidth() - totalDeckW) / 2;
        return new Rectangle(startX + index * (CARD_W + CARD_GAP), CARD_TOP, CARD_W, CARD_H);
    }

    public void setSelectedTroopIndex(int idx) {
        this.selectedTroopIndex = idx;
        if (idx < 0) isDraggingTroop = false;
    }

    // ========== MAIN RENDER PIPELINE ==========

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);

        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_SPEED);
        g2.setRenderingHint(RenderingHints.KEY_COLOR_RENDERING, RenderingHints.VALUE_COLOR_RENDER_SPEED);
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);

        int camY = (int) Math.round(gameStateModel.getCameraY());
        float deltaTime = 16.67f; // ~60 FPS fixed timestep

        // ===== 1. CITY BACKGROUND (Sky, Skyline, Ground from baseline, Horizon) =====
        cityBackgroundRenderer.render(g2, camY, deltaTime);
        renderDistantGate(g2, camY, 0, 0);

        // ===== 2. ROAD SCANLINES & AVENUE BUILDINGS (Painter's Order in front of Palace) =====
        roadRenderer.render(g2, roadCameraY(camY), VIEWPORT_W, VIEWPORT_H);
        cityBackgroundRenderer.renderAvenue(g2, camY);
        renderStartZone(g2, camY);
        cityBackgroundRenderer.renderForeground(g2, camY, deltaTime);

        // ===== 3. ENTITIES (Turret, Enemy, Troop, TimRedam, Projectile, Hazard) =====
        renderTurrets(g2, camY);
        renderEnemies(g2, camY);
        renderTroops(g2, camY);
        renderTimRedamResponders(g2, camY);
        renderProjectiles(g2, camY);
        renderHazards(g2, camY);

        // ===== 4. COMMAND MARKER & JUICY FEEDBACK =====
        renderCommandMarker(g2);
        renderHoverTargetRing(g2, camY);
        renderJuiceEffects(g2, camY);

        // ===== 5. DROP ZONE & GHOST PREVIEW =====
        renderDropZones(g2);
        renderGhostPreview(g2, camY);

        // ===== 5B. HD-2D ATMOSPHERIC LIGHTING (Vignette, Sunbeams, Dust Motes) =====
        renderAtmosphericLighting(g2);

        // ===== 6. TOP HUD =====
        renderTopHUD(g2);

        // ===== 7. TACTICAL ROAD GAUGE =====
        renderTacticalRoadGauge(g2, camY);

        // ===== 8. MANUAL CAMERA PILL =====
        renderManualCameraPill(g2);

        // ===== 9. BOTTOM DECK =====
        renderBottomDeck(g2);

        // ===== 10. WNK JAMMER INDICATOR =====
        renderWNKJammerIndicator(g2);

        // ===== 11. ACHIEVEMENT BANNER =====
        renderAchievementBannerPopup(g2);

        if (debugOverlayEnabled) renderDebugOverlay(g2, camY);

        // ===== 12. PAUSE OVERLAY =====
        if (gameStateModel.isPaused()) {
            renderPauseOverlay(g2);
        }
    }

    private void renderDebugOverlay(Graphics2D g2, int camY) {
        Graphics2D debug = (Graphics2D) g2.create();
        debug.setStroke(new BasicStroke(1.5f));
        for (int y = WorldProjection.HORIZON_Y; y <= DECK_Y; y += 8) {
            double worldY = WorldProjection.unprojectY(y, camY);
            int left = (int)Math.round(WorldProjection.projectX(WorldProjection.ROAD_WORLD_LEFT, worldY, camY));
            int right = (int)Math.round(WorldProjection.projectX(WorldProjection.ROAD_WORLD_RIGHT, worldY, camY));
            debug.setColor(new Color(64, 220, 255, 170));
            debug.drawLine(left, y, left, y + 2);
            debug.drawLine(right, y, right, y + 2);
        }

        drawDebugZone(debug, camY, GameStateModel.DROP_ZONE_MIN_Y,
            GameStateModel.DROP_ZONE_MAX_Y, new Color(60, 235, 120, 210), "MUSTER ZONE");
        drawDebugZone(debug, camY, GameStateModel.DROP_ZONE_MIN_Y + 64,
            GameStateModel.DROP_ZONE_MAX_Y, new Color(255, 211, 64, 220), "UNIT FOOT RANGE");

        int baseCenterX = (int)Math.round(WorldProjection.roadCenterAt(0, camY));
        int baseY = WorldProjection.HORIZON_Y - 2;
        debug.setColor(new Color(255, 211, 64));
        debug.drawLine(baseCenterX - 18, baseY, baseCenterX + 18, baseY);
        debug.drawLine(baseCenterX, baseY - 8, baseCenterX, WorldProjection.HORIZON_Y + 8);
        drawDebugLabel(debug, String.format(java.util.Locale.ROOT,
            "BASE CENTER x=%.0f", GameStateModel.WORLD_WIDTH / 2.0), baseCenterX + 20, baseY);
        int level = gameStateModel.getCurrentLevel();
        String baseKey = level == 1 ? "markas_level1" : level == 2 ? "markas_level2" : "gerbang_istana";
        BufferedImage baseImage = assetManager.getImage(baseKey);
        if (baseImage != null) {
            double scale = Math.min(level == 3 ? 0.62 : 0.35,
                Math.min((WorldProjection.HORIZON_Y - 58.0) / baseImage.getHeight(),
                    (getWidth() * 0.72) / baseImage.getWidth()));
            int baseWidth = (int)Math.round(baseImage.getWidth() * scale);
            int baseHeight = (int)Math.round(baseImage.getHeight() * scale);
            int baseLeft = baseCenterX - baseWidth / 2;
            int baseRight = baseLeft + baseWidth;
            int baseTop = baseY - baseHeight;
            debug.setColor(new Color(255, 211, 64));
            debug.drawRect(baseLeft, baseTop, baseWidth, baseHeight);
            debug.drawLine(baseCenterX, baseTop - 8, baseCenterX, baseY + 8);
            debug.setColor(new Color(255, 76, 86));
            debug.drawLine(baseLeft, baseY, baseRight, baseY);
            double roadAtGate = WorldProjection.roadWidthAt(0, camY);
            drawDebugLabel(debug, String.format(java.util.Locale.ROOT,
                "GATE bbox %dpx | ROAD %.0fpx | CENTER %.0f", baseWidth, roadAtGate,
                baseCenterX - GameStateModel.WORLD_WIDTH / 2.0), 10, 128);
        }

        for (Enemy enemy : gameStateModel.getEnemies()) {
            if (!enemy.isActive()) continue;
            int[] bounds = WorldProjection.projectBounds(enemy.getX(), enemy.getY(),
                enemy.getWidth(), enemy.getHeight(), camY);
            boolean inside = enemy.getX() >= WorldProjection.ROAD_WORLD_LEFT
                && enemy.getX() + enemy.getWidth() <= WorldProjection.ROAD_WORLD_RIGHT;
            debug.setColor(inside ? new Color(74, 222, 128) : new Color(255, 76, 86));
            debug.drawRect(bounds[0], bounds[1], Math.max(1, bounds[2]), Math.max(1, bounds[3]));
            drawDebugLabel(debug, String.format(java.util.Locale.ROOT,
                "%s x=%.1f y=%.1f %s", enemy.getEnemyType(), enemy.getX(), enemy.getY(),
                inside ? "IN" : "OFF ROAD"), bounds[0], bounds[1] - 3);
        }

        for (Troop troop : gameStateModel.getPlayerTroops()) {
            if (!troop.isActive()) continue;
            int[] bounds = WorldProjection.projectBounds(troop.getX(), troop.getY(),
                troop.getWidth(), troop.getHeight(), camY);
            debug.setColor(new Color(101, 255, 131));
            debug.drawRect(bounds[0], bounds[1], Math.max(1, bounds[2]), Math.max(1, bounds[3]));
            drawDebugLabel(debug, String.format(java.util.Locale.ROOT,
                "%s x=%.1f footY=%.1f", troop.getTroopType(), troop.getX() + troop.getWidth() / 2.0,
                troop.getY() + troop.getHeight()), bounds[0], bounds[1] - 3);
        }

        double worldX = WorldProjection.unprojectX(mouseX, mouseY, camY);
        double worldY = WorldProjection.unprojectY(mouseY, camY);
        boolean valid = isDropZoneValid(mouseX, mouseY);
        debug.setColor(valid ? new Color(92, 255, 153) : new Color(255, 87, 87));
        debug.drawLine(mouseX - 9, mouseY, mouseX + 9, mouseY);
        debug.drawLine(mouseX, mouseY - 9, mouseX, mouseY + 9);
        String status = selectedTroopIndex < 0 ? "NO UNIT SELECTED"
            : valid ? "VALID" : placementRejectReason(worldX, worldY);
        drawDebugPanel(debug, String.format(java.util.Locale.ROOT,
            "DEBUG F3 | camY %.1f | screen %d,%d | world %.1f,%.1f | %s",
            gameStateModel.getCameraY(), mouseX, mouseY, worldX, worldY, status));
        debug.dispose();
    }

    private void drawDebugZone(Graphics2D g2, int camY, int minWorldY, int maxWorldY,
                               Color color, String label) {
        int firstY = Math.max(WorldProjection.HORIZON_Y,
            (int)Math.ceil(WorldProjection.projectY(minWorldY, camY)));
        int lastY = Math.min(DECK_Y, (int)Math.floor(WorldProjection.projectY(maxWorldY, camY)));
        if (firstY > lastY) return;
        int left = -1, right = -1, previousY = -1;
        g2.setColor(color);
        for (int y = firstY; y <= lastY; y += 2) {
            double worldY = WorldProjection.unprojectY(y, camY);
            int nextLeft = (int)Math.round(WorldProjection.projectX(WorldProjection.ROAD_WORLD_LEFT + 32, worldY, camY));
            int nextRight = (int)Math.round(WorldProjection.projectX(WorldProjection.ROAD_WORLD_RIGHT - 32, worldY, camY));
            if (previousY >= 0) {
                g2.drawLine(left, previousY, nextLeft, y);
                g2.drawLine(right, previousY, nextRight, y);
            }
            left = nextLeft;
            right = nextRight;
            previousY = y;
        }
        drawDebugLabel(g2, label, left, firstY - 3);
    }

    private void drawDebugLabel(Graphics2D g2, String text, int x, int baselineY) {
        if (baselineY < WorldProjection.HORIZON_Y + 12) baselineY = WorldProjection.HORIZON_Y + 12;
        g2.setFont(new Font(Font.MONOSPACED, Font.BOLD, 10));
        int width = g2.getFontMetrics().stringWidth(text);
        g2.setColor(new Color(12, 18, 24, 220));
        g2.fillRect(x - 2, baselineY - 10, width + 4, 13);
        g2.setColor(Color.WHITE);
        g2.drawString(text, x, baselineY);
    }

    private void drawDebugPanel(Graphics2D g2, String text) {
        g2.setFont(new Font(Font.MONOSPACED, Font.BOLD, 11));
        int width = g2.getFontMetrics().stringWidth(text);
        g2.setColor(new Color(12, 18, 24, 235));
        g2.fillRoundRect(10, 82, width + 18, 26, 6, 6);
        g2.setColor(new Color(255, 211, 64));
        g2.drawRoundRect(10, 82, width + 18, 26, 6, 6);
        g2.drawString(text, 18, 99);
    }

    private String placementRejectReason(double worldX, double worldY) {
        if (selectedTroopIndex < 0) return "NO UNIT SELECTED";
        if (mouseY >= DECK_Y) return "HUD COVERS TARGET";
        int unitHeight = selectedTroopIndex == TURRET_CARD_INDEX ? 60 : 64;
        if (worldY < GameStateModel.DROP_ZONE_MIN_Y + unitHeight
            || worldY > GameStateModel.DROP_ZONE_MAX_Y) return "OUTSIDE MUSTER Y";
        if (worldX < WorldProjection.ROAD_WORLD_LEFT + PLACEMENT_ROAD_INSET
            || worldX > WorldProjection.ROAD_WORLD_RIGHT - PLACEMENT_ROAD_INSET) return "OUTSIDE ROAD LANE";
        if (selectedTroopIndex == TURRET_CARD_INDEX && presenter != null && presenter.isJammerActive()) return "JAMMER BLOCKS TURRET";
        int cost = CARD_COSTS[Math.min(selectedTroopIndex, CARD_COSTS.length - 1)];
        if (presenter != null && presenter.isJammerActive() && selectedTroopIndex < TROOP_CARD_COUNT) cost = (int)Math.round(cost * 1.2);
        if (gameStateModel.getSolidarityPoints() < cost) return "NOT ENOUGH POINTS";
        return "REJECTED";
    }

    // ========== ROAD WITH PLANETARY CURVATURE ==========
    
    /**
     * Render road with planetary curvature projection.
     * Uses same projection math as CityBackgroundRenderer for buildings.
     * Road narrows with distance (perspective + planetary curvature).
     * Buildings lean outward from planet center.
     */
    private double roadCameraY(double viewportCameraY) {
        return Math.min(RenderConfig.CAM_Y_MAX, viewportCameraY + GameStateModel.VIEWPORT_HEIGHT);
    }

    private double[] unprojectFocal(int sx, int sy, double roadCamY) {
        double scale = (sy - RenderConfig.HORIZON_Y) / RenderConfig.GROUND_PX;
        if (!(scale > 0.02)) return null;
        double z = RenderConfig.FOCAL * (1.0 / scale - 1.0);
        double wy = roadCamY - z;
        double wx = RenderConfig.CAM_X + (sx - RenderConfig.CAM_X) / scale;
        return new double[]{wx, wy};
    }

    private boolean isInsideFocalDropZone(double worldX, double worldY, int unitHeight) {
        return worldX >= WorldProjection.ROAD_WORLD_LEFT + PLACEMENT_ROAD_INSET
            && worldX <= WorldProjection.ROAD_WORLD_RIGHT - PLACEMENT_ROAD_INSET
            && worldY >= 0.0
            && worldY <= GameStateModel.DROP_ZONE_MAX_Y;
    }

    private HazardFog findFogAtScreen(int sx, int sy, int camY) {
        double roadCamY = roadCameraY(camY);
        for (HazardFog fog : gameStateModel.getHazards()) {
            if (!fog.isActive()) continue;
            int[] b = projectFocalBounds(fog.getX(), fog.getY(), fog.getWidth(), fog.getHeight(), roadCamY);
            int hitW = Math.max(32, b[2] + 16);
            int hitH = Math.max(32, b[3] + 16);
            int hitX = b[0] + (b[2] - hitW) / 2;
            int hitY = b[1] + (b[3] - hitH) / 2;
            if (sx >= hitX && sx <= hitX + hitW && sy >= hitY && sy <= hitY + hitH) {
                return fog;
            }
        }
        return null;
    }

    private double projectFocalScale(double worldY, double roadCamY) {
        double z = roadCamY - worldY;
        if (z < RenderConfig.Z_NEAR) return -1.0;
        return RenderConfig.FOCAL / (RenderConfig.FOCAL + z);
    }

    private double projectFocalX(double worldX, double scale) {
        return RenderConfig.CAM_X + (worldX - RenderConfig.CAM_X) * scale;
    }

    private double projectFocalY(double scale) {
        return RenderConfig.HORIZON_Y + RenderConfig.GROUND_PX * scale;
    }

    private int[] projectFocalBounds(double worldX, double worldY, double width, double height, double roadCamY) {
        double footY = worldY + height;
        double scale = projectFocalScale(footY, roadCamY);
        if (scale <= 0.02) return new int[]{0, -9999, 1, 1};
        double sxCenter = projectFocalX(worldX + width / 2.0, scale);
        double syFoot = projectFocalY(scale);
        int w = Math.max(1, (int) Math.round(width * scale));
        int h = Math.max(1, (int) Math.round(height * scale));
        int left = (int) Math.round(sxCenter - w / 2.0);
        int top = (int) Math.round(syFoot - h);
        return new int[]{left, top, w, h};
    }

    private void renderDistantGate(Graphics2D g2, int camY, double firstY, double lastY) {
        int level = gameStateModel.getCurrentLevel();
        String key = level == 1 ? "markas_level1" : level == 2 ? "markas_level2" : "gerbang_istana";
        BufferedImage gate = assetManager.getImage(key);
        if (gate == null) return;
        double roadCamY = roadCameraY(camY);
        double gateScale = projectFocalScale(0.0, roadCamY);
        if (gateScale <= 0.0) gateScale = 0.22;
        double baselineY = projectFocalY(gateScale);
        // Ensure gate always sits cleanly on the horizon/road end
        int baseline = (int) Math.round(Math.max(RenderConfig.HORIZON_Y + 4, baselineY));
        double maxHeightScale = Math.max(0.05, (baseline - 56.0) / gate.getHeight());
        double desiredScale = (level == 3 ? 0.56 : 0.34) * (0.85 + gateScale * 0.75);
        double scale = Math.min(desiredScale,
            Math.min(maxHeightScale, (getWidth() * 0.72) / gate.getWidth()));
        int targetW = Math.max(1, (int) Math.round(gate.getWidth() * scale));
        int targetH = Math.max(1, (int) Math.round(gate.getHeight() * scale));
        int center = (int) Math.round(RenderConfig.CAM_X);
        g2.drawImage(gate, center - targetW / 2, baseline - targetH, targetW, targetH, null);
    }

    private void renderStartZone(Graphics2D g2, int camY) {
        double roadCamY = roadCameraY(camY);
        double firstWorldY = GameStateModel.DROP_ZONE_MIN_Y;
        double lastWorldY = GameStateModel.DROP_ZONE_MAX_Y;
        double sTop = projectFocalScale(firstWorldY, roadCamY);
        double sBot = projectFocalScale(lastWorldY, roadCamY);
        if (sTop <= 0.05 || sBot <= 0.05) return;

        int topY = (int) Math.round(projectFocalY(sTop));
        int botY = (int) Math.round(projectFocalY(sBot));
        if (botY < RenderConfig.HORIZON_Y || topY > DECK_Y) return;

        int topLeftX = (int) Math.round(projectFocalX(232, sTop));
        int topRightX = (int) Math.round(projectFocalX(568, sTop));
        int botLeftX = (int) Math.round(projectFocalX(232, sBot));
        int botRightX = (int) Math.round(projectFocalX(568, sBot));

        Polygon staging = new Polygon(
            new int[]{topLeftX, topRightX, botRightX, botLeftX},
            new int[]{topY, topY, botY, botY},
            4
        );
        g2.setColor(COLOR_STAGE_FILL);
        g2.fillPolygon(staging);

        g2.setColor(COLOR_STAGE_EDGE);
        g2.setStroke(STROKE_2);
        g2.drawPolygon(staging);

        if (topY >= RenderConfig.HORIZON_Y && topY < DECK_Y) {
            String label = "PANGKAL PASUKAN · KLIK UNTUK KERAHKAN";
            g2.setFont(FONT_HUD_9);
            int textW = g2.getFontMetrics().stringWidth(label);
            int labelX = (int) Math.round(RenderConfig.CAM_X - textW / 2.0);
            g2.setColor(new Color(15, 18, 24, 225));
            g2.fillRoundRect(labelX - 8, topY - 20, textW + 16, 17, 6, 6);
            g2.setColor(COLOR_GOLD_BORDER);
            g2.setStroke(STROKE_1);
            g2.drawRoundRect(labelX - 8, topY - 20, textW + 16, 17, 6, 6);
            g2.setColor(COLOR_GOLD_TEXT);
            g2.drawString(label, labelX, topY - 8);
        }
    }

    // ========== 2. RENDER ENTITAS & COMBAT ==========
    
    /**
     * Cek apakah musuh tersembunyi di balik kabut (concealed).
     * @param enemy musuh
     * @return true jika dalam bounds kabut aktif
     */
    private boolean isEnemyConcealedByFog(Enemy enemy) {
        for (HazardFog fog : gameStateModel.getHazards()) {
            if (fog.isActive() && fog.intersects(enemy)) {
                return true;
            }
        }
        return false;
    }

    private void renderHazards(Graphics2D g2, int camY) {
        double roadCamY = roadCameraY(camY);
        for (HazardFog hazard : gameStateModel.getHazards()) {
            if (!hazard.isActive()) continue;
            int[] b = projectFocalBounds(hazard.getX(), hazard.getY(), hazard.getWidth(), hazard.getHeight(), roadCamY);
            if (b[1] + b[3] < RenderConfig.HORIZON_Y || b[1] > DECK_Y) continue;
            BufferedImage sprite = hazard.getCurrentSprite();
            if (sprite == null) sprite = hazard.getSprite();
            if (sprite == null) sprite = assetManager.getImage("kabut_pedih_0");
            Graphics2D copy = (Graphics2D)g2.create();
            copy.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.min(0.95f, 0.55f + hazard.getIntensity() * 0.04f)));
            if (sprite != null) copy.drawImage(sprite, b[0], b[1], b[2], b[3], null);
            else {
                copy.setColor(new Color(210, 215, 205, 185));
                copy.fillOval(b[0] + b[2] / 6, b[1] + b[3] / 6, b[2] * 2 / 3, b[3] * 2 / 3);
                copy.fillOval(b[0], b[1] + b[3] / 3, b[2] / 2, b[3] / 2);
                copy.fillOval(b[0] + b[2] / 2, b[1] + b[3] / 5, b[2] / 2, b[3] / 2);
            }
            copy.dispose();
            String fogLabel = "TAHAN KLIK: PADAMKAN";
            g2.setFont(FONT_HUD_9);
            int flW = g2.getFontMetrics().stringWidth(fogLabel);
            int flX = b[0] + (b[2] - flW) / 2;
            int flY = b[1] - 6;
            g2.setColor(new Color(15, 18, 24, 215));
            g2.fillRoundRect(flX - 5, flY - 11, flW + 10, 14, 5, 5);
            g2.setColor(new Color(254, 240, 138));
            g2.drawString(fogLabel, flX, flY);
        }
    }

    private void renderTurrets(Graphics2D g2, int camY) {
        long now = System.currentTimeMillis();
        double roadCamY = roadCameraY(camY);
        for (Turret turret : gameStateModel.getTurrets()) {
            if (!turret.isActive()) continue;
            int[] b = projectFocalBounds(turret.getX(), turret.getY(), turret.getWidth(), turret.getHeight(), roadCamY);
            if (b[1] + b[3] < RenderConfig.HORIZON_Y || b[1] > DECK_Y) continue;
            double scale = projectFocalScale(turret.getY() + turret.getHeight(), roadCamY);
            if (scale <= 0) continue;
            int centerX = b[0] + b[2] / 2;
            int centerY = b[1] + b[3] / 2;
            int radius = Math.max(2, (int)Math.round(turret.getWaveRadius() * scale));
            int pulse = (int)((now % 1200) * radius / 1200.0);
            g2.setColor(new Color(0, 0, 0, 110));
            g2.fillOval(b[0] + b[2] / 6, b[1] + b[3] - Math.max(2, b[3] / 10), b[2] * 2 / 3, Math.max(3, b[3] / 8));
            if (radius >= 8) {
                g2.setColor(new Color(56, 189, 248, 45));
                g2.setStroke(STROKE_1);
                g2.drawOval(centerX - radius, centerY - radius, radius * 2, radius * 2);
                g2.setColor(new Color(56, 189, 248, 70));
                g2.drawOval(centerX - pulse, centerY - pulse, pulse * 2, pulse * 2);
            }
            BufferedImage sprite = turret.getCurrentSprite();
            if (sprite != null) g2.drawImage(sprite, b[0], b[1], b[2], b[3], null);
            else { g2.setColor(new Color(0x36576B)); g2.fillRoundRect(b[0], b[1], b[2], b[3], 6, 6); }
            if (b[2] >= 20) {
                g2.setFont(FONT_HUD_9);
                g2.setColor(new Color(125, 211, 252));
                g2.drawString("POS SUARA", b[0] - 3, b[1] - 3);
            }
        }
    }

    private void renderEnemies(Graphics2D g2, int camY) {
        long now = System.currentTimeMillis();
        double roadCamY = roadCameraY(camY);
        List<Enemy> sorted = new java.util.ArrayList<>(gameStateModel.getEnemies());
        sorted.sort(java.util.Comparator.comparingDouble(Enemy::getY));
        for (Enemy enemy : sorted) {
            if (!enemy.isActive()) continue;
            double vW = (enemy instanceof MobilSemprot) ? enemy.getWidth() * 1.65 : enemy.getWidth();
            double vH = (enemy instanceof MobilSemprot) ? enemy.getHeight() * 1.55 : enemy.getHeight();
            int[] b = projectFocalBounds(enemy.getX() - (vW - enemy.getWidth()) / 2.0,
                enemy.getY() - (vH - enemy.getHeight()), vW, vH, roadCamY);
            if (b[1] + b[3] < RenderConfig.HORIZON_Y || b[1] > DECK_Y) continue;
            if (isEnemyConcealedByFog(enemy)) {
                g2.setFont(FONT_HUD_9);
                g2.setColor(new Color(240, 240, 240, 160));
                g2.drawString("?", b[0] + b[2] / 2, b[1] + b[3] / 2);
                continue;
            }
            int clashDx = 0;
            int clashDy = 0;
            if (enemy.isBlocked()) {
                double phase = now * 0.015 + System.identityHashCode(enemy) * 1.7;
                clashDy = (int) Math.round(Math.abs(Math.sin(phase)) * Math.max(2, b[3] * 0.12));
                clashDx = (int) Math.round(Math.cos(phase * 1.3) * Math.max(1, b[2] * 0.05));
            }
            g2.setColor(new Color(0, 0, 0, 100));
            g2.fillOval(b[0] + b[2] / 6, b[1] + b[3] - Math.max(2, b[3] / 10), b[2] * 2 / 3, Math.max(3, b[3] / 8));
            BufferedImage sprite = enemy.getCurrentSprite();
            if (sprite != null) g2.drawImage(sprite, b[0] + clashDx, b[1] + clashDy, b[2], b[3], null);
            else { g2.setColor(new Color(0xBD3944)); g2.fillRect(b[0] + clashDx, b[1] + clashDy, b[2], b[3]); }
            if (enemy instanceof MobilSemprot ms && ms.isSpraying()) {
                renderWaterCannonSpray(g2, b[0] + clashDx, b[1] + clashDy, b[2], b[3], now);
            }
            drawHealthBar(g2, b[0], b[1] - Math.max(3, b[3] / 7), b[2], enemy.getHealth(), enemy.getMaxHealth(), false);
        }
    }

    private void renderWaterCannonSpray(Graphics2D g2, int x, int y, int w, int h, long now) {
        int nozzleX = x + w / 2;
        int nozzleY = y + (int) Math.round(h * 0.36);
        int reach = Math.max(28, (int) Math.round(h * 1.55));
        int targetY = Math.min(DECK_Y - 6, y + h + reach);
        int spread = Math.max(8, (int) Math.round(w * 0.42));
        int sway = (int) Math.round(Math.sin(now * 0.018) * Math.max(3, w * 0.12));

        Graphics2D sg = (Graphics2D) g2.create();
        // Outer mist cone
        Polygon cone = new Polygon(
            new int[]{nozzleX - 3, nozzleX + 3, nozzleX + sway + spread, nozzleX + sway - spread},
            new int[]{nozzleY, nozzleY, targetY, targetY},
            4
        );
        sg.setColor(new Color(56, 189, 248, 125));
        sg.fillPolygon(cone);

        // High-pressure white/cyan inner jet
        sg.setColor(new Color(224, 247, 255, 220));
        sg.setStroke(new BasicStroke(Math.max(2f, w * 0.08f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        sg.drawLine(nozzleX, nozzleY, nozzleX + sway, targetY - 4);

        // Animated splash droplets at impact
        int pulse = (int) ((now / 45) % 6);
        sg.setColor(new Color(186, 230, 253, 210));
        for (int i = -2; i <= 2; i++) {
            int dropX = nozzleX + sway + i * (spread / 2) + ((i & 1) == 0 ? pulse : -pulse);
            int dropY = targetY - 4 + Math.abs(i) * 2;
            sg.fillOval(dropX - 3, dropY - 3, 6, 6);
        }
        sg.dispose();
    }

    private void renderTroops(Graphics2D g2, int camY) {
        long now = System.currentTimeMillis();
        double roadCamY = roadCameraY(camY);
        List<Troop> sorted = new java.util.ArrayList<>(gameStateModel.getPlayerTroops());
        sorted.sort(java.util.Comparator.comparingDouble(Troop::getY));
        for (Troop troop : sorted) {
            if (!troop.isActive()) continue;
            int[] b = projectFocalBounds(troop.getX(), troop.getY(), troop.getWidth(), troop.getHeight(), roadCamY);
            if (b[1] + b[3] < RenderConfig.HORIZON_Y || b[1] > DECK_Y) continue;
            int clashDx = 0;
            int clashDy = 0;
            if (troop.isBlocked()) {
                double phase = now * 0.015 + System.identityHashCode(troop) * 1.9;
                clashDy = -(int) Math.round(Math.abs(Math.sin(phase)) * Math.max(2, b[3] * 0.14));
                clashDx = (int) Math.round(Math.sin(phase * 1.3) * Math.max(1, b[2] * 0.05));
            }
            g2.setColor(COLOR_SHADOW);
            g2.fillOval(b[0] + b[2] / 6, b[1] + b[3] - Math.max(2, b[3] / 10), b[2] * 2 / 3, Math.max(3, b[3] / 8));
            BufferedImage sprite = troop.getCurrentSprite();
            if (sprite != null) g2.drawImage(sprite, b[0] + clashDx, b[1] + clashDy, b[2], b[3], null);
            else { g2.setColor(COLOR_COST_AFFORD_TXT); g2.fillRect(b[0] + clashDx, b[1] + clashDy, b[2], b[3]); }
            if (troop.isBlocked() && b[2] >= 14) {
                // Clash spark burst at point of contact
                int sparkR = Math.max(4, (int) Math.round(b[2] * 0.18)) + (int) ((now / 60) % 3);
                int sparkX = b[0] + b[2] / 2 + clashDx;
                int sparkY = b[1] + clashDy;
                g2.setColor(new Color(253, 224, 71, 200));
                g2.fillOval(sparkX - sparkR, sparkY - sparkR / 2, sparkR * 2, sparkR);
                g2.setColor(new Color(255, 255, 255, 220));
                g2.drawLine(sparkX - sparkR - 2, sparkY, sparkX + sparkR + 2, sparkY);
            }
            drawHealthBar(g2, b[0], b[1] - Math.max(3, b[3] / 7), b[2], troop.getHealth(), troop.getMaxHealth(), true);
            if (troop.hasSiPemberaniBuff()) {
                g2.setColor(COLOR_GOLD_TEXT);
                g2.setStroke(STROKE_1);
                g2.drawOval(b[0] - 2, b[1] - 2, b[2] + 4, b[3] + 4);
            }
        }
    }

    private void renderTimRedamResponders(Graphics2D g2, int camY) {
        List<com.ecowarrior.model.entity.TimRedamResponder> responders = gameStateModel.getTimRedamResponders();
        if (responders == null || responders.isEmpty()) return;
        double roadCamY = roadCameraY(camY);
        for (com.ecowarrior.model.entity.TimRedamResponder responder : responders) {
            int[] b = projectFocalBounds(responder.getX(), responder.getY(), 48, 48, roadCamY);
            if (b[1] + b[3] < RenderConfig.HORIZON_Y || b[1] > DECK_Y) continue;
            g2.setColor(COLOR_SHADOW);
            g2.fillOval(b[0] + b[2] / 6, b[1] + b[3] - Math.max(2, b[3] / 10), b[2] * 2 / 3, Math.max(3, b[3] / 8));
            BufferedImage sprite = responder.getCurrentSprite();
            if (sprite != null) g2.drawImage(sprite, b[0], b[1], b[2], b[3], null);
            else { g2.setColor(COLOR_COST_AFFORD_TXT); g2.fillRect(b[0], b[1], b[2], b[3]); }
            if (responder.isExtinguishing() && b[2] >= 16) {
                int fx = Math.max(8, b[2] / 2);
                int fy = Math.max(8, b[3] / 2);
                g2.setColor(COLOR_RESCUE_SPRAY);
                g2.fillOval(b[0] - fx / 2, b[1] - fy / 2, b[2] + fx, b[3] + fy);
                g2.setColor(COLOR_WHITE_200);
                g2.setStroke(STROKE_1);
                g2.drawOval(b[0] - fx / 2, b[1] - fy / 2, b[2] + fx, b[3] + fy);
            }
        }
    }

    private void renderProjectiles(Graphics2D g2, int camY) {
        double roadCamY = roadCameraY(camY);
        for (Projectile projectile : gameStateModel.getProjectiles()) {
            if (!projectile.isActive()) continue;
            double scale = projectFocalScale(projectile.getY(), roadCamY);
            if (scale <= 0.02) continue;
            double screenY = projectFocalY(scale);
            if (screenY < RenderConfig.HORIZON_Y - 16 || screenY > DECK_Y + 16) continue;
            int x = (int)Math.round(projectFocalX(projectile.getX(), scale));
            int y = (int)Math.round(screenY);
            int size = Math.max(2, (int)Math.round(14 * scale));
            if (projectile.getType() == Projectile.ProjectileType.WATER_SPRAY
                || projectile.getType() == Projectile.ProjectileType.EXTINGUISH_SPRAY) {
                g2.setColor(new Color(56, 189, 248, 190));
                g2.fillOval(x - size / 2, y - size / 2, size, size);
            } else if (projectile.getType() == Projectile.ProjectileType.BULLET) {
                g2.setColor(new Color(0xFFD700));
                g2.fillOval(x - size / 3, y - size / 3, Math.max(2, size * 2 / 3), Math.max(2, size * 2 / 3));
            } else {
                g2.setColor(new Color(160, 175, 190, 150));
                g2.fillOval(x - size / 2, y - size / 2, size, size);
            }
        }
    }

    /**
     * Draw health bar di atas entity.
     * @param g2 graphics
     * @param x bar X
     * @param y bar Y
     * @param w bar width
     * @param hp current HP
     * @param maxHp max HP
     * @param isPlayer true=green, false=red
     */
    private void drawHealthBar(Graphics2D g2, int x, int y, int w, int hp, int maxHp, boolean isPlayer) {
        if (w <= 2) return;
        int barH = Math.max(2, Math.min(4, w / 7));
        g2.setColor(COLOR_HP_BG);
        g2.fillRect(x, y, w, barH);

        double pct = Math.max(0.0, Math.min(1.0, (double) hp / maxHp));
        Color hpColor = isPlayer ? COLOR_HP_GREEN : COLOR_HP_RED;
        if (pct < 0.35) hpColor = COLOR_HP_ORANGE;

        g2.setColor(hpColor);
        g2.fillRect(x, y, (int) (w * pct), barH);
        g2.setColor(COLOR_CURB_DARK);
        g2.drawRect(x, y, w, barH);
    }

    private void renderCommandMarker(Graphics2D g2) {
        if (commandTarget != null) {
            long elapsed = System.currentTimeMillis() - commandMarkerTime;
            if (elapsed < 1200) {
                int r = 18 + (int) (elapsed / 40);
                float alpha = Math.max(0f, 1.0f - (elapsed / 1200f));
                Graphics2D gCopy = (Graphics2D) g2.create();
                gCopy.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
                gCopy.setColor(new Color(0xF6AD55));
                gCopy.setStroke(new BasicStroke(2));
                gCopy.drawOval(commandTarget.x - r, commandTarget.y - r, r * 2, r * 2);
                gCopy.drawLine(commandTarget.x - r - 4, commandTarget.y, commandTarget.x + r + 4, commandTarget.y);
                gCopy.drawLine(commandTarget.x, commandTarget.y - r - 4, commandTarget.x, commandTarget.y + r + 4);
                gCopy.dispose();
            } else {
                commandTarget = null;
            }
        }
    }

    public boolean isDropZoneValid(int sx, int sy) {
        if (selectedTroopIndex < 0 || sy < RenderConfig.HORIZON_Y || sy >= DECK_Y) return false;
        double cameraY = gameStateModel.getCameraY();
        int unitHeight = selectedTroopIndex == TURRET_CARD_INDEX ? 60 : 64;
        double[] focalWorld = unprojectFocal(sx, sy, roadCameraY(cameraY));
        boolean focalValid = focalWorld != null && isInsideFocalDropZone(focalWorld[0], focalWorld[1], unitHeight);
        boolean legacyValid = WorldProjection.isInsidePlacementLaneScreen(sx, sy, cameraY,
            PLACEMENT_ROAD_INSET, GameStateModel.DROP_ZONE_MIN_Y + unitHeight);
        if (!focalValid && !legacyValid) return false;
        boolean jammerActive = presenter != null && presenter.isJammerActive();
        if (selectedTroopIndex >= CARD_COSTS.length) return false;
        int cost = CARD_COSTS[selectedTroopIndex];
        if (jammerActive && selectedTroopIndex < TROOP_CARD_COUNT) cost = (int)Math.round(cost * 1.2);
        if (selectedTroopIndex == TURRET_CARD_INDEX && jammerActive) return false;
        return gameStateModel.getSolidarityPoints() >= cost;
    }

    /**
     * Render visualisasi area boleh vs dilarang drop pasukan:
     * - Hijau & Lajur Taktis: Seluruh badan jalan protokol dapat dipilih sebagai target lajur gerak.
     *   Pasukan otomatis berangkat dari pangkal jalan bawah (zona konsolidasi) menuju lajur tersebut.
     * - Merah: Trotoar dan area luar jalan raya yang dilarang.
     */
    private void renderDropZones(Graphics2D g2) {
        if (selectedTroopIndex < 0 && !isDraggingTroop) return;
        boolean validHover = isDropZoneValid(mouseX, mouseY);
        double cameraY = gameStateModel.getCameraY();
        int unitHeight = selectedTroopIndex == TURRET_CARD_INDEX ? 60 : 64;
        double laneLeft = WorldProjection.ROAD_WORLD_LEFT + PLACEMENT_ROAD_INSET;
        double laneRight = WorldProjection.ROAD_WORLD_RIGHT - PLACEMENT_ROAD_INSET;
        int firstY = Math.max(WorldProjection.HORIZON_Y + 8,
            (int)Math.ceil(WorldProjection.projectY(GameStateModel.DROP_ZONE_MIN_Y + unitHeight, cameraY)));
        int lastY = Math.min(DECK_Y - 1,
            (int)Math.floor(WorldProjection.projectY(GameStateModel.DROP_ZONE_MAX_Y, cameraY)));
        if (firstY > lastY) return;
        Polygon rallyLane = new Polygon();
        for (int y = firstY; y <= lastY; y += 5) {
            double worldY = WorldProjection.unprojectY(y, cameraY);
            rallyLane.addPoint((int)Math.round(WorldProjection.projectX(laneLeft, worldY, cameraY)), y);
        }
        for (int y = lastY; y >= firstY; y -= 5) {
            double worldY = WorldProjection.unprojectY(y, cameraY);
            rallyLane.addPoint((int)Math.round(WorldProjection.projectX(laneRight, worldY, cameraY)), y);
        }
        g2.setColor(COLOR_RALLY_LANE);
        g2.fillPolygon(rallyLane);
        g2.setColor(new Color(74, 222, 128, 150));
        g2.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        int previousX = -1, previousY = -1;
        for (int y = firstY; y <= lastY; y += 5) {
            double worldY = WorldProjection.unprojectY(y, cameraY);
            int center = (int)Math.round(WorldProjection.roadCenterAt(worldY, cameraY));
            if (previousX >= 0) g2.drawLine(previousX, previousY, center, y);
            previousX = center;
            previousY = y;
        }
        if (validHover) {
            double worldY = WorldProjection.unprojectY(mouseY, cameraY);
            int center = (int)Math.round(WorldProjection.roadCenterAt(worldY, cameraY));
            int width = Math.max(12, (int)Math.round(WorldProjection.roadWidthAt(worldY, cameraY)
                * ((laneRight - laneLeft) / WorldProjection.ROAD_BASE_WIDTH)));
            g2.setColor(new Color(74, 222, 128, 92));
            g2.fillRoundRect(center - width / 2, mouseY - 4, width, 8, 6, 6);
        }
    }

    private void renderGhostPreview(Graphics2D g2, int camY) {
        if (selectedTroopIndex >= 0 && selectedTroopIndex < CARD_COUNT) {
            boolean isValid = isDropZoneValid(mouseX, mouseY);

            Graphics2D gCopy = (Graphics2D) g2.create();
            gCopy.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.85f));

            BufferedImage ghostImg = assetManager.getImage(CARD_SPRITES[selectedTroopIndex]);
            int worldHeight = selectedTroopIndex == TURRET_CARD_INDEX ? 60 : 64;
            int worldWidth = 48;
            double roadCamY = roadCameraY(camY);
            double[] focal = unprojectFocal(mouseX, mouseY, roadCamY);
            double worldX = focal != null ? focal[0] : WorldProjection.unprojectX(mouseX, mouseY, camY);
            double worldY = focal != null ? focal[1] : WorldProjection.unprojectY(mouseY, camY);
            int[] previewBounds = projectFocalBounds(worldX - worldWidth / 2.0,
                worldY - worldHeight, worldWidth, worldHeight, roadCamY);
            int targetX = previewBounds[0];
            int targetY = previewBounds[1];
            int gw = previewBounds[2];
            int gh = previewBounds[3];
            double scale = projectFocalScale(worldY, roadCamY);
            if (scale <= 0.05) scale = 0.5;

            // Lingkaran status di bawah kaki unit
            gCopy.setColor(isValid ? new Color(74, 222, 128, 160) : new Color(239, 68, 68, 180));
            int shadowW = Math.max(8, gw);
            int shadowH = Math.max(3, (int)Math.round(10 * scale));
            gCopy.fillOval(mouseX - shadowW / 2, mouseY - shadowH / 2, shadowW, shadowH);
            gCopy.setColor(isValid ? new Color(74, 222, 128) : new Color(239, 68, 68));
            gCopy.setStroke(STROKE_2);
            gCopy.drawOval(mouseX - shadowW / 2, mouseY - shadowH / 2, shadowW, shadowH);

            // Sprite unit
            if (ghostImg != null) {
                gCopy.drawImage(ghostImg, targetX, targetY, gw, gh, null);
            }

            // Teks status di atas kepala (pakai koordinat fokal agar 100% akurat)
            gCopy.setFont(hudFontSm);
            String statusText = isValid ? "SIAP" : placementRejectReason(worldX, worldY);
            int tw = gCopy.getFontMetrics().stringWidth(statusText);
            int badgeW = tw + 12;
            int badgeH = 18;
            int badgeX = mouseX + gw / 2 + 8;
            double stageLabelY = WorldProjection.projectY(GameStateModel.DROP_ZONE_MIN_Y, camY);
            if (Math.abs(targetY - stageLabelY) < 34) {
                int stageLabelW = gCopy.getFontMetrics().stringWidth("PANGKAL PASUKAN") + 12;
                int stageLabelRight = (int)Math.round(WorldProjection.roadCenterAt(GameStateModel.DROP_ZONE_MIN_Y, camY)
                    + stageLabelW / 2.0);
                badgeX = Math.max(badgeX, stageLabelRight + 8);
            }
            if (badgeX + badgeW > getWidth() - 8) badgeX = mouseX - gw / 2 - badgeW - 8;
            badgeX = Math.max(8, Math.min(getWidth() - badgeW - 8, badgeX));
            int badgeY = Math.max(WorldProjection.HORIZON_Y + 4,
                Math.min(DECK_Y - badgeH - 4, targetY - badgeH / 2));
            gCopy.setColor(new Color(15, 18, 24, 210));
            gCopy.fillRoundRect(badgeX, badgeY, badgeW, badgeH, 6, 6);
            gCopy.setColor(isValid ? new Color(134, 239, 172) : new Color(252, 165, 165));
            gCopy.drawString(statusText, badgeX + 6, badgeY + 13);

            gCopy.dispose();
        }
    }

    // ========== 3. RENDER HORIZON KEJAUHAN & MINIMAP JALAN MEMANJANG ==========

    // renderDistantHorizon() removed - now handled by CityBackgroundRenderer

    private void renderHoverTargetRing(Graphics2D g2, int camY) {
        if (selectedTroopIndex >= 0 || mouseY < RenderConfig.HORIZON_Y || mouseY >= DECK_Y) return;
        double roadCamY = roadCameraY(camY);
        HazardFog hoverFog = findFogAtScreen(mouseX, mouseY, camY);
        if (hoverFog != null) {
            int[] b = projectFocalBounds(hoverFog.getX(), hoverFog.getY(), hoverFog.getWidth(), hoverFog.getHeight(), roadCamY);
            g2.setColor(new Color(79, 209, 197, 210));
            g2.setStroke(STROKE_2);
            g2.drawOval(b[0] - 4, b[1] - 4, b[2] + 8, b[3] + 8);
            return;
        }
        for (Enemy enemy : gameStateModel.getEnemies()) {
            if (!enemy.isActive() || isEnemyConcealedByFog(enemy)) continue;
            int[] b = projectFocalBounds(enemy.getX(), enemy.getY(), enemy.getWidth(), enemy.getHeight(), roadCamY);
            if (mouseX >= b[0] - 6 && mouseX <= b[0] + b[2] + 6 && mouseY >= b[1] - 6 && mouseY <= b[1] + b[3] + 6) {
                g2.setColor(new Color(245, 101, 101, 210));
                g2.setStroke(STROKE_2);
                g2.drawOval(b[0] - 4, b[1] + b[3] - Math.max(4, b[3] / 4), b[2] + 8, Math.max(8, b[3] / 3));
                break;
            }
        }
    }

    private void renderJuiceEffects(Graphics2D g2, int camY) {
        long now = System.currentTimeMillis();
        double roadCamY = roadCameraY(camY);

        // Detect model milestones for floating combat text & deploy ripples
        int curDestroyer = gameStateModel.getPlayerDestroyerCount();
        if (curDestroyer > lastDestroyerCount) {
            double fx = 400, fy = Math.max(180, camY + 260);
            floatingTexts.add(new FloatingText(fx, fy, "LAWAN MUNDUR! +POIN", COLOR_GOLD_TEXT));
        }
        lastDestroyerCount = curDestroyer;

        int curFire = gameStateModel.getPlayerFireCount();
        if (curFire > lastFireCount) {
            double fx = 400, fy = Math.max(180, camY + 240);
            floatingTexts.add(new FloatingText(fx, fy, "KABUT PADAM! +10", COLOR_COST_AFFORD_TXT));
        }
        lastFireCount = curFire;

        List<Troop> troops = gameStateModel.getPlayerTroops();
        if (troops.size() > lastTroopCount && !troops.isEmpty()) {
            Troop newest = troops.get(troops.size() - 1);
            deployRipples.add(new DeployRipple(newest.getX() + newest.getWidth() / 2.0, newest.getY() + newest.getHeight()));
        }
        lastTroopCount = troops.size();

        // Render expanding deploy ripples
        for (DeployRipple r : deployRipples) {
            long age = now - r.startTime;
            if (age > 650) { deployRipples.remove(r); continue; }
            double scale = projectFocalScale(r.worldY, roadCamY);
            if (scale <= 0.05) continue;
            int sx = (int) Math.round(projectFocalX(r.worldX, scale));
            int sy = (int) Math.round(projectFocalY(scale));
            float p = age / 650f;
            int rw = (int) Math.round((24 + 54 * p) * scale);
            int rh = Math.max(4, rw / 3);
            int alpha = Math.max(0, Math.min(220, (int) ((1.0f - p) * 220)));
            g2.setColor(new Color(74, 222, 128, alpha));
            g2.setStroke(STROKE_2);
            g2.drawOval(sx - rw / 2, sy - rh / 2, rw, rh);
        }

        // Render rising floating combat text
        g2.setFont(FONT_HUD_SM);
        for (FloatingText ft : floatingTexts) {
            long age = now - ft.startTime;
            if (age > 1100) { floatingTexts.remove(ft); continue; }
            double scale = projectFocalScale(ft.worldY, roadCamY);
            if (scale <= 0.05) scale = 0.5;
            int sx = (int) Math.round(projectFocalX(ft.worldX, scale));
            int sy = (int) Math.round(projectFocalY(scale)) - (int) (age * 0.038);
            int alpha = Math.max(0, Math.min(255, (int) ((1.0 - age / 1100.0) * 255)));
            int tw = g2.getFontMetrics().stringWidth(ft.text);
            g2.setColor(new Color(0, 0, 0, alpha));
            g2.drawString(ft.text, sx - tw / 2 + 1, sy + 1);
            g2.setColor(new Color(ft.color.getRed(), ft.color.getGreen(), ft.color.getBlue(), alpha));
            g2.drawString(ft.text, sx - tw / 2, sy);
        }
    }

    private void renderAtmosphericLighting(Graphics2D g2) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        // 1. Lazy-cached radial vignette (zero per-frame allocation)
        if (cachedVignette == null || cachedVignetteW != w || cachedVignetteH != h) {
            cachedVignetteW = w;
            cachedVignetteH = h;
            cachedVignette = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            Graphics2D vg = cachedVignette.createGraphics();
            float cx = w * 0.5f;
            float cy = h * 0.46f;
            float radius = (float) Math.hypot(cx, cy);
            RadialGradientPaint rgp = new RadialGradientPaint(
                cx, cy, radius,
                new float[]{0.0f, 0.58f, 0.85f, 1.0f},
                new Color[]{
                    new Color(0, 0, 0, 0),
                    new Color(10, 14, 24, 0),
                    new Color(10, 14, 24, 48),
                    new Color(8, 10, 18, 96)
                }
            );
            vg.setPaint(rgp);
            vg.fillRect(0, 0, w, h);
            vg.dispose();
        }
        g2.drawImage(cachedVignette, 0, 0, null);

        // 2. Subtle warm diagonal sunbeams from top-right sun
        int sunX = w - 80;
        int sunY = 72;
        Graphics2D lg = (Graphics2D) g2.create();
        lg.setColor(new Color(255, 232, 160, 14));
        int[][] rays = {
            {sunX - 18, sunY + 12, sunX - 280, 320, sunX - 210, 320, sunX + 10, sunY + 26},
            {sunX - 30, sunY + 4, sunX - 420, 290, sunX - 365, 290, sunX - 10, sunY + 18},
            {sunX + 6, sunY + 20, sunX - 135, 340, sunX - 80, 340, sunX + 26, sunY + 26}
        };
        for (int[] r : rays) {
            lg.fillPolygon(new int[]{r[0], r[2], r[4], r[6]}, new int[]{r[1], r[3], r[5], r[7]}, 4);
        }

        // 3. Ambient floating dust motes catching sunlight
        long now = System.currentTimeMillis();
        for (int i = 0; i < 16; i++) {
            double t = now * 0.018 + i * 73.0;
            int mx = (int) ((i * 97 + t * (0.4 + (i % 3) * 0.2)) % w);
            int my = 95 + (int) ((i * 53 + Math.sin(t * 0.03) * 18 + t * 0.15) % (DECK_Y - 120));
            int alpha = 35 + (int) (35 * (0.5 + 0.5 * Math.sin(now * 0.003 + i)));
            lg.setColor(new Color(255, 240, 185, alpha));
            lg.fillRect(mx, my, (i % 3 == 0) ? 3 : 2, (i % 3 == 0) ? 3 : 2);
        }
        lg.dispose();
    }

    /** Tactical Road Gauge (Minimap Vertikal) */
    private void renderTacticalRoadGauge(Graphics2D g2, int camY) {
        int gx = CAMERA_GAUGE_X;
        int gy = CAMERA_GAUGE_Y;
        int gw = CAMERA_GAUGE_W;
        int gh = CAMERA_GAUGE_H;

        g2.setColor(new Color(14, 18, 26, 215));
        g2.fillRoundRect(gx, gy, gw, gh, 10, 10);
        g2.setColor(COLOR_GAUGE_BORDER);
        g2.setStroke(STROKE_1);
        g2.drawRoundRect(gx, gy, gw, gh, 10, 10);

        g2.setFont(FONT_HUD_9);
        g2.setColor(COLOR_GOLD_BORDER);
        g2.drawString("ISTANA", gx + 5, gy + 14);
        g2.setColor(COLOR_ZONE_TEXT);
        g2.drawString("PANGKAL", gx + 3, gy + gh - 7);

        int railTop = CAMERA_RAIL_TOP;
        int railBot = CAMERA_RAIL_BOTTOM;
        int railH = railBot - railTop;
        g2.setColor(COLOR_GAUGE_RAIL);
        g2.fillRect(gx + gw / 2 - 2, railTop, 4, railH);

        g2.setColor(COLOR_HP_RED);
        for (Enemy e : gameStateModel.getEnemies()) {
            if (!e.isActive() || isEnemyConcealedByFog(e)) continue;
            double pct = Math.max(0.0, Math.min(1.0, e.getY() / (double) GameStateModel.WORLD_HEIGHT));
            int ey = (int) (railTop + pct * railH);
            g2.fillOval(gx + gw / 2 - 3, ey - 3, 6, 6);
        }

        g2.setColor(COLOR_COST_AFFORD_TXT);
        for (Troop t : gameStateModel.getPlayerTroops()) {
            if (!t.isActive()) continue;
            double pct = Math.max(0.0, Math.min(1.0, t.getY() / (double) GameStateModel.WORLD_HEIGHT));
            int ty = (int) (railTop + pct * railH);
            g2.fillOval(gx + gw / 2 - 3, ty - 3, 6, 6);
        }

        double camPct = Math.max(0.0, Math.min(1.0, camY / (double) (GameStateModel.WORLD_HEIGHT - GameStateModel.VIEWPORT_HEIGHT)));
        int viewBoxH = (int) (GameStateModel.VIEWPORT_HEIGHT / (double) GameStateModel.WORLD_HEIGHT * railH);
        int viewBoxY = (int) (railTop + camPct * (railH - viewBoxH));

        g2.setColor(COLOR_GAUGE_VIEW_BG);
        g2.fillRoundRect(gx + 3, viewBoxY, gw - 6, viewBoxH, 5, 5);
        g2.setColor(COLOR_GOLD_BORDER);
        g2.setStroke(STROKE_1_5);
        g2.drawRoundRect(gx + 3, viewBoxY, gw - 6, viewBoxH, 5, 5);

        g2.setColor(COLOR_NAV_BTN_BG);
        g2.fillRoundRect(CAMERA_BUTTON_X, CAMERA_TOP_BUTTON_Y, CAMERA_BUTTON_W, 19, 6, 6);
        g2.setColor(COLOR_GAUGE_BORDER);
        g2.setStroke(STROKE_1);
        g2.drawRoundRect(CAMERA_BUTTON_X, CAMERA_TOP_BUTTON_Y, CAMERA_BUTTON_W, 19, 6, 6);
        g2.setColor(COLOR_GOLD_BORDER);
        g2.setFont(FONT_HUD_9);
        g2.drawString("TOP", CAMERA_BUTTON_X + 16, CAMERA_TOP_BUTTON_Y + 13);

        g2.setColor(COLOR_NAV_BTN_BG);
        g2.fillRoundRect(CAMERA_BUTTON_X, CAMERA_BOTTOM_BUTTON_Y, CAMERA_BUTTON_W, 19, 6, 6);
        g2.setColor(COLOR_GAUGE_BORDER);
        g2.drawRoundRect(CAMERA_BUTTON_X, CAMERA_BOTTOM_BUTTON_Y, CAMERA_BUTTON_W, 19, 6, 6);
        g2.setColor(COLOR_ZONE_TEXT);
        g2.drawString("BOT", CAMERA_BUTTON_X + 16, CAMERA_BOTTOM_BUTTON_Y + 13);
    }

    /** Floating Pill Status Kamera Manual */
    private void renderManualCameraPill(Graphics2D g2) {
        if (!gameStateModel.isManualCameraActive()) return;

        int px = CAMERA_PILL_X;
        int py = CAMERA_PILL_Y;
        int pw = CAMERA_PILL_W;
        int ph = CAMERA_PILL_H;

        g2.setColor(COLOR_MANUAL_PILL_BG);
        g2.fillRoundRect(px, py, pw, ph, 13, 13);
        g2.setColor(COLOR_GOLD_BORDER);
        g2.setStroke(STROKE_1_5);
        g2.drawRoundRect(px, py, pw, ph, 13, 13);

        g2.setFont(FONT_HUD_10);
        g2.setColor(COLOR_CREAM_TEXT);
        g2.drawString(CAMERA_PILL_LABEL, px + 8, py + 15);
    }

    // ========== 4. RENDER HUD ATAS & DECK BAWAH ==========

    private void renderTopHUD(Graphics2D g2) {
        int w = getWidth();
        g2.setColor(new Color(14, 17, 24, 232));
        g2.fillRoundRect(10, 8, w - 20, 42, 10, 10);
        g2.setColor(COLOR_GOLD_BORDER);
        g2.setStroke(STROKE_1);
        g2.drawRoundRect(10, 8, w - 20, 42, 10, 10);

        // Poin Kebersamaan Pill
        g2.setColor(new Color(45, 36, 16));
        g2.fillRoundRect(18, 14, 92, 30, 7, 7);
        g2.setColor(COLOR_GOLD_BORDER);
        g2.drawRoundRect(18, 14, 92, 30, 7, 7);
        g2.setFont(FONT_HUD_9);
        g2.setColor(COLOR_GOLD_BORDER);
        g2.drawString("POIN", 25, 33);
        g2.setFont(FONT_HUD_18);
        g2.setColor(COLOR_GOLD_TEXT);
        g2.drawString(String.valueOf(gameStateModel.getSolidarityPoints()), 56, 35);

        // Level + Timer
        g2.setFont(FONT_HUD_SM);
        g2.setColor(COLOR_SLATE_TEXT);
        long sec = gameStateModel.getElapsedTime() / 1000;
        String timeStr = String.format("%02d:%02d", sec / 60, sec % 60);
        String lvlStr = switch (gameStateModel.getCurrentLevel()) {
            case 1 -> "Lv.1 Simpang Awal";
            case 2 -> "Lv.2 Gedung Sidang";
            case 3 -> "Lv.3 Gerbang WNK";
            default -> "Misi Aksi";
        };
        g2.drawString(lvlStr, 122, 26);
        g2.setFont(FONT_HUD_9);
        g2.setColor(COLOR_MUTED_TEXT);
        g2.drawString("WAKTU " + timeStr, 122, 40);

        // Stats pills (Destroyer, Fire, Achievement, Gelar)
        g2.setFont(FONT_HUD_9);
        g2.setColor(COLOR_MUTED_TEXT);
        g2.drawString("LAWAN", 285, 25);
        g2.setFont(FONT_HUD);
        g2.setColor(COLOR_CREAM_TEXT);
        g2.drawString(String.valueOf(gameStateModel.getPlayerDestroyerCount()), 285, 40);

        g2.setFont(FONT_HUD_9);
        g2.setColor(COLOR_MUTED_TEXT);
        g2.drawString("KABUT", 350, 25);
        g2.setFont(FONT_HUD);
        g2.setColor(COLOR_COST_AFFORD_TXT);
        g2.drawString(String.valueOf(gameStateModel.getPlayerFireCount()), 350, 40);

        g2.setFont(FONT_HUD_9);
        g2.setColor(COLOR_MUTED_TEXT);
        g2.drawString("SKOR", 415, 25);
        g2.setFont(FONT_HUD);
        g2.setColor(COLOR_HP_ORANGE);
        g2.drawString(String.valueOf(gameStateModel.getPlayerAchievement()), 415, 40);

        String title = switch (gameStateModel.getCurrentGelar()) {
            case 1 -> "Suara Kecil";
            case 2 -> "Barisan Panjang";
            case 3 -> "Sampai Gerbang";
            default -> "Pejuang Baru";
        };
        g2.setFont(FONT_HUD_9);
        g2.setColor(COLOR_MUTED_TEXT);
        g2.drawString("GELAR", 482, 25);
        g2.setFont(FONT_HUD_SM);
        g2.setColor(COLOR_VOLUNTEER_TXT);
        g2.drawString(title, 482, 40);

        // Pause Button
        g2.setColor(COLOR_NAV_BTN_BG);
        g2.fillRoundRect(w - 88, 15, 72, 28, 7, 7);
        g2.setColor(COLOR_GOLD_BORDER);
        g2.drawRoundRect(w - 88, 15, 72, 28, 7, 7);
        g2.setFont(FONT_HUD_SM);
        g2.setColor(COLOR_CREAM_TEXT);
        g2.drawString("Jeda [P]", w - 77, 33);

        // Sleek Quorum Progress Bar
        int barX = 220;
        int barY = 54;
        int barW = 360;
        int barH = 18;
        g2.setColor(new Color(14, 17, 24, 220));
        g2.fillRoundRect(barX, barY, barW, barH, 9, 9);
        g2.setColor(COLOR_GAUGE_BORDER);
        g2.drawRoundRect(barX, barY, barW, barH, 9, 9);
        int pct = Math.max(0, Math.min(100, gameStateModel.getBreachedPercentage()));
        int fillW = (int)Math.round((barW - 6) * pct / 100.0);
        if (fillW > 0) {
            g2.setColor(pct >= 100 ? COLOR_GOLD_BORDER : COLOR_ZONE_TEXT);
            g2.fillRoundRect(barX + 3, barY + 3, fillW, barH - 6, 6, 6);
        }
        g2.setFont(FONT_HUD_9);
        g2.setColor(Color.WHITE);
        String quorum = "KUORUM " + pct + "% · " + gameStateModel.getTroopsBreachedCount() + "/" + gameStateModel.getTargetBreachedCount();
        int textW = g2.getFontMetrics().stringWidth(quorum);
        g2.drawString(quorum, barX + (barW - textW) / 2, barY + 13);
    }

    private void renderBottomDeck(Graphics2D g2) {
        int w = getWidth();

        g2.setColor(COLOR_DOCK_BG);
        g2.fillRoundRect(20, DECK_Y, w - 40, DECK_H, 14, 14);
        g2.setColor(COLOR_GOLD_BORDER);
        g2.setStroke(STROKE_1_5);
        g2.drawRoundRect(20, DECK_Y, w - 40, DECK_H, 14, 14);

        g2.setFont(FONT_HUD_SM);
        g2.setColor(COLOR_SUBTITLE_TEXT);
        g2.drawString("Pilih unit [1-4] / [T] Pos Suara · Klik di mana saja di jalan untuk turunkan · Tahan klik pada kabut · [P] Jeda", 42, DECK_Y + 18);

        boolean jammerActive = presenter != null && presenter.isJammerActive();
        int hoveredCard = getCardIndexAt(mouseX, mouseY);
        for (int i = 0; i < CARD_COUNT; i++) {
            Rectangle card = getCardBounds(i);
            int cx = card.x;
            boolean isSelected = (selectedTroopIndex == i);
            boolean isHovered = (hoveredCard == i);
            int cardY = card.y - (isHovered && !isSelected ? 4 : 0);
            int cost = (i < TROOP_CARD_COUNT && jammerActive) ? (int)Math.round(CARD_COSTS[i] * 1.2) : CARD_COSTS[i];
            boolean canAfford = gameStateModel.getSolidarityPoints() >= cost && !(i == TURRET_CARD_INDEX && jammerActive);

            if (isSelected) {
                g2.setColor(COLOR_CARD_SELECTED_BG);
                g2.fillRoundRect(cx, cardY, CARD_W, CARD_H, 10, 10);
                g2.setColor(COLOR_GOLD_TEXT);
                g2.setStroke(STROKE_2_5);
                g2.drawRoundRect(cx, cardY, CARD_W, CARD_H, 10, 10);
            } else if (isHovered) {
                g2.setColor(canAfford ? new Color(0x28, 0x31, 0x42) : COLOR_CARD_UNAFFORD_BG);
                g2.fillRoundRect(cx, cardY, CARD_W, CARD_H, 10, 10);
                g2.setColor(canAfford ? COLOR_GOLD_BORDER : COLOR_CARD_UNAFFORD_BORDER);
                g2.setStroke(STROKE_2);
                g2.drawRoundRect(cx, cardY, CARD_W, CARD_H, 10, 10);
            } else {
                g2.setColor(canAfford ? COLOR_CARD_AFFORD_BG : COLOR_CARD_UNAFFORD_BG);
                g2.fillRoundRect(cx, cardY, CARD_W, CARD_H, 10, 10);
                g2.setColor(canAfford ? COLOR_CARD_AFFORD_BORDER : COLOR_CARD_UNAFFORD_BORDER);
                g2.setStroke(STROKE_1);
                g2.drawRoundRect(cx, cardY, CARD_W, CARD_H, 10, 10);
            }

            g2.setColor(isSelected ? COLOR_GOLD_TEXT : COLOR_GOLD_BORDER);
            g2.fillRoundRect(cx + 5, cardY + 5, 24, 15, 4, 4);
            g2.setFont(FONT_HUD_9);
            g2.setColor(Color.BLACK);
            g2.drawString(CARD_KEYS[i], cx + 8, cardY + 16);

            BufferedImage slotFrame = assetManager.getScaledImage(isSelected ? "slot_small_a" : "slot_small_b", 48, 52);
            if (slotFrame != null) {
                g2.drawImage(slotFrame, cx + (CARD_W - 48) / 2, cardY + 18, null);
            }

            int pw = (i == TURRET_CARD_INDEX) ? 40 : 34;
            int ph = (i == TURRET_CARD_INDEX) ? 40 : 44;
            BufferedImage pImg = assetManager.getScaledImage(CARD_SPRITES[i], pw, ph);
            if (pImg != null) {
                g2.drawImage(pImg, cx + (CARD_W - pw) / 2, cardY + 22, null);
            }

            g2.setFont(FONT_HUD_10);
            g2.setColor(canAfford ? Color.WHITE : COLOR_MUTED_TEXT);
            int nw = g2.getFontMetrics().stringWidth(CARD_NAMES[i]);
            g2.drawString(CARD_NAMES[i], cx + (CARD_W - nw) / 2, cardY + 76);

            g2.setColor(canAfford ? COLOR_COST_AFFORD_BG : COLOR_COST_UNAFFORD_BG);
            g2.fillRoundRect(cx + 12, cardY + 81, CARD_W - 24, 16, 6, 6);
            g2.setFont(FONT_HUD_9);
            g2.setColor(canAfford ? COLOR_COST_AFFORD_TXT : COLOR_COST_UNAFFORD_TXT);
            String costStr = cost + " POIN";
            int cw = g2.getFontMetrics().stringWidth(costStr);
            g2.drawString(costStr, cx + (CARD_W - cw) / 2, cardY + 93);
        }

        if (hoveredCard >= 0 && hoveredCard < CARD_ROLES.length) {
            Rectangle hCard = getCardBounds(hoveredCard);
            String tip = CARD_NAMES[hoveredCard] + " · " + CARD_ROLES[hoveredCard];
            g2.setFont(FONT_HUD_9);
            int tipW = g2.getFontMetrics().stringWidth(tip) + 16;
            int tipX = Math.max(24, Math.min(w - tipW - 24, hCard.x + (hCard.width - tipW) / 2));
            int tipY = DECK_Y - 24;
            g2.setColor(new Color(14, 17, 24, 235));
            g2.fillRoundRect(tipX, tipY, tipW, 20, 7, 7);
            g2.setColor(COLOR_GOLD_BORDER);
            g2.setStroke(STROKE_1);
            g2.drawRoundRect(tipX, tipY, tipW, 20, 7, 7);
            g2.setColor(COLOR_CREAM_TEXT);
            g2.drawString(tip, tipX + 8, tipY + 14);
        }
    }

    private void renderWNKJammerIndicator(Graphics2D g2) {
        if (gameStateModel.getCurrentLevel() != 3 || presenter == null || !presenter.isJammerActive()) return;
        int pulse = 65 + (int) (55 * (0.5 + 0.5 * Math.sin(System.currentTimeMillis() * 0.01)));
        g2.setColor(new Color(220, 38, 38, pulse));
        g2.setStroke(STROKE_3);
        g2.drawRect(2, 2, getWidth() - 4, getHeight() - 4);

        int x = 592;
        int y = 54;
        g2.setColor(new Color(112, 24, 30, 238));
        g2.fillRoundRect(x, y, 144, 22, 8, 8);
        g2.setColor(new Color(255, 130, 120));
        g2.setStroke(STROKE_1);
        g2.drawRoundRect(x, y, 144, 22, 8, 8);
        g2.setFont(FONT_HUD_9);
        g2.setColor(Color.WHITE);
        g2.drawString("JAMMER AKTIF · +20%", x + 10, y + 15);
    }

    private void renderPauseOverlay(Graphics2D g2) {
        int w = getWidth();
        int h = getHeight();

        g2.setColor(new Color(0, 0, 0, 190));
        g2.fillRect(0, 0, w, h);

        int pw = 420;
        int ph = 180;
        int px = (w - pw) / 2;
        int py = (h - ph) / 2;

        g2.setColor(new Color(0x1A202C));
        g2.fillRoundRect(px, py, pw, ph, 16, 16);
        g2.setColor(new Color(0xDDA946));
        g2.setStroke(new BasicStroke(2));
        g2.drawRoundRect(px, py, pw, ph, 16, 16);

        g2.setFont(titleFont);
        g2.setColor(new Color(0xFFD700));
        String pTitle = "PERMAINAN DIJEDA";
        int tw = g2.getFontMetrics().stringWidth(pTitle);
        g2.drawString(pTitle, px + (pw - tw) / 2, py + 48);

        g2.setFont(hudFont);
        g2.setColor(new Color(0xE2E8F0));
        String ins1 = "Tekan [P] untuk Melanjutkan Permainan";
        int iw1 = g2.getFontMetrics().stringWidth(ins1);
        g2.drawString(ins1, px + (pw - iw1) / 2, py + 95);

        g2.setColor(new Color(0xCBD5E1));
        String ins2 = "Tekan [Spasi] untuk Simpan Skor & Ke Menu";
        int iw2 = g2.getFontMetrics().stringWidth(ins2);
        g2.drawString(ins2, px + (pw - iw2) / 2, py + 128);
    }

    private void renderAchievementBannerPopup(Graphics2D g2) {
        if (!gameStateModel.isAchievementBannerActive()) return;
        float alpha = gameStateModel.getBannerAlpha();
        if (alpha <= 0.01f) return;

        int bw = 500;
        int bh = 64;
        int bx = (getWidth() - bw) / 2;
        int by = 86;

        Graphics2D g2d = (Graphics2D) g2.create();
        g2d.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));

        g2d.setColor(new Color(0x0F, 0x17, 0x2A, 240));
        g2d.fillRoundRect(bx, by, bw, bh, 12, 12);

        g2d.setStroke(STROKE_2);
        g2d.setColor(COLOR_GOLD_BORDER);
        g2d.drawRoundRect(bx, by, bw, bh, 12, 12);
        g2d.setColor(new Color(255, 255, 255, 30));
        g2d.drawLine(bx + 10, by + 2, bx + bw - 10, by + 2);

        String icon = gameStateModel.getActiveBannerIcon();
        g2d.setFont(new Font("Segoe UI Emoji", Font.PLAIN, 26));
        g2d.drawString(icon != null ? icon : "⭐", bx + 16, by + 42);

        g2d.setFont(new Font("Segoe UI", Font.BOLD, 13));
        g2d.setColor(COLOR_GOLD_TEXT);
        String title = gameStateModel.getActiveBannerTitle();
        if (title != null) {
            g2d.drawString(title, bx + 58, by + 26);
        }

        g2d.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        g2d.setColor(new Color(226, 232, 240));
        String sub = gameStateModel.getActiveBannerSubtitle();
        if (sub != null) {
            g2d.drawString(sub, bx + 58, by + 46);
        }

        g2d.dispose();
    }
}