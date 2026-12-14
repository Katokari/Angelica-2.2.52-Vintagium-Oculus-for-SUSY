package com.gtnewhorizons.angelica.mixins.early;

import com.gtnewhorizons.angelica.dynamiclights.DynamicLights;
import com.gtnewhorizons.angelica.fpsreducer.FpsReducer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class MixinMinecraft_Angelica {

    @Inject(method = "getLimitFramerate", at = @At("RETURN"), cancellable = true)
    private void angelica$applyFpsReducer(CallbackInfoReturnable<Integer> cir) {
        int current = cir.getReturnValueI();
        int reduced = FpsReducer.modifyFpsLimit(current);
        if (reduced != current) {
            cir.setReturnValue(reduced);
        }
    }

    @Inject(method = "loadWorld(Lnet/minecraft/client/multiplayer/WorldClient;Ljava/lang/String;)V", at = @At("HEAD"))
    private void angelica$clearDynamicLightsOnWorldChange(WorldClient worldClientIn, String loadingMessage, CallbackInfo ci) {
        DynamicLights.get().clearLightSources();
    }
}
