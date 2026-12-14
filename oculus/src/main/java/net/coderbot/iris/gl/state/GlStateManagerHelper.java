package net.coderbot.iris.gl.state;

import net.coderbot.iris.Iris;
import net.minecraft.client.renderer.GlStateManager;
import sun.misc.Unsafe;

import java.lang.reflect.Field;

/**
 * High-performance, obfuscation-safe access to GlStateManager's private state on Java 8-25.
 *
 * Avoids Class.getDeclaredClasses() / Class.getSimpleName() (which retain Notch inner_name
 * attributes in Forge 1.12.2 runtime deobfuscation) by deriving inner classes directly from
 * GlStateManager's field descriptors, and uses cached sun.misc.Unsafe offsets + singleton
 * references for zero-overhead per-draw reads and writes.
 */
public final class GlStateManagerHelper {

    // GlStateManager tracks 8 texture units in 1.12.2
    private static final int MAX_TRACKED_UNITS = 8;

    private static final Unsafe UNSAFE;

    private static final Object ACTIVE_TEXTURE_BASE;
    private static final long ACTIVE_TEXTURE_OFFSET;

    private static final GlStateManager.AlphaState ALPHA_STATE_INST;
    private static final GlStateManager.BlendState BLEND_STATE_INST;
    private static final GlStateManager.DepthState DEPTH_STATE_INST;
    private static final GlStateManager.FogState FOG_STATE_INST;
    private static final GlStateManager.ColorMask COLOR_MASK_INST;
    private static final Object[] TEXTURE_STATES;

    private static final long BOOLEAN_CURRENT_STATE_OFFSET;
    private static final long TEXTURE_2D_STATE_OFFSET;
    private static final long TEXTURE_NAME_OFFSET;

    static {
        try {
            Field theUnsafe = Unsafe.class.getDeclaredField("theUnsafe");
            theUnsafe.setAccessible(true);
            UNSAFE = (Unsafe) theUnsafe.get(null);

            Field activeTextureField = findField(GlStateManager.class, "activeTextureUnit", "field_179162_o");
            ACTIVE_TEXTURE_BASE = UNSAFE.staticFieldBase(activeTextureField);
            ACTIVE_TEXTURE_OFFSET = UNSAFE.staticFieldOffset(activeTextureField);

            Field alphaStateField = findFieldOrFirstOfType(GlStateManager.class, GlStateManager.AlphaState.class, "alphaState", "field_179160_a");
            Field blendStateField = findField(GlStateManager.class, "blendState", "field_179157_e");
            Field depthStateField = findField(GlStateManager.class, "depthState", "field_179154_f");
            Field fogStateField = findField(GlStateManager.class, "fogState", "field_179155_g");
            Field textureStateField = findField(GlStateManager.class, "textureState", "field_179174_p");
            Field colorMaskField = findField(GlStateManager.class, "colorMaskState", "field_179171_s");

            ALPHA_STATE_INST = (GlStateManager.AlphaState) alphaStateField.get(null);
            BLEND_STATE_INST = (GlStateManager.BlendState) blendStateField.get(null);
            DEPTH_STATE_INST = (GlStateManager.DepthState) depthStateField.get(null);
            FOG_STATE_INST = (GlStateManager.FogState) fogStateField.get(null);
            COLOR_MASK_INST = (GlStateManager.ColorMask) colorMaskField.get(null);
            TEXTURE_STATES = (Object[]) textureStateField.get(null);

            // Derive BooleanState class directly from BlendState.blend field type (never relies on InnerClasses simpleName)
            Field blendBooleanField = findFieldOrFirstNonPrimitive(GlStateManager.BlendState.class, "blend", "field_179213_a");
            Class<?> booleanStateClass = blendBooleanField.getType();
            Field currentStateField = findFieldOrFirstOfType(booleanStateClass, boolean.class, "currentState", "field_179201_b");
            BOOLEAN_CURRENT_STATE_OFFSET = UNSAFE.objectFieldOffset(currentStateField);

            // Derive TextureState class directly from textureState[] component type
            Class<?> textureStateClass = textureStateField.getType().getComponentType();
            Field texture2DStateField = findFieldOrFirstNonPrimitive(textureStateClass, "texture2DState", "field_179060_a");
            TEXTURE_2D_STATE_OFFSET = UNSAFE.objectFieldOffset(texture2DStateField);
            Field textureNameField = findFieldOrFirstOfType(textureStateClass, int.class, "textureName", "field_179059_b");
            TEXTURE_NAME_OFFSET = UNSAFE.objectFieldOffset(textureNameField);
        } catch (Exception e) {
            Iris.logger.error("[GlStateManagerHelper] Failed to initialize GlStateManager field offsets", e);
            throw new ExceptionInInitializerError(e);
        }
    }

    private GlStateManagerHelper() {
    }

    public static int getActiveTexture() {
        return UNSAFE.getInt(ACTIVE_TEXTURE_BASE, ACTIVE_TEXTURE_OFFSET);
    }

    public static GlStateManager.AlphaState getAlphaState() {
        return ALPHA_STATE_INST;
    }

    public static GlStateManager.BlendState getBlendState() {
        return BLEND_STATE_INST;
    }

    public static GlStateManager.DepthState getDepthState() {
        return DEPTH_STATE_INST;
    }

    public static GlStateManager.FogState getFogState() {
        return FOG_STATE_INST;
    }

    public static GlStateManager.ColorMask getColorMask() {
        return COLOR_MASK_INST;
    }

    public static int getTextureName(int unit) {
        if (unit < 0 || unit >= MAX_TRACKED_UNITS || unit >= TEXTURE_STATES.length) {
            return 0;
        }
        return UNSAFE.getInt(TEXTURE_STATES[unit], TEXTURE_NAME_OFFSET);
    }

    public static void setTextureName(int unit, int texture) {
        if (unit < 0 || unit >= MAX_TRACKED_UNITS || unit >= TEXTURE_STATES.length) {
            return;
        }
        UNSAFE.putInt(TEXTURE_STATES[unit], TEXTURE_NAME_OFFSET, texture);
    }

    public static boolean isBooleanStateEnabled(Object booleanState) {
        if (booleanState == null) {
            return false;
        }
        return UNSAFE.getBoolean(booleanState, BOOLEAN_CURRENT_STATE_OFFSET);
    }

    public static boolean isTexture2DEnabled(int unit) {
        if (unit < 0 || unit >= MAX_TRACKED_UNITS || unit >= TEXTURE_STATES.length) {
            return false;
        }
        Object boolState = UNSAFE.getObject(TEXTURE_STATES[unit], TEXTURE_2D_STATE_OFFSET);
        return isBooleanStateEnabled(boolState);
    }

    public static boolean isTexture2DEnabled() {
        return isTexture2DEnabled(getActiveTexture());
    }

    private static Field findField(Class<?> clazz, String mcpName, String srgName) {
        try {
            Field f = clazz.getDeclaredField(mcpName);
            f.setAccessible(true);
            return f;
        } catch (NoSuchFieldException e) {
            try {
                Field f = clazz.getDeclaredField(srgName);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException e2) {
                Iris.logger.error("[GlStateManagerHelper] Could not find field '{}' or '{}' in {}", mcpName, srgName, clazz.getName());
                throw new RuntimeException("Could not find field '" + mcpName + "' or '" + srgName + "' in " + clazz.getName(), e2);
            }
        }
    }

    private static Field findFieldOrFirstNonPrimitive(Class<?> clazz, String mcpName, String srgName) {
        try {
            return findField(clazz, mcpName, srgName);
        } catch (RuntimeException ignored) {
            for (Field f : clazz.getDeclaredFields()) {
                if (!f.getType().isPrimitive() && !java.lang.reflect.Modifier.isStatic(f.getModifiers())) {
                    f.setAccessible(true);
                    return f;
                }
            }
            throw ignored;
        }
    }

    private static Field findFieldOrFirstOfType(Class<?> clazz, Class<?> expectedType, String mcpName, String srgName) {
        try {
            return findField(clazz, mcpName, srgName);
        } catch (RuntimeException ignored) {
            for (Field f : clazz.getDeclaredFields()) {
                if (f.getType() == expectedType) {
                    f.setAccessible(true);
                    return f;
                }
            }
            throw ignored;
        }
    }
}
