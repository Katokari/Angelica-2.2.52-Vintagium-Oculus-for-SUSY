package com.gtnewhorizons.angelica.compat;

import com.google.common.collect.Table;
import com.gtnewhorizons.angelica.AngelicaMod;
import com.gtnewhorizons.angelica.mixins.early.ModelBakeryAccessor;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.registries.IRegistryDelegate;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Refreshes GregTech CEu's resource-pack-dependent {@code MaterialIconType} lookup caches and
 * {@code MetaItem} variant model tables whenever resources are reloaded (e.g. adding or removing
 * GT/SuSy resource packs in-game), and synchronizes any newly selected fallback variant paths
 * into VintageFix's {@code ModelLocationInformation} before {@code TextureCollector} starts.
 */
public final class GregTechResourceReloadCompat {

    private static boolean initialized = false;
    private static boolean available = false;

    private static Table<?, ?, ?> itemModelCache;
    private static Table<?, ?, ?> blockTextureCache;
    private static Table<?, ?, ?> blockModelCache;

    private static Method getMetaItemsMethod;
    private static Field metaItemsModelsField;
    private static Field specialItemsModelsField;
    private static Method registerModelsMethod;

    private static Method vfixStopItemBakeThreadMethod;
    private static Map<ModelResourceLocation, ResourceLocation> vfixInventoryVariantLocations;
    private static Set<ModelResourceLocation> vfixAllItemVariants;
    private static Set<ModelResourceLocation> vfixAllKnownModelLocations;
    private static Method vfixGetItemLocationMethod;
    private static Method vfixGetInventoryVariantMethod;

    private GregTechResourceReloadCompat() {
    }

    @SuppressWarnings("unchecked")
    private static void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        if (!Loader.isModLoaded("gregtech")) {
            return;
        }
        try {
            Class<?> iconTypeClass = Class.forName("gregtech.api.unification.material.info.MaterialIconType");
            Field itemCacheF = iconTypeClass.getDeclaredField("ITEM_MODEL_CACHE");
            Field blockTexCacheF = iconTypeClass.getDeclaredField("BLOCK_TEXTURE_CACHE");
            Field blockModelCacheF = iconTypeClass.getDeclaredField("BLOCK_MODEL_CACHE");
            itemCacheF.setAccessible(true);
            blockTexCacheF.setAccessible(true);
            blockModelCacheF.setAccessible(true);

            itemModelCache = (Table<?, ?, ?>) itemCacheF.get(null);
            blockTextureCache = (Table<?, ?, ?>) blockTexCacheF.get(null);
            blockModelCache = (Table<?, ?, ?>) blockModelCacheF.get(null);

            Class<?> metaItemClass = Class.forName("gregtech.api.items.metaitem.MetaItem");
            getMetaItemsMethod = metaItemClass.getMethod("getMetaItems");
            metaItemsModelsField = metaItemClass.getDeclaredField("metaItemsModels");
            specialItemsModelsField = metaItemClass.getDeclaredField("specialItemsModels");
            metaItemsModelsField.setAccessible(true);
            specialItemsModelsField.setAccessible(true);
            registerModelsMethod = metaItemClass.getMethod("registerModels");

            // Optional VintageFix DynamicResources hooks
            try {
                Class<?> itemBakeThreadClass = Class.forName("org.embeddedt.vintagefix.dynamicresources.ItemBakeThread");
                vfixStopItemBakeThreadMethod = itemBakeThreadClass.getMethod("stopAndJoin");
            } catch (ClassNotFoundException ignored) {
            }

            try {
                Class<?> mliClass = Class.forName("org.embeddedt.vintagefix.dynamicresources.model.ModelLocationInformation");
                Field invLocsF = mliClass.getDeclaredField("inventoryVariantLocations");
                Field allItemVarsF = mliClass.getDeclaredField("allItemVariants");
                Field allKnownF = mliClass.getDeclaredField("allKnownModelLocations");
                invLocsF.setAccessible(true);
                allItemVarsF.setAccessible(true);
                allKnownF.setAccessible(true);

                vfixInventoryVariantLocations = (Map<ModelResourceLocation, ResourceLocation>) invLocsF.get(null);
                vfixAllItemVariants = (Set<ModelResourceLocation>) allItemVarsF.get(null);
                vfixAllKnownModelLocations = (Set<ModelResourceLocation>) allKnownF.get(null);
                vfixGetItemLocationMethod = mliClass.getMethod("getItemLocation", String.class);
                vfixGetInventoryVariantMethod = mliClass.getMethod("getInventoryVariant", String.class);
            } catch (ClassNotFoundException ignored) {
            }

            available = true;
        } catch (Throwable t) {
            AngelicaMod.LOGGER.warn("[Angelica] Failed to initialize GregTech resource reload compatibility", t);
        }
    }

    public static void onBeforeModelManagerReload() {
        if (!Loader.isModLoaded("gregtech")) {
            return;
        }
        init();
        if (!available) {
            return;
        }
        try {
            List<?> metaItems = (List<?>) getMetaItemsMethod.invoke(null);
            if (metaItems == null || metaItems.isEmpty()) {
                return;
            }

            // Skip the very first startup reload before ModelRegistryEvent has populated MetaItem models
            boolean hasInitialModels = false;
            for (Object obj : metaItems) {
                Map<?, ?> models = (Map<?, ?>) metaItemsModelsField.get(obj);
                Map<?, ?> specialModels = (Map<?, ?>) specialItemsModelsField.get(obj);
                if ((models != null && !models.isEmpty()) || (specialModels != null && !specialModels.isEmpty())) {
                    hasInitialModels = true;
                    break;
                }
            }
            if (!hasInitialModels) {
                return;
            }

            if (vfixStopItemBakeThreadMethod != null) {
                try {
                    vfixStopItemBakeThreadMethod.invoke(null);
                } catch (Throwable ignored) {
                }
            }

            itemModelCache.clear();
            blockTextureCache.clear();
            blockModelCache.clear();

            Map<IRegistryDelegate<Item>, Set<String>> customVariantNames =
                    ModelBakeryAccessor.angelica$getCustomVariantNames();

            int syncedVariants = 0;
            for (Object obj : metaItems) {
                if (!(obj instanceof Item)) {
                    continue;
                }
                Item item = (Item) obj;
                if (customVariantNames != null && item.delegate != null) {
                    Set<String> existing = customVariantNames.get(item.delegate);
                    if (existing != null) {
                        existing.clear();
                    }
                }

                Map<?, ?> models = (Map<?, ?>) metaItemsModelsField.get(obj);
                if (models != null) {
                    models.clear();
                }
                Map<?, ?> specialModels = (Map<?, ?>) specialItemsModelsField.get(obj);
                if (specialModels != null) {
                    specialModels.clear();
                }

                registerModelsMethod.invoke(obj);

                if (vfixInventoryVariantLocations != null && customVariantNames != null && item.delegate != null) {
                    Set<String> updated = customVariantNames.get(item.delegate);
                    if (updated != null) {
                        for (String variantName : updated) {
                            ResourceLocation itemLoc =
                                    (ResourceLocation) vfixGetItemLocationMethod.invoke(null, variantName);
                            ModelResourceLocation invVariant =
                                    (ModelResourceLocation) vfixGetInventoryVariantMethod.invoke(null, variantName);
                            vfixAllItemVariants.add(invVariant);
                            vfixAllKnownModelLocations.add(invVariant);
                            vfixInventoryVariantLocations.put(invVariant, itemLoc);
                            syncedVariants++;
                        }
                    }
                }
            }

            AngelicaMod.LOGGER.info(
                    "[Angelica] Refreshed GregTech material model caches across {} MetaItems ({} dynamic variants) on resource reload",
                    metaItems.size(), syncedVariants);
        } catch (Throwable t) {
            AngelicaMod.LOGGER.error("[Angelica] Error refreshing GregTech material model caches on resource reload", t);
        }
    }
}
