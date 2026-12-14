package net.coderbot.iris.mixin;

import net.coderbot.iris.Iris;
import net.coderbot.iris.pipeline.ShadowRenderer;
import net.coderbot.iris.pipeline.WorldRenderingPhase;
import net.coderbot.iris.pipeline.WorldRenderingPipeline;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.WorldVertexBufferUploader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Ensures every immediate-mode Tessellator/BufferBuilder draw during world rendering
 * polls GL state (bound texture, fog, blend) and switches between textured/untextured
 * gbuffer programs (e.g. SKY vs SKY_TEXTURED in modded IRenderHandler sky renderers).
 */
@Mixin(WorldVertexBufferUploader.class)
public class MixinWorldVertexBufferUploader {

    @Inject(method = "draw", at = @At("HEAD"))
    private void iris$beforeBufferDraw(BufferBuilder bufferBuilderIn, CallbackInfo ci) {
        if (ShadowRenderer.ACTIVE) {
            return;
        }
        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();
        if (pipeline != null && pipeline.getPhase() != WorldRenderingPhase.NONE) {
            pipeline.syncProgram();
        }
    }
}
