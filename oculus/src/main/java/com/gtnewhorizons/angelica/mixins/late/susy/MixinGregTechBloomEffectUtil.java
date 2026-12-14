package com.gtnewhorizons.angelica.mixins.late.susy;

import gregtech.client.utils.BloomEffectUtil;
import net.irisshaders.iris.api.v0.IrisApi;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.entity.Entity;
import net.minecraft.util.BlockRenderLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Ensures GregTech CEu's custom FBO bloom pass yields cleanly to active Iris/Angelica shaderpacks
 * (even if SussyPatches' realtimeshadercheck is disabled), while allowing GregTech's native
 * Vintagium Bloom render pass to run normally whenever shaders are toggled off.
 */
@Mixin(value = BloomEffectUtil.class, remap = false)
public abstract class MixinGregTechBloomEffectUtil {

    @Inject(method = "getEffectiveBloomLayer(Lnet/minecraft/util/BlockRenderLayer;)Lnet/minecraft/util/BlockRenderLayer;",
            at = @At("HEAD"), cancellable = true, remap = false)
    private static void angelica$useFallbackLayerWhenShadersActive(BlockRenderLayer fallback,
                                                                   CallbackInfoReturnable<BlockRenderLayer> cir) {
        if (IrisApi.getInstance().isShaderPackInUse()) {
            cir.setReturnValue(fallback);
        }
    }

    @Inject(method = "getEffectiveBloomLayer(ZLnet/minecraft/util/BlockRenderLayer;)Lnet/minecraft/util/BlockRenderLayer;",
            at = @At("HEAD"), cancellable = true, remap = false)
    private static void angelica$useFallbackLayerFlaggedWhenShadersActive(boolean isBloomEnabled,
                                                                          BlockRenderLayer fallback,
                                                                          CallbackInfoReturnable<BlockRenderLayer> cir) {
        if (IrisApi.getInstance().isShaderPackInUse()) {
            cir.setReturnValue(fallback);
        }
    }

    @Inject(method = "renderBloomBlockLayer", at = @At("HEAD"), cancellable = true, remap = false)
    private static void angelica$skipBloomFboWhenShadersActive(RenderGlobal renderGlobal,
                                                               BlockRenderLayer layer,
                                                               double partialTicks,
                                                               int pass,
                                                               Entity entity,
                                                               CallbackInfoReturnable<Integer> cir) {
        if (IrisApi.getInstance().isShaderPackInUse()) {
            cir.setReturnValue(renderGlobal.renderBlockLayer(layer, partialTicks, pass, entity));
        }
    }
}
