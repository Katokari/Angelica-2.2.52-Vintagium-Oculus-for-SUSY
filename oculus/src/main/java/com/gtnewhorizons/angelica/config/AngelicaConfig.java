package com.gtnewhorizons.angelica.config;

import com.gtnewhorizons.angelica.dynamiclights.AdaptiveTickCalculator;
import com.gtnewhorizons.angelica.dynamiclights.ChunkRebuildManager;
import com.gtnewhorizons.angelica.dynamiclights.DynamicLights;
import com.gtnewhorizons.angelica.dynamiclights.DynamicLightsMode;
import net.minecraftforge.common.config.Configuration;

import java.io.File;

/**
 * Configuration for Angelica 2.2.52 (1.12.2 Supersymmetry Port).
 */
public final class AngelicaConfig {

    public static final String CAT_DYNAMIC_LIGHTS = "dynamic_lights";
    public static final String CAT_ZOOM = "zoom";
    public static final String CAT_HUD_CACHING = "hud_caching";
    public static final String CAT_FPS_REDUCER = "fps_reducer";
    public static final String CAT_MENU_BLUR = "menu_blur";

    private static Configuration config;

    // Dynamic Lights
    public static boolean enableDynamicLights = true;
    public static String dynamicLightsMode = "REALTIME";
    public static boolean dynamicLightsShaderForce = false;
    public static boolean dynamicLightsFrustumCulling = true;
    public static boolean dynamicLightsAdaptiveTicking = true;
    public static int dynamicLightsSlowDistance = 32;
    public static int dynamicLightsSlowerDistance = 64;
    public static int dynamicLightsBackgroundDistance = 128;
    public static int dynamicLightsMaxTicksWaiting = 100;

    // Zoom
    public static boolean enableZoom = true;
    public static float zoomDefault = 4.0F;
    public static boolean zoomSmooth = true;
    public static int zoomSmoothSpeed = 14;
    public static boolean zoomCinematic = false;

    // HUD Caching
    public static boolean enableHudCaching = false;
    public static int hudCachingFPS = 20;

    // FPS Reducer
    public static boolean enableFpsReducer = true;
    public static int unfocusedFpsLimit = 30;
    public static int minimizedFpsLimit = 10;

    // Menu Blur
    public static boolean enableMenuBlur = false;
    public static int menuBlurRadius = 8;
    public static int menuBlurFadeTime = 200;
    public static String menuBlurGradientTopColor = "75101010";
    public static String menuBlurGradientBottomColor = "75101010";
    public static String[] menuBlurExcludedGuis = new String[] {
        "net.minecraft.client.gui.GuiChat",
        "net.minecraft.client.gui.GuiSleepMP"
    };

    private AngelicaConfig() {}

    public static void init(File configFile) {
        if (config == null) {
            config = new Configuration(configFile);
        }
        syncConfig(true);
    }

    public static Configuration getConfiguration() {
        return config;
    }

    public static void syncConfig(boolean loadFromFile) {
        if (config == null) {
            return;
        }
        if (loadFromFile) {
            config.load();
        }

        // Dynamic Lights
        enableDynamicLights = config.getBoolean(
            "enableDynamicLights", CAT_DYNAMIC_LIGHTS, true,
            "Enable Angelica Dynamic Lights for held items, dropped items, armor/baubles, and glowing entities.");
        dynamicLightsMode = config.getString(
            "dynamicLightsMode", CAT_DYNAMIC_LIGHTS, "REALTIME",
            "Dynamic Lights update rate: OFF, SLOW (500ms), FAST (250ms), REALTIME (50ms).",
            new String[] { "OFF", "SLOW", "FAST", "REALTIME" });
        dynamicLightsShaderForce = config.getBoolean(
            "dynamicLightsShaderForce", CAT_DYNAMIC_LIGHTS, false,
            "Keep Angelica chunk dynamic lights active even when an Iris/Oculus shaderpack is in use.");
        dynamicLightsFrustumCulling = config.getBoolean(
            "dynamicLightsFrustumCulling", CAT_DYNAMIC_LIGHTS, true,
            "Defer dynamic light chunk rebuilds for off-screen chunks.");
        dynamicLightsAdaptiveTicking = config.getBoolean(
            "dynamicLightsAdaptiveTicking", CAT_DYNAMIC_LIGHTS, true,
            "Tick distant or behind-camera dynamic light sources less frequently to save CPU.");
        dynamicLightsSlowDistance = config.getInt(
            "dynamicLightsSlowDistance", CAT_DYNAMIC_LIGHTS, 32, 8, 256,
            "Distance in blocks beyond which dynamic light sources tick every 5 ticks.");
        dynamicLightsSlowerDistance = config.getInt(
            "dynamicLightsSlowerDistance", CAT_DYNAMIC_LIGHTS, 64, 16, 256,
            "Distance in blocks beyond which dynamic light sources tick every 10 ticks.");
        dynamicLightsBackgroundDistance = config.getInt(
            "dynamicLightsBackgroundDistance", CAT_DYNAMIC_LIGHTS, 128, 32, 512,
            "Distance in blocks beyond which dynamic light sources tick every 20 ticks.");
        dynamicLightsMaxTicksWaiting = config.getInt(
            "dynamicLightsMaxTicksWaiting", CAT_DYNAMIC_LIGHTS, 100, 20, 600,
            "Maximum ticks an off-screen dynamic light chunk rebuild may wait before being forced.");

        // Zoom
        enableZoom = config.getBoolean(
            "enableZoom", CAT_ZOOM, true,
            "Enable Angelica Zoom keybind and mouse-wheel zoom scaling.");
        zoomDefault = config.getFloat(
            "zoomDefault", CAT_ZOOM, 4.0F, 1.5F, 32.0F,
            "Default zoom magnification factor when pressing the Zoom key.");
        zoomSmooth = config.getBoolean(
            "zoomSmooth", CAT_ZOOM, true,
            "Smoothly interpolate FOV transitions when zooming in, out, or scrolling.");
        zoomSmoothSpeed = config.getInt(
            "zoomSmoothSpeed", CAT_ZOOM, 14, 2, 40,
            "Exponential smoothing rate for zoom transitions.");
        zoomCinematic = config.getBoolean(
            "zoomCinematic", CAT_ZOOM, false,
            "Enable vanilla smooth cinematic camera filtering while zoomed in.");

        // HUD Caching
        enableHudCaching = config.getBoolean(
            "enableHudCaching", CAT_HUD_CACHING, false,
            "Cache the in-game HUD overlay into an offscreen FBO and refresh at hudCachingFPS.");
        hudCachingFPS = config.getInt(
            "hudCachingFPS", CAT_HUD_CACHING, 20, 5, 120,
            "Target refresh rate (FPS) for the cached HUD overlay.");

        // FPS Reducer
        enableFpsReducer = config.getBoolean(
            "enableFpsReducer", CAT_FPS_REDUCER, true,
            "Automatically cap framerate when the game window is unfocused or minimized.");
        unfocusedFpsLimit = config.getInt(
            "unfocusedFpsLimit", CAT_FPS_REDUCER, 30, 1, 240,
            "Maximum FPS when the Minecraft window is unfocused.");
        minimizedFpsLimit = config.getInt(
            "minimizedFpsLimit", CAT_FPS_REDUCER, 10, 1, 60,
            "Maximum FPS when the Minecraft window is minimized.");

        // Menu Blur
        enableMenuBlur = config.getBoolean(
            "enableMenuBlur", CAT_MENU_BLUR, false,
            "Blur the world background behind open in-game GUI screens.");
        menuBlurRadius = config.getInt(
            "menuBlurRadius", CAT_MENU_BLUR, 8, 1, 32,
            "Gaussian blur radius in pixels for Menu Blur.");
        menuBlurFadeTime = config.getInt(
            "menuBlurFadeTime", CAT_MENU_BLUR, 200, 0, 2000,
            "Fade-in duration in milliseconds when opening a GUI.");
        menuBlurGradientTopColor = config.getString(
            "menuBlurGradientTopColor", CAT_MENU_BLUR, "75101010",
            "ARGB hex color for top of GUI background gradient while Menu Blur is active.");
        menuBlurGradientBottomColor = config.getString(
            "menuBlurGradientBottomColor", CAT_MENU_BLUR, "75101010",
            "ARGB hex color for bottom of GUI background gradient while Menu Blur is active.");
        menuBlurExcludedGuis = config.getStringList(
            "menuBlurExcludedGuis", CAT_MENU_BLUR,
            new String[] {
                "net.minecraft.client.gui.GuiChat",
                "net.minecraft.client.gui.GuiSleepMP"
            },
            "Fully qualified GuiScreen class names excluded from Menu Blur.");

        if (config.hasChanged()) {
            config.save();
        }

        applyRuntimeSettings();
    }

    private static void applyRuntimeSettings() {
        DynamicLights.Mode = DynamicLightsMode.fromName(dynamicLightsMode);
        DynamicLights.ShaderForce = dynamicLightsShaderForce;
        DynamicLights.FrustumCullingEnabled = dynamicLightsFrustumCulling;
        DynamicLights.AdaptiveTickingEnabled = dynamicLightsAdaptiveTicking;
        AdaptiveTickCalculator.setSlowDistance(dynamicLightsSlowDistance);
        AdaptiveTickCalculator.setSlowerDistance(dynamicLightsSlowerDistance);
        AdaptiveTickCalculator.setBackgroundDistance(dynamicLightsBackgroundDistance);
        ChunkRebuildManager.setMaxTicksWaiting(dynamicLightsMaxTicksWaiting);
    }
}
