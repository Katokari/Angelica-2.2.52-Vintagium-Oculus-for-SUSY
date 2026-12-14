package com.gtnewhorizons.angelica.mixins.early;

import com.gtnewhorizons.angelica.compat.GregTechResourceReloadCompat;
import net.minecraft.client.renderer.block.model.ModelManager;
import net.minecraft.client.resources.IResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Priority 1100 ensures our {@code @At("HEAD")} hook is applied after VintageFix's
 * {@code @Overwrite} (priority 1000) on {@code ModelManager#onResourceManagerReload},
 * executing right before {@code TextureCollector.startDiscovery()} and {@code ModelLocationInformation.init(...)}.
 */
@Mixin(value = ModelManager.class, priority = 1100)
public abstract class MixinModelManager_Angelica {

    @Inject(method = "onResourceManagerReload", at = @At("HEAD"))
    private void angelica$refreshGregTechModelsBeforeReload(IResourceManager resourceManager, CallbackInfo ci) {
        GregTechResourceReloadCompat.onBeforeModelManagerReload();
    }

    @Inject(method = "onResourceManagerReload", at = @At("RETURN"))
    private void angelica$clearTextureInfoCacheAfterReload(IResourceManager resourceManager, CallbackInfo ci) {
        net.coderbot.iris.texture.TextureInfoCache.INSTANCE.clear();
    }
}
