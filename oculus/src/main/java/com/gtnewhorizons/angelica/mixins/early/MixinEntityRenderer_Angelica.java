package com.gtnewhorizons.angelica.mixins.early;

import com.gtnewhorizons.angelica.blur.MenuBlur;
import com.gtnewhorizons.angelica.dynamiclights.DynamicLights;
import com.gtnewhorizons.angelica.hudcaching.HUDCaching;
import com.gtnewhorizons.angelica.zoom.IEntityRendererZoomExt;
import com.gtnewhorizons.angelica.zoom.Zoom;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.GuiIngame;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.culling.ICamera;
import net.minecraft.entity.Entity;
import net.minecraft.util.MouseFilter;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
public abstract class MixinEntityRenderer_Angelica implements IEntityRendererZoomExt {

    @Shadow @Final private Minecraft mc;
    @Shadow private MouseFilter mouseFilterXAxis;
    @Shadow private MouseFilter mouseFilterYAxis;

    @Override
    public void angelica$resetMouseFilters() {
        if (this.mouseFilterXAxis != null) {
            this.mouseFilterXAxis.reset();
        }
        if (this.mouseFilterYAxis != null) {
            this.mouseFilterYAxis.reset();
        }
    }

    @WrapOperation(
        method = "updateCameraAndRender",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/entity/EntityPlayerSP;turn(FF)V")
    )
    private void angelica$scaleMouseTurnWhenZoomed(EntityPlayerSP player, float yaw, float pitch, Operation<Void> original) {
        float zoom = Zoom.getCurrentZoom();
        if (Zoom.isZoomedIn() && zoom > 1.001F) {
            yaw /= zoom;
            pitch /= zoom;
        }
        original.call(player, yaw, pitch);
    }

    @WrapOperation(
        method = "renderWorldPass",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/RenderGlobal;setupTerrain(Lnet/minecraft/entity/Entity;DLnet/minecraft/client/renderer/culling/ICamera;IZ)V"
        )
    )
    private void angelica$updateDynamicLightsBeforeTerrain(
        RenderGlobal renderGlobal,
        Entity viewEntity,
        double partialTicks,
        ICamera camera,
        int frameCount,
        boolean playerSpectator,
        Operation<Void> original
    ) {
        DynamicLights.get().updateAll(camera);
        original.call(renderGlobal, viewEntity, partialTicks, camera, frameCount, playerSpectator);
    }

    @WrapOperation(
        method = "updateCameraAndRender",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiIngame;renderGameOverlay(F)V")
    )
    private void angelica$wrapHudCaching(GuiIngame ingameGui, float partialTicks, Operation<Void> original) {
        if (!HUDCaching.renderCachedHud(ingameGui, partialTicks)) {
            original.call(ingameGui, partialTicks);
        }
    }

    @Inject(
        method = "updateCameraAndRender",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraftforge/client/ForgeHooksClient;drawScreen(Lnet/minecraft/client/gui/GuiScreen;IIF)V"
        )
    )
    private void angelica$renderMenuBlurBeforeScreen(float partialTicks, long nanoTime, CallbackInfo ci) {
        MenuBlur.renderBlur();
    }

    @Inject(method = "updateCameraAndRender", at = @At("RETURN"))
    private void angelica$resetMenuBlurWhenNoScreen(float partialTicks, long nanoTime, CallbackInfo ci) {
        if (this.mc.currentScreen == null && MenuBlur.isBlurring()) {
            MenuBlur.renderBlur();
        }
    }
}
