package com.ecowarrior.engine;

import com.ecowarrior.model.entity.*;
import com.ecowarrior.model.GameStateModel;
import com.ecowarrior.model.RoadProfile;

import java.awt.Rectangle;
import java.awt.geom.Point2D;
import java.util.List;

/**
 * Collision Engine - Kalkulasi tabrakan 2D & adu dorong (Tug-of-War).
 * Menangani deteksi tabrakan dan respons fisika antara entity.
 */
public class CollisionEngine {
    // Referensi ke model untuk akses konstanta dunia
    private final GameStateModel gameStateModel;

    /**
     * Konstruktor.
     * @param gameStateModel model state game
     */
    public CollisionEngine(GameStateModel gameStateModel) {
        this.gameStateModel = gameStateModel;
    }

    /**
     * Cek tabrakan AABB (Axis-Aligned Bounding Box) antara dua entity.
     * @param a entity pertama
     * @param b entity kedua
     * @return true jika bounds overlap
     */
    public boolean checkCollision(Entity a, Entity b) {
        if (a == null || b == null || !a.isActive() || !b.isActive()) {
            return false;
        }
        return a.getBounds().intersects(b.getBounds());
    }

    /**
     * Cek tabrakan dengan padding/tolerance (perluas bounds).
     * Berguna untuk deteksi early/near-miss.
     * @param a       entity pertama
     * @param b       entity kedua
     * @param padding pixel tambahan di semua sisi
     * @return true jika bounds dengan padding overlap
     */
    public boolean checkCollisionWithPadding(Entity a, Entity b, double padding) {
        if (a == null || b == null || !a.isActive() || !b.isActive()) {
            return false;
        }

        Rectangle boundsA = new Rectangle(
            (int) (a.getX() - padding),
            (int) (a.getY() - padding),
            (int) (a.getWidth() + 2 * padding),
            (int) (a.getHeight() + 2 * padding)
        );

        Rectangle boundsB = new Rectangle(
            (int) (b.getX() - padding),
            (int) (b.getY() - padding),
            (int) (b.getWidth() + 2 * padding),
            (int) (b.getHeight() + 2 * padding)
        );

        return boundsA.intersects(boundsB);
    }

    /**
     * Resolusi tabrakan antara pasukan dan musuh (Tug-of-War / Adu Dorong).
     * Mendorong kedua entity berdasarkan pushPower relatif, apply damage timbal balik.
     * @param troop  pasukan mahasiswa
     * @param enemy  musuh/lawan
     * @return true jika terjadi tabrakan
     */
    public boolean resolveTroopEnemyCollision(Troop troop, Enemy enemy) {
        if (troop == null || enemy == null || !troop.isActive() || !enemy.isActive()) {
            return false;
        }

        Rectangle troopBounds = troop.getBounds();
        Rectangle enemyBounds = enemy.getBounds();

        if (!troopBounds.intersects(enemyBounds)) {
            return false;
        }

        // Hitung vektor dorong berdasarkan pushPower relatif
        double troopPush = troop.getPushPower();
        double enemyPush = enemy.getPushPower();
        double totalPush = troopPush + enemyPush;

        if (totalPush <= 0) return false;

        double troopRatio = troopPush / totalPush;
        double enemyRatio = enemyPush / totalPush;

        // Vektor dari pasukan ke musuh
        double dx = enemy.getX() - troop.getX();
        double dy = enemy.getY() - troop.getY();
        double distance = Math.sqrt(dx * dx + dy * dy);

        if (distance <= 0) return false;

        // Normalisasi vektor
        double nx = dx / distance;
        double ny = dy / distance;

        // Force dorong (setengah dari pushPower pasukan)
        double pushForce = troop.getPushPower() * 0.5;
        double pushX = nx * pushForce;
        double pushY = ny * pushForce;

        // Dorong musuh mundur (arah ke pasukan)
        enemy.setVelocity(
            enemy.getVelocityX() + pushX * enemyRatio,
            enemy.getVelocityY() + pushY * enemyRatio
        );

        // Dorong pasukan sedikit ke belakang (recoil)
        troop.setVelocity(
            troop.getVelocityX() - pushX * 0.3 * troopRatio,
            troop.getVelocityY() - pushY * 0.3 * troopRatio
        );

        // Damage timbal balik
        enemy.takeDamage(troop.getDamage());
        troop.takeDamage(enemy.getAttackDamage());

        return true;
    }

    /**
     * Cek tabrakan troop vs hazard (kabut pedih).
     * @param troop  pasukan
     * @param hazard kabut
     * @return true jika overlap
     */
    public boolean checkTroopHazardCollision(Troop troop, HazardFog hazard) {
        if (troop == null || hazard == null || !troop.isActive() || !hazard.isActive()) {
            return false;
        }
        return troop.getBounds().intersects(hazard.getBounds());
    }

    /**
     * Cek tabrakan projectile vs enemy.
     * @param projectile proyektil
     * @param enemy      musuh
     * @return true jika overlap
     */
    public boolean checkProjectileEnemyCollision(Projectile projectile, Enemy enemy) {
        if (projectile == null || enemy == null || !projectile.isActive() || !enemy.isActive()) {
            return false;
        }
        return projectile.getBounds().intersects(enemy.getBounds());
    }

    /**
     * Cek tabrakan projectile vs hazard (untuk memadamkan kabut).
     * @param projectile proyektil air
     * @param hazard     kabut
     * @return true jika overlap
     */
    public boolean checkProjectileHazardCollision(Projectile projectile, HazardFog hazard) {
        if (projectile == null || hazard == null || !projectile.isActive() || !hazard.isActive()) {
            return false;
        }
        return projectile.getBounds().intersects(hazard.getBounds());
    }

    /**
     * Handle troop vs hazard collision - apply slow effect.
     * Tim Redam immune, Si Pemberani buff protects.
     * @param troop  pasukan
     * @param hazard kabut
     */
    public void handleTroopHazardCollision(Troop troop, HazardFog hazard) {
        if (troop == null || hazard == null || !troop.isActive() || !hazard.isActive()) {
            return;
        }

        if (troop.getBounds().intersects(hazard.getBounds())) {
            // Tim Redam immune terhadap kabut
            if (troop instanceof TimRedam) {
                return;
            }

            // Si Pemberani buff protects dari slow
            if (troop.hasSiPemberaniBuff()) {
                return;
            }

            // Apply slow factor dari kabut
            troop.setVelocity(
                troop.getVelocityX() * hazard.getSlowFactor(),
                troop.getVelocityY() * hazard.getSlowFactor()
            );
        }
    }

    /**
     * Handle enemy vs hazard collision - musuh juga kena slow.
     * @param enemy  musuh
     * @param hazard kabut
     */
    public void handleEnemyHazardCollision(Enemy enemy, HazardFog hazard) {
        if (enemy == null || hazard == null || !enemy.isActive() || !hazard.isActive()) {
            return;
        }

        if (enemy.getBounds().intersects(hazard.getBounds())) {
            // Musuh juga melambat di kabut
            enemy.setVelocity(
                enemy.getVelocityX() * hazard.getSlowFactor(),
                enemy.getVelocityY() * hazard.getSlowFactor()
            );
        }
    }

    /**
     * Cek tabrakan turret wave vs enemy (sonic wave radius).
     * Apply slow 50% ke musuh dalam radius.
     * @param turret turret/pos suara
     * @param enemy  musuh
     */
    public void checkTurretWaveCollision(Turret turret, Enemy enemy) {
        if (turret == null || enemy == null || !turret.isActive() || !enemy.isActive()) {
            return;
        }

        double dx = enemy.getX() - turret.getX();
        double dy = enemy.getY() - turret.getY();
        double distance = Math.sqrt(dx * dx + dy * dy);

        if (distance <= turret.getWaveRadius()) {
            // Apply slow effect 50%
            enemy.setVelocity(
                enemy.getVelocityX() * 0.5,
                enemy.getVelocityY() * 0.5
            );
        }
    }

    /**
     * Cek apakah projectile mengenai target (dengan owner check).
     * @param projectile proyektil
     * @param target     target entity
     * @return true jika hit dan bukan owner
     */
    public boolean checkProjectileHit(Projectile projectile, Entity target) {
        if (projectile == null || target == null || !projectile.isActive() || !target.isActive()) {
            return false;
        }

        // Jangan hit owner (friendly fire prevention)
        if (projectile.getOwner() == target) {
            return false;
        }

        return projectile.getBounds().intersects(target.getBounds());
    }

    /**
     * Resolve projectile hit - apply damage dan call onHit.
     * @param projectile proyektil
     * @param target     target entity
     */
    public void resolveProjectileHit(Projectile projectile, Entity target) {
        if (!checkProjectileHit(projectile, target)) {
            return;
        }

        target.takeDamage((int) projectile.getDamage());
        projectile.onHit(target);

        // onHit already handles hitsCount increment and deactivation
    }

    /**
     * Cek tabrakan dengan grid/grid-based collision.
     * @param entity   entity
     * @param gridX    grid X coordinate
     * @param gridY    grid Y coordinate
     * @param gridSize ukuran grid cell
     * @return true jika entity di grid tersebut
     */
    public boolean checkGridCollision(Entity entity, int gridX, int gridY, int gridSize) {
        if (entity == null) return false;

        int entityGridX = (int) (entity.getX() / gridSize);
        int entityGridY = (int) (entity.getY() / gridSize);

        return entityGridX == gridX && entityGridY == gridY;
    }

    /**
     * Cek tabrakan dengan batas dunia (world bounds).
     * @param entity     entity
     * @param worldWidth lebar dunia
     * @param worldHeight tinggi dunia
     * @return true jika entity keluar bounds
     */
    public boolean checkWorldBounds(Entity entity, double worldWidth, double worldHeight) {
        if (entity == null) return false;

        double x = entity.getX();
        double y = entity.getY();
        double w = entity.getWidth();
        double h = entity.getHeight();

        return x < 0 || y < 0 || x + w > worldWidth || y + h > worldHeight;
    }

    /**
     * Clamp entity ke dalam batas dunia (prevent out of bounds).
     * @param entity     entity
     * @param worldWidth lebar dunia
     * @param worldHeight tinggi dunia
     */
    public void clampToWorld(Entity entity, double worldWidth, double worldHeight) {
        if (entity == null) return;

        double x = Math.max(0, Math.min(entity.getX(), worldWidth - entity.getWidth()));
        double y = Math.max(0, Math.min(entity.getY(), worldHeight - entity.getHeight()));

        entity.setX(x);
        entity.setY(y);
    }

    /** Clamp full entity footprint to shared road, preserving road margin. */
    public void clampToRoad(Entity entity, double margin) {
        if (entity == null || !entity.isActive()) return;
        if (!Double.isFinite(margin) || margin < 0.0) {
            throw new IllegalArgumentException("road margin must be finite and non-negative");
        }
        double minX = RoadProfile.leftEdgeAt(entity.getY()) + margin;
        double maxX = RoadProfile.rightEdgeAt(entity.getY()) - entity.getWidth() - margin;
        if (maxX < minX) throw new IllegalArgumentException("entity wider than road with requested margin");
        double x = Math.max(minX, Math.min(maxX, entity.getX()));
        if (x != entity.getX()) entity.setX(x);
        if ((x <= minX && entity.getVelocityX() < 0)
            || (x >= maxX && entity.getVelocityX() > 0)) {
            entity.setVelocity(0.0, entity.getVelocityY());
        }
    }

    /**
     * Cek tabrakan lingkaran (untuk efek area/radius).
     * @param x1 pusat lingkaran 1 X
     * @param y1 pusat lingkaran 1 Y
     * @param r1 radius lingkaran 1
     * @param x2 pusat lingkaran 2 X
     * @param y2 pusat lingkaran 2 Y
     * @param r2 radius lingkaran 2
     * @return true jika lingkaran overlap
     */
    public boolean checkCircleCollision(double x1, double y1, double r1, double x2, double y2, double r2) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double distance = Math.sqrt(dx * dx + dy * dy);
        return distance <= (r1 + r2);
    }

    /**
     * Cek tabrakan kotak (Rectangle) vs lingkaran.
     * Menggunakan closest point on rectangle to circle center.
     * @param rect      kotak
     * @param circleX   pusat lingkaran X
     * @param circleY   pusat lingkaran Y
     * @param radius    radius lingkaran
     * @return true jika overlap
     */
    public boolean checkRectCircleCollision(Rectangle rect, double circleX, double circleY, double radius) {
        // Find closest point on rectangle to circle center
        double closestX = Math.max(rect.x, Math.min(circleX, rect.x + rect.width));
        double closestY = Math.max(rect.y, Math.min(circleY, rect.y + rect.height));

        double dx = circleX - closestX;
        double dy = circleY - closestY;
        double distanceSq = dx * dx + dy * dy;

        return distanceSq <= radius * radius;
    }

    /**
     * Hitung jarak Euclidean antara dua entity.
     * @param a entity pertama
     * @param b entity kedua
     * @return jarak dalam pixel, MAX_VALUE jika null
     */
    public double getDistance(Entity a, Entity b) {
        if (a == null || b == null) return Double.MAX_VALUE;

        double dx = a.getX() - b.getX();
        double dy = a.getY() - b.getY();
        return Math.sqrt(dx * dx + dy * dy);
    }

    /**
     * Dapatkan entity terdekat dari titik tertentu dalam radius maksimal.
     * @param x         titik X
     * @param y         titik Y
     * @param entities  list entity kandidat
     * @param maxRange  radius pencarian maksimal
     * @param <T>       tipe Entity
     * @return entity terdekat atau null
     */
    public <T extends Entity> T findNearest(double x, double y, List<T> entities, double maxRange) {
        T nearest = null;
        double minDistSq = maxRange * maxRange;

        for (T entity : entities) {
            if (entity == null || !entity.isActive()) continue;

            double dx = entity.getX() - x;
            double dy = entity.getY() - y;
            double distSq = dx * dx + dy * dy;

            if (distSq < minDistSq) {
                minDistSq = distSq;
                nearest = entity;
            }
        }

        return nearest;
    }

    /**
     * Dapatkan semua entity dalam radius dari titik.
     * @param x        titik X
     * @param y        titik Y
     * @param radius   radius pencarian
     * @param entities list entity kandidat
     * @param <T>      tipe Entity
     * @return list entity dalam radius
     */
    public <T extends Entity> List<T> getEntitiesInRadius(double x, double y, double radius, List<T> entities) {
        List<T> result = new java.util.ArrayList<>();
        double radiusSq = radius * radius;

        for (T entity : entities) {
            if (entity == null || !entity.isActive()) continue;

            double dx = entity.getX() - x;
            double dy = entity.getY() - y;
            double distSq = dx * dx + dy * dy;

            if (distSq <= radiusSq) {
                result.add(entity);
            }
        }

        return result;
    }
}