package net.coderbot.iris.pipeline;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import net.coderbot.iris.Iris;
import net.coderbot.iris.block_rendering.BlockRenderingSettings;
import net.coderbot.iris.compat.Camera;
import net.coderbot.iris.compat.MainRenderTarget;
import net.coderbot.iris.gbuffer_overrides.matching.InputAvailability;
import net.coderbot.iris.gbuffer_overrides.matching.RenderCondition;
import net.coderbot.iris.gbuffer_overrides.matching.SpecialCondition;
import net.coderbot.iris.gbuffer_overrides.state.RenderTargetStateListener;
import net.coderbot.iris.gl.IrisRenderSystem;
import net.coderbot.iris.gl.blending.AlphaTestOverride;
import net.coderbot.iris.gl.blending.BlendModeOverride;
import net.coderbot.iris.gl.blending.BufferBlendInformation;
import net.coderbot.iris.gl.blending.BufferBlendOverride;
import net.coderbot.iris.gl.buffer.ShaderStorageBufferHolder;
import net.coderbot.iris.gl.buffer.ShaderStorageInfo;
import net.coderbot.iris.gl.framebuffer.GlFramebuffer;
import net.coderbot.iris.gl.image.GlImage;
import net.coderbot.iris.gl.image.ImageInformation;
import net.coderbot.iris.gl.program.Program;
import net.coderbot.iris.gl.program.ProgramBuilder;
import net.coderbot.iris.gl.program.ProgramImages;
import net.coderbot.iris.gl.program.ProgramSamplers;
import net.coderbot.iris.gl.program.ProgramUniforms;
import net.coderbot.iris.gl.sampler.SamplerLimits;
import net.coderbot.iris.gl.texture.DepthBufferFormat;
import net.coderbot.iris.gl.texture.TextureType;
import net.coderbot.iris.mixin.LevelRendererAccessor;
import net.coderbot.iris.pipeline.transform.PatchShaderType;
import net.coderbot.iris.pipeline.transform.TransformPatcher;
import net.coderbot.iris.postprocess.BufferFlipper;
import net.coderbot.iris.postprocess.CenterDepthSampler;
import net.coderbot.iris.postprocess.CompositeRenderer;
import net.coderbot.iris.postprocess.FinalPassRenderer;
import net.coderbot.iris.rendertarget.RenderTargets;
import net.coderbot.iris.samplers.IrisImages;
import net.coderbot.iris.samplers.IrisSamplers;
import net.coderbot.iris.shaderpack.*;
import net.coderbot.iris.shaderpack.loading.ProgramId;
import net.coderbot.iris.shaderpack.texture.TextureStage;
import net.coderbot.iris.shadows.ShadowCompositeRenderer;
import net.coderbot.iris.shadows.ShadowRenderTargets;
import net.coderbot.iris.texture.pbr.PBRTextureManager;
import net.coderbot.iris.uniforms.CapturedRenderingState;
import net.coderbot.iris.uniforms.CommonUniforms;
import net.coderbot.iris.uniforms.FrameUpdateNotifier;
import net.coderbot.iris.uniforms.SystemTimeUniforms;
import net.coderbot.iris.vendored.joml.Vector3d;
import net.coderbot.iris.vendored.joml.Vector4f;
import net.coderbot.iris.gl.state.GlStateManagerHelper;
import net.coderbot.iris.gl.state.StateTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.resources.IResourceManager;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.*;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * Full implementation of DeferredWorldRenderingPipeline for 1.12.2.
 *
 * This creates and manages the entire shader rendering pipeline:
 * - G-buffer render targets for deferred rendering
 * - Shadow map rendering
 * - Gbuffer shader programs for terrain, entities, etc.
 * - Composite and deferred post-processing passes
 * - Final pass compositing to screen
 */
public class DeferredWorldRenderingPipeline implements WorldRenderingPipeline, RenderTargetStateListener {
    // ===== Pack Configuration =====
    private final PackDirectives packDirectives;
    private final float sunPathRotation;
    private final CloudSetting cloudSetting;
    private final boolean shouldRenderUnderwaterOverlay;
    private final boolean shouldRenderVignette;
    private final boolean shouldRenderSun;
    private final boolean shouldRenderMoon;
    private final boolean shouldRenderStars;
    private final boolean shouldWriteRainAndSnowToDepthBuffer;
    private final boolean shouldRenderParticlesBeforeDeferred;
    private final boolean allowConcurrentCompute;
    private final boolean prepareBeforeShadow;
    private final OptionalInt forcedShadowRenderDistanceChunks;

    // ===== Rendering Infrastructure =====
    private final FrameUpdateNotifier updateNotifier;
    private final RenderTargets renderTargets;
    private final int ownDepthTextureId;
    private final AbstractTexture whitePixel;
    private final CustomTextureManager customTextureManager;
    private final Set<GlImage> customImages;
    private final GlImage[] clearImages;
    @Nullable
    private final ShaderStorageBufferHolder shaderStorageBufferHolder;
    private final CenterDepthSampler centerDepthSampler;
    private final HorizonRenderer horizonRenderer;

    @Nullable
    private final ShadowRenderTargets shadowRenderTargets;
    @Nullable
    private final ShadowRenderer shadowRenderer;
    @Nullable
    private final ShadowCompositeRenderer shadowCompositeRenderer;
    @Nullable
    private final CompositeRenderer prepareRenderer;
    @Nullable
    private final CompositeRenderer deferredRenderer;
    @Nullable
    private final CompositeRenderer compositeRenderer;
    private final FinalPassRenderer finalPassRenderer;

    // ===== Gbuffer Programs =====
    private final EnumMap<RenderCondition, GbufferPass> gbufferPasses;
    private final GlFramebuffer baseline; // default gbuffer FBO (colortex0 + depth)
    private ImmutableList<ClearPass> clearPassesFull;
    private ImmutableList<ClearPass> clearPasses;

    // ===== Buffer Flipping State =====
    private final ImmutableSet<Integer> flippedAfterPrepare;
    private final ImmutableSet<Integer> flippedAfterTranslucent;

    // ===== Runtime State =====
    private WorldRenderingPhase phase = WorldRenderingPhase.NONE;
    private WorldRenderingPhase overridePhase = null;
    private InputAvailability inputs = new InputAvailability(false, false, false);
    private SpecialCondition special = null;
    private int currentNormalTexture = 0;
    private int currentSpecularTexture = 0;
    @Nullable
    private GbufferPass currentPass = null;
    private boolean isMainBound = true;
    @Nullable
    private SodiumTerrainPipeline sodiumTerrainPipeline;
    private boolean isBeforeTranslucent = true;
    private boolean frameStarted = false;
    private boolean gbuffersClearedThisFrame = false;
    private int cachedWidth;
    private int cachedHeight;

    public DeferredWorldRenderingPipeline(ProgramSet programs) {
        Objects.requireNonNull(programs);

        // Initialize state tracker BEFORE building any programs/uniforms so dynamic Uniform
        // constructors capture live StateUpdateNotifiers instead of NOOP when shaders are
        // enabled for the first time at runtime.
        StateTracker.INSTANCE.init();

        this.packDirectives = programs.getPackDirectives();
        this.updateNotifier = new FrameUpdateNotifier();

        // Extract pack directives
        this.cloudSetting = packDirectives.getCloudSetting();
        this.shouldRenderUnderwaterOverlay = packDirectives.underwaterOverlay();
        this.shouldRenderVignette = packDirectives.vignette();
        this.shouldRenderSun = packDirectives.shouldRenderSun();
        this.shouldRenderMoon = packDirectives.shouldRenderMoon();
        this.shouldRenderStars = packDirectives.areStarsEnabled();
        this.shouldWriteRainAndSnowToDepthBuffer = packDirectives.rainDepth();
        this.shouldRenderParticlesBeforeDeferred = packDirectives.areParticlesBeforeDeferred();
        this.allowConcurrentCompute = packDirectives.getConcurrentCompute();
        this.prepareBeforeShadow = packDirectives.isPrepareBeforeShadow();
        this.sunPathRotation = packDirectives.getSunPathRotation();

        // Calculate forced shadow render distance
        PackShadowDirectives shadowDirectives = packDirectives.getShadowDirectives();
        if (shadowDirectives.isDistanceRenderMulExplicit()) {
            if (shadowDirectives.getDistanceRenderMul() >= 0.0) {
                forcedShadowRenderDistanceChunks =
                        OptionalInt.of(((int) (shadowDirectives.getDistance() * shadowDirectives.getDistanceRenderMul()) + 15) / 16);
            } else {
                forcedShadowRenderDistanceChunks = OptionalInt.of(-1);
            }
        } else {
            forcedShadowRenderDistanceChunks = OptionalInt.empty();
        }

        // Create white pixel texture for fallback sampling
        this.whitePixel = new WhitePixelTexture();

        // Get screen dimensions
        this.cachedWidth = MainRenderTarget.getWidth();
        this.cachedHeight = MainRenderTarget.getHeight();

        // Create our own depth texture since MC 1.12.2 uses a renderbuffer for depth
        this.ownDepthTextureId = createDepthTexture(cachedWidth, cachedHeight);

        // Create G-buffer render targets
        Map<Integer, PackRenderTargetDirectives.RenderTargetSettings> renderTargetSettings =
                packDirectives.getRenderTargetDirectives().getRenderTargetSettings();
        this.renderTargets = new RenderTargets(cachedWidth, cachedHeight,
                ownDepthTextureId, 0, DepthBufferFormat.DEPTH24,
                renderTargetSettings, packDirectives);

        // Create custom textures (per-stage + global customTexture.<name>) and noise
        this.customTextureManager = new CustomTextureManager(packDirectives,
                programs.getPack().getCustomTextureDataMap(),
                programs.getPack().getIrisCustomTextureDataMap(),
                programs.getPack().getCustomNoiseTexture());
        IntSupplier noiseTexture = customTextureManager.getNoiseTexture();
        Object2ObjectMap<String, IntSupplier> irisCustomTextures = customTextureManager.getIrisCustomTextures();

        // Create custom storage images (image.<name> = ...)
        this.customImages = new HashSet<>();
        float inferredVoxelHalfXZ = 0.0f;
        float inferredVoxelHalfY = 0.0f;
        Object2ObjectMap<String, ImageInformation> customImageInfos = programs.getPack().getCustomImages();
        if (!customImageInfos.isEmpty()) {
            if (IrisRenderSystem.supportsImageLoadStore()) {
                for (Object2ObjectMap.Entry<String, ImageInformation> entry : customImageInfos.object2ObjectEntrySet()) {
                    ImageInformation info = entry.getValue();
                    if (info.isRelative()) {
                        this.customImages.add(new GlImage.Relative(
                                info.name(), info.samplerName(), info.format(), info.internalTextureFormat(),
                                info.type(), info.clear(), info.relativeWidth(), info.relativeHeight(),
                                cachedWidth, cachedHeight));
                    } else {
                        this.customImages.add(new GlImage(
                                info.name(), info.samplerName(), info.target(), info.format(),
                                info.internalTextureFormat(), info.type(), info.clear(),
                                info.width(), info.height(), info.depth()));
                        if (info.target() == TextureType.TEXTURE_3D) {
                            float halfXZ = 0.5f * Math.max(info.width(), info.depth());
                            float halfY = 0.5f * info.height();
                            if (halfXZ > inferredVoxelHalfXZ) {
                                inferredVoxelHalfXZ = halfXZ;
                            }
                            if (halfY > inferredVoxelHalfY) {
                                inferredVoxelHalfY = halfY;
                            }
                        }
                    }
                }
                Iris.logger.info("Created {} custom shader images", this.customImages.size());
            } else {
                Iris.logger.warn("Shader pack requested {} custom images, but image load/store is unsupported",
                        customImageInfos.size());
            }
        }
        this.clearImages = this.customImages.stream().filter(GlImage::shouldClear).toArray(GlImage[]::new);

        // Create SSBOs (bufferObject.<index> = ...)
        it.unimi.dsi.fastutil.ints.Int2ObjectMap<ShaderStorageInfo> bufferObjects = programs.getPack().getBufferObjects();
        if (!bufferObjects.isEmpty()) {
            if (IrisRenderSystem.supportsSSBO()) {
                this.shaderStorageBufferHolder = new ShaderStorageBufferHolder(bufferObjects, cachedWidth, cachedHeight);
                Iris.logger.info("Created {} shader storage buffer objects (SSBOs)", bufferObjects.size());
            } else {
                Iris.logger.warn("Shader pack requested SSBOs, but GL 4.3 shader storage buffers are unsupported");
                this.shaderStorageBufferHolder = null;
            }
        } else {
            this.shaderStorageBufferHolder = null;
        }

        // Create center depth sampler
        this.centerDepthSampler = new CenterDepthSampler(renderTargets::getDepthTexture,
                packDirectives.getCenterDepthHalfLife());
        this.horizonRenderer = new HorizonRenderer();

        // Create shadow infrastructure if the pack has shadow or shadowcomp programs
        Supplier<ShadowRenderTargets> shadowTargetsSupplier;
        boolean hasShadowComp = hasValidSource(programs.getShadowComposite())
                || hasValidComputes(programs.getShadowCompCompute());
        if (programs.getShadow().isPresent() || hasShadowComp) {
            PackShadowDirectives packShadowDirectives = packDirectives.getShadowDirectives();
            this.shadowRenderTargets = new ShadowRenderTargets(packShadowDirectives.getResolution(), packShadowDirectives);
            if (programs.getShadow().isPresent()) {
                this.shadowRenderer = new ShadowRenderer(programs.getShadow().orElse(null),
                        packDirectives, shadowRenderTargets, !this.customImages.isEmpty(),
                        inferredVoxelHalfXZ, inferredVoxelHalfY);
            } else {
                this.shadowRenderer = null;
            }
            if (hasShadowComp) {
                ShadowCompositeRenderer scr = new ShadowCompositeRenderer(
                        packDirectives,
                        programs.getShadowComposite(),
                        programs.getShadowCompCompute(),
                        this.shadowRenderTargets,
                        noiseTexture,
                        updateNotifier,
                        customTextureManager.getCustomTextureIdMap(TextureStage.SHADOWCOMP),
                        this.customImages,
                        irisCustomTextures);
                this.shadowCompositeRenderer = scr.hasPasses() ? scr : null;
                if (this.shadowCompositeRenderer != null) {
                    Iris.logger.info("Shadow composite / compute passes (shadowcomp) enabled");
                }
            } else {
                this.shadowCompositeRenderer = null;
            }
            shadowTargetsSupplier = () -> shadowRenderTargets;

            Iris.logger.info("Shadow maps enabled: {}x{}", packShadowDirectives.getResolution(), packShadowDirectives.getResolution());
        } else {
            this.shadowRenderTargets = null;
            this.shadowRenderer = null;
            this.shadowCompositeRenderer = null;
            shadowTargetsSupplier = () -> {
                throw new IllegalStateException("Shadow targets not available");
            };
        }

        // ===== Create Composite Renderers =====
        BufferFlipper bufferFlipper = new BufferFlipper();

        Object2ObjectMap<String, IntSupplier> prepareCustomTextures =
                customTextureManager.getCustomTextureIdMap(TextureStage.PREPARE);
        Object2ObjectMap<String, IntSupplier> gbufferCustomTextures =
                customTextureManager.getCustomTextureIdMap(TextureStage.GBUFFERS_AND_SHADOW);
        Object2ObjectMap<String, IntSupplier> deferredCustomTextures =
                customTextureManager.getCustomTextureIdMap(TextureStage.DEFERRED);
        Object2ObjectMap<String, IntSupplier> compositeCustomTextures =
                customTextureManager.getCustomTextureIdMap(TextureStage.COMPOSITE_AND_FINAL);

        // Prepare passes
        ProgramSource[] prepareSources = programs.getPrepare();
        ComputeSource[][] prepareComputes = programs.getPrepareCompute();
        if (hasValidSource(prepareSources) || hasValidComputes(prepareComputes)) {
            this.prepareRenderer = new CompositeRenderer(packDirectives, prepareSources, prepareComputes,
                    renderTargets, noiseTexture, updateNotifier, centerDepthSampler, bufferFlipper,
                    shadowTargetsSupplier, prepareCustomTextures,
                    packDirectives.getExplicitFlips("prepare_pre"),
                    this.customImages, irisCustomTextures);
            Iris.logger.info("Prepare passes enabled");
        } else {
            this.prepareRenderer = null;
        }

        this.flippedAfterPrepare = bufferFlipper.snapshot();

        // Create sampler/image factories for Sodium terrain pipeline.
        // The flip supplier is dynamic: during opaque terrain it uses flippedAfterPrepare,
        // during translucent terrain it uses flippedAfterTranslucent (post-deferred).
        // This ensures samplers like gaux1/gaux2/depthtex1 read from the correct textures.
        // 'this' reference needed to access final fields from lambda during construction
        DeferredWorldRenderingPipeline self = this;
        Supplier<ImmutableSet<Integer>> flippedForTerrain = () -> {
            WorldRenderingPhase p = self.getPhase();
            if (p == WorldRenderingPhase.TERRAIN_TRANSLUCENT || p == WorldRenderingPhase.TRIPWIRE
                    || p == WorldRenderingPhase.HAND_TRANSLUCENT) {
                return self.flippedAfterTranslucent;
            }
            return self.flippedAfterPrepare;
        };

        java.util.function.IntFunction<ProgramSamplers> createTerrainSamplers = (programId) -> {
            ProgramSamplers.Builder builder = ProgramSamplers.builder(programId, IrisSamplers.WORLD_RESERVED_TEXTURE_UNITS);
            ProgramSamplers.CustomTextureSamplerInterceptor interceptor =
                    ProgramSamplers.customTextureSamplerInterceptor(builder, gbufferCustomTextures, flippedAfterPrepare);

            IrisSamplers.addRenderTargetSamplers(interceptor, flippedForTerrain, renderTargets, false);
            IrisSamplers.addCustomTextures(interceptor, irisCustomTextures);
            IrisSamplers.addCustomImages(interceptor, self.customImages);
            IrisSamplers.addLevelSamplers(interceptor, this, whitePixel, new InputAvailability(true, true, false));
            IrisSamplers.addWorldDepthSamplers(interceptor, renderTargets);
            IrisSamplers.addNoiseSampler(interceptor, customTextureManager.getNoiseTexture());

            if (IrisSamplers.hasShadowSamplers(interceptor) && shadowRenderTargets != null) {
                IrisSamplers.addShadowSamplers(interceptor, shadowRenderTargets);
            }

            return builder.build();
        };

        java.util.function.IntFunction<ProgramImages> createTerrainImages = (programId) -> {
            ProgramImages.Builder builder = ProgramImages.builder(programId);
            IrisImages.addRenderTargetImages(builder, flippedForTerrain, renderTargets);
            IrisImages.addCustomImages(builder, self.customImages);
            if (IrisImages.hasShadowImages(builder) && shadowRenderTargets != null) {
                IrisImages.addShadowColorImages(builder, shadowRenderTargets);
            }
            return builder.build();
        };

        java.util.function.IntFunction<ProgramSamplers> createShadowTerrainSamplers = shadowRenderer != null ? (programId) -> {
            ProgramSamplers.Builder builder = ProgramSamplers.builder(programId, IrisSamplers.WORLD_RESERVED_TEXTURE_UNITS);
            ProgramSamplers.CustomTextureSamplerInterceptor interceptor =
                    ProgramSamplers.customTextureSamplerInterceptor(builder, gbufferCustomTextures, flippedAfterPrepare);

            IrisSamplers.addRenderTargetSamplers(interceptor, flippedForTerrain, renderTargets, false);
            IrisSamplers.addCustomTextures(interceptor, irisCustomTextures);
            IrisSamplers.addCustomImages(interceptor, self.customImages);
            IrisSamplers.addLevelSamplers(interceptor, this, whitePixel, new InputAvailability(true, true, false));
            IrisSamplers.addNoiseSampler(interceptor, customTextureManager.getNoiseTexture());

            if (IrisSamplers.hasShadowSamplers(interceptor) && shadowRenderTargets != null) {
                IrisSamplers.addShadowSamplers(interceptor, shadowRenderTargets);
            }

            return builder.build();
        } : null;

        java.util.function.IntFunction<ProgramImages> createShadowTerrainImages = shadowRenderer != null ? (programId) -> {
            ProgramImages.Builder builder = ProgramImages.builder(programId);
            IrisImages.addRenderTargetImages(builder, flippedForTerrain, renderTargets);
            IrisImages.addCustomImages(builder, self.customImages);
            if (IrisImages.hasShadowImages(builder) && shadowRenderTargets != null) {
                IrisImages.addShadowColorImages(builder, shadowRenderTargets);
            }
            return builder.build();
        } : null;

        // Create Sodium terrain pipeline with patched gbuffer shaders
        this.sodiumTerrainPipeline = new SodiumTerrainPipeline(this, programs,
                createTerrainSamplers, createShadowTerrainSamplers,
                createTerrainImages, createShadowTerrainImages);

        // Deferred passes
        ProgramSource[] deferredSources = programs.getDeferred();
        ComputeSource[][] deferredComputes = programs.getDeferredCompute();
        if (hasValidSource(deferredSources) || hasValidComputes(deferredComputes)) {
            this.deferredRenderer = new CompositeRenderer(packDirectives, deferredSources, deferredComputes,
                    renderTargets, noiseTexture, updateNotifier, centerDepthSampler, bufferFlipper,
                    shadowTargetsSupplier, deferredCustomTextures,
                    packDirectives.getExplicitFlips("deferred_pre"),
                    this.customImages, irisCustomTextures);
            Iris.logger.info("Deferred passes enabled");
        } else {
            this.deferredRenderer = null;
        }

        this.flippedAfterTranslucent = bufferFlipper.snapshot();

        // Create gbuffer programs (after both flip states are known)
        this.gbufferPasses = createGbufferPrograms(programs, flippedAfterPrepare, noiseTexture,
                shadowTargetsSupplier, gbufferCustomTextures);

        // Create the baseline gbuffer framebuffer (colortex0 + depth)
        this.baseline = renderTargets.createGbufferFramebuffer(flippedAfterPrepare, new int[]{0});
        this.clearPassesFull = ClearPassCreator.createClearPasses(renderTargets, true,
                packDirectives.getRenderTargetDirectives());
        this.clearPasses = ClearPassCreator.createClearPasses(renderTargets, false,
                packDirectives.getRenderTargetDirectives());

        // Composite passes
        ProgramSource[] compositeSources = programs.getComposite();
        ComputeSource[][] compositeComputes = programs.getCompositeCompute();
        if (hasValidSource(compositeSources) || hasValidComputes(compositeComputes)) {
            this.compositeRenderer = new CompositeRenderer(packDirectives, compositeSources, compositeComputes,
                    renderTargets, noiseTexture, updateNotifier, centerDepthSampler, bufferFlipper,
                    shadowTargetsSupplier, compositeCustomTextures,
                    packDirectives.getExplicitFlips("composite_pre"),
                    this.customImages, irisCustomTextures);
            Iris.logger.info("Composite passes enabled");
        } else {
            this.compositeRenderer = null;
        }

        // Final pass
        ImmutableSet<Integer> flippedAfterComposite = bufferFlipper.snapshot();
        this.finalPassRenderer = new FinalPassRenderer(programs, renderTargets, noiseTexture,
                updateNotifier, flippedAfterComposite, centerDepthSampler,
                shadowTargetsSupplier, compositeCustomTextures,
                compositeRenderer != null ? compositeRenderer.getFlippedAtLeastOnceFinal() : ImmutableSet.of(),
                this.customImages, irisCustomTextures);

        // Configure block rendering settings
        // Populate block state ID map from shader pack's block.properties
        BlockRenderingSettings.INSTANCE.setBlockStateIds(
                net.coderbot.iris.block_rendering.BlockMaterialMapping.createBlockStateIdMap(
                        programs.getPack().getIdMap().getBlockProperties()));
        BlockRenderingSettings.INSTANCE.setBlockTypeIds(
                net.coderbot.iris.block_rendering.BlockMaterialMapping.createBlockTypeMap(
                        programs.getPack().getIdMap().getBlockRenderTypeMap()));
        BlockRenderingSettings.INSTANCE.setEntityIds(programs.getPack().getIdMap().getEntityIdMap());
        BlockRenderingSettings.INSTANCE.setDisableDirectionalShading(shouldDisableDirectionalShading());
        BlockRenderingSettings.INSTANCE.setUseSeparateAo(packDirectives.shouldUseSeparateAo());
        BlockRenderingSettings.INSTANCE.setAmbientOcclusionLevel(packDirectives.getAmbientOcclusionLevel());
        BlockRenderingSettings.INSTANCE.setUseExtendedVertexFormat(true);

        // Initialize state tracker for fog/blend/texture polling
        StateTracker.INSTANCE.init();

        Iris.logger.info("Deferred rendering pipeline initialized successfully.");
    }

    // ===== Gbuffer Program Creation =====

    private EnumMap<RenderCondition, GbufferPass> createGbufferPrograms(ProgramSet programs,
            ImmutableSet<Integer> flipped, IntSupplier noiseTexture,
            Supplier<ShadowRenderTargets> shadowTargetsSupplier,
            Object2ObjectMap<String, IntSupplier> customTextureIds) {

        EnumMap<RenderCondition, GbufferPass> passes = new EnumMap<>(RenderCondition.class);
        ProgramFallbackResolver resolver = new ProgramFallbackResolver(programs);

        // Cache keyed by source + input availability so SkyBasic/SkyTextured/TexturedLit receive proper attribute patching
        Map<String, GbufferPass> cache = new HashMap<>();

        for (RenderCondition condition : RenderCondition.values()) {
            if (condition == RenderCondition.SHADOW) {
                // Shadow uses a different rendering path
                continue;
            }

            ProgramId id = conditionToProgramId(condition);
            ProgramSource source = resolver.resolveNullable(id);
            if (source == null) {
                continue;
            }

            InputAvailability availability = conditionToInputAvailability(condition);
            String cacheKey = source.getName() + ":" + availability.texture + ":" + availability.lightmap;
            GbufferPass pass = cache.get(cacheKey);
            if (pass == null) {
                try {
                    pass = createGbufferPass(source, id, availability, flipped, noiseTexture,
                            shadowTargetsSupplier, customTextureIds);
                    cache.put(cacheKey, pass);
                } catch (Exception e) {
                    Iris.logger.error("Failed to create gbuffer program for {} (id={}): {}", condition, id, e.getMessage(), e);
                    continue;
                }
            }

            passes.put(condition, pass);
        }

        Iris.logger.info("Created {} unique gbuffer programs for {} render conditions",
                cache.size(), passes.size());
        return passes;
    }

    private GbufferPass createGbufferPass(ProgramSource source, ProgramId programId, InputAvailability availability,
            ImmutableSet<Integer> flipped, IntSupplier noiseTexture,
            Supplier<ShadowRenderTargets> shadowTargetsSupplier,
            Object2ObjectMap<String, IntSupplier> customTextureIds) {

        // Patch the shader source for attribute handling
        Map<PatchShaderType, String> transformed = TransformPatcher.patchAttributes(
                source.getVertexSource().orElseThrow(NullPointerException::new),
                source.getGeometrySource().orElse(null),
                source.getFragmentSource().orElseThrow(NullPointerException::new),
                availability);

        String vertex = transformed.get(PatchShaderType.VERTEX);
        String geometry = transformed.get(PatchShaderType.GEOMETRY);
        String fragment = transformed.get(PatchShaderType.FRAGMENT);
        PatchedShaderPrinter.debugPatchedShaders(source.getName(), vertex, geometry, fragment);

        ProgramBuilder builder;
        try {
            builder = ProgramBuilder.begin(source.getName(), vertex, geometry, fragment,
                    IrisSamplers.WORLD_RESERVED_TEXTURE_UNITS);
        } catch (RuntimeException e) {
            throw new RuntimeException("Shader compilation failed for " + source.getName(), e);
        }

        // Add uniforms
        CommonUniforms.addCommonUniforms(builder, source.getParent().getPack().getIdMap(),
                source.getParent().getPackDirectives(), updateNotifier);

        // Sampler interceptor for custom texture overrides
        ProgramSamplers.CustomTextureSamplerInterceptor interceptor =
                ProgramSamplers.customTextureSamplerInterceptor(builder, customTextureIds, flipped);

        // Add level samplers (texture, lightmap, overlay with fallbacks)
        IrisSamplers.addLevelSamplers(interceptor, this, whitePixel, availability);

        // Add render target samplers (colortex4-15 only for gbuffer programs)
        IrisSamplers.addRenderTargetSamplers(interceptor, () -> flipped, renderTargets, false);

        // Add global custom textures and custom storage images (samplers + image units)
        IrisSamplers.addCustomTextures(interceptor, customTextureManager.getIrisCustomTextures());
        IrisSamplers.addCustomImages(interceptor, this.customImages);

        // Add depth samplers
        IrisSamplers.addWorldDepthSamplers(interceptor, renderTargets);

        // Add noise sampler
        IrisSamplers.addNoiseSampler(interceptor, noiseTexture);

        // Add shadow samplers if needed
        if (IrisSamplers.hasShadowSamplers(interceptor)) {
            IrisSamplers.addShadowSamplers(interceptor, shadowTargetsSupplier.get());
            IrisImages.addShadowColorImages(builder, shadowTargetsSupplier.get());
        }

        // Add render target & custom images
        IrisImages.addRenderTargetImages(builder, () -> flipped, renderTargets);
        IrisImages.addCustomImages(builder, this.customImages);

        Program program = builder.build();

        // Create framebuffer for this program's draw buffers
        int[] drawBuffers = source.getDirectives().getDrawBuffers();
        // Create TWO framebuffers: one for before deferred (opaque), one for after (translucent).
        // This matches the original Iris 1.16 architecture where each Pass has both FBOs.
        GlFramebuffer fboBefore = renderTargets.createGbufferFramebuffer(flippedAfterPrepare, drawBuffers);
        GlFramebuffer fboAfter = renderTargets.createGbufferFramebuffer(flippedAfterTranslucent, drawBuffers);

        // Get alpha test, blend mode override & per-buffer blend overrides
        AlphaTestOverride alphaOverride = source.getDirectives().getAlphaTestOverride().orElse(null);
        BlendModeOverride blendOverride = source.getDirectives().getBlendModeOverride()
                .orElse(programId.getBlendModeOverride());
        List<BufferBlendOverride> bufferBlendOverrides = new ArrayList<>();
        for (BufferBlendInformation info : source.getDirectives().getBufferBlendOverrides()) {
            int slot = -1;
            for (int i = 0; i < drawBuffers.length; i++) {
                if (drawBuffers[i] == info.getIndex()) {
                    slot = i;
                    break;
                }
            }
            if (slot >= 0) {
                bufferBlendOverrides.add(new BufferBlendOverride(slot, info.getBlendMode()));
            }
        }

        return new GbufferPass(program, fboBefore, fboAfter, drawBuffers, alphaOverride, blendOverride, bufferBlendOverrides);
    }

    // ===== WorldRenderingPipeline Implementation =====

    private void handleResizeIfNeeded() {
        int newWidth = MainRenderTarget.getWidth();
        int newHeight = MainRenderTarget.getHeight();
        if (newWidth != cachedWidth || newHeight != cachedHeight) {
            cachedWidth = newWidth;
            cachedHeight = newHeight;
            resizeDepthTexture(ownDepthTextureId, newWidth, newHeight);
            boolean resized = renderTargets.resizeIfNeeded(MainRenderTarget.getDepthBufferVersion(),
                    ownDepthTextureId, newWidth, newHeight, DepthBufferFormat.DEPTH24, packDirectives);
            if (resized) {
                if (prepareRenderer != null) prepareRenderer.recalculateSizes();
                if (deferredRenderer != null) deferredRenderer.recalculateSizes();
                if (compositeRenderer != null) compositeRenderer.recalculateSizes();
                finalPassRenderer.recalculateSwapPassSize();

                for (GlImage image : customImages) {
                    image.updateNewSize(newWidth, newHeight);
                }
                if (shaderStorageBufferHolder != null) {
                    shaderStorageBufferHolder.hasResizedScreen(newWidth, newHeight);
                }

                clearPassesFull.forEach(clearPass -> renderTargets.destroyFramebuffer(clearPass.getFramebuffer()));
                clearPasses.forEach(clearPass -> renderTargets.destroyFramebuffer(clearPass.getFramebuffer()));
                clearPassesFull = ClearPassCreator.createClearPasses(renderTargets, true,
                        packDirectives.getRenderTargetDirectives());
                clearPasses = ClearPassCreator.createClearPasses(renderTargets, false,
                        packDirectives.getRenderTargetDirectives());
            }
        }
    }

    private void clearGbuffers() {
        GlStateManager.depthMask(true);
        GlStateManager.colorMask(true, true, true, true);
        GlStateManager.disableBlend();

        Vector3d fog = CapturedRenderingState.INSTANCE.getFogColor();
        Vector4f defaultClearColor = new Vector4f((float) fog.x, (float) fog.y, (float) fog.z, 1.0F);
        ImmutableList<ClearPass> passes;
        if (renderTargets.isFullClearRequired()) {
            passes = clearPassesFull;
            renderTargets.onFullClear();
        } else {
            passes = clearPasses;
        }
        for (ClearPass clearPass : passes) {
            clearPass.execute(defaultClearColor);
        }
        gbuffersClearedThisFrame = true;
    }

    @Override
    public void startFrame() {
        handleResizeIfNeeded();

        // Advance frame counters and notify uniform listeners BEFORE shadow / shadowcomp / prepare
        // so framemod2, frameCounter, cameraPositionInt, and previousCameraPositionInt stay in sync
        // across shadow voxelization, shadowcomp ping-pong floodfill, and deferred/gbuffers.
        SystemTimeUniforms.COUNTER.beginFrame();
        SystemTimeUniforms.TIMER.beginFrame(System.nanoTime());
        updateNotifier.onNewFrame();

        if (shaderStorageBufferHolder != null) {
            shaderStorageBufferHolder.setupBuffers();
        }

        for (GlImage image : clearImages) {
            image.clear();
        }

        gbuffersClearedThisFrame = false;
        frameStarted = true;
    }

    @Override
    public void beginLevelRendering() {
        if (!frameStarted) {
            startFrame();
        }
        frameStarted = false;

        if (!gbuffersClearedThisFrame) {
            clearGbuffers();
        }

        // Bind the baseline gbuffer framebuffer and clear depth
        baseline.bind();
        GlStateManager.viewport(0, 0, cachedWidth, cachedHeight);
        GlStateManager.depthMask(true);
        GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);

        // Execute prepare passes if not already executed before shadow pass
        if (!prepareBeforeShadow && prepareRenderer != null) {
            prepareRenderer.renderAll();
            baseline.bind();
            GlStateManager.viewport(0, 0, cachedWidth, cachedHeight);
        }

        GL20.glUseProgram(0);
        currentPass = null;
        phase = WorldRenderingPhase.NONE;
        overridePhase = null;
        isBeforeTranslucent = true;
        isMainBound = false;

        // Restore clean vanilla pre-sky GL state
        GlStateManager.enableDepth();
        GlStateManager.depthMask(true);
        GlStateManager.disableBlend();
        GlStateManager.enableAlpha();
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.5F);
        GlStateManager.enableCull();
    }

    @Override
    public void renderShadows(LevelRendererAccessor levelRenderer, Camera camera) {
        if (!frameStarted) {
            startFrame();
        }

        if (prepareBeforeShadow && prepareRenderer != null) {
            clearGbuffers();
            prepareRenderer.renderAll();
            OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, 0);
            Minecraft mc = Minecraft.getMinecraft();
            GlStateManager.viewport(0, 0, mc.displayWidth, mc.displayHeight);
        }

        if (shadowRenderer != null) {
            shadowRenderer.renderShadows(levelRenderer, camera);
        }

        if (shadowCompositeRenderer != null) {
            shadowCompositeRenderer.renderAll();
        }

        setPhase(WorldRenderingPhase.NONE);
    }

    @Override
    public void addDebugText(List<String> messages) {
        messages.add("");
        messages.add("[Iris] Deferred rendering pipeline (1.12.2)");
        if (shadowRenderer != null) {
            messages.add("[Iris] Shadow Maps: " + shadowRenderer.getDebugStringOverall());
            messages.add("[Iris] Shadow Terrain: " + shadowRenderer.getDebugStringTerrain());
            messages.add("[Iris] Shadow Entities: " + shadowRenderer.getRenderedShadowEntities());
            messages.add("[Iris] Shadow Block Entities: " + shadowRenderer.getRenderedShadowBlockEntities());
        } else {
            messages.add("[Iris] Shadow Maps: disabled");
        }
        messages.add("[Iris] Gbuffer programs: " + gbufferPasses.size());
    }

    @Override
    public OptionalInt getForcedShadowRenderDistanceChunksForDisplay() {
        return forcedShadowRenderDistanceChunks;
    }

    @Override
    public WorldRenderingPhase getPhase() {
        if (overridePhase != null) {
            return overridePhase;
        }
        return phase;
    }

    @Override
    public void setPhase(WorldRenderingPhase phase) {
        if (this.phase != phase) {
            this.phase = phase;
            StateTracker.INSTANCE.onPhaseChanged();
        }
    }

    @Override
    public void beginSodiumTerrainRendering() {
        // Sodium/Vintagium terrain hooks - not yet implemented
    }

    @Override
    public void endSodiumTerrainRendering() {
        // Sodium/Vintagium terrain hooks - not yet implemented
    }

    @Override
    public void setOverridePhase(WorldRenderingPhase phase) {
        if (this.overridePhase != phase) {
            this.overridePhase = phase;
            StateTracker.INSTANCE.onPhaseChanged();
        }
    }

    @Override
    public void renderHorizon() {
        horizonRenderer.renderHorizon();
    }

    @Override
    public void setInputs(InputAvailability availability) {
        this.inputs = availability;
    }

    @Override
    public void setSpecialCondition(SpecialCondition special) {
        this.special = special;
    }

    @Override
    public void syncProgram() {
        // Poll GL state for fog/blend/texture changes (replaces mixin-based notifications)
        StateTracker.INSTANCE.poll();

        // NOTE: do NOT capture GL matrices here. syncProgram() runs for every
        // pass including composite/deferred/final (fullscreen ortho) and the
        // shadow pass (shadow ortho). Capturing here clobbered the frame's
        // CAMERA gbufferModelView/gbufferProjection with those wrong matrices,
        // breaking BSL's depth->world reconstruction in composite (only a
        // player-centred blob reconstructs, everything else goes black).
        // gbuffer* must stay the camera matrices captured once per frame by
        // MixinEntityRenderer.iris$captureMatrices (after setupCameraTransform),
        // which is the Iris-correct source of truth.

        RenderCondition condition = getCurrentCondition();
        GbufferPass pass = gbufferPasses.get(condition);

        if (pass == currentPass) {
            // Already bound
            return;
        }

        // Unbind old program
        if (currentPass != null) {
            currentPass.unbind();
        }

        currentPass = pass;

        if (pass != null) {
            pass.bind(isBeforeTranslucent);
            isMainBound = false;
        } else {
            // No shader program for this condition - use fixed function
            GL20.glUseProgram(0);
            baseline.bind();
            isMainBound = true;
        }
    }

    @Override
    public RenderTargetStateListener getRenderTargetStateListener() {
        return this;
    }

    @Override
    public int getCurrentNormalTexture() {
        return currentNormalTexture;
    }

    @Override
    public int getCurrentSpecularTexture() {
        return currentSpecularTexture;
    }

    @Override
    public void onBindTexture(int id) {
        // Track PBR texture bindings (normal and specular maps)
        if (id == 0) {
            currentNormalTexture = 0;
            currentSpecularTexture = 0;
            return;
        }

        try {
            net.coderbot.iris.texture.pbr.PBRTextureHolder holder = PBRTextureManager.INSTANCE.getHolder(id);
            if (holder != null) {
                currentNormalTexture = holder.getNormalTexture().getGlTextureId();
                currentSpecularTexture = holder.getSpecularTexture().getGlTextureId();
            } else {
                currentNormalTexture = 0;
                currentSpecularTexture = 0;
            }
        } catch (Exception e) {
            currentNormalTexture = 0;
            currentSpecularTexture = 0;
        }
    }

    @Override
    public void beginHand() {
        // Copy the depth buffer before hand rendering for depthtex2
        renderTargets.copyPreHandDepth();

        // Set hand phase so syncProgram() binds gbuffers_hand
        phase = WorldRenderingPhase.HAND_SOLID;
        syncProgram();
    }

    @Override
    public void beginTranslucents() {
        // Switch from pre-translucent to post-translucent state.
        // This controls which FBO each GbufferPass uses and which
        // flip state the samplers return.
        isBeforeTranslucent = false;
        phase = WorldRenderingPhase.NONE;
        StateTracker.INSTANCE.onPhaseChanged();

        // Unbind current gbuffer program
        if (currentPass != null) {
            currentPass.unbind();
            currentPass = null;
        }

        // Copy pre-translucent depth for depthtex1
        renderTargets.copyPreTranslucentDepth();

        // Run deferred passes (lighting from gbuffer data)
        if (deferredRenderer != null) {
            deferredRenderer.renderAll();
        }

        // Note: colortex4 (gaux1) contains cloud distance data written by deferred1.
        // Do NOT clear it here - the water shader needs this data.

        // Restore GL state after deferred passes for block rendering.
        // syncProgram() will be called by the mixin after this returns,
        // binding the correct post-deferred FBO + Water shader.
        GlStateManager.enableBlend();
        GlStateManager.enableAlpha();

        isMainBound = false;
    }

    private void runCompositeFinal() {
        if (compositeRenderer != null) {
            compositeRenderer.renderAll();
        }
        centerDepthSampler.sampleCenterDepth();
        finalPassRenderer.renderFinalPass();
    }

    @Override
    public void finalizeLevelRendering() {
        // Unbind current gbuffer program
        if (currentPass != null) {
            currentPass.unbind();
            currentPass = null;
        }

        // Run composite + final passes. These always run here (after all gbuffer
        // rendering including translucent), matching the original Iris 1.16 architecture.
        runCompositeFinal();

        // Reset state
        phase = WorldRenderingPhase.NONE;
        overridePhase = null;
        special = null;

        // Bind MC's framebuffer
        MainRenderTarget.bindWrite(true);
        GL20.glUseProgram(0);
        isMainBound = true;

        // Force-sync GlStateManager with actual GL state.
        // Iris uses raw GL calls that bypass GlStateManager's cache,
        // leaving it stale. MC's subsequent fixed-function rendering
        // (GUI, framebufferRender) relies on the cache being accurate.
        GlStateManager.depthMask(true);
        GlStateManager.enableDepth();
        GlStateManager.enableAlpha();
        GlStateManager.enableBlend();
        GlStateManager.enableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.color(1.0f, 1.0f, 1.0f, 1.0f);
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);

        // Clear any GL errors that accumulated during pipeline rendering
        // so MC's "Post render" check doesn't report stale errors
        while (GL11.glGetError() != GL11.GL_NO_ERROR) {}

    }

    @Override
    public void destroy() {
        Iris.logger.info("Destroying deferred rendering pipeline");

        // Destroy gbuffer programs
        Set<GbufferPass> destroyed = Collections.newSetFromMap(new IdentityHashMap<>());
        for (GbufferPass pass : gbufferPasses.values()) {
            if (destroyed.add(pass)) {
                pass.destroy();
            }
        }

        // Destroy composite renderers
        if (prepareRenderer != null) prepareRenderer.destroy();
        if (deferredRenderer != null) deferredRenderer.destroy();
        if (compositeRenderer != null) compositeRenderer.destroy();
        finalPassRenderer.destroy();

        // Destroy center depth sampler & horizon VBO
        centerDepthSampler.destroy();
        horizonRenderer.destroy();

        // Destroy shadow infrastructure
        if (shadowCompositeRenderer != null) shadowCompositeRenderer.destroy();
        if (shadowRenderer != null) shadowRenderer.destroy();
        if (shadowRenderTargets != null) shadowRenderTargets.destroy();

        // Destroy custom storage images & SSBOs
        for (GlImage image : customImages) {
            image.destroy();
        }
        customImages.clear();
        if (shaderStorageBufferHolder != null) {
            shaderStorageBufferHolder.destroyBuffers();
        }

        // Destroy render targets
        renderTargets.destroy();

        // Destroy custom textures
        customTextureManager.destroy();

        // Destroy own depth texture
        GlStateManager.deleteTexture(ownDepthTextureId);

        // Destroy white pixel texture
        whitePixel.deleteGlTexture();
    }

    @Override
    public SodiumTerrainPipeline getSodiumTerrainPipeline() {
        return sodiumTerrainPipeline;
    }

    @Override
    public FrameUpdateNotifier getFrameUpdateNotifier() {
        return updateNotifier;
    }

    @Override
    public boolean shouldDisableVanillaEntityShadows() {
        return shadowRenderer != null || packDirectives.shouldDisableVanillaEntityShadows();
    }

    @Override
    public boolean shouldDisableDirectionalShading() {
        return packDirectives.shouldDisableDirectionalShading();
    }

    @Override
    public CloudSetting getCloudSetting() {
        return cloudSetting;
    }

    @Override
    public boolean shouldRenderUnderwaterOverlay() {
        return shouldRenderUnderwaterOverlay;
    }

    @Override
    public boolean shouldRenderVignette() {
        return shouldRenderVignette;
    }

    @Override
    public boolean shouldRenderSun() {
        return shouldRenderSun;
    }

    @Override
    public boolean shouldRenderMoon() {
        return shouldRenderMoon;
    }

    @Override
    public boolean shouldRenderStars() {
        return shouldRenderStars;
    }

    @Override
    public boolean shouldWriteRainAndSnowToDepthBuffer() {
        return shouldWriteRainAndSnowToDepthBuffer;
    }

    @Override
    public boolean shouldRenderParticlesBeforeDeferred() {
        return shouldRenderParticlesBeforeDeferred;
    }

    @Override
    public boolean allowConcurrentCompute() {
        return allowConcurrentCompute;
    }

    @Override
    public float getSunPathRotation() {
        return sunPathRotation;
    }

    // ===== RenderTargetStateListener =====

    @Override
    public void beginPostChain() {
        isMainBound = false;
    }

    @Override
    public void endPostChain() {
        isMainBound = true;
    }

    @Override
    public void setIsMainBound(boolean bound) {
        isMainBound = bound;
    }

    // ===== Helper Methods =====

    private RenderCondition getCurrentCondition() {
        if (special != null) {
            switch (special) {
                case ENTITY_EYES: return RenderCondition.ENTITY_EYES;
                case BEACON_BEAM: return RenderCondition.BEACON_BEAM;
                case GLINT: return RenderCondition.GLINT;
            }
        }

        WorldRenderingPhase p = getPhase();
        switch (p) {
            case SUN:
            case MOON:
                return RenderCondition.SKY_TEXTURED;
            case CUSTOM_SKY:
                return GlStateManagerHelper.isTexture2DEnabled() ? RenderCondition.SKY_TEXTURED : RenderCondition.SKY;
            case SKY:
            case SUNSET:
            case STARS:
            case VOID:
                return RenderCondition.SKY;
            case TERRAIN_SOLID:
            case TERRAIN_CUTOUT_MIPPED:
            case TERRAIN_CUTOUT:
                return RenderCondition.TERRAIN_OPAQUE;
            case TERRAIN_TRANSLUCENT:
            case TRIPWIRE:
                return RenderCondition.TERRAIN_TRANSLUCENT;
            case CLOUDS:
                return RenderCondition.CLOUDS;
            case RAIN_SNOW:
                return RenderCondition.RAIN_SNOW;
            case ENTITIES:
                return RenderCondition.ENTITIES;
            case BLOCK_ENTITIES:
                return RenderCondition.BLOCK_ENTITIES;
            case DESTROY:
                return RenderCondition.DESTROY;
            case HAND_SOLID:
                return RenderCondition.HAND_OPAQUE;
            case HAND_TRANSLUCENT:
                return RenderCondition.HAND_TRANSLUCENT;
            case WORLD_BORDER:
                return RenderCondition.WORLD_BORDER;
            case PARTICLES:
                // Particles are textured + lit, same as world border
                return RenderCondition.WORLD_BORDER;
            default:
                return GlStateManagerHelper.isTexture2DEnabled() ? RenderCondition.TEXTURED : RenderCondition.DEFAULT;
        }
    }

    private static InputAvailability conditionToInputAvailability(RenderCondition condition) {
        switch (condition) {
            case DEFAULT:
            case SKY:
                return new InputAvailability(false, false, false);
            case TEXTURED:
            case SKY_TEXTURED:
            case CLOUDS:
            case BEACON_BEAM:
            case GLINT:
            case ENTITY_EYES:
                return new InputAvailability(true, false, false);
            default:
                return new InputAvailability(true, true, false);
        }
    }

    private static ProgramId conditionToProgramId(RenderCondition condition) {
        switch (condition) {
            case DEFAULT: return ProgramId.Basic;
            case TEXTURED: return ProgramId.Textured;
            case SKY: return ProgramId.SkyBasic;
            case SKY_TEXTURED: return ProgramId.SkyTextured;
            case TERRAIN_OPAQUE: return ProgramId.Terrain;
            case TERRAIN_TRANSLUCENT: return ProgramId.Water;
            case CLOUDS: return ProgramId.Clouds;
            case DESTROY: return ProgramId.DamagedBlock;
            case BLOCK_ENTITIES: return ProgramId.Block;
            case BEACON_BEAM: return ProgramId.BeaconBeam;
            case ENTITIES: return ProgramId.Entities;
            case ENTITIES_TRANSLUCENT: return ProgramId.EntitiesTrans;
            case GLINT: return ProgramId.ArmorGlint;
            case ENTITY_EYES: return ProgramId.SpiderEyes;
            case HAND_OPAQUE: return ProgramId.Hand;
            case HAND_TRANSLUCENT: return ProgramId.HandWater;
            case RAIN_SNOW: return ProgramId.Weather;
            case WORLD_BORDER: return ProgramId.TexturedLit;
            case SHADOW: return ProgramId.Shadow;
            default: return ProgramId.Basic;
        }
    }

    private static boolean hasValidSource(ProgramSource[] sources) {
        if (sources == null) {
            return false;
        }
        for (ProgramSource source : sources) {
            if (source != null && source.isValid()) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasValidComputes(ComputeSource[][] computes) {
        if (computes == null) {
            return false;
        }
        for (ComputeSource[] stage : computes) {
            if (stage == null) {
                continue;
            }
            for (ComputeSource src : stage) {
                if (src != null && src.getSource().isPresent()) {
                    return true;
                }
            }
        }
        return false;
    }

    private static int createDepthTexture(int width, int height) {
        int textureId = GlStateManager.generateTexture();
        GlStateManager.bindTexture(textureId);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL14.GL_DEPTH_COMPONENT24,
                width, height, 0, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, (ByteBuffer) null);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GlStateManager.bindTexture(0);
        return textureId;
    }

    private static void resizeDepthTexture(int textureId, int width, int height) {
        GlStateManager.bindTexture(textureId);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL14.GL_DEPTH_COMPONENT24,
                width, height, 0, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, (ByteBuffer) null);
        GlStateManager.bindTexture(0);
    }

    // ===== Inner Classes =====

    /**
     * Holds a compiled gbuffer shader program and its associated framebuffer.
     */
    private static class GbufferPass {
        final Program program;
        final GlFramebuffer framebufferBeforeTranslucents;
        final GlFramebuffer framebufferAfterTranslucents;
        final int[] drawBuffers;
        @Nullable
        final AlphaTestOverride alphaTestOverride;
        @Nullable
        final BlendModeOverride blendModeOverride;
        final List<BufferBlendOverride> bufferBlendOverrides;

        GbufferPass(Program program, GlFramebuffer fboBefore, GlFramebuffer fboAfter,
                    int[] drawBuffers, @Nullable AlphaTestOverride alphaTestOverride,
                    @Nullable BlendModeOverride blendModeOverride,
                    List<BufferBlendOverride> bufferBlendOverrides) {
            this.program = program;
            this.framebufferBeforeTranslucents = fboBefore;
            this.framebufferAfterTranslucents = fboAfter;
            this.drawBuffers = drawBuffers;
            this.alphaTestOverride = alphaTestOverride;
            this.blendModeOverride = blendModeOverride;
            this.bufferBlendOverrides = bufferBlendOverrides;
        }

        void bind(boolean isBeforeTranslucent) {
            if (isBeforeTranslucent) {
                framebufferBeforeTranslucents.bind();
            } else {
                framebufferAfterTranslucents.bind();
            }
            program.use();
            if (alphaTestOverride != null) {
                alphaTestOverride.apply();
            }
            if (blendModeOverride != null) {
                blendModeOverride.apply();
            }
            for (BufferBlendOverride bufferBlend : bufferBlendOverrides) {
                bufferBlend.apply();
            }
        }

        void unbind() {
            Program.unbind();
            if (alphaTestOverride != null) {
                AlphaTestOverride.restore();
            }
            if (blendModeOverride != null || !bufferBlendOverrides.isEmpty()) {
                BlendModeOverride.restore();
            }
        }

        void destroy() {
            program.destroy();
        }
    }

    /**
     * Simple 1x1 white pixel texture for fallback sampling.
     */
    private static class WhitePixelTexture extends AbstractTexture {
        WhitePixelTexture() {
            int id = getGlTextureId();
            GlStateManager.bindTexture(id);
            ByteBuffer pixel = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder());
            pixel.put((byte) 0xFF).put((byte) 0xFF).put((byte) 0xFF).put((byte) 0xFF);
            pixel.flip();
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, 1, 1, 0,
                    GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixel);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GlStateManager.bindTexture(0);
        }

        @Override
        public void loadTexture(IResourceManager resourceManager) {
            // Already loaded in constructor
        }
    }
}
