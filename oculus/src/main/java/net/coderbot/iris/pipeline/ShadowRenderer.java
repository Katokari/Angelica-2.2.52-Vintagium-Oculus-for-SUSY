package net.coderbot.iris.pipeline;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import java.util.ArrayList;
import java.util.List;
import net.coderbot.iris.Iris;
import net.coderbot.iris.compat.Camera;
import net.coderbot.iris.gl.IrisRenderSystem;
import net.coderbot.iris.gl.framebuffer.GlFramebuffer;
import net.coderbot.iris.mixin.LevelRendererAccessor;
import net.coderbot.iris.shaderpack.OptionalBoolean;
import net.coderbot.iris.shaderpack.PackDirectives;
import net.coderbot.iris.shaderpack.PackShadowDirectives;
import net.coderbot.iris.shaderpack.ProgramSource;
import net.coderbot.iris.shaderpack.ShadowCullState;
import net.coderbot.iris.shadow.ShadowMatrices;
import net.coderbot.iris.shadows.ShadowRenderTargets;
import net.coderbot.iris.shadows.frustum.BoxCuller;
import net.coderbot.iris.shadows.frustum.FrustumHolder;
import net.coderbot.iris.shadows.frustum.advanced.AdvancedShadowCullingFrustum;
import net.coderbot.iris.shadows.frustum.advanced.SafeZoneCullingFrustum;
import net.coderbot.iris.shadows.frustum.fallback.BoxCullingFrustum;
import net.coderbot.iris.shadows.frustum.fallback.NonCullingFrustum;
import net.coderbot.iris.uniforms.CameraUniforms;
import net.coderbot.iris.uniforms.CapturedRenderingState;
import net.coderbot.iris.uniforms.CelestialUniforms;
import net.coderbot.iris.vendored.joml.Matrix4f;
import net.coderbot.iris.vendored.joml.Vector3d;
import net.coderbot.iris.vendored.joml.Vector3f;
import net.coderbot.iris.vendored.joml.Vector4f;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.profiler.Profiler;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/**
 * Handles shadow map rendering for shader packs.
 * Adapted for 1.12.2 - this is a stub implementation that needs to be filled in.
 */
public class ShadowRenderer {

    public static Matrix4f MODELVIEW;
    public static Matrix4f PROJECTION;
    public static List<TileEntity> visibleBlockEntities;
    public static boolean ACTIVE = false;

    private final float halfPlaneLength;
    private final float renderDistanceMultiplier;
    private final float entityShadowDistanceMultiplier;
    private final int resolution;
    private final float intervalSize;
    private final Float fov;
    private final GlFramebuffer shadowFb;
    private final ShadowRenderTargets targets;
    private final OptionalBoolean packCullingState;
    private final ShadowCullState shadowCullState;
    private final float voxelHalfXZ;
    private final float voxelHalfY;
    private final CelestialUniforms celestialUniforms;
    private final boolean shouldRenderTerrain;
    private final boolean shouldRenderTranslucent;
    private final boolean shouldRenderEntities;
    private final boolean shouldRenderPlayer;
    private final boolean shouldRenderBlockEntities;
    private final float sunPathRotation;
    private final List<MipmapPass> mipmapPasses = new ArrayList<>();
    private final ImmutableList<ClearPass> clearPasses;
    private final ImmutableList<ClearPass> clearPassesFull;
    private final String debugStringOverall;
    private boolean packHasVoxelization;
    private FrustumHolder terrainFrustumHolder;
    private FrustumHolder entityFrustumHolder;
    private String debugStringTerrain = "(unavailable)";
    private int renderedShadowEntities = 0;
    private int renderedShadowBlockEntities = 0;
    private Profiler profiler;

    public ShadowRenderer(
        ProgramSource shadow,
        PackDirectives directives,
        ShadowRenderTargets shadowRenderTargets
    ) {
        this(shadow, directives, shadowRenderTargets, false, 0.0f, 0.0f);
    }

    public ShadowRenderer(
        ProgramSource shadow,
        PackDirectives directives,
        ShadowRenderTargets shadowRenderTargets,
        boolean hasCustomImages,
        float inferredVoxelHalfXZ,
        float inferredVoxelHalfY
    ) {
        this.profiler = Minecraft.getMinecraft().profiler;

        final PackShadowDirectives shadowDirectives =
            directives.getShadowDirectives();

        this.halfPlaneLength = shadowDirectives.getDistance();
        this.renderDistanceMultiplier = shadowDirectives.getDistanceRenderMul();
        this.entityShadowDistanceMultiplier =
            shadowDirectives.getEntityShadowDistanceMul();
        this.resolution = shadowDirectives.getResolution();
        this.intervalSize = shadowDirectives.getIntervalSize();
        this.shouldRenderTerrain = shadowDirectives.shouldRenderTerrain();
        this.shouldRenderTranslucent =
            shadowDirectives.shouldRenderTranslucent();
        this.shouldRenderEntities = shadowDirectives.shouldRenderEntities();
        this.shouldRenderPlayer = shadowDirectives.shouldRenderPlayer();
        this.shouldRenderBlockEntities =
            shadowDirectives.shouldRenderBlockEntities();
        this.shadowCullState = shadowDirectives.getShadowCullState();

        float explicitVoxelDist = shadowDirectives.getVoxelDistance();
        if (explicitVoxelDist > 0.0f) {
            this.voxelHalfXZ = explicitVoxelDist;
            this.voxelHalfY = inferredVoxelHalfY > 0.0f
                ? Math.min(explicitVoxelDist, inferredVoxelHalfY)
                : explicitVoxelDist;
        } else {
            this.voxelHalfXZ = inferredVoxelHalfXZ;
            this.voxelHalfY = inferredVoxelHalfY;
        }

        debugStringOverall =
            "half plane = " +
            halfPlaneLength +
            " meters @ " +
            resolution +
            "x" +
            resolution;

        this.terrainFrustumHolder = new FrustumHolder();
        this.entityFrustumHolder = new FrustumHolder();

        this.fov = shadowDirectives.getFov();
        this.targets = shadowRenderTargets;
        int[] shadowDrawBuffers = shadow != null ? shadow.getDirectives().getDrawBuffers() : new int[]{0};
        this.shadowFb = shadowRenderTargets.createFramebufferWritingToMain(shadowDrawBuffers);
        this.clearPasses = ClearPassCreator.createShadowClearPasses(shadowRenderTargets, false, shadowDirectives);
        this.clearPassesFull = ClearPassCreator.createShadowClearPasses(shadowRenderTargets, true, shadowDirectives);

        if (shadow != null) {
            this.packHasVoxelization = shadow.getGeometrySource().isPresent() || hasCustomImages;
            this.packCullingState = shadowDirectives.getCullingState();
        } else {
            this.packHasVoxelization = hasCustomImages;
            this.packCullingState = OptionalBoolean.DEFAULT;
        }

        this.sunPathRotation = directives.getSunPathRotation();
        this.celestialUniforms = new CelestialUniforms(this.sunPathRotation);

        configureSamplingSettings(shadowDirectives);
    }

    private Vector3f computeShadowLightVector() {
        Vector4f lightPos = celestialUniforms.getShadowLightPositionInWorldSpace();
        Vector3f dir = new Vector3f(lightPos.x(), lightPos.y(), lightPos.z());
        if (dir.lengthSquared() > 1.0e-6f) {
            dir.normalize();
        } else {
            dir.set(0.0f, 1.0f, 0.0f);
        }
        return dir;
    }

    private Frustum createTerrainShadowFrustum(double shadowDistance) {
        Matrix4f playerView = CapturedRenderingState.INSTANCE.getGbufferModelView();
        Matrix4f playerProj = CapturedRenderingState.INSTANCE.getGbufferProjection();
        BoxCuller distanceCuller = new BoxCuller(shadowDistance + 8.0, true);

        if (playerView != null && playerProj != null) {
            if (shadowCullState == ShadowCullState.SAFE_ZONE) {
                double safeXZ = (voxelHalfXZ > 0.0f ? voxelHalfXZ : shadowDistance) + 4.0;
                double safeY = (voxelHalfY > 0.0f ? voxelHalfY : safeXZ) + 4.0;
                BoxCuller voxelCuller = new BoxCuller(safeXZ, safeY, safeXZ);
                debugStringTerrain = "safe-zone frustum (" + (int) safeXZ + "x" + (int) safeY + "m)";
                return new SafeZoneCullingFrustum(playerView, playerProj, computeShadowLightVector(),
                        voxelCuller, distanceCuller);
            }
            boolean useAdvanced = shadowCullState == ShadowCullState.ADVANCED
                    || (shadowCullState == ShadowCullState.DEFAULT
                        && packCullingState != OptionalBoolean.FALSE
                        && !packHasVoxelization);
            if (useAdvanced) {
                debugStringTerrain = "advanced shadow frustum (" + (int) shadowDistance + "m)";
                return new AdvancedShadowCullingFrustum(playerView, playerProj, computeShadowLightVector(),
                        distanceCuller);
            }
        }

        debugStringTerrain = "distance box (" + (int) shadowDistance + "m)";
        return new BoxCullingFrustum(distanceCuller);
    }

    private Frustum createEntityShadowFrustum(double entityShadowDist, double camX, double camY, double camZ) {
        Matrix4f playerView = CapturedRenderingState.INSTANCE.getGbufferModelView();
        Matrix4f playerProj = CapturedRenderingState.INSTANCE.getGbufferProjection();
        BoxCuller culler = new BoxCuller(entityShadowDist + 4.0, false);
        Frustum frustum;
        if (playerView != null && playerProj != null) {
            frustum = new AdvancedShadowCullingFrustum(playerView, playerProj, computeShadowLightVector(), culler);
        } else {
            frustum = new BoxCullingFrustum(culler);
        }
        frustum.setPosition(camX, camY, camZ);
        return frustum;
    }

    public static Matrix4f createShadowModelView(
        float sunPathRotation,
        float intervalSize
    ) {
        Vector3d cameraPos = CameraUniforms.getUnshiftedCameraPosition();

        double cameraX = cameraPos.x;
        double cameraY = cameraPos.y;
        double cameraZ = cameraPos.z;

        Matrix4f modelView = new Matrix4f();
        ShadowMatrices.createModelViewMatrix(
            modelView,
            getShadowAngle(),
            intervalSize,
            sunPathRotation,
            cameraX,
            cameraY,
            cameraZ
        );

        return modelView;
    }

    private static WorldClient getLevel() {
        return Minecraft.getMinecraft().world;
    }

    public static float getShadowAngle() {
        float skyAngle = getLevel().getCelestialAngle(
            CapturedRenderingState.INSTANCE.getTickDelta()
        );

        float shadowAngle = skyAngle < 0.75F ? skyAngle + 0.25F : skyAngle - 0.75F;
        if (shadowAngle > 0.5F) {
            shadowAngle -= 0.5F;
        }
        return shadowAngle;
    }

    private void configureSamplingSettings(
        PackShadowDirectives shadowDirectives
    ) {
        // Configure hardware shadow filtering for depth textures
        for (
            int i = 0;
            i < shadowDirectives.getDepthSamplingSettings().size();
            i++
        ) {
            PackShadowDirectives.DepthSamplingSettings settings =
                shadowDirectives.getDepthSamplingSettings().get(i);
            int textureId;
            if (i == 0) {
                textureId = targets.getDepthTexture().getTextureId();
            } else if (i == 1) {
                textureId = targets
                    .getDepthTextureNoTranslucents()
                    .getTextureId();
            } else {
                continue;
            }

            if (settings.getHardwareFiltering()) {
                // Enable hardware shadow comparison
                GlStateManager.bindTexture(textureId);
                GL11.glTexParameteri(
                    GL11.GL_TEXTURE_2D,
                    GL11.GL_TEXTURE_MIN_FILTER,
                    GL11.GL_LINEAR
                );
                GL11.glTexParameteri(
                    GL11.GL_TEXTURE_2D,
                    GL11.GL_TEXTURE_MAG_FILTER,
                    GL11.GL_LINEAR
                );
                GL11.glTexParameteri(
                    GL11.GL_TEXTURE_2D,
                    GL14.GL_TEXTURE_COMPARE_MODE,
                    GL14.GL_COMPARE_R_TO_TEXTURE
                );
                GlStateManager.bindTexture(0);
            }
        }
    }

    public void renderShadows(
        LevelRendererAccessor levelRenderer,
        Camera playerCamera
    ) {
        ACTIVE = true;

        Minecraft mc = Minecraft.getMinecraft();
        profiler = mc.profiler;

        profiler.startSection("shadow_setup");

        // ===== Step 1: Compute shadow matrices =====
        MODELVIEW = createShadowModelView(sunPathRotation, intervalSize);

        if (fov != null) {
            // Perspective shadow projection
            float[] projData = ShadowMatrices.createPerspectiveMatrix(fov);
            PROJECTION = new Matrix4f().set(projData);
        } else {
            // Orthographic shadow projection
            float[] projData = ShadowMatrices.createOrthoMatrix(
                halfPlaneLength
            );
            PROJECTION = new Matrix4f().set(projData);
        }

        profiler.endStartSection("shadow_bind");

        // ===== Step 2 & 3: Clear shadow color buffers and depth =====
        GlStateManager.depthMask(true);
        GlStateManager.colorMask(true, true, true, true);
        GlStateManager.disableBlend();

        net.coderbot.iris.vendored.joml.Vector4f defaultShadowClear =
            new net.coderbot.iris.vendored.joml.Vector4f(1.0f, 1.0f, 1.0f, 1.0f);
        ImmutableList<ClearPass> passes = targets.isFullClearRequired() ? clearPassesFull : clearPasses;
        for (ClearPass clearPass : passes) {
            clearPass.execute(defaultShadowClear);
        }
        if (targets.isFullClearRequired()) {
            targets.onFullClear();
        }

        shadowFb.bind();
        GlStateManager.viewport(0, 0, resolution, resolution);
        GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);

        // ===== Step 4: Set up GL state for shadow rendering =====
        // Enable depth testing
        GlStateManager.enableDepth();
        GlStateManager.depthFunc(GL11.GL_LEQUAL);
        GlStateManager.depthMask(true);

        // Disable blending for shadow pass
        GlStateManager.disableBlend();

        // NOTE: Do NOT GL-polygon-offset the shadow map. Upstream Iris/Oculus
        // renders the shadow map UNBIASED and lets the shader pack apply its own
        // normal+depth shadow bias (BSL is tuned for an unbiased map). The
        // previous custom glPolygonOffset(1.1, 4.0) fought BSL's bias and pushed
        // large flat surfaces into self-shadow across the whole ortho footprint
        // (vertical geometry had enough depth separation to still look right,
        // which is why buildings shadowed correctly but open ground went dark).
        GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);

        // Use fixed function for shadow pass (Vintagium uses its own shader for terrain)
        GL20.glUseProgram(0);

        // Enable alpha test so leaves, fences, etc. have proper cutout shadows
        GlStateManager.enableAlpha();
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1f);

        // ===== Step 5: Set up shadow modelview and projection matrices =====
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        // Load shadow projection matrix
        loadJomlMatrix(PROJECTION);

        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        // Load shadow modelview matrix
        loadJomlMatrix(MODELVIEW);

        // Update ActiveRenderInfo's cached matrices so that Vintagium's
        // GameRendererContext.getModelViewProjectionMatrix() returns the shadow MVP.
        // Without this, terrain renders from the camera's perspective, not the light's.
        net.minecraft.client.renderer.ActiveRenderInfo.updateRenderInfo(
            mc.getRenderViewEntity(),
            mc.gameSettings.thirdPersonView == 2
        );

        // Also disable backface culling for shadow rendering (prevents light leaking)
        GlStateManager.disableCull();

        // TODO: Entity shadow rendering produces shadows at wrong positions.
        // GL matrices are verified correct (loadJomlMatrix works), but entity
        // renderers appear to use a different transform pipeline. Needs deeper
        // investigation into MC 1.12.2 entity rendering matrix handling.

        // ===== Step 5.5: Rebuild Vintagium chunk visibility for the light =====
        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();
        boolean shadowChunksRebuilt = false;
        if (shouldRenderTerrain) {
            Vector3d shadowCam = CameraUniforms.getUnshiftedCameraPosition();
            float distMul =
                renderDistanceMultiplier > 0.0f ? renderDistanceMultiplier : 1.0f;
            double shadowDistance = Math.max(
                16.0,
                halfPlaneLength * distMul
            );
            Frustum shadowTerrainFrustum = createTerrainShadowFrustum(shadowDistance);
            shadowChunksRebuilt =
                net.coderbot.iris.compat.sodium.impl.ShadowChunkRenderer.rebuildForShadow(
                    shadowCam.x,
                    shadowCam.y,
                    shadowCam.z,
                    CapturedRenderingState.INSTANCE.getTickDelta(),
                    shadowTerrainFrustum,
                    computeShadowLightVector()
                );
        }

        profiler.endStartSection("shadow_terrain");

        // Allow compiled pack shadow shaders (e.g. Complementary shadow.glsl DRAWBUFFERS:01)
        // to write shadowcolor0/shadowcolor1; only mask color if using the GLSL-110 fallback.
        boolean maskShadowColor =
            net.coderbot.iris.compat.sodium.impl.IrisChunkProgramOverrides.isUsingFallbackShadow();
        GlStateManager.colorMask(!maskShadowColor, !maskShadowColor, !maskShadowColor, !maskShadowColor);

        // ===== Step 6: Render opaque terrain into shadow map =====
        if (shouldRenderTerrain) {
            Entity viewEntity = mc.getRenderViewEntity();
            if (viewEntity != null) {
                float partialTicks =
                    CapturedRenderingState.INSTANCE.getTickDelta();

                // Update pipeline phase per block layer so renderStage uniform is accurate
                // (required by Complementary shadow.glsl UpdateVoxelMap(mat)!)
                if (pipeline != null) pipeline.setPhase(WorldRenderingPhase.TERRAIN_SOLID);
                levelRenderer.invokeRenderBlockLayer(
                    BlockRenderLayer.SOLID,
                    partialTicks,
                    2,
                    viewEntity
                );
                if (pipeline != null) pipeline.setPhase(WorldRenderingPhase.TERRAIN_CUTOUT_MIPPED);
                levelRenderer.invokeRenderBlockLayer(
                    BlockRenderLayer.CUTOUT_MIPPED,
                    partialTicks,
                    2,
                    viewEntity
                );
                if (pipeline != null) pipeline.setPhase(WorldRenderingPhase.TERRAIN_CUTOUT);
                levelRenderer.invokeRenderBlockLayer(
                    BlockRenderLayer.CUTOUT,
                    partialTicks,
                    2,
                    viewEntity
                );
                if (pipeline != null) pipeline.setPhase(WorldRenderingPhase.NONE);
            }
        } else {
            debugStringTerrain = "disabled by shader pack";
        }

        profiler.endStartSection("shadow_entities");

        // ===== Step 7: Render entities & block entities into shadow map =====
        renderedShadowEntities = 0;
        renderedShadowBlockEntities = 0;

        if (shouldRenderEntities || shouldRenderBlockEntities) {
            float partialTicks = CapturedRenderingState.INSTANCE.getTickDelta();
            WorldClient world = levelRenderer.getWorld();
            RenderManager renderManager = levelRenderer.getRenderManager();
            Entity viewEntity = mc.getRenderViewEntity();

            Vector3d shadowOrigin = CameraUniforms.getUnshiftedCameraPosition();
            double ox = shadowOrigin.x;
            double oy = shadowOrigin.y;
            double oz = shadowOrigin.z;

            // Re-bind shadow FBO and restore shadow state after Vintagium terrain
            shadowFb.bind();
            GlStateManager.viewport(0, 0, resolution, resolution);
            int iris$entProg = ensureEntityShadowProgram();
            if (iris$entProg != 0) {
                GL20.glUseProgram(iris$entProg);
                if (iris$entityShadowTexLoc >= 0) {
                    GL20.glUniform1i(iris$entityShadowTexLoc, 0);
                }
            } else {
                GL20.glUseProgram(0);
            }

            GlStateManager.matrixMode(GL11.GL_PROJECTION);
            GlStateManager.loadIdentity();
            loadJomlMatrix(PROJECTION);

            GlStateManager.matrixMode(GL11.GL_MODELVIEW);
            GlStateManager.loadIdentity();
            loadJomlMatrix(MODELVIEW);

            GlStateManager.enableDepth();
            GlStateManager.depthFunc(GL11.GL_LEQUAL);
            GlStateManager.depthMask(true);
            GlStateManager.colorMask(false, false, false, false);
            GlStateManager.disableCull();
            GlStateManager.enableAlpha();
            GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1f);
            GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);
            GlStateManager.disableBlend();

            if (world != null && renderManager != null) {
                renderManager.setRenderPosition(ox, oy, oz);
                net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher.staticPlayerX = ox;
                net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher.staticPlayerY = oy;
                net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher.staticPlayerZ = oz;

                double shadowDist = halfPlaneLength * entityShadowDistanceMultiplier;
                double shadowDistSq = shadowDist * shadowDist;
                Frustum entityFrustum = createEntityShadowFrustum(shadowDist, ox, oy, oz);

                if (shouldRenderEntities) {
                    if (pipeline != null) pipeline.setPhase(WorldRenderingPhase.ENTITIES);
                    net.minecraft.client.renderer.RenderHelper.enableStandardItemLighting();

                    for (Entity entity : world.loadedEntityList) {
                        if (entity == viewEntity && mc.gameSettings.thirdPersonView == 0) continue;
                        if (!shouldRenderPlayer && entity instanceof net.minecraft.entity.player.EntityPlayer) continue;
                        if (!entity.shouldRenderInPass(0)) continue;

                        double dx = entity.posX - ox;
                        double dy = entity.posY - oy;
                        double dz = entity.posZ - oz;
                        if (dx * dx + dy * dy + dz * dz > shadowDistSq) continue;
                        if (!entity.ignoreFrustumCheck && !entityFrustum.isBoundingBoxInFrustum(entity.getRenderBoundingBox())) continue;

                        try {
                            double ex = entity.lastTickPosX + (entity.posX - entity.lastTickPosX) * partialTicks;
                            double ey = entity.lastTickPosY + (entity.posY - entity.lastTickPosY) * partialTicks;
                            double ez = entity.lastTickPosZ + (entity.posZ - entity.lastTickPosZ) * partialTicks;
                            float eyaw = entity.prevRotationYaw + (entity.rotationYaw - entity.prevRotationYaw) * partialTicks;
                            boolean prevShadow = renderManager.isRenderShadow();
                            renderManager.setRenderShadow(false);
                            GlStateManager.enableDepth();
                            GlStateManager.depthMask(true);
                            GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);
                            renderManager.renderEntity(entity, ex - ox, ey - oy, ez - oz, eyaw, partialTicks, false);
                            renderManager.setRenderShadow(prevShadow);
                            renderedShadowEntities++;
                        } catch (Exception ignored) {}
                    }

                    net.minecraft.client.renderer.RenderHelper.disableStandardItemLighting();
                }

                if (shouldRenderBlockEntities) {
                    if (pipeline != null) pipeline.setPhase(WorldRenderingPhase.BLOCK_ENTITIES);
                    net.minecraft.client.renderer.RenderHelper.enableStandardItemLighting();
                    net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher dispatcher =
                        net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher.instance;

                    for (TileEntity te : world.loadedTileEntityList) {
                        if (!te.shouldRenderInPass(0)) continue;
                        BlockPos pos = te.getPos();
                        double dx = pos.getX() + 0.5 - ox;
                        double dy = pos.getY() + 0.5 - oy;
                        double dz = pos.getZ() + 0.5 - oz;
                        double distSq = dx * dx + dy * dy + dz * dz;
                        if (distSq > shadowDistSq || distSq >= te.getMaxRenderDistanceSquared()) continue;
                        if (!entityFrustum.isBoundingBoxInFrustum(te.getRenderBoundingBox())) continue;

                        try {
                            dispatcher.render(te, partialTicks, -1);
                            renderedShadowBlockEntities++;
                        } catch (Exception ignored) {}
                    }

                    net.minecraft.client.renderer.RenderHelper.disableStandardItemLighting();
                }

                if (pipeline != null) pipeline.setPhase(WorldRenderingPhase.NONE);
            }

            // Unbind the entity shadow distortion program.
            GL20.glUseProgram(0);
        }

        // Copy pre-translucent shadow depth (opaque terrain + entities) to shadowtex1!
        // Without this, shadowtex1 remains uninitialized/1.0 and volumetric lightshafts treat
        // every opaque hill/tree shadow as 400%-bright stained glass.
        targets.copyPreTranslucentDepth();

        // Render translucent shadow terrain (water caustics, stained glass) into shadowtex0 + shadowcolor0/1
        if (shouldRenderTerrain && shouldRenderTranslucent) {
            Entity viewEntity = mc.getRenderViewEntity();
            if (viewEntity != null) {
                float partialTicks = CapturedRenderingState.INSTANCE.getTickDelta();
                shadowFb.bind();
                GlStateManager.viewport(0, 0, resolution, resolution);
                GlStateManager.matrixMode(GL11.GL_PROJECTION);
                GlStateManager.loadIdentity();
                loadJomlMatrix(PROJECTION);
                GlStateManager.matrixMode(GL11.GL_MODELVIEW);
                GlStateManager.loadIdentity();
                loadJomlMatrix(MODELVIEW);
                net.minecraft.client.renderer.ActiveRenderInfo.updateRenderInfo(
                    viewEntity,
                    mc.gameSettings.thirdPersonView == 2
                );
                GlStateManager.enableDepth();
                GlStateManager.depthFunc(GL11.GL_LEQUAL);
                GlStateManager.depthMask(true);
                GlStateManager.disableBlend();
                GlStateManager.disableCull();
                GlStateManager.enableAlpha();
                GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1f);
                GlStateManager.colorMask(!maskShadowColor, !maskShadowColor, !maskShadowColor, !maskShadowColor);
                if (pipeline != null) pipeline.setPhase(WorldRenderingPhase.TERRAIN_TRANSLUCENT);
                levelRenderer.invokeRenderBlockLayer(
                    BlockRenderLayer.TRANSLUCENT,
                    partialTicks,
                    2,
                    viewEntity
                );
                if (pipeline != null) pipeline.setPhase(WorldRenderingPhase.NONE);
            }
        }

        // Re-enable color writes after shadow rendering.
        GlStateManager.colorMask(true, true, true, true);

        profiler.endStartSection("shadow_cleanup");

        // ===== Step 8: Restore GL state =====
        GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);
        GlStateManager.enableCull();

        // Restore matrices
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.popMatrix();
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.popMatrix();

        // Restore ActiveRenderInfo's cached matrices to camera matrices
        net.minecraft.client.renderer.ActiveRenderInfo.updateRenderInfo(
            mc.getRenderViewEntity(),
            mc.gameSettings.thirdPersonView == 2
        );

        // Force Sodium to rebuild the camera-frustum chunk list for the main
        // pass; setupTerrain (which runs after this) otherwise skips the
        // rebuild when the player is stationary, leaving our shadow list.
        if (shadowChunksRebuilt) {
            net.coderbot.iris.compat.sodium.impl.ShadowChunkRenderer.markCameraDirty();
        }

        // Generate mipmaps for shadow textures
        for (MipmapPass pass : mipmapPasses) {
            pass.generate();
        }

        // Restore viewport
        GlStateManager.viewport(0, 0, mc.displayWidth, mc.displayHeight);

        // Unbind shadow framebuffer
        OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, 0);

        GL20.glUseProgram(0);

        profiler.endSection();

        ACTIVE = false;
    }

    /**
     * Load a JOML Matrix4f into the current GL matrix.
     */
    private static final java.nio.FloatBuffer SHADOW_MATRIX_BUF =
        org.lwjgl.BufferUtils.createFloatBuffer(16);

    /**
     * Load a JOML Matrix4f directly into the current GL matrix using glLoadMatrix without heap allocations.
     */
    private static void loadJomlMatrix(Matrix4f matrix) {
        SHADOW_MATRIX_BUF.clear();
        matrix.get(SHADOW_MATRIX_BUF);
        SHADOW_MATRIX_BUF.rewind();
        GL11.glLoadMatrix(SHADOW_MATRIX_BUF);
    }

    /**
     * Lazily builds a GLSL-110 program (compatibility built-ins so it works with
     * fixed-function entity submission) that applies BSL's exact shadow-map
     * distortion - identical to the terrain fallback in IrisChunkProgramOverrides
     * and to BSL program/shadow.glsl. Bound during the Step 7 entity pass so
     * entities occupy the SAME distorted shadow space BSL samples.
     */
    private static int iris$entityShadowProgram = 0;
    private static int iris$entityShadowTexLoc = -1;

    private static int ensureEntityShadowProgram() {
        if (iris$entityShadowProgram != 0) {
            return iris$entityShadowProgram;
        }

        float halfPlaneLength = 256.0f; // BSL default if PROJECTION unset
        try {
            if (PROJECTION != null && Math.abs(PROJECTION.m00()) > 1.0e-6f) {
                halfPlaneLength = 1.0f / PROJECTION.m00();
            }
        } catch (Throwable ignored) {}
        String SMB = Float.toString(1.0f - 25.6f / halfPlaneLength);

        String vsh =
            "#version 110\n" +
            "varying vec2 vTex;\n" +
            "void main() {\n" +
            "    vec4 clip = gl_ModelViewProjectionMatrix * gl_Vertex;\n" +
            "    float d = sqrt(clip.x * clip.x + clip.y * clip.y);\n" +
            "    float f = d * " + SMB + " + (1.0 - " + SMB + ");\n" +
            "    clip.xy *= 1.0 / f;\n" +
            "    clip.z *= 0.2;\n" +
            "    gl_Position = clip;\n" +
            "    vTex = gl_MultiTexCoord0.xy;\n" +
            "    gl_FrontColor = gl_Color;\n" +
            "}\n";
        String fsh =
            "#version 110\n" +
            "uniform sampler2D tex;\n" +
            "varying vec2 vTex;\n" +
            "void main() {\n" +
            "    vec4 c = texture2D(tex, vTex) * gl_Color;\n" +
            "    if (c.a < 0.1) discard;\n" +
            "    gl_FragColor = c;\n" +
            "}\n";

        int v = GL20.glCreateShader(GL20.GL_VERTEX_SHADER);
        GL20.glShaderSource(v, vsh);
        GL20.glCompileShader(v);
        int fr = GL20.glCreateShader(GL20.GL_FRAGMENT_SHADER);
        GL20.glShaderSource(fr, fsh);
        GL20.glCompileShader(fr);
        int prog = GL20.glCreateProgram();
        GL20.glAttachShader(prog, v);
        GL20.glAttachShader(prog, fr);
        GL20.glLinkProgram(prog);

        if (GL20.glGetProgrami(prog, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
            Iris.logger.error(
                "[Shadow] entity shadow program link failed: {} | vsh: {} | fsh: {}",
                GL20.glGetProgramInfoLog(prog, 1024),
                GL20.glGetShaderInfoLog(v, 1024),
                GL20.glGetShaderInfoLog(fr, 1024));
            GL20.glDeleteProgram(prog);
            GL20.glDeleteShader(v);
            GL20.glDeleteShader(fr);
            return 0;
        }

        GL20.glDeleteShader(v);
        GL20.glDeleteShader(fr);
        iris$entityShadowProgram = prog;
        iris$entityShadowTexLoc = GL20.glGetUniformLocation(prog, "tex");
        Iris.logger.info(
            "[Shadow] built entity shadow distortion program (bias src hpl={})",
            halfPlaneLength);
        return iris$entityShadowProgram;
    }

    public int getResolution() {
        return resolution;
    }

    public ShadowRenderTargets getRenderTargets() {
        return targets;
    }

    public String getDebugStringOverall() {
        return debugStringOverall;
    }

    public String getDebugStringTerrain() {
        return debugStringTerrain;
    }

    public int getRenderedShadowEntities() {
        return renderedShadowEntities;
    }

    public int getRenderedShadowBlockEntities() {
        return renderedShadowBlockEntities;
    }

    public float getSunPathRotation() {
        return sunPathRotation;
    }

    public float getIntervalSize() {
        return intervalSize;
    }

    public void addMipmapPass(MipmapPass pass) {
        mipmapPasses.add(pass);
    }

    public void destroy() {
        // Cleanup
    }

    public static class MipmapPass {

        private final int texture;
        private final int target;

        public MipmapPass(int texture, int target) {
            this.texture = texture;
            this.target = target;
        }

        public void generate() {
            IrisRenderSystem.generateMipmaps(texture, target);
        }
    }
}
