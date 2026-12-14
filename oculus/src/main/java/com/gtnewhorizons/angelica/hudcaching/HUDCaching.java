package com.gtnewhorizons.angelica.hudcaching;

import com.gtnewhorizons.angelica.config.AngelicaConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiIngame;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.shader.Framebuffer;
import org.lwjgl.opengl.GL11;

/**
 * Port of GTNewHorizons Angelica 2.2.52 HUDCaching to Minecraft 1.12.2 GlStateManager & Framebuffer.
 */
public final class HUDCaching {

    private static Framebuffer hudFramebuffer;
    private static long nextHudRefreshMillis = 0L;
    private static boolean renderingIntoCache = false;

    private HUDCaching() {}

    public static boolean isRenderingIntoCache() {
        return renderingIntoCache;
    }

    public static boolean renderCachedHud(GuiIngame ingameGui, float partialTicks) {
        final Minecraft mc = Minecraft.getMinecraft();
        if (!AngelicaConfig.enableHudCaching
            || mc.displayWidth < 16
            || mc.displayHeight < 16
            || mc.gameSettings.showDebugInfo
            || mc.currentScreen != null) {
            return false;
        }

        ensureFramebuffer(mc.displayWidth, mc.displayHeight);
        if (hudFramebuffer == null) {
            return false;
        }

        final long now = System.currentTimeMillis();
        final int targetFps = Math.max(5, AngelicaConfig.hudCachingFPS);
        if (now >= nextHudRefreshMillis) {
            nextHudRefreshMillis = now + (1000L / targetFps);
            renderingIntoCache = true;
            try {
                hudFramebuffer.framebufferClear();
                hudFramebuffer.bindFramebuffer(false);
                GlStateManager.enableAlpha();
                GlStateManager.enableBlend();
                GlStateManager.tryBlendFuncSeparate(
                    GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA,
                    GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
                ingameGui.renderGameOverlay(partialTicks);
            } finally {
                renderingIntoCache = false;
                mc.getFramebuffer().bindFramebuffer(false);
            }
        }

        compositeHud(mc);
        return true;
    }

    private static void ensureFramebuffer(int width, int height) {
        if (hudFramebuffer == null) {
            hudFramebuffer = new Framebuffer(width, height, true);
            hudFramebuffer.setFramebufferColor(0.0F, 0.0F, 0.0F, 0.0F);
        } else if (hudFramebuffer.framebufferWidth != width || hudFramebuffer.framebufferHeight != height) {
            hudFramebuffer.createBindFramebuffer(width, height);
            Minecraft.getMinecraft().getFramebuffer().bindFramebuffer(false);
        }
    }

    private static void compositeHud(Minecraft mc) {
        ScaledResolution scaled = new ScaledResolution(mc);
        double sw = scaled.getScaledWidth_double();
        double sh = scaled.getScaledHeight_double();

        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(
            GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA,
            GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.disableAlpha();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enableTexture2D();

        hudFramebuffer.bindFramebufferTexture();

        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        buffer.pos(0.0D, sh, 0.0D).tex(0.0D, 0.0D).endVertex();
        buffer.pos(sw, sh, 0.0D).tex(1.0D, 0.0D).endVertex();
        buffer.pos(sw, 0.0D, 0.0D).tex(1.0D, 1.0D).endVertex();
        buffer.pos(0.0D, 0.0D, 0.0D).tex(0.0D, 1.0D).endVertex();
        tessellator.draw();

        hudFramebuffer.unbindFramebufferTexture();
        GlStateManager.depthMask(true);
        GlStateManager.enableDepth();
        GlStateManager.enableAlpha();
        GlStateManager.tryBlendFuncSeparate(
            GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA,
            GL11.GL_ONE, GL11.GL_ZERO);
    }
}
