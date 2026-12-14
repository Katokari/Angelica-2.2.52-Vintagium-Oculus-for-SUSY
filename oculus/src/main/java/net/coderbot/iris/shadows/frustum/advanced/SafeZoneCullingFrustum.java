package net.coderbot.iris.shadows.frustum.advanced;

import net.coderbot.iris.shadows.frustum.BoxCuller;
import net.coderbot.iris.vendored.joml.Matrix4f;
import net.coderbot.iris.vendored.joml.Vector3f;
import net.minecraft.util.math.AxisAlignedBB;

/**
 * Combined shadow frustum for packs with {@code shadow.culling = reversed} (e.g. Complementary / Euphoria
 * Colored Lighting & World-Space Reflections):
 * <ul>
 *   <li>Rejects anything outside the horizontal {@code distanceCuller} ({@code shadowDistance}).</li>
 *   <li>Unconditionally accepts anything inside {@code voxelCuller} (the 3D voxelization volume around the player),
 *       even behind the camera, so off-screen light emitters and occluding walls populate {@code voxel_img}.</li>
 *   <li>Outside the voxel volume, falls back to {@link AdvancedShadowCullingFrustum} so chunks behind/outside
 *       the player's view that cannot cast shadows into the camera frustum are culled.</li>
 * </ul>
 */
public class SafeZoneCullingFrustum extends AdvancedShadowCullingFrustum {
    private final BoxCuller distanceCuller;

    public SafeZoneCullingFrustum(Matrix4f playerView, Matrix4f playerProjection,
                                  Vector3f shadowLightVectorFromOrigin,
                                  BoxCuller voxelCuller, BoxCuller distanceCuller) {
        super(playerView, playerProjection, shadowLightVectorFromOrigin, voxelCuller);
        this.distanceCuller = distanceCuller;
    }

    @Override
    public void setPosition(double cameraX, double cameraY, double cameraZ) {
        if (this.distanceCuller != null) {
            this.distanceCuller.setPosition(cameraX, cameraY, cameraZ);
        }
        super.setPosition(cameraX, cameraY, cameraZ);
    }

    @Override
    public boolean isBoxInFrustum(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        if (distanceCuller != null && distanceCuller.isCulled(minX, minY, minZ, maxX, maxY, maxZ)) {
            return false;
        }
        if (boxCuller != null && !boxCuller.isCulled(minX, minY, minZ, maxX, maxY, maxZ)) {
            return true;
        }
        return isVisible(minX, minY, minZ, maxX, maxY, maxZ);
    }

    @Override
    public boolean isBoundingBoxInFrustum(AxisAlignedBB aabb) {
        return isBoxInFrustum(aabb.minX, aabb.minY, aabb.minZ, aabb.maxX, aabb.maxY, aabb.maxZ);
    }

    @Override
    public boolean fastAabbTest(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        if (distanceCuller != null && distanceCuller.isCulled(minX, minY, minZ, maxX, maxY, maxZ)) {
            return false;
        }
        if (boxCuller != null && !boxCuller.isCulled(minX, minY, minZ, maxX, maxY, maxZ)) {
            return true;
        }
        return isVisible(minX, minY, minZ, maxX, maxY, maxZ);
    }
}
