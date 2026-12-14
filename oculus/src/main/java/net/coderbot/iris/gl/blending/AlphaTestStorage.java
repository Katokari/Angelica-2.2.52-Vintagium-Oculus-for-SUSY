package net.coderbot.iris.gl.blending;

import net.coderbot.iris.gl.state.GlStateManagerHelper;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.opengl.GL11;

/**
 * Stores and restores alpha test state via GlStateManagerHelper without synchronous GL queries.
 */
public class AlphaTestStorage {
    private static boolean originalAlphaTestEnable;
    private static int originalAlphaFunc = GL11.GL_ALWAYS;
    private static float originalAlphaRef = 0.0f;
    private static boolean alphaTestLocked;

    public static boolean isAlphaTestLocked() {
        return alphaTestLocked;
    }

    public static void trackAlphaEnabled(boolean enabled) {
        if (!alphaTestLocked) {
            originalAlphaTestEnable = enabled;
        }
    }

    public static void trackAlphaFunc(int func, float ref) {
        if (!alphaTestLocked) {
            originalAlphaFunc = func;
            originalAlphaRef = ref;
        }
    }

    public static void overrideAlphaTest(AlphaTest override) {
        if (!alphaTestLocked) {
            GlStateManager.AlphaState alphaState = GlStateManagerHelper.getAlphaState();
            originalAlphaTestEnable = GlStateManagerHelper.isBooleanStateEnabled(alphaState.alphaTest);
            originalAlphaFunc = alphaState.func;
            originalAlphaRef = alphaState.ref >= 0.0f ? alphaState.ref : 0.0f;
        }

        alphaTestLocked = false;

        if (override == null) {
            GlStateManager.disableAlpha();
        } else {
            GlStateManager.enableAlpha();
            GlStateManager.alphaFunc(override.getFunction().getGlId(), override.getReference());
        }

        alphaTestLocked = true;
    }

    public static void deferAlphaTestToggle(boolean enabled) {
        originalAlphaTestEnable = enabled;
    }

    public static void deferAlphaFunc(int function, float reference) {
        originalAlphaFunc = function;
        originalAlphaRef = reference;
    }

    public static void restoreAlphaTest() {
        if (!alphaTestLocked) {
            return;
        }

        alphaTestLocked = false;

        if (originalAlphaTestEnable) {
            GlStateManager.enableAlpha();
        } else {
            GlStateManager.disableAlpha();
        }

        GlStateManager.alphaFunc(originalAlphaFunc, originalAlphaRef);
    }
}
