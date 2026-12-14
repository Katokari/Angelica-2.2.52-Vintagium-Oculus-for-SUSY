package net.coderbot.iris.pipeline;

import net.coderbot.iris.gbuffer_overrides.matching.InputAvailability;
import net.coderbot.iris.gbuffer_overrides.matching.SpecialCondition;
import net.coderbot.iris.gbuffer_overrides.state.RenderTargetStateListener;
import net.coderbot.iris.mixin.LevelRendererAccessor;
import net.coderbot.iris.shaderpack.CloudSetting;
import net.coderbot.iris.compat.Camera;
import net.coderbot.iris.uniforms.FrameUpdateNotifier;

import java.util.List;
import java.util.OptionalInt;

public interface WorldRenderingPipeline {
    default void startFrame() {
    }

    void beginLevelRendering();

    void renderShadows(LevelRendererAccessor levelRenderer, Camera camera);

    void addDebugText(List<String> messages);

    OptionalInt getForcedShadowRenderDistanceChunksForDisplay();

    WorldRenderingPhase getPhase();

    void setPhase(WorldRenderingPhase phase);

    void beginSodiumTerrainRendering();

    void endSodiumTerrainRendering();

    void setOverridePhase(WorldRenderingPhase phase);

    void setInputs(InputAvailability availability);

    void setSpecialCondition(SpecialCondition special);

    void syncProgram();

    default void renderHorizon() {
    }

    RenderTargetStateListener getRenderTargetStateListener();

    int getCurrentNormalTexture();

    int getCurrentSpecularTexture();

    void onBindTexture(int id);

    void beginHand();

    void beginTranslucents();

    void finalizeLevelRendering();

    void destroy();

    SodiumTerrainPipeline getSodiumTerrainPipeline();

    FrameUpdateNotifier getFrameUpdateNotifier();

    boolean shouldDisableVanillaEntityShadows();

    boolean shouldDisableDirectionalShading();

    CloudSetting getCloudSetting();

    boolean shouldRenderUnderwaterOverlay();

    boolean shouldRenderVignette();

    boolean shouldRenderSun();

    boolean shouldRenderMoon();

    default boolean shouldRenderStars() {
        return true;
    }

    boolean shouldWriteRainAndSnowToDepthBuffer();

    boolean shouldRenderParticlesBeforeDeferred();

    boolean allowConcurrentCompute();

    float getSunPathRotation();
}
