package com.gtnewhorizons.angelica.fpsreducer;

import com.gtnewhorizons.angelica.config.AngelicaConfig;
import org.lwjgl.opengl.Display;

/**
 * Port of Angelica's background/unfocused/minimized FPS reducer.
 */
public final class FpsReducer {

    private FpsReducer() {}

    public static int modifyFpsLimit(int vanillaLimit) {
        if (!AngelicaConfig.enableFpsReducer || !Display.isCreated()) {
            return vanillaLimit;
        }
        if (!Display.isVisible()) {
            return Math.min(vanillaLimit, AngelicaConfig.minimizedFpsLimit);
        }
        if (!Display.isActive()) {
            return Math.min(vanillaLimit, AngelicaConfig.unfocusedFpsLimit);
        }
        return vanillaLimit;
    }
}
