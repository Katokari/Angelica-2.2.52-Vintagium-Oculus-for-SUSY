package com.gtnewhorizons.angelica.zoom;

import com.gtnewhorizons.angelica.AngelicaMod;
import com.gtnewhorizons.angelica.config.AngelicaConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/**
 * Port of GTNewHorizons Angelica 2.2.52 Zoom to Minecraft 1.12.2.
 */
public class Zoom {

    public static final float ZOOM_MIN = 1.0F;
    public static final float ZOOM_MAX = 64.0F;
    public static final float ZOOM_STEP = 1.2F;
    public static final float ZOOM_SMOOTH_SNAP_EPSILON = 0.001F;

    private static float zoom = 4.0F;
    private static float currentZoom = 1.0F;
    private static long zoomLerpLastNano = 0L;
    private static boolean zoomEnabled = false;
    private static boolean prevSmoothCamera = false;
    private static boolean appliedCinematic = false;

    private static final KeyBinding zoomKey = new KeyBinding("angelica.keybind.zoom", Keyboard.KEY_C, AngelicaMod.KEY_CATEGORY);

    public static void init() {
        zoom = AngelicaConfig.zoomDefault;
        ClientRegistry.registerKeyBinding(zoomKey);
        MinecraftForge.EVENT_BUS.register(new Zoom());
    }

    public static float getZoom() {
        return zoom;
    }

    public static float getCurrentZoom() {
        return currentZoom;
    }

    public static KeyBinding getZoomKey() {
        return zoomKey;
    }

    public static boolean isZoomedIn() {
        return AngelicaConfig.enableZoom && (zoomEnabled || currentZoom > 1.001F);
    }

    public static void modifyZoom(int eventDWheel) {
        if (eventDWheel == 0) {
            return;
        }
        zoom = MathHelper.clamp((float) (zoom * Math.pow(ZOOM_STEP, Integer.signum(eventDWheel))), ZOOM_MIN, ZOOM_MAX);
    }

    public static void updateZoomLerp() {
        if (!AngelicaConfig.enableZoom) {
            currentZoom = 1.0F;
            zoomEnabled = false;
            return;
        }
        final long now = System.nanoTime();
        float dt = zoomLerpLastNano == 0L ? 0.0F : (now - zoomLerpLastNano) / 1.0e9F;
        zoomLerpLastNano = now;

        final float target = zoomEnabled ? zoom : 1.0F;

        if (dt <= 0.0F || !AngelicaConfig.zoomSmooth) {
            currentZoom = target;
            return;
        }

        dt = Math.min(dt, 0.1F);
        final int rate = AngelicaConfig.zoomSmoothSpeed;
        currentZoom += (target - currentZoom) * (1.0F - (float) Math.exp(-dt * rate));

        if (Math.abs(target - currentZoom) < ZOOM_SMOOTH_SNAP_EPSILON) {
            currentZoom = target;
        }
    }

    private static void resetMouseFilters(Minecraft mc) {
        if (mc.entityRenderer instanceof IEntityRendererZoomExt) {
            ((IEntityRendererZoomExt) mc.entityRenderer).angelica$resetMouseFilters();
        }
    }

    public static void resetZoom() {
        final Minecraft mc = Minecraft.getMinecraft();
        zoomEnabled = false;
        zoom = AngelicaConfig.zoomDefault;
        if (appliedCinematic && mc.gameSettings != null) {
            mc.gameSettings.smoothCamera = prevSmoothCamera;
            appliedCinematic = false;
        }
        resetMouseFilters(mc);
    }

    private void handleKeyEvent() {
        if (!AngelicaConfig.enableZoom || zoomKey.getKeyCode() == 0) {
            return;
        }
        final Minecraft mc = Minecraft.getMinecraft();
        if (mc.currentScreen != null) {
            if (zoomEnabled) {
                resetZoom();
            }
            return;
        }

        if (zoomKey.isKeyDown()) {
            if (!zoomEnabled) {
                zoom = AngelicaConfig.zoomDefault;
                zoomEnabled = true;
                if (AngelicaConfig.zoomCinematic && mc.gameSettings != null) {
                    prevSmoothCamera = mc.gameSettings.smoothCamera;
                    mc.gameSettings.smoothCamera = true;
                    appliedCinematic = true;
                }
            }
        } else if (zoomEnabled) {
            resetZoom();
        }
    }

    @SubscribeEvent
    public void onKeyPress(InputEvent.KeyInputEvent e) {
        handleKeyEvent();
    }

    @SubscribeEvent
    public void onMouseKeyPress(InputEvent.MouseInputEvent e) {
        if (Mouse.getEventButton() >= 0) {
            handleKeyEvent();
        }
    }

    @SubscribeEvent
    public void onMouseEvent(MouseEvent e) {
        if (AngelicaConfig.enableZoom && zoomEnabled && e.getDwheel() != 0) {
            modifyZoom(e.getDwheel());
            e.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onRenderTick(TickEvent.RenderTickEvent e) {
        if (e.phase != TickEvent.Phase.START) {
            return;
        }
        if (zoomEnabled && Minecraft.getMinecraft().currentScreen != null) {
            resetZoom();
        }
        updateZoomLerp();
    }

    @SubscribeEvent
    public void onFovModifier(EntityViewRenderEvent.FOVModifier e) {
        if (AngelicaConfig.enableZoom && currentZoom > 1.001F) {
            e.setFOV(e.getFOV() / currentZoom);
        }
    }
}
