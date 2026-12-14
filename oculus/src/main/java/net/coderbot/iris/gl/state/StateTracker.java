package net.coderbot.iris.gl.state;

import net.coderbot.iris.Iris;
import net.minecraft.client.renderer.GlStateManager;

/**
 * Polls GlStateManager for fog/blend/texture state changes and fires the
 * appropriate StateUpdateNotifier listeners without per-frame reflection.
 */
public class StateTracker {
    public static final StateTracker INSTANCE = new StateTracker();

    // Cached state
    private boolean lastFogEnabled;
    private int lastFogMode;
    private float lastFogStart;
    private float lastFogEnd;
    private float lastFogDensity;
    private int lastBlendSrcRgb;
    private int lastBlendDstRgb;
    private int lastBlendSrcAlpha;
    private int lastBlendDstAlpha;
    private int lastBoundTexture;

    // Listeners
    private Runnable fogToggleListener;
    private Runnable fogModeListener;
    private Runnable fogStartListener;
    private Runnable fogEndListener;
    private Runnable fogDensityListener;
    private Runnable blendFuncListener;
    private Runnable bindTextureListener;
    private Runnable phaseChangeListener;

    private boolean initialized = false;
    private boolean reflectionFailed = false;

    private StateTracker() {}

    public void init() {
        if (initialized) return;
        initialized = true;

        // Note: StateUpdateNotifiers.bindTextureNotifier is owned by TextureTracker, which
        // notifies both its uniform listener and pipeline.onBindTexture(id). Do not clobber it here;
        // pollTexture() forwards directly to TextureTracker.INSTANCE.onBindTexture(bound).
        StateUpdateNotifiers.fogToggleNotifier = listener -> fogToggleListener = listener;
        StateUpdateNotifiers.fogModeNotifier = listener -> fogModeListener = listener;
        StateUpdateNotifiers.fogStartNotifier = listener -> fogStartListener = listener;
        StateUpdateNotifiers.fogEndNotifier = listener -> fogEndListener = listener;
        StateUpdateNotifiers.fogDensityNotifier = listener -> fogDensityListener = listener;
        StateUpdateNotifiers.blendFuncNotifier = listener -> blendFuncListener = listener;
        StateUpdateNotifiers.phaseChangeNotifier = listener -> phaseChangeListener = listener;

        try {
            snapshotState();
        } catch (Exception e) {
            Iris.logger.error("[StateTracker] Failed to initialize GlStateManager state tracking", e);
            reflectionFailed = true;
        }
    }

    private void snapshotState() {
        GlStateManager.FogState fogState = GlStateManagerHelper.getFogState();
        lastFogEnabled = GlStateManagerHelper.isBooleanStateEnabled(fogState.fog);
        lastFogMode = fogState.mode;
        lastFogStart = fogState.start;
        lastFogEnd = fogState.end;
        lastFogDensity = fogState.density;

        GlStateManager.BlendState blendState = GlStateManagerHelper.getBlendState();
        lastBlendSrcRgb = blendState.srcFactor;
        lastBlendDstRgb = blendState.dstFactor;
        lastBlendSrcAlpha = blendState.srcFactorAlpha;
        lastBlendDstAlpha = blendState.dstFactorAlpha;

        lastBoundTexture = GlStateManagerHelper.getTextureName(0);
    }

    public void poll() {
        if (!initialized || reflectionFailed) return;

        pollFog();
        pollBlend();
        pollTexture();
    }

    public void onPhaseChanged() {
        if (phaseChangeListener != null) {
            phaseChangeListener.run();
        }
    }

    private void pollFog() {
        GlStateManager.FogState fogState = GlStateManagerHelper.getFogState();

        boolean fogEnabled = GlStateManagerHelper.isBooleanStateEnabled(fogState.fog);
        if (fogEnabled != lastFogEnabled) {
            lastFogEnabled = fogEnabled;
            if (fogToggleListener != null) fogToggleListener.run();
        }

        int mode = fogState.mode;
        if (mode != lastFogMode) {
            lastFogMode = mode;
            if (fogModeListener != null) fogModeListener.run();
        }

        float start = fogState.start;
        if (start != lastFogStart) {
            lastFogStart = start;
            if (fogStartListener != null) fogStartListener.run();
        }

        float end = fogState.end;
        if (end != lastFogEnd) {
            lastFogEnd = end;
            if (fogEndListener != null) fogEndListener.run();
        }

        float density = fogState.density;
        if (density != lastFogDensity) {
            lastFogDensity = density;
            if (fogDensityListener != null) fogDensityListener.run();
        }
    }

    private void pollBlend() {
        GlStateManager.BlendState blendState = GlStateManagerHelper.getBlendState();

        int src = blendState.srcFactor;
        int dst = blendState.dstFactor;
        int srcA = blendState.srcFactorAlpha;
        int dstA = blendState.dstFactorAlpha;

        if (src != lastBlendSrcRgb || dst != lastBlendDstRgb
                || srcA != lastBlendSrcAlpha || dstA != lastBlendDstAlpha) {
            lastBlendSrcRgb = src;
            lastBlendDstRgb = dst;
            lastBlendSrcAlpha = srcA;
            lastBlendDstAlpha = dstA;
            if (blendFuncListener != null) blendFuncListener.run();
        }
    }

    private void pollTexture() {
        int bound = GlStateManagerHelper.getTextureName(0);
        if (bound != lastBoundTexture) {
            lastBoundTexture = bound;
            if (bindTextureListener != null) bindTextureListener.run();
            net.coderbot.iris.texture.TextureTracker.INSTANCE.onBindTexture(bound);
        }
    }
}
