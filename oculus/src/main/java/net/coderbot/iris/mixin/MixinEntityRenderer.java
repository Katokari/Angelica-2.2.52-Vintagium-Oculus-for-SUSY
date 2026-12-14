package net.coderbot.iris.mixin;

import net.coderbot.iris.Iris;
import net.coderbot.iris.compat.Camera;
import net.coderbot.iris.pipeline.WorldRenderingPipeline;
import net.coderbot.iris.uniforms.CapturedRenderingState;
import net.coderbot.iris.vendored.joml.Matrix4f;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EntityRenderer;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.FloatBuffer;

/**
 * Hooks into EntityRenderer to drive the Iris rendering pipeline lifecycle.
 * <p>
 * The rendering flow in MC 1.12.2's renderWorldPass:
 * 1. Camera setup → we capture matrices here
 * 2. Sky rendering
 * 3. Terrain (SOLID, CUTOUT_MIPPED, CUTOUT)
 * 4. Entities
 * 5. Particles, weather
 * 6. Translucent terrain
 * 7. Hand
 */
@Mixin(EntityRenderer.class)
public class MixinEntityRenderer {
    private static final FloatBuffer iris$MATRIX_BUFFER = BufferUtils.createFloatBuffer(16);

    @Shadow
    private float fogColorRed;
    @Shadow
    private float fogColorGreen;
    @Shadow
    private float fogColorBlue;

    @Inject(method = "updateFogColor", at = @At("RETURN"))
    private void iris$captureFogColor(float partialTicks, CallbackInfo ci) {
        CapturedRenderingState.INSTANCE.setFogColor(this.fogColorRed, this.fogColorGreen, this.fogColorBlue);
    }

    /**
     * At the start of renderWorldPass: ensure pipeline is ready and record tick delta.
     * Actual shadow pass + G-buffer clear + beginLevelRendering happen right after
     * updateFogColor, main FBO clear, and setupCameraTransform complete.
     */
    @Inject(method = "renderWorldPass", at = @At("HEAD"))
    private void iris$beginLevelRendering(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
        Iris.ensurePipelineReady();
        net.coderbot.iris.shaderpack.materialmap.NamespacedId currentDimension = Iris.getCurrentDimension();
        if (Iris.getPipelineManager().getPipelineNullable() == null
                || !java.util.Objects.equals(currentDimension, Iris.lastDimension)) {
            Iris.lastDimension = currentDimension;
            Iris.getPipelineManager().preparePipeline(currentDimension);
        }
        CapturedRenderingState.INSTANCE.setTickDelta(partialTicks);
    }

    /**
     * Right after setupCameraTransform:
     * 1. Capture camera modelview & projection matrices for this frame.
     * 2. Render shadow maps (which end on FBO 0 and restore GL matrices).
     * 3. Update ActiveRenderInfo with the camera matrices.
     * 4. Run pipeline.beginLevelRendering() to advance frame uniforms, clear colortex0..15,
     *    run prepare passes, and bind the baseline G-buffer FBO ready for renderSky.
     */
    @Inject(method = "renderWorldPass",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/EntityRenderer;setupCameraTransform(FI)V",
                    shift = At.Shift.AFTER))
    private void iris$captureMatrices(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
        iris$updateMatrices();

        Minecraft mc = Minecraft.getMinecraft();
        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();
        if (pipeline != null) {
            pipeline.startFrame();
            Camera camera = new Camera(partialTicks);
            pipeline.renderShadows((LevelRendererAccessor) mc.renderGlobal, camera);
        }

        net.minecraft.client.renderer.ActiveRenderInfo.updateRenderInfo(
                mc.getRenderViewEntity(),
                mc.gameSettings.thirdPersonView == 2);

        if (pipeline != null) {
            pipeline.beginLevelRendering();
        }
    }

    /**
     * Read the current GL matrices and store them for shader uniforms.
     * Called from multiple injection points.
     */
    private static void iris$updateMatrices() {
        // Read GL modelview matrix
        iris$MATRIX_BUFFER.clear();
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, iris$MATRIX_BUFFER);
        iris$MATRIX_BUFFER.rewind();
        Matrix4f modelView = new Matrix4f();
        modelView.set(iris$MATRIX_BUFFER);
        CapturedRenderingState.INSTANCE.setGbufferModelView(modelView);

        // Read GL projection matrix
        iris$MATRIX_BUFFER.clear();
        GL11.glGetFloat(GL11.GL_PROJECTION_MATRIX, iris$MATRIX_BUFFER);
        iris$MATRIX_BUFFER.rewind();
        Matrix4f projection = new Matrix4f();
        projection.set(iris$MATRIX_BUFFER);
        CapturedRenderingState.INSTANCE.setGbufferProjection(projection);
    }

    /**
     * Before lit particles: set PARTICLES phase (tracking only, no shader override).
     * Particles use vanilla rendering - binding a gbuffer shader breaks their
     * texture/blend state and they render as white cubes.
     */
    /**
     * Before block damage overlay: set DESTROY phase.
     */
    @Inject(method = "renderWorldPass",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/RenderGlobal;drawBlockDamageTexture(Lnet/minecraft/client/renderer/Tessellator;Lnet/minecraft/client/renderer/BufferBuilder;Lnet/minecraft/entity/Entity;F)V"))
    private void iris$beginDestroy(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();
        if (pipeline != null) {
            pipeline.setPhase(net.coderbot.iris.pipeline.WorldRenderingPhase.DESTROY);
            pipeline.syncProgram();
        }
    }

    @Inject(method = "renderWorldPass",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/particle/ParticleManager;renderLitParticles(Lnet/minecraft/entity/Entity;F)V"))
    private void iris$beginParticles(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();
        if (pipeline != null) {
            pipeline.setPhase(net.coderbot.iris.pipeline.WorldRenderingPhase.PARTICLES);
            pipeline.syncProgram();
        }
    }

    @Inject(method = "renderWorldPass",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/EntityRenderer;renderRainSnow(F)V"))
    private void iris$beginWeather(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();
        if (pipeline != null) {
            pipeline.setPhase(net.coderbot.iris.pipeline.WorldRenderingPhase.RAIN_SNOW);
        }
    }

    /**
     * Before world border: set WORLD_BORDER phase.
     */
    @Inject(method = "renderWorldPass",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/RenderGlobal;renderWorldBorder(Lnet/minecraft/entity/Entity;F)V"))
    private void iris$beginWorldBorder(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();
        if (pipeline != null) {
            pipeline.setPhase(net.coderbot.iris.pipeline.WorldRenderingPhase.WORLD_BORDER);
        }
    }

    /**
     * Before hand rendering: notify the pipeline to copy depth and set hand phase.
     */
    @Inject(method = "renderWorldPass",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/EntityRenderer;renderHand(FI)V"))
    private void iris$beginHand(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();
        if (pipeline != null) {
            // Reset weather phase before hand
            pipeline.setPhase(net.coderbot.iris.pipeline.WorldRenderingPhase.NONE);
            pipeline.syncProgram();
            pipeline.beginHand();
        }
    }

    /**
     * At the end of renderWorldPass: finalize pipeline (run composite/final passes).
     */
    @Inject(method = "renderWorldPass", at = @At("RETURN"))
    private void iris$finalizeLevelRendering(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();
        if (pipeline != null) {
            pipeline.finalizeLevelRendering();
        }
    }
}
