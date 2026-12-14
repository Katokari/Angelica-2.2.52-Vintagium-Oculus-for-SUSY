package com.gtnewhorizons.angelica.mixins.early;

import com.gtnewhorizons.angelica.blur.MenuBlur;
import com.gtnewhorizons.angelica.config.AngelicaConfig;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.GuiScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GuiScreen.class)
public abstract class MixinGuiScreen_Blur {

    @WrapOperation(
        method = "drawWorldBackground",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiScreen;drawGradientRect(IIIIII)V")
    )
    private void angelica$tintMenuBlurGradient(
        GuiScreen instance,
        int left,
        int top,
        int right,
        int bottom,
        int startColor,
        int endColor,
        Operation<Void> original
    ) {
        if (MenuBlur.isBlurring()) {
            startColor = MenuBlur.getBackgroundColor(startColor, AngelicaConfig.menuBlurGradientTopColor);
            endColor = MenuBlur.getBackgroundColor(endColor, AngelicaConfig.menuBlurGradientBottomColor);
        }
        original.call(instance, left, top, right, bottom, startColor, endColor);
    }
}
