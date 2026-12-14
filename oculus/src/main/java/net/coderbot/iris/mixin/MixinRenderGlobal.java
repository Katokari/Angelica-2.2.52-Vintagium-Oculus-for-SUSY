package net.coderbot.iris.mixin;

import net.coderbot.iris.Iris;
import net.coderbot.iris.pipeline.DeferredWorldRenderingPipeline;
import net.coderbot.iris.pipeline.ShadowRenderer;
import net.coderbot.iris.pipeline.WorldRenderingPhase;
import net.coderbot.iris.pipeline.WorldRenderingPipeline;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.culling.ICamera;
import net.minecraft.entity.Entity;
import net.minecraft.util.BlockRenderLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Hooks into RenderGlobal to set rendering phases (including sky sub-phases and horizon fill)
 * for the Iris deferred pipeline.
 */
@Mixin(RenderGlobal.class)
public class MixinRenderGlobal {

    @Shadow
    private WorldClient world;

    @Inject(method = "renderBlockLayer", at = @At("HEAD"))
    private void iris$onRenderBlockLayerStart(BlockRenderLayer layer, double partialTicks, int pass,
                                               Entity entity, CallbackInfoReturnable<Integer> cir) {
        if (ShadowRenderer.ACTIVE) return;

        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();
        if (pipeline == null) return;

        if (layer == BlockRenderLayer.TRANSLUCENT) {
            pipeline.beginTranslucents();
        }

        WorldRenderingPhase phase = WorldRenderingPhase.fromBlockRenderLayer(layer);
        pipeline.setPhase(phase);
        pipeline.syncProgram();
    }

    @Inject(method = "renderBlockLayer", at = @At("RETURN"))
    private void iris$onRenderBlockLayerEnd(BlockRenderLayer layer, double partialTicks, int pass,
                                             Entity entity, CallbackInfoReturnable<Integer> cir) {
        if (ShadowRenderer.ACTIVE) return;

        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();
        if (pipeline == null) return;

        pipeline.setPhase(WorldRenderingPhase.NONE);
        pipeline.syncProgram();
    }

    @Inject(method = "renderEntities", at = @At("HEAD"))
    private void iris$onRenderEntitiesStart(Entity renderViewEntity, ICamera camera,
                                             float partialTicks, CallbackInfo ci) {
        if (ShadowRenderer.ACTIVE) return;

        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();
        if (pipeline == null) return;

        pipeline.setPhase(WorldRenderingPhase.ENTITIES);
        pipeline.syncProgram();
    }

    @Inject(method = "renderEntities",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/tileentity/TileEntityRendererDispatcher;preDrawBatch()V"))
    private void iris$onBlockEntitiesStart(Entity renderViewEntity, ICamera camera,
                                            float partialTicks, CallbackInfo ci) {
        if (ShadowRenderer.ACTIVE) return;

        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();
        if (pipeline == null) return;

        pipeline.setPhase(WorldRenderingPhase.BLOCK_ENTITIES);
        pipeline.syncProgram();
    }

    @Inject(method = "renderEntities", at = @At("RETURN"))
    private void iris$onRenderEntitiesEnd(Entity renderViewEntity, ICamera camera,
                                           float partialTicks, CallbackInfo ci) {
        if (ShadowRenderer.ACTIVE) return;

        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();
        if (pipeline == null) return;

        pipeline.setPhase(WorldRenderingPhase.NONE);
        pipeline.syncProgram();
    }

    @Inject(method = "renderSkyEnd", at = @At("HEAD"))
    private void iris$onRenderSkyEndDimension(CallbackInfo ci) {
        if (ShadowRenderer.ACTIVE) return;

        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();
        if (pipeline == null) return;

        pipeline.setPhase(WorldRenderingPhase.CUSTOM_SKY);
        pipeline.syncProgram();
    }

    @Inject(method = "renderSky(FI)V", at = @At("HEAD"))
    private void iris$onRenderSkyStart(float partialTicks, int pass, CallbackInfo ci) {
        if (ShadowRenderer.ACTIVE) return;

        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();
        if (pipeline == null) return;

        boolean hasCustomSkyRenderer = this.world != null
                && this.world.provider != null
                && this.world.provider.getSkyRenderer() != null;
        pipeline.setPhase(hasCustomSkyRenderer ? WorldRenderingPhase.CUSTOM_SKY : WorldRenderingPhase.SKY);
        pipeline.syncProgram();
    }

    /**
     * Right after vanilla renders the y = +16 upper sky dome (and right before the first
     * GlStateManager.disableFog() in renderSky), render the 360-degree horizon prism & bottom plane.
     */
    @Inject(method = "renderSky(FI)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/GlStateManager;disableFog()V",
                    ordinal = 0))
    private void iris$renderHorizonAfterSkyDome(float partialTicks, int pass, CallbackInfo ci) {
        if (ShadowRenderer.ACTIVE) return;

        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();
        if (pipeline == null) return;

        pipeline.renderHorizon();
    }

    @Inject(method = "renderSky(FI)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/WorldProvider;calcSunriseSunsetColors(FF)[F"))
    private void iris$beforeSunsetFan(float partialTicks, int pass, CallbackInfo ci) {
        if (ShadowRenderer.ACTIVE) return;

        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();
        if (pipeline == null) return;

        pipeline.setPhase(WorldRenderingPhase.SUNSET);
        pipeline.syncProgram();
    }

    @Inject(method = "renderSky(FI)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/texture/TextureManager;bindTexture(Lnet/minecraft/util/ResourceLocation;)V",
                    ordinal = 0,
                    shift = At.Shift.AFTER))
    private void iris$afterBindSunTexture(float partialTicks, int pass, CallbackInfo ci) {
        if (ShadowRenderer.ACTIVE) return;

        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();
        if (pipeline == null) return;

        pipeline.setPhase(WorldRenderingPhase.SUN);
        pipeline.syncProgram();
    }

    @Redirect(method = "renderSky(FI)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/Tessellator;draw()V",
                    ordinal = 1))
    private void iris$drawOrSkipSun(Tessellator tessellator) {
        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();
        if (!ShadowRenderer.ACTIVE && pipeline != null && !pipeline.shouldRenderSun()) {
            tessellator.getBuffer().finishDrawing();
            tessellator.getBuffer().reset();
            return;
        }
        tessellator.draw();
    }

    @Inject(method = "renderSky(FI)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/texture/TextureManager;bindTexture(Lnet/minecraft/util/ResourceLocation;)V",
                    ordinal = 1,
                    shift = At.Shift.AFTER))
    private void iris$afterBindMoonTexture(float partialTicks, int pass, CallbackInfo ci) {
        if (ShadowRenderer.ACTIVE) return;

        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();
        if (pipeline == null) return;

        pipeline.setPhase(WorldRenderingPhase.MOON);
        pipeline.syncProgram();
    }

    @Redirect(method = "renderSky(FI)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/Tessellator;draw()V",
                    ordinal = 2))
    private void iris$drawOrSkipMoon(Tessellator tessellator) {
        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();
        if (!ShadowRenderer.ACTIVE && pipeline != null && !pipeline.shouldRenderMoon()) {
            tessellator.getBuffer().finishDrawing();
            tessellator.getBuffer().reset();
            return;
        }
        tessellator.draw();
    }

    @Redirect(method = "renderSky(FI)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/multiplayer/WorldClient;getStarBrightness(F)F"))
    private float iris$beforeStars(WorldClient worldClient, float partialTicks) {
        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();
        if (!ShadowRenderer.ACTIVE && pipeline != null) {
            pipeline.setPhase(WorldRenderingPhase.STARS);
            pipeline.syncProgram();
            if (!pipeline.shouldRenderStars()) {
                return 0.0F;
            }
        }
        return worldClient.getStarBrightness(partialTicks);
    }

    @Inject(method = "renderSky(FI)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/multiplayer/WorldClient;getHorizon()D"),
            cancellable = true)
    private void iris$beforeVoidSky(float partialTicks, int pass, CallbackInfo ci) {
        if (ShadowRenderer.ACTIVE) return;

        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();
        if (pipeline == null) return;

        if (pipeline instanceof DeferredWorldRenderingPipeline) {
            // HorizonRenderer already rendered the seamless 360-degree horizon prism and bottom plane
            // before SUNSET, SUN, and MOON; skip vanilla's post-sun/moon void plane & black box so
            // they do not overwrite the lower disk/halo of the setting sun and rising moon.
            GlStateManager.enableTexture2D();
            GlStateManager.depthMask(true);
            pipeline.setPhase(WorldRenderingPhase.NONE);
            pipeline.syncProgram();
            ci.cancel();
            return;
        }

        pipeline.setPhase(WorldRenderingPhase.VOID);
        pipeline.syncProgram();
    }

    @Inject(method = "renderSky(FI)V", at = @At("RETURN"))
    private void iris$onRenderSkyEnd(float partialTicks, int pass, CallbackInfo ci) {
        if (ShadowRenderer.ACTIVE) return;

        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();
        if (pipeline == null) return;

        pipeline.setPhase(WorldRenderingPhase.NONE);
        pipeline.syncProgram();
    }

    @Inject(method = "renderClouds", at = @At("HEAD"))
    private void iris$onRenderCloudsStart(float partialTicks, int pass, double x, double y, double z,
                                           CallbackInfo ci) {
        if (ShadowRenderer.ACTIVE) return;

        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();
        if (pipeline == null) return;

        pipeline.setPhase(WorldRenderingPhase.CLOUDS);
        pipeline.syncProgram();
    }

    @Inject(method = "renderClouds", at = @At("RETURN"))
    private void iris$onRenderCloudsEnd(float partialTicks, int pass, double x, double y, double z,
                                         CallbackInfo ci) {
        if (ShadowRenderer.ACTIVE) return;

        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();
        if (pipeline == null) return;

        pipeline.setPhase(WorldRenderingPhase.NONE);
        pipeline.syncProgram();
    }
}
