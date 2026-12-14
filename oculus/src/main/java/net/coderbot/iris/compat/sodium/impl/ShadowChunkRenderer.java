package net.coderbot.iris.compat.sodium.impl;

import me.jellysquid.mods.sodium.client.gl.device.RenderDevice;
import me.jellysquid.mods.sodium.client.render.SodiumWorldRenderer;
import me.jellysquid.mods.sodium.client.render.chunk.ChunkRenderManager;
import me.jellysquid.mods.sodium.client.util.math.FrustumExtended;
import net.coderbot.iris.Iris;
import net.coderbot.iris.compat.sodium.mixin.AccessorSodiumWorldRenderer;
import net.coderbot.iris.shadows.frustum.BoxCuller;
import net.coderbot.iris.shadows.frustum.fallback.BoxCullingFrustum;
import net.coderbot.iris.uniforms.CapturedRenderingState;
import net.coderbot.iris.vendored.joml.Matrix4f;
import net.coderbot.iris.vendored.joml.Vector3f;
import net.minecraft.client.renderer.culling.Frustum;

/**
 * Drives Vintagium's isolated shadow chunk render lists without clobbering the main camera chunk lists
 * or applying camera-centered face/cave occlusion culling to shadow casters and 3D voxels.
 */
public final class ShadowChunkRenderer {
    private ShadowChunkRenderer() {}

    private static ChunkRenderManager<?> getManager() {
        SodiumWorldRenderer swr = SodiumWorldRenderer.getInstanceNullable();
        if (swr == null) {
            return null;
        }
        return ((AccessorSodiumWorldRenderer) swr).getChunkRenderManager();
    }

    public static boolean rebuildForShadow(double camX, double camY, double camZ,
                                           float ticks, double shadowDistance) {
        return rebuildForShadow(camX, camY, camZ, ticks,
                new BoxCullingFrustum(new BoxCuller(shadowDistance + 8.0, true)),
                new Vector3f(0.0f, 1.0f, 0.0f));
    }

    public static boolean rebuildForShadow(double camX, double camY, double camZ,
                                           float ticks, Frustum frustum) {
        return rebuildForShadow(camX, camY, camZ, ticks, frustum, new Vector3f(0.0f, 1.0f, 0.0f));
    }

    /**
     * Activates and updates Vintagium's dedicated shadow render lists (reusing cached lists when
     * camera position, view orientation, sun direction, and chunk build state are unchanged).
     */
    public static boolean rebuildForShadow(double camX, double camY, double camZ,
                                           float ticks, Frustum frustum, Vector3f shadowLightVector) {
        try {
            ChunkRenderManager<?> crm = getManager();
            if (crm == null) {
                return false;
            }

            frustum.setPosition(camX, camY, camZ);

            float camFwdX = 0.0f, camFwdY = 0.0f, camFwdZ = -1.0f;
            Matrix4f mv = CapturedRenderingState.INSTANCE.getGbufferModelView();
            if (mv != null) {
                camFwdX = -mv.m02();
                camFwdY = -mv.m12();
                camFwdZ = -mv.m22();
                float len = (float) Math.sqrt(camFwdX * camFwdX + camFwdY * camFwdY + camFwdZ * camFwdZ);
                if (len > 1.0e-6f) {
                    camFwdX /= len;
                    camFwdY /= len;
                    camFwdZ /= len;
                }
            }

            RenderDevice.enterManagedCode();
            try {
                crm.beginShadowPass(camX, camY, camZ, (FrustumExtended) frustum,
                        camFwdX, camFwdY, camFwdZ,
                        shadowLightVector.x(), shadowLightVector.y(), shadowLightVector.z());
            } finally {
                RenderDevice.exitManagedCode();
            }
            return true;
        } catch (Throwable t) {
            Iris.logger.error("[Shadow] Failed to prepare Vintagium shadow chunk list", t);
            return false;
        }
    }

    /**
     * Exits Vintagium's shadow render list mode so the main camera pass uses its untouched camera lists.
     */
    public static void markCameraDirty() {
        try {
            ChunkRenderManager<?> crm = getManager();
            if (crm != null) {
                crm.endShadowPass();
            }
        } catch (Throwable t) {
            Iris.logger.error("[Shadow] Failed to exit Vintagium shadow pass", t);
        }
    }
}
