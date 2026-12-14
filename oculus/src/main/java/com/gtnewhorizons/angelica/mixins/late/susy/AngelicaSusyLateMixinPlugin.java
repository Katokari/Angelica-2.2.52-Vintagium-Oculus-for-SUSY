package com.gtnewhorizons.angelica.mixins.late.susy;

import net.minecraft.launchwrapper.Launch;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.io.IOException;
import java.util.List;
import java.util.Set;

public class AngelicaSusyLateMixinPlugin implements IMixinConfigPlugin {

    private static boolean classExists(String internalOrDotName) {
        try {
            return Launch.classLoader.getClassBytes(internalOrDotName) != null;
        } catch (IOException e) {
            return false;
        }
    }

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (mixinClassName.endsWith("MixinGregTechShaders")) {
            return classExists("gregtech.client.shader.Shaders");
        }
        if (mixinClassName.endsWith("MixinGregTechBloomEffectUtil")) {
            return classExists("gregtech.client.utils.BloomEffectUtil");
        }
        if (mixinClassName.endsWith("MixinSussyOptiFineHelper")) {
            return classExists("dev.tianmi.sussypatches.api.util.OptiFineHelper");
        }
        if (mixinClassName.endsWith("MixinModelLoaderCTM")) {
            return classExists("team.chisel.ctm.client.model.parsing.ModelLoaderCTM");
        }
        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
