package com.ecowarrior.view;

import com.ecowarrior.engine.AssetManager;
import com.ecowarrior.model.GameStateModel;
import com.ecowarrior.view.render.RenderConfig;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * CityBackgroundRenderer — Advanced cityscape renderer with parallax layers,
 * dynamic sky, procedural skyline, atmospheric effects, and sidewalk life.
 * 
 * Layers (back to front):
 * 1. Sky Gradient (time-of-day aware)
 * 2. Far Mountains/Hills (slowest parallax)
 * 3. Distant Skyline (silhouette + lit windows)
 * 4. Mid-ground Buildings (level-themed)
 * 5. Foreground Buildings (detailed, with props)
 * 6. Street-level Details (pedestrians, traffic, vendors)
 * 7. Atmospheric Effects (haze, heat shimmer, smoke)
 */
public class CityBackgroundRenderer {
    
    // ===== CONFIGURATION =====
    private static final int WORLD_W = GameStateModel.WORLD_WIDTH;
    private static final int WORLD_H = GameStateModel.WORLD_HEIGHT;
    private static final int VIEW_W = GameStateModel.VIEWPORT_WIDTH;
    private static final int VIEW_H = GameStateModel.VIEWPORT_HEIGHT;
    private static final int ROAD_X = 180;
    private static final int ROAD_W = 440;
    
    // Parallax factors (0 = static, 1 = moves with camera)
    private static final double PARALLAX_SKY = 0.0;
    private static final double PARALLAX_FAR_MOUNTAINS = 0.05;
    private static final double PARALLAX_DISTANT_SKYLINE = 0.15;
    private static final double PARALLAX_MID_BUILDINGS = 0.35;
    private static final double PARALLAX_FOREGROUND = 0.6;
    private static final double PARALLAX_STREET_LEVEL = 0.85;
    
    // ===== HELPER: Color with alpha (0xRRGGBBAA format -> Java ARGB) =====
    private static Color c(int rgba) {
        int argb = ((rgba & 0xFF) << 24) | ((rgba >>> 8) & 0xFFFFFF);
        return new Color(argb, true);
    }
    private static Color c(int rgb, int a) {
        int argb = ((a & 0xFF) << 24) | (rgb & 0xFFFFFF);
        return new Color(argb, true);
    }

    private double roadCameraY(int camY) {
        return Math.min(RenderConfig.CAM_Y_MAX, camY + GameStateModel.VIEWPORT_HEIGHT);
    }

    private double focalScale(double worldY, double roadCamY) {
        double z = roadCamY - worldY;
        if (z < RenderConfig.Z_NEAR) return -1.0;
        return RenderConfig.FOCAL / (RenderConfig.FOCAL + z);
    }

    private double focalScreenX(double worldX, double scale) {
        return RenderConfig.CAM_X + (worldX - RenderConfig.CAM_X) * scale;
    }

    private double focalScreenY(double scale) {
        return RenderConfig.HORIZON_Y + RenderConfig.GROUND_PX * scale;
    }
    
    // ===== CONFIGURATION =====
    private final AssetManager assetManager;
    private final Random random = new Random(12345); // Fixed seed for consistency
    private final GameStateModel gameStateModel;
    
    // Cached procedural geometry
    private final List<Building> farMountains = new ArrayList<>();
    private final List<Building> distantSkyline = new ArrayList<>();
    private final List<Building> midBuildingsLeft = new ArrayList<>();
    private final List<Building> midBuildingsRight = new ArrayList<>();
    private final List<Building> foregroundBuildingsLeft = new ArrayList<>();
    private final List<Building> foregroundBuildingsRight = new ArrayList<>();
    private final List<StreetElement> streetElements = new ArrayList<>();
    private final List<Pedestrian> pedestrians = new ArrayList<>();
    private final List<Vehicle> vehicles = new ArrayList<>();
    private final List<SmokePuff> smokePuffs = new ArrayList<>();
    private final List<HeatShimmer> heatShimmers = new ArrayList<>();
    
    // Sky state
    private float skyTime = 0f;
    private float skyTransitionProgress = 0f;
    private int currentSkyTheme = 0;
    
    private int lastLevel = -1;
    
    public CityBackgroundRenderer(GameStateModel gameStateModel) {
        this.gameStateModel = gameStateModel;
        this.assetManager = AssetManager.getInstance();
        generateProceduralCity();
    }
    
    // =========================================================================
    // PROCEDURAL CITY GENERATION
    // =========================================================================
    
    private void generateProceduralCity() {
        generateMidBuildings();
        generateForegroundBuildings();
        generateStreetElements();
        generateAtmosphericEffects();
    }
    
    private void generateFarMountains() {
        farMountains.clear();
        for (int i = 0; i < 4; i++) {
            Building m = new Building();
            m.x = random.nextInt(WORLD_W);
            m.y = WORLD_H - random.nextInt(300) - 100;
            m.width = 200 + random.nextInt(300);
            m.height = 150 + random.nextInt(200);
            m.type = BuildingType.MOUNTAIN;
            m.color = c(0x1A1D2EB4);
            m.parallax = PARALLAX_FAR_MOUNTAINS;
            m.windowPattern = null;
            farMountains.add(m);
        }
    }
    
    private void generateDistantSkyline() {
        distantSkyline.clear();
        int buildingCount = 12 + random.nextInt(6);
        int totalWidth = 0;
        
        for (int i = 0; i < buildingCount; i++) {
            Building b = new Building();
            b.width = 60 + random.nextInt(100);
            b.height = 120 + random.nextInt(200);
            b.x = totalWidth + random.nextInt(40);
            b.y = WORLD_H - 400 - random.nextInt(150);
            totalWidth = (int) (b.x + b.width);
            
            b.type = BuildingType.DISTANT_SKYLINE;
            b.parallax = PARALLAX_DISTANT_SKYLINE;
            b.windowPattern = generateWindowPattern(b.width, b.height, 0.3f);
            b.color = c(0x0D1018CC);
            distantSkyline.add(b);
        }
    }
    
    private void generateMidBuildings() {
        midBuildingsLeft.clear();
        midBuildingsRight.clear();
        foregroundBuildingsLeft.clear();
        foregroundBuildingsRight.clear();
        String[][] lots = {
            {"ruko_toko", "warung", "ruko_apotek", "rumah_warga", "musala", "ruko_toko", "warung", "rumah_warga", "ruko_apotek"},
            {"rumah_warga", "ruko_apotek", "warung", "ruko_toko", "musala", "ruko_toko", "rumah_warga", "warung", "ruko_apotek"}
        };
        // Avenue buildings start at y=50 (strictly in front of Palace at y=0)
        for (int row = 0; row < 19; row++) {
            int stagger = random.nextInt(14);
            int yL = 50 + row * 124 + stagger;
            int yR = 70 + row * 124 + random.nextInt(14);
            addBuildingLot(midBuildingsLeft, lots[0][row % lots[0].length], true, 0, yL, 0);
            addBuildingLot(midBuildingsRight, lots[1][row % lots[1].length], false, 0, yR, 0);
        }
    }

    private void generateForegroundBuildings() {
        foregroundBuildingsLeft.clear();
        foregroundBuildingsRight.clear();
    }

    private void addBuildingLot(List<Building> destination, String type, boolean leftSide, int x, int y, int rowLayer) {
        Building building = new Building();
        BufferedImage image;
        building.assetKey = type + (rowLayer > 0 ? "_depan" : (leftSide ? "_kanan" : "_kiri"));
        image = assetManager.getImage(building.assetKey);
        if (image == null) {
            building.assetKey = type + "_depan";
            image = assetManager.getImage(building.assetKey);
        }
        if (image == null) return;
        double archScale = switch (type) {
            case "ruko_toko", "ruko_apotek", "musala" -> 2.45;
            default -> 2.35;
        };
        building.width = (int) Math.round(image.getWidth() * archScale);
        building.height = (int) Math.round(image.getHeight() * archScale);
        if (rowLayer == 2) {
            building.x = leftSide ? (-380 - building.width / 2) : (1180 - building.width / 2);
        } else if (rowLayer == 1) {
            building.x = leftSide ? (35 - building.width) : 765;
        } else {
            // Lock inner edge flush at sidewalk (148 / 652) so taller buildings never block the road
            building.x = leftSide ? (148 - building.width) : 652;
        }
        building.y = y;
        building.parallax = PARALLAX_FOREGROUND;
        building.type = BuildingType.FOREGROUND_COMMERCIAL;
        building.detailLevel = 0;
        destination.add(building);
    }
    
    private void generateStreetElements() {
        streetElements.clear();
        pedestrians.clear();
        vehicles.clear();
        int y = 130;
        for (int row = 0; y < WORLD_H - 80; row++) {
            int stagger = random.nextInt(74);
            int leftX = 148 + random.nextInt(34);
            int rightX = 620 + random.nextInt(32);
            String leftProp = (row % 3 == 0) ? "pohon_rindang" : (row % 3 == 1) ? "lampu_jalan" : "tiang_listrik";
            String rightProp = (row % 4 == 0) ? "pohon_kelapa" : (row % 4 == 1) ? "lampu_jalan" : "pohon_pisang";
            addStreetSprite(leftX, y + stagger, row % 2 == 0 ? "world_environment_04" : leftProp);
            addStreetSprite(rightX, y + stagger / 2, row % 2 == 1 ? "world_environment_05" : rightProp);
            if (gameStateModel.getCurrentLevel() >= 2 && row % 4 == 1) {
                addStreetSprite(188 + random.nextInt(22), y + stagger, "karung_pasir");
                addStreetSprite(590 + random.nextInt(22), y + stagger / 2, "karung_pasir");
            }
            if (gameStateModel.getCurrentLevel() >= 3 && row % 3 == 0) {
                addStreetSprite(190, y + stagger, "barikade_kawat");
                addStreetSprite(562, y + stagger / 2, "barikade_kawat");
            }
            y += 164 + random.nextInt(76);
        }
        for (int i = 0; i < 8; i++) {
            Pedestrian p = new Pedestrian();
            p.side = random.nextBoolean();
            p.x = p.side ? 68 + random.nextInt(70) : 654 + random.nextInt(72);
            p.y = 200 + random.nextInt(WORLD_H - 300);
            p.speed = 26 + random.nextInt(16);
            p.direction = random.nextBoolean() ? 1 : -1;
            p.spriteVariant = random.nextInt(4);
            p.walkCycle = random.nextFloat() * 6.28f;
            p.targetY = p.y + (random.nextBoolean() ? 1 : -1) * (100 + random.nextInt(200));
            pedestrians.add(p);
        }
    }

    private void addStreetSprite(float x, float y, String assetKey) {
        StreetElement element = new StreetElement();
        element.x = x;
        element.y = y;
        element.assetKey = assetKey;
        streetElements.add(element);
    }
    
    private void addStreetElement(float x, float y, StreetElementType type) {
        StreetElement e = new StreetElement();
        e.x = x;
        e.y = y;
        e.type = type;
        streetElements.add(e);
    }
    
    private void generateAtmosphericEffects() {
        smokePuffs.clear();
        heatShimmers.clear();
        
        if (gameStateModel.getCurrentLevel() >= 3) {
            for (int i = 0; i < 4; i++) {
                SmokePuff s = new SmokePuff();
                s.x = random.nextInt(WORLD_W);
                s.y = 100 + random.nextInt(400);
                s.size = 60 + random.nextInt(80);
                s.speedY = -5 - random.nextInt(10);
                s.opacity = 0.08f + random.nextFloat() * 0.07f;
                s.driftX = (random.nextFloat() - 0.5f) * 3;
                smokePuffs.add(s);
            }
        }
        
        if (gameStateModel.getCurrentLevel() >= 2) {
            for (int i = 0; i < 8; i++) {
                HeatShimmer h = new HeatShimmer();
                h.x = ROAD_X + 20 + random.nextInt(ROAD_W - 40);
                h.y = 200 + random.nextInt(WORLD_H - 400);
                h.width = 20 + random.nextInt(30);
                h.height = 15 + random.nextInt(25);
                h.phase = random.nextFloat() * 6.28f;
                h.speed = 0.02f + random.nextFloat() * 0.03f;
                heatShimmers.add(h);
            }
        }
    }
    
    private BuildingType getLevelBuildingType(boolean leftSide) {
        int level = gameStateModel.getCurrentLevel();
        if (level == 1) {
            return random.nextFloat() < 0.5 ? BuildingType.CAMPUS_FACULTY : BuildingType.CANTEEN;
        } else if (level == 2) {
            return random.nextFloat() < 0.6 ? BuildingType.GOVERNMENT_OFFICE : BuildingType.COURT;
        } else {
            return random.nextFloat() < 0.5 ? BuildingType.PALACE_WING : BuildingType.MONUMENT;
        }
    }
    
    private Color getBuildingColor(BuildingType type) {
        switch (type) {
            case CAMPUS_FACULTY: return c(0x2A2F3ACC);
            case CANTEEN: return c(0x3A3528CC);
            case GOVERNMENT_OFFICE: return c(0x1D2A3ACC);
            case COURT: return c(0x2D1F28CC);
            case PALACE_WING: return c(0x2C1E1ACC);
            case MONUMENT: return c(0x3A2E1ACC);
            case FOREGROUND_COMMERCIAL: return c(0x1E2530CC);
            default: return c(0x252A35CC);
        }
    }
    
    private boolean[][] generateWindowPattern(int width, int height, float litRatio) {
        int cols = width / 12;
        int rows = height / 14;
        boolean[][] pattern = new boolean[rows][cols];
        
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                float edgeFactor = 1f;
                if (c == 0 || c == cols - 1) edgeFactor = 0.3f;
                if (r == 0 || r == rows - 1) edgeFactor = 0.5f;
                
                pattern[r][c] = random.nextFloat() < (litRatio * edgeFactor);
            }
        }
        return pattern;
    }
    
    // =========================================================================
    // MAIN RENDER METHOD
    // =========================================================================
    
    private int horizonBaseline(int camY) {
        double roadCamY = roadCameraY(camY);
        double gateScale = focalScale(0.0, roadCamY);
        if (gateScale <= 0.0) gateScale = 0.22;
        return (int) Math.round(Math.max(RenderConfig.HORIZON_Y + 4, focalScreenY(gateScale)));
    }

    private void renderGroundPlane(Graphics2D g2, int camY) {
        int baseline = horizonBaseline(camY);
        Graphics2D ground = (Graphics2D) g2.create();
        // Start ground strictly at baseline so sky, clouds, and skyline are never clipped by a grey wall
        ground.setPaint(new GradientPaint(
            0, baseline, new Color(0x5B, 0x67, 0x61),
            0, VIEW_H, new Color(0x3A, 0x45, 0x3D)
        ));
        ground.fillRect(0, baseline, VIEW_W, VIEW_H - baseline);
        ground.dispose();
    }

    private void renderDistantBackdrop(Graphics2D g2, int camY) {
        double roadCamY = roadCameraY(camY);
        double gateScale = focalScale(0.0, roadCamY);
        if (gateScale <= 0.0) gateScale = 0.22;
        int baseline = horizonBaseline(camY);

        // Layered pixel-art urban skyline silhouettes sitting on the horizon
        int[][] skylineLeft = {
            {10, 48, 62}, {54, 42, 86}, {92, 56, 54}, {144, 38, 72}, {178, 44, 46}, {218, 34, 58}
        };
        int[][] skylineRight = {
            {548, 36, 58}, {580, 46, 46}, {622, 40, 74}, {658, 54, 56}, {708, 44, 88}, {748, 52, 64}
        };
        g2.setColor(new Color(0x4A, 0x58, 0x6E, 185));
        for (int[] b : skylineLeft) {
            g2.fillRect(b[0], baseline - b[2] - 20, b[1], b[2] + 22);
        }
        for (int[] b : skylineRight) {
            g2.fillRect(b[0], baseline - b[2] - 20, b[1], b[2] + 22);
        }

        // Grounded horizon parkway strip locked to Palace baseline
        g2.setColor(new Color(0x36, 0x4B, 0x3D));
        g2.fillRect(0, baseline - 14, VIEW_W, 18);
        g2.setColor(new Color(0x4A, 0x56, 0x52));
        g2.fillRect(0, baseline, VIEW_W, 4);

        // Mid-horizon Indonesian city buildings (no flags, no slogans) locked to Palace baseline
        String[] flankKeys = {
            "ruko_toko_depan", "ruko_apotek_depan", "rumah_warga_depan", "musala_depan",
            "rumah_warga_depan", "ruko_toko_depan", "ruko_apotek_depan", "ruko_toko_depan"
        };
        int[] flankX = {36, 118, 196, 268, 532, 604, 682, 764};
        double flankZoom = 0.95 + gateScale * 0.75;
        for (int i = 0; i < flankKeys.length; i++) {
            BufferedImage img = assetManager.getImage(flankKeys[i]);
            if (img == null) continue;
            int bw = (int) Math.round(img.getWidth() * flankZoom);
            int bh = (int) Math.round(img.getHeight() * flankZoom);
            g2.drawImage(img, flankX[i] - bw / 2, baseline - bh, bw, bh, null);
        }

        // Lush city parkway foliage & trees filling the outer left/right plaza triangles naturally
        String[] parkKeys = {"world_environment_04", "world_environment_05", "pohon_rindang", "world_environment_04", "world_environment_05", "pohon_rindang"};
        int[] parkX = {28, 86, 134, 666, 714, 772};
        int[] parkYOff = {76, 84, 70, 70, 84, 76};
        for (int i = 0; i < parkKeys.length; i++) {
            BufferedImage tree = assetManager.getImage(parkKeys[i]);
            if (tree == null) continue;
            int tw = (int) Math.round(tree.getWidth() * 0.68);
            int th = (int) Math.round(tree.getHeight() * 0.68);
            int ty = baseline + parkYOff[i];
            g2.setColor(new Color(0, 0, 0, 48));
            g2.fillOval(parkX[i] - tw / 3, ty - 4, tw * 2 / 3, 8);
            g2.drawImage(tree, parkX[i] - tw / 2, ty - th, tw, th, null);
        }
    }

    public void render(Graphics2D g2, int camY, float deltaTime) {
        if (lastLevel != gameStateModel.getCurrentLevel()) {
            lastLevel = gameStateModel.getCurrentLevel();
            generateProceduralCity();
        }
        updateDynamicElements(deltaTime);
        updateSkyCycle(deltaTime);

        int w = VIEW_W;
        int h = VIEW_H;
        
        renderSky(g2, h);
        renderGroundPlane(g2, camY);
        renderDistantBackdrop(g2, camY);
        renderLayer(g2, camY, farMountains, PARALLAX_FAR_MOUNTAINS);
        renderLayer(g2, camY, distantSkyline, PARALLAX_DISTANT_SKYLINE);
        renderAtmosphericHaze(g2, camY);
        renderSmokePuffs(g2, camY);
        renderHeatShimmers(g2, camY);
        renderFogSmoke(g2, camY);
    }

    public void renderAvenue(Graphics2D g2, int camY) {
        renderLayer(g2, camY, foregroundBuildingsLeft, PARALLAX_FOREGROUND);
        renderLayer(g2, camY, foregroundBuildingsRight, PARALLAX_FOREGROUND);
        renderLayer(g2, camY, midBuildingsLeft, PARALLAX_MID_BUILDINGS);
        renderLayer(g2, camY, midBuildingsRight, PARALLAX_MID_BUILDINGS);
    }
    
    public void renderForeground(Graphics2D g2, int camY, float deltaTime) {
        renderStreetElements(g2, camY);
        renderPedestrians(g2, camY, deltaTime);
        renderVehicles(g2, camY, deltaTime);
        renderRoadHeatShimmers(g2, camY);
    }

    private void renderLayer(Graphics2D g2, int camY, List<Building> buildings, double parallax) {
        if (buildings.isEmpty()) return;
        double roadCamY = roadCameraY(camY);
        List<Building> sorted = new ArrayList<>(buildings);
        sorted.sort((a, b) -> Float.compare(a.y + a.height, b.y + b.height));
        for (Building b : sorted) {
            double worldFootY = b.y + b.height;
            double scale = focalScale(worldFootY, roadCamY);
            if (scale <= 0.04 || scale > 1.65) continue;
            double screenXCenter = focalScreenX(b.x + b.width / 2.0, scale);
            double footY = focalScreenY(scale);
            if (footY < RenderConfig.HORIZON_Y + 6 || footY > VIEW_H + 140) continue;

            // Boost building scale slightly so pixel-art storefronts frame the avenue nicely
            double visualScale = scale * 1.15;
            int width = Math.max(1, (int) Math.round(b.width * visualScale));
            int height = Math.max(1, (int) Math.round(b.height * visualScale));
            int screenX = (int) Math.round(screenXCenter - width / 2.0);
            int screenY = (int) Math.round(footY - height);

            // Grounded contact shadow beneath building
            g2.setColor(new Color(0, 0, 0, 52));
            g2.fillRect(screenX + 2, (int) Math.round(footY) - 2, Math.max(2, width - 4), Math.max(2, (int) Math.round(5 * scale)));

            renderBuilding(g2, b, screenX, screenY, width, height);
        }
    }
    
    private void renderBuilding(Graphics2D g2, Building b, int x, int y, int width, int height) {
        if (b.assetKey != null) {
            BufferedImage sprite = assetManager.getImage(b.assetKey);
            if (sprite != null) {
                g2.drawImage(sprite, x, y, width, height, null);
                return;
            }
        }
        Graphics2D g = (Graphics2D) g2.create();
        
        g.setColor(b.color);
        g.fillRect(x, y, width, height);
        
        g.setColor(darker(b.color, 0.2f));
        int[] roofX = {x - 5, x + b.width / 2, x + b.width + 5};
        int[] roofY = {y, y - 8, y};
        g.fillPolygon(roofX, roofY, 3);
        
        if (b.windowPattern != null) {
            renderWindows(g, b, x, y);
        }
        
        if (b.detailLevel >= 1) {
            if (b.hasBalcony) {
                g.setColor(darker(b.color, 0.15f));
                for (int wy = y + 20; wy < y + b.height - 15; wy += 22) {
                    g.fillRect(x - 3, wy, b.width + 6, 4);
                    g.setColor(c(0x888888B4));
                    for (int bx = x + 10; bx < x + b.width - 10; bx += 8) {
                        g.drawLine(bx, wy, bx, wy + 4);
                    }
                }
            }
            
            if (b.hasAC) {
                g.setColor(c(0x999999C8));
                for (int wy = y + 30; wy < y + b.height - 20; wy += 35) {
                    if (random.nextFloat() < 0.7f) {
                        g.fillRect(x + b.width - 2, wy, 6, 12);
                        g.setColor(c(0x666666C8));
                        g.fillRect(x + b.width - 2, wy + 2, 6, 8);
                        g.setColor(c(0x999999C8));
                    }
                }
            }
            
            if (b.hasSignage && b.detailLevel >= 2) {
                renderSignage(g, x, y, b.width, b.height);
            }
            
            switch (b.type) {
                case GOVERNMENT_OFFICE -> renderGovernmentDetails(g, x, y, b.width, b.height);
                case COURT -> renderCourtDetails(g, x, y, b.width, b.height);
                case PALACE_WING -> renderPalaceDetails(g, x, y, b.width, b.height);
                case MONUMENT -> renderMonumentDetails(g, x, y, b.width, b.height);
                case CAMPUS_FACULTY -> renderCampusDetails(g, x, y, b.width, b.height);
                case CANTEEN -> renderCanteenDetails(g, x, y, b.width, b.height);
                case FOREGROUND_COMMERCIAL -> renderCommercialDetails(g, x, y, b.width, b.height);
            }
            
            g.dispose();
        }
    }
    
    private void renderWindows(Graphics2D g, Building b, int x, int y) {
        if (b.windowPattern == null) return;
        
        int cols = b.windowPattern[0].length;
        int rows = b.windowPattern.length;
        int winW = b.width / (cols + 1);
        int winH = b.height / (rows + 1);
        
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                if (b.windowPattern[r][c]) {
                    int wx = x + (c + 1) * winW - winW / 3;
                    int wy = y + (r + 1) * winH - winH / 2;
                    int ww = winW / 2;
                    int wh = winH / 2;
                    
                    Color litColor = getWindowLitColor();
                    g.setColor(litColor);
                    g.fillRect(wx, wy, ww, wh);
                    
                    g.setColor(c(0x332211C8));
                    g.drawRect(wx, wy, ww, wh);
                    
                    g.setColor(new Color(litColor.getRed(), litColor.getGreen(), litColor.getBlue(), 80));
                    g.fillRect(wx + 1, wy + 1, ww - 2, wh - 2);
                } else {
                    g.setColor(c(0x0A0A12B4));
                    int wx = x + (c + 1) * winW - winW / 3;
                    int wy = y + (r + 1) * winH - winH / 2;
                    int ww = winW / 2;
                    int wh = winH / 2;
                    g.fillRect(wx, wy, ww, wh);
                    
                    g.setColor(c(0x1A1A2A96));
                    g.drawRect(wx, wy, ww, wh);
                }
            }
        }
    }
    
    private Color getWindowLitColor() {
        switch (currentSkyTheme) {
            case 0: return c(0xFFE8A0DC);
            case 1: return c(0xFFF5D0C8);
            case 2: return c(0xFFD8A0E6);
            case 3: return c(0xFFC870FF);
            default: return c(0xFFE8A0DC);
        }
    }
    
    private void renderSignage(Graphics2D g, int x, int y, int w, int h) {
        // Building asset artwork already contains fixed signs; no per-frame random copy.
    }
    
    private void renderGovernmentDetails(Graphics2D g, int x, int y, int w, int h) {
        g.setColor(c(0x884422FF));
        g.drawLine(x + w - 10, y, x + w - 10, y - 30);
        g.setColor(c(0xFF0000E6));
        g.fillRect(x + w - 10, y - 30, 25, 18);
        g.setColor(Color.WHITE);
        g.fillRect(x + w - 10, y - 30, 25, 6);
    }
    
    private void renderCourtDetails(Graphics2D g, int x, int y, int w, int h) {
        g.setColor(c(0xFFD700CC));
        int cx = x + w/2;
        int cy = y - 15;
        g.drawOval(cx - 8, cy - 8, 16, 16);
        g.drawLine(cx, cy, cx, cy + 10);
        g.drawLine(cx - 12, cy + 10, cx + 12, cy + 10);
    }
    
    private void renderPalaceDetails(Graphics2D g, int x, int y, int w, int h) {
        g.setColor(c(0xFFD700E6));
        g.fillOval(x + w/2 - 25, y - 30, 50, 25);
        g.setColor(c(0xFFD700FF));
        int[] spireX = {x + w/2 - 3, x + w/2, x + w/2 + 3};
        int[] spireY = {y - 30, y - 50, y - 30};
        g.fillPolygon(spireX, spireY, 3);
    }
    
    private void renderMonumentDetails(Graphics2D g, int x, int y, int w, int h) {
        g.setColor(c(0xCCCCCCCC));
        int[] obX = {x + w/2 - 8, x + w/2, x + w/2 + 8, x + w/2 + 6, x + w/2 - 6};
        int[] obY = {y, y - 60, y, y + 10, y + 10};
        g.fillPolygon(obX, obY, 5);
    }
    
    private void renderCampusDetails(Graphics2D g, int x, int y, int w, int h) {
        g.setColor(c(0xFFFFFFB4));
        g.setFont(new Font("Segoe UI", Font.BOLD, 9));
        g.drawString("FAKULTAS", x + w/2 - 25, y + h/2);
    }
    
    private void renderCanteenDetails(Graphics2D g, int x, int y, int w, int h) {
        g.setColor(c(0xFF8800DC));
        g.fillRect(x - 10, y + h - 25, w + 20, 20);
        g.setColor(Color.WHITE);
        g.setFont(new Font("Segoe UI", Font.BOLD, 11));
        g.drawString("MAKAN", x + w/2 - 18, y + h - 10);
    }
    
    private void renderCommercialDetails(Graphics2D g, int x, int y, int w, int h) {
        g.setColor(c(0x44446696));
        for (int i = 0; i < 3; i++) {
            int dx = x + 15 + i * (w / 3);
            g.fillRect(dx, y + h - 30, 25, 30);
            g.setColor(c(0xFFFFCC64));
            g.fillRect(dx + 2, y + h - 28, 21, 26);
            g.setColor(c(0x44446696));
        }
    }
    
    private void updateSkyCycle(float dt) {
        skyTime += dt * 0.001f;
        if (skyTime > 1000f) skyTime = 0f;
        float progress = gameStateModel.getBreachedPercentage() / 100f;
        if (progress < 0.25f) currentSkyTheme = 0;
        else if (progress < 0.5f) currentSkyTheme = 1;
        else if (progress < 0.75f) currentSkyTheme = 2;
        else currentSkyTheme = 3;
        
        float targetProgress = progress * 4f - currentSkyTheme;
        skyTransitionProgress += dt * 0.0001f;
        if (skyTransitionProgress > 1f) skyTransitionProgress = 1f;
    }
    
    private void renderSky(Graphics2D g2, int h) {
        Color[] skyTop = getSkyTopColors();
        Color[] skyBottom = getSkyBottomColors();
        
        GradientPaint skyGrad = new GradientPaint(
            0, 0, interpolateColor(skyTop[0], skyTop[1], skyTransitionProgress),
            0, h, interpolateColor(skyBottom[0], skyBottom[1], skyTransitionProgress)
        );
        g2.setPaint(skyGrad);
        g2.fillRect(0, 0, VIEW_W, h);
        
        renderCelestialBody(g2);
        renderClouds(g2);
        renderBirds(g2);
    }
    
    private Color[] getSkyTopColors() {
        switch (currentSkyTheme) {
            case 0: return new Color[]{c(0x4A90D9FF), c(0x5BA3E0FF)};
            case 1: return new Color[]{c(0x2E86DEFF), c(0x3AA1FFFF)};
            case 2: return new Color[]{c(0xE87A4AFF), c(0xF39C12FF)};
            case 3: return new Color[]{c(0x1A1A3AFF), c(0x2D2D5AFF)};
            default: return new Color[]{c(0x4A90D9FF), c(0x5BA3E0FF)};
        }
    }
    
    private Color[] getSkyBottomColors() {
        switch (currentSkyTheme) {
            case 0: return new Color[]{c(0xFFE8A0FF), c(0xFFD880FF)};
            case 1: return new Color[]{c(0xA8D0E6FF), c(0x88C0E0FF)};
            case 2: return new Color[]{c(0xFF8C4AFF), c(0xFF6B35FF)};
            case 3: return new Color[]{c(0x2D2D5AFF), c(0x1A1A3AFF)};
            default: return new Color[]{c(0xFFE8A0FF), c(0xFFD880FF)};
        }
    }
    
    private Color interpolateColor(Color c1, Color c2, float t) {
        float it = 1f - t;
        int r = (int)(c1.getRed() * it + c2.getRed() * t);
        int g = (int)(c1.getGreen() * it + c2.getGreen() * t);
        int b = (int)(c1.getBlue() * it + c2.getBlue() * t);
        return new Color(r, g, b);
    }
    
    private void renderCelestialBody(Graphics2D g2) {
        int cx = VIEW_W - 80;
        int cy = 80;
        int r = 35;
        
        if (currentSkyTheme == 3) {
            g2.setColor(c(0xF0F0E0E6));
            g2.fillOval(cx - r, cy - r, r * 2, r * 2);
            g2.setColor(c(0xCCCCBB96));
            g2.fillOval(cx - 8, cy - 5, 12, 12);
            g2.fillOval(cx + 10, cy + 8, 8, 8);
            g2.fillOval(cx - 12, cy + 12, 6, 6);
            Graphics2D glow = (Graphics2D) g2.create();
            glow.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.15f));
            glow.setColor(Color.WHITE);
            for (int i = 1; i <= 4; i++) {
                glow.drawOval(cx - r - i*4, cy - r - i*4, (r + i*4)*2, (r + i*4)*2);
            }
            glow.dispose();
        } else {
            g2.setColor(c(0xFFF8A0FF));
            g2.fillOval(cx - r, cy - r, r * 2, r * 2);
            g2.setColor(c(0xFFF8A064));
            g2.setStroke(new BasicStroke(2f));
            for (int i = 0; i < 12; i++) {
                double angle = i * Math.PI / 6 + System.currentTimeMillis() * 0.0005;
                int x1 = cx + (int)(Math.cos(angle) * (r + 10));
                int y1 = cy + (int)(Math.sin(angle) * (r + 10));
                int x2 = cx + (int)(Math.cos(angle) * (r + 30));
                int y2 = cy + (int)(Math.sin(angle) * (r + 30));
                g2.drawLine(x1, y1, x2, y2);
            }
        }
    }
    
    private void renderClouds(Graphics2D g2) {
        Color cloudColor = currentSkyTheme == 3 ? c(0x44446678) : c(0xFFFFFFB4);
        for (int i = 0; i < 5; i++) {
            double rawX = (94 + i * 167 + skyTime * 10 * (i % 2 == 0 ? 1 : -1)) % (VIEW_W + 150);
            int x = (int)rawX - 75;
            int y = 34 + i * 37 + (i % 2) * 12;
            String key = (i % 2 == 0) ? "cloud_large" : "cloud_small";
            int width = (i % 2 == 0) ? 116 : 76;
            int height = (i % 2 == 0) ? 43 : 47;
            BufferedImage cloud = assetManager.getScaledImage(key, width, height);
            if (cloud != null) {
                Graphics2D copy = (Graphics2D)g2.create();
                copy.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, currentSkyTheme == 3 ? 0.32f : 0.68f));
                copy.drawImage(cloud, x, y, null);
                copy.dispose();
            } else {
                g2.setColor(cloudColor);
                g2.fillOval(x, y, width, height);
            }
        }
    }

    private void renderBirds(Graphics2D g2) {
        if (currentSkyTheme == 3) return;
        g2.setColor(c(0x333333B4));
        g2.setStroke(new BasicStroke(1.5f));
        for (int i = 0; i < 5; i++) {
            int x = (int)((i * 137 + skyTime * 18) % VIEW_W);
            int y = 70 + i * 23;
            float wing = (float)Math.sin(skyTime * 0.8 + i) * 4;
            g2.drawLine(x - 5, y, x, y + (int)wing);
            g2.drawLine(x, y + (int)wing, x + 5, y);
        }
    }
    
    private void renderAtmosphericHaze(Graphics2D g2, int camY) {
        for (int i = 0; i < 3; i++) {
            float hazeY = WORLD_H - 400 - i * 80 - camY * 0.2f;
            int screenY = (int)hazeY;
            if (screenY < -50 || screenY > VIEW_H) continue;
            
            float alpha = 0.04f - i * 0.01f;
            if (currentSkyTheme == 3) alpha *= 0.5f;
            
            Graphics2D g = (Graphics2D) g2.create();
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
            g.setColor(c(0xCCCCDDCC));
            g.fillRect(0, screenY, VIEW_W, 60);
            
            if (currentSkyTheme != 3 && random.nextFloat() < 0.001f * 60) {
                g.setColor(c(0xFFF8A050));
                for (int ray = 0; ray < 5; ray++) {
                    int rx = random.nextInt(VIEW_W);
                    g.fillRect(rx, screenY, 2 + random.nextInt(4), 60);
                }
            }
            g.dispose();
        }
    }
    
    private void renderSmokePuffs(Graphics2D g2, int camY) {
        for (SmokePuff s : smokePuffs) {
            int screenY = (int)(s.y - camY * 0.5);
            if (screenY + s.size < 0 || screenY > VIEW_H) continue;
            
            Graphics2D g = (Graphics2D) g2.create();
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, s.opacity));
            g.setColor(c(0xCCCCCCCC));
            
            g.fillOval((int)s.x - s.size/2, screenY - s.size/2, s.size, s.size);
            g.fillOval((int)s.x - s.size/4, screenY - s.size/2, s.size/2, s.size);
            g.fillOval((int)s.x + s.size/4, screenY - s.size/4, s.size/2, s.size/2);
            g.fillOval((int)s.x, screenY + s.size/4, s.size/3, s.size/3);
            g.dispose();
        }
    }
    
    private void updateDynamicElements(float dt) {
        for (SmokePuff s : smokePuffs) {
            s.y += s.speedY * dt * 60;
            s.x += s.driftX * dt * 60;
            s.opacity *= 0.999f;
            if (s.opacity < 0.01f || s.y < -100) {
                s.x = random.nextInt(WORLD_W);
                s.y = WORLD_H - 200;
                s.opacity = 0.08f + random.nextFloat() * 0.07f;
                s.driftX = (random.nextFloat() - 0.5f) * 3;
            }
        }
        
        for (HeatShimmer h : heatShimmers) {
            h.phase += h.speed * dt * 60;
        }
        
        for (Pedestrian p : pedestrians) {
            p.walkCycle += dt * 60 * p.speed * 0.01f;
            p.y += p.direction * p.speed * dt * 60 * 0.3f;
            
            if (p.y < 150 || p.y > WORLD_H - 150) {
                p.direction *= -1;
                p.targetY = p.y + (random.nextBoolean() ? 1 : -1) * (100 + random.nextInt(200));
            }
            
            if (random.nextFloat() < dt * 0.02f) {
                p.direction *= -1;
            }
        }
        
        for (Vehicle v : vehicles) {
            v.y += v.direction * v.speed * dt * 60 * 0.5f;
            
            if (v.y < -50) v.y = WORLD_H + 50;
            if (v.y > WORLD_H + 50) v.y = -50;
        }
        
        for (Pedestrian p : pedestrians) {
            for (com.ecowarrior.model.entity.HazardFog fog : gameStateModel.getHazards()) {
                if (!fog.isActive()) continue;
                double dx = p.x - fog.getX();
                double dy = p.y - fog.getY();
                double dist = Math.sqrt(dx*dx + dy*dy);
                if (dist < 120) {
                    p.coughTimer = 60;
                }
            }
        }
    }
    
    private void renderPedestrians(Graphics2D g2, int camY, float dt) {
        for (Pedestrian p : pedestrians) {
            double screenY = WorldProjection.projectY(p.y, camY);
            if (screenY < WorldProjection.HORIZON_Y - 25 || screenY > VIEW_H + 25) continue;
            double scale = WorldProjection.scaleAt(p.y, camY);
            int size = Math.max(4, (int)Math.round(30 * scale));
            int screenX = (int)Math.round(WorldProjection.projectX(p.x, p.y, camY));
            Graphics2D g = (Graphics2D)g2.create();
            g.translate(screenX, (int)screenY - size);
            g.scale(size / 30.0, size / 30.0);
            g.setColor(c(0x00000050));
            g.fillOval(-6, 27, 12, 4);
            Color[] skinTones = {c(0xFFDBACFF), c(0xE8C4A0FF), c(0xD4A574FF), c(0xC89666FF), c(0xB8885AFF), c(0xA07850FF)};
            Color skin = skinTones[p.spriteVariant % skinTones.length];
            int legOffset = (int)(Math.sin(p.walkCycle) * 3);
            g.setColor(skin);
            g.fillRect(-4 + legOffset, 16, 4, 14);
            g.fillRect(2 - legOffset, 16, 4, 14);
            Color[] shirtColors = {c(0xFF6B6BFF), c(0x4ECDC4FF), c(0xFFE66DFF), c(0x95E1D3FF), c(0xFFA07AFF), c(0x98D8C8FF), c(0xF7DC6FFF), c(0xBB8FCEFF), c(0x85C1E9FF)};
            g.setColor(shirtColors[p.spriteVariant % shirtColors.length]);
            g.fillRect(-5, 4, 10, 14);
            g.setColor(skin);
            g.fillRect(-7, 6 + legOffset, 3, 10);
            g.fillRect(6, 6 - legOffset, 3, 10);
            g.fillOval(-4, -4, 8, 8);
            g.setColor(c(0x3D2B1FFF));
            g.fillOval(-4, -6, 8, 6);
            g.dispose();
        }
    }
    
    private void renderVehicles(Graphics2D g2, int camY, float dt) {
        for (Vehicle v : vehicles) {
            int screenY = (int)(v.y - camY);
            if (screenY < -40 || screenY > VIEW_H + 40) continue;
            
            int screenX = (int)v.x;
            
            Graphics2D g = (Graphics2D) g2.create();
            g.translate(screenX, screenY);
            
            g.setColor(c(0x00000064));
            g.fillOval(-15, 18, 30, 6);
            
            g.setColor(v.color);
            g.fillRoundRect(-15, -5, 30, 15, 4, 4);
            
            g.setColor(darker(v.color, 0.2f));
            g.fillRoundRect(-12, -12, 24, 8, 3, 3);
            
            g.setColor(c(0xAADDFFC8));
            g.fillRect(-10, -3, 8, 7);
            g.fillRect(2, -3, 8, 7);
            
            g.setColor(c(0x1A1A1AFF));
            g.fillOval(-12, 10, 10, 10);
            g.fillOval(2, 10, 10, 10);
            g.setColor(c(0x333333FF));
            g.fillOval(-10, 12, 6, 6);
            g.fillOval(4, 12, 6, 6);
            
            if (v.direction > 0) {
                g.setColor(c(0xFF3333E6));
                g.fillRect(-15, 8, 4, 4);
                g.fillRect(11, 8, 4, 4);
            } else {
                g.setColor(c(0xFFFFEEE6));
                g.fillRect(-15, -5, 4, 4);
                g.fillRect(11, -5, 4, 4);
            }
            
            g.dispose();
        }
    }
    
    private void renderStreetElements(Graphics2D g2, int camY) {
        double roadCamY = roadCameraY(camY);
        List<StreetElement> sorted = new ArrayList<>(streetElements);
        sorted.sort((a, b) -> Float.compare(a.y, b.y));
        for (StreetElement e : sorted) {
            double scale = focalScale(e.y, roadCamY);
            if (scale <= 0.06 || scale > 1.55) continue;
            double screenY = focalScreenY(scale);
            if (screenY < RenderConfig.HORIZON_Y + 6 || screenY > VIEW_H + 80) continue;
            double screenX = focalScreenX(e.x, scale);
            int width = Math.max(1, (int) Math.round(62 * scale));
            int height = Math.max(1, (int) Math.round(86 * scale));
            BufferedImage sprite = assetManager.getImage(e.assetKey);
            if (sprite != null) {
                g2.setColor(new Color(0, 0, 0, 58));
                g2.fillOval((int) Math.round(screenX - width * 0.35), (int) Math.round(screenY - 3 * scale),
                    Math.max(4, (int) Math.round(width * 0.7)), Math.max(2, (int) Math.round(6 * scale)));
                g2.drawImage(sprite, (int) screenX - width / 2, (int) screenY - height, width, height, null);
            }
        }
    }
    
    private void renderLampPost(Graphics2D g2, int x, int y) {
        g2.setColor(c(0x444444FF));
        g2.fillRect(x - 1, y, 3, 50);
        g2.fillRect(x - 1, y - 8, 25, 2);
        
        g2.setColor(c(0x333333FF));
        g2.fillRoundRect(x + 22, y - 20, 18, 12, 4, 4);
        
        if (currentSkyTheme >= 2) {
            Graphics2D glow = (Graphics2D) g2.create();
            glow.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.4f));
            glow.setColor(c(0xFFE880CC));
            glow.fillOval(x + 25, y - 25, 30, 30);
            glow.setColor(c(0xFFE88064));
            glow.fillOval(x + 20, y - 30, 40, 40);
            glow.dispose();
            
            g2.setColor(c(0xFFE88028));
            g2.fillPolygon(new int[]{x + 20, x + 30, x + 35, x + 15}, new int[]{y + 30, y + 30, y + 50, y + 50}, 4);
        }
        
        g2.setColor(c(0x222222FF));
        g2.fillRect(x - 4, y + 45, 10, 5);
    }
    
    private void renderTrashCan(Graphics2D g2, int x, int y) {
        g2.setColor(c(0x3A3A3AFF));
        g2.fillRoundRect(x - 8, y, 16, 25, 3, 3);
        g2.setColor(c(0x2A2A2AFF));
        g2.fillRect(x - 6, y - 3, 12, 4);
    }
    
    private void renderBench(Graphics2D g2, int x, int y) {
        g2.setColor(c(0x554433FF));
        g2.fillRect(x, y, 40, 4);
        g2.fillRect(x + 2, y - 20, 4, 24);
        g2.fillRect(x + 34, y - 20, 4, 24);
        g2.fillRect(x, y - 20, 36, 4);
        g2.fillRect(x + 2, y, 4, 10);
        g2.fillRect(x + 34, y, 4, 10);
    }
    
    private void renderVendorCart(Graphics2D g2, int x, int y) {
        g2.setColor(c(0x8B5A2BFF));
        g2.fillRoundRect(x - 15, y, 30, 20, 3, 3);
        g2.setColor(c(0x333333FF));
        g2.fillOval(x - 12, y + 18, 8, 8);
        g2.fillOval(x + 4, y + 18, 8, 8);
        g2.setColor(c(0xFF4444E6));
        g2.fillPolygon(new int[]{x - 18, x, x + 18}, new int[]{y - 15, y - 30, y - 15}, 3);
        g2.setColor(c(0xCC0000FF));
        g2.drawLine(x, y - 30, x, y);
        g2.setColor(Color.WHITE);
        g2.setFont(new Font("Segoe UI", Font.BOLD, 9));
        g2.drawString("MAKAN", x - 15, y + 5);
    }
    
    private void renderPlanter(Graphics2D g2, int x, int y) {
        g2.setColor(c(0x8B5A2BFF));
        g2.fillRoundRect(x - 12, y, 24, 18, 4, 4);
        g2.setColor(c(0x4A3728FF));
        g2.fillRoundRect(x - 10, y + 2, 20, 14, 3, 3);
        g2.setColor(c(0x2E8B57E6));
        g2.fillOval(x - 6, y - 12, 12, 18);
        g2.fillOval(x - 2, y - 18, 8, 14);
    }
    
    private void renderSandbag(Graphics2D g2, int x, int y) {
        g2.setColor(c(0xC2B280FF));
        g2.fillOval(x - 10, y, 20, 12);
        g2.setColor(c(0xA09060FF));
        g2.drawOval(x - 10, y, 20, 12);
        g2.setColor(c(0x90805064));
        for (int i = 0; i < 4; i++) {
            g2.drawLine(x - 8 + i * 4, y + 2, x - 8 + i * 4, y + 8);
        }
    }
    
    private void renderWireFence(Graphics2D g2, int x, int y) {
        g2.setColor(c(0x888888CC));
        g2.setStroke(new BasicStroke(1.5f));
        for (int i = 0; i < 5; i++) {
            int px = x + i * 15;
            g2.drawLine(px, y, px, y + 35);
        }
        for (int row = 0; row < 3; row++) {
            int wy = y + 10 + row * 12;
            g2.drawLine(x, wy, x + 60, wy);
        }
        g2.setColor(c(0xAA4444B4));
        for (int i = 0; i < 8; i++) {
            int bx = x + i * 8;
            int by = y + 10 + (i % 3) * 12;
            g2.fillOval(bx - 1, by - 1, 3, 3);
        }
    }
    
    private void renderHeatShimmers(Graphics2D g2, int camY) {
        for (HeatShimmer h : heatShimmers) {
            int screenY = (int)(h.y - camY);
            if (screenY < -30 || screenY > VIEW_H + 30) continue;
            
            int screenX = (int)h.x;
            
            Graphics2D g = (Graphics2D) g2.create();
            g.translate(screenX, screenY);
            
            float distortion = (float)Math.sin(h.phase) * h.width * 0.3f;
            
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.08f));
            g.setColor(c(0xFFF8E050));
            
            for (int i = 0; i < 4; i++) {
                float dx = distortion * (i - 1.5f);
                g.fillRect((int)dx - 2, -h.height/2, 3, h.height);
            }
            g.dispose();
        }
    }
    
    private void renderRoadHeatShimmers(Graphics2D g2, int camY) {
        if (currentSkyTheme < 1) return;
        Graphics2D g = (Graphics2D)g2.create();
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.035f));
        g.setColor(c(0xFFF0D0CC));
        for (int i = 0; i < 15; i++) {
            double worldY = 180 + (i * 157 % Math.max(1, WORLD_H - 300));
            double screenY = WorldProjection.projectY(worldY, camY);
            if (screenY < WorldProjection.HORIZON_Y || screenY > VIEW_H) continue;
            double center = WorldProjection.roadCenterAt(worldY, camY);
            double half = WorldProjection.roadWidthAt(worldY, camY) * 0.42;
            int width = Math.max(2, (int)Math.round((20 + i % 3 * 8) * WorldProjection.scaleAt(worldY, camY)));
            double drift = Math.sin(skyTime * 2 + i) * 3;
            int x = (int)Math.round(center - half + (i * 47 % Math.max(1, (int)(half * 2))) + drift);
            int height = Math.max(1, (int)Math.round(8 * WorldProjection.scaleAt(worldY, camY)));
            g.fillRoundRect(x, (int)screenY, width, height, height, height);
        }
        g.dispose();
    }
    
    private void renderFogSmoke(Graphics2D g2, int camY) {
        for (com.ecowarrior.model.entity.HazardFog fog : gameStateModel.getHazards()) {
            if (!fog.isActive()) continue;
            
            int screenX = (int)(fog.getX() - camY * 0.1);
            int screenY = (int)(fog.getY() - camY);
            
            if (screenY < -50 || screenY > VIEW_H + 50) continue;
            
            Graphics2D g = (Graphics2D) g2.create();
            g.translate(screenX + fog.getWidth()/2, screenY + fog.getHeight()/2);
            
            long t = System.currentTimeMillis();
            
            for (int i = 0; i < 3; i++) {
                float phase = (t * 0.001f + i * 2.1f) % 6.28f;
                float dx = (float)Math.sin(phase) * 15;
                float dy = (float)Math.cos(phase * 0.7f) * 20 - i * 15;
                float alpha = 0.12f - i * 0.03f;
                float size = 25 - i * 5;
                
                Graphics2D puff = (Graphics2D) g.create();
                puff.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
                puff.setColor(c(0xDDDDDDCC));
                puff.fillOval((int)dx - (int)size/2, (int)dy - (int)size/2, (int)size, (int)size);
                puff.dispose();
            }
            g.dispose();
        }
    }
    
    private Color darker(Color c, float factor) {
        int r = Math.max(0, (int)(c.getRed() * (1 - factor)));
        int g = Math.max(0, (int)(c.getGreen() * (1 - factor)));
        int b = Math.max(0, (int)(c.getBlue() * (1 - factor)));
        return new Color(r, g, b, c.getAlpha());
    }
    
    private Color lighter(Color c, float factor) {
        int r = Math.min(255, (int)(c.getRed() + (255 - c.getRed()) * factor));
        int g = Math.min(255, (int)(c.getGreen() + (255 - c.getGreen()) * factor));
        int b = Math.min(255, (int)(c.getBlue() + (255 - c.getBlue()) * factor));
        return new Color(r, g, b, c.getAlpha());
    }
    
    public enum BuildingType {
        MOUNTAIN,
        DISTANT_SKYLINE,
        CAMPUS_FACULTY,
        CANTEEN,
        GOVERNMENT_OFFICE,
        COURT,
        PALACE_WING,
        MONUMENT,
        FOREGROUND_COMMERCIAL
    }
    
    public static class Building {
        public float x, y;
        public int width, height;
        public BuildingType type;
        public String assetKey;
        public Color color;
        public double parallax;
        public boolean[][] windowPattern;
        public boolean hasBalcony = false;
        public boolean hasAC = false;
        public boolean hasSignage = false;
        public int detailLevel = 1;
    }
    
    public enum StreetElementType {
        LAMP_POST, TRASH_CAN, BENCH, VENDOR_CART, PLANTER, SANDBAG, WIRE_FENCE
    }
    
    public static class StreetElement {
        public float x, y;
        public String assetKey;
        public StreetElementType type;
    }
    
    public static class Pedestrian {
        public float x, y;
        public boolean side;
        public float speed;
        public int direction;
        public int spriteVariant;
        public float walkCycle;
        public float targetY;
        public int coughTimer = 0;
    }
    
    public enum VehicleType {
        CAR, MOTORCYCLE, TRUCK, BUS, AMBULANCE, POLICE;
        public static final Color[] COLORS = {
            c(0xE84C3DFF), c(0x3498DBFF), c(0x2C3E50FF),
            c(0xF39C12FF), c(0xE74C3CFF), c(0x34495EFF)
        };
    }
    
    public static class Vehicle {
        public float x, y;
        public float speed;
        public int direction;
        public VehicleType type;
        public Color color;
    }
    
    public static class SmokePuff {
        public float x, y;
        public int size;
        public float speedY;
        public float opacity;
        public float driftX;
    }
    
    public static class HeatShimmer {
        public float x, y;
        public int width, height;
        public float phase;
        public float speed;
    }
}