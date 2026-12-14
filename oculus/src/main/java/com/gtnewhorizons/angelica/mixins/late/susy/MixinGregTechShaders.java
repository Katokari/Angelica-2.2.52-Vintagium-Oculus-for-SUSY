package com.gtnewhorizons.angelica.mixins.late.susy;

import gregtech.client.shader.Shaders;
import net.irisshaders.iris.api.v0.IrisApi;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Reports active Iris/Oculus/Angelica shaderpacks to GregTech CEu so GregTech disables its
 * post-process FBO bloom pass while an external shaderpack is rendering, while keeping
 * GregTech's native Vintagium Bloom render pass active whenever shaders are toggled off.
 */
@Mixin(value = Shaders.class, remap = false)
public abstract class MixinGregTechShaders {

    @Inject(method = "isOptiFineShaderPackLoaded", at = @At("HEAD"), cancellable = true)
    private static void angelica$reportActiveShaderpack(CallbackInfoReturnable<Boolean> cir) {
        if (IrisApi.getInstance().isShaderPackInUse()) {
            cir.setReturnValue(Boolean.TRUE);
        }
    }
}
