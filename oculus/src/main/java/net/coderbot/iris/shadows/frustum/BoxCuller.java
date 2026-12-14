package net.coderbot.iris.shadows.frustum;

import net.minecraft.util.math.AxisAlignedBB;

public class BoxCuller {
    private final double maxDistanceX;
    private final double maxDistanceY;
    private final double maxDistanceZ;
    private final boolean ignoreY;

    private double minAllowedX;
    private double maxAllowedX;
    private double minAllowedY;
    private double maxAllowedY;
    private double minAllowedZ;
    private double maxAllowedZ;

    public BoxCuller(double maxDistance) {
        this(maxDistance, maxDistance, maxDistance, false);
    }

    public BoxCuller(double maxDistance, boolean ignoreY) {
        this(maxDistance, maxDistance, maxDistance, ignoreY);
    }

    public BoxCuller(double maxDistanceX, double maxDistanceY, double maxDistanceZ) {
        this(maxDistanceX, maxDistanceY, maxDistanceZ, false);
    }

    private BoxCuller(double maxDistanceX, double maxDistanceY, double maxDistanceZ, boolean ignoreY) {
        this.maxDistanceX = maxDistanceX;
        this.maxDistanceY = maxDistanceY;
        this.maxDistanceZ = maxDistanceZ;
        this.ignoreY = ignoreY;
    }

    public void setPosition(double cameraX, double cameraY, double cameraZ) {
        this.minAllowedX = cameraX - maxDistanceX;
        this.maxAllowedX = cameraX + maxDistanceX;
        this.minAllowedY = cameraY - maxDistanceY;
        this.maxAllowedY = cameraY + maxDistanceY;
        this.minAllowedZ = cameraZ - maxDistanceZ;
        this.maxAllowedZ = cameraZ + maxDistanceZ;
    }

    public boolean isCulled(AxisAlignedBB aabb) {
        return isCulled(aabb.minX, aabb.minY, aabb.minZ, aabb.maxX, aabb.maxY, aabb.maxZ);
    }

    public boolean isCulled(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        if (maxX < this.minAllowedX || minX > this.maxAllowedX) {
            return true;
        }

        if (!ignoreY && (maxY < this.minAllowedY || minY > this.maxAllowedY)) {
            return true;
        }

        return maxZ < this.minAllowedZ || minZ > this.maxAllowedZ;
    }

    public boolean isCulled(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        if (maxX < this.minAllowedX || minX > this.maxAllowedX) {
            return true;
        }

        if (!ignoreY && (maxY < this.minAllowedY || minY > this.maxAllowedY)) {
            return true;
        }

        return maxZ < this.minAllowedZ || minZ > this.maxAllowedZ;
    }
}
