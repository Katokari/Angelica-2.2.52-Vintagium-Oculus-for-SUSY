package com.gtnewhorizons.angelica.mixins.late.susy;

import net.minecraft.client.resources.IResourceManager;
import net.minecraft.util.ResourceLocation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import team.chisel.ctm.api.model.IModelCTM;
import team.chisel.ctm.client.model.parsing.ModelLoaderCTM;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * Fixes two Java 25 + VintageFix DynamicResources issues in {@link ModelLoaderCTM}:
 * <ol>
 *   <li>Re-entrant {@code HashMap#computeIfAbsent} {@link java.util.ConcurrentModificationException}
 *       on Java 9+ whenever a CTM model (such as {@code ShaderTech.zip}'s {@code models/item/beacon.json})
 *       recursively loads a CTM parent model ({@code models/block/beacon.json}).</li>
 *   <li>Concurrent access to {@code loadedModels} and {@code parsedLocations} across VintageFix's
 *       {@code ItemBakeThread}, Vintagium chunk builder threads, and the client thread, plus clearing
 *       stale {@code parsedLocations} on resource reloads.</li>
 * </ol>
 */
@Mixin(value = ModelLoaderCTM.class, remap = false)
public abstract class MixinModelLoaderCTM {

    @Shadow(remap = false)
    private Map<ResourceLocation, IModelCTM> loadedModels;

    @Shadow(remap = false)
    @Final
    @Mutable
    public static Set<ResourceLocation> parsedLocations;

    @Inject(method = "<init>", at = @At("RETURN"), remap = false)
    private void angelica$makeLoadedModelsThreadSafe(CallbackInfo ci) {
        if (this.loadedModels instanceof HashMap) {
            this.loadedModels = new ConcurrentHashMap<>(this.loadedModels);
        }
    }

    @Inject(method = "<clinit>", at = @At("RETURN"), remap = false)
    private static void angelica$makeParsedLocationsThreadSafe(CallbackInfo ci) {
        if (parsedLocations instanceof HashSet) {
            Set<ResourceLocation> concurrent = ConcurrentHashMap.newKeySet();
            concurrent.addAll(parsedLocations);
            parsedLocations = concurrent;
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    @Redirect(
        method = "loadModel(Lnet/minecraft/util/ResourceLocation;)Lnet/minecraftforge/client/model/IModel;",
        at = @At(
            value = "INVOKE",
            target = "Ljava/util/Map;computeIfAbsent(Ljava/lang/Object;Ljava/util/function/Function;)Ljava/lang/Object;"
        ),
        remap = false
    )
    private Object angelica$safeReentrantComputeIfAbsent(Map map, Object key, Function mappingFunction) {
        synchronized (this) {
            Object existing = map.get(key);
            if (existing == null) {
                existing = mappingFunction.apply(key);
                if (existing != null) {
                    map.put(key, existing);
                }
            }
            return existing;
        }
    }

    @Inject(method = "func_110549_a", at = @At("RETURN"), remap = false)
    private void angelica$clearParsedLocationsOnReload(IResourceManager manager, CallbackInfo ci) {
        synchronized (this) {
            if (parsedLocations != null) {
                parsedLocations.clear();
            }
        }
    }
}
