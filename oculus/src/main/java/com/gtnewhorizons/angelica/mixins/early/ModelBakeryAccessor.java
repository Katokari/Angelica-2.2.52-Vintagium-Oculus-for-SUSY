package com.gtnewhorizons.angelica.mixins.early;

import net.minecraft.client.renderer.block.model.ModelBakery;
import net.minecraft.item.Item;
import net.minecraftforge.registries.IRegistryDelegate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;
import java.util.Set;

@Mixin(ModelBakery.class)
public interface ModelBakeryAccessor {

    @Accessor(value = "customVariantNames", remap = false)
    static Map<IRegistryDelegate<Item>, Set<String>> angelica$getCustomVariantNames() {
        throw new AssertionError();
    }
}
