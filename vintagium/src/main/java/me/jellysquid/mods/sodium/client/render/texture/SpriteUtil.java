package me.jellysquid.mods.sodium.client.render.texture;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraftforge.fml.common.Loader;
import zone.rong.loliasm.client.sprite.ondemand.IAnimatedSpriteActivator;

import java.lang.reflect.Method;

public class SpriteUtil {
    private static final boolean USING_CENSORED_ASM = Loader.isModLoaded("loliasm");
    private static final boolean USING_FERMIUM_ASM = Loader.isModLoaded("normalasm");
    private static final Class<?> NORMAL_ACTIVATOR_CLASS;
    private static final Method NORMAL_SET_ACTIVE;

    static {
        Class<?> cls = null;
        Method m = null;
        if (USING_FERMIUM_ASM) {
            try {
                cls = Class.forName("mirror.normalasm.client.sprite.ondemand.IAnimatedSpriteActivator");
                m = cls.getMethod("setActive", boolean.class);
            } catch (Throwable ignored) {
                cls = null;
                m = null;
            }
        }
        NORMAL_ACTIVATOR_CLASS = cls;
        NORMAL_SET_ACTIVE = m;
    }

    public static void markSpriteActive(TextureAtlasSprite sprite) {
        if (sprite == null) {
            return;
        }
        if (USING_CENSORED_ASM && sprite instanceof IAnimatedSpriteActivator) {
            ((IAnimatedSpriteActivator) sprite).setActive(true);
        } else if (NORMAL_ACTIVATOR_CLASS != null && NORMAL_ACTIVATOR_CLASS.isInstance(sprite)) {
            try {
                NORMAL_SET_ACTIVE.invoke(sprite, Boolean.TRUE);
            } catch (Throwable ignored) {
            }
        }
    }
}
