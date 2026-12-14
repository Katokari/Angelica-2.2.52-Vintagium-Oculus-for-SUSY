package com.gtnewhorizons.angelica.mixins.late.susy;

import dev.tianmi.sussypatches.api.util.OptiFineHelper;
import net.irisshaders.iris.api.v0.IrisApi;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Reports real-time Iris/Oculus/Angelica shaderpack status to SussyPatches's realtime shader check.
 */
@Mixin(value = OptiFineHelper.class, remap = false)
public abstract class MixinSussyOptiFineHelper {

    @Inject(method = "isShaderActive", at = @At("HEAD"), cancellable = true)
    private static void angelica$reportIrisShaderActive(CallbackInfoReturnable<Boolean> cir) {
        if (IrisApi.getInstance().isShaderPackInUse()) {
            cir.setReturnValue(Boolean.TRUE);
        }
    }
}
