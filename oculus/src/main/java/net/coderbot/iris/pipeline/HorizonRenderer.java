package net.coderbot.iris.pipeline;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.renderer.vertex.VertexBuffer;
import org.lwjgl.opengl.GL11;

/**
 * Renders the 360-degree sky horizon prism (y = -16..16) and bottom plane (y = -16)
 * right after vanilla draws its upper sky dome (y = +16), sealing the horizon gap
 * when the gbuffer clear color is (0, 0, 0, 0).
 */
public class HorizonRenderer {
    private static final float TOP = 16.0F;
    private static final float BOTTOM = -16.0F;
    private static final double COS_22_5 = Math.cos(Math.toRadians(22.5));
    private static final double SIN_22_5 = Math.sin(Math.toRadians(22.5));

    private VertexBuffer buffer;
    private int currentRenderDistance;

    public HorizonRenderer() {
        currentRenderDistance = Minecraft.getMinecraft().gameSettings.renderDistanceChunks;
        rebuildBuffer();
    }

    private void rebuildBuffer() {
        if (this.buffer != null) {
            this.buffer.deleteGlBuffers();
        }

        // Dedicated BufferBuilder so we never disturb active Tessellator state
        BufferBuilder bufferBuilder = new BufferBuilder(4096);
        bufferBuilder.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION);
        buildHorizon(currentRenderDistance * 16, bufferBuilder);
        bufferBuilder.finishDrawing();

        this.buffer = new VertexBuffer(DefaultVertexFormats.POSITION);
        this.buffer.bufferData(bufferBuilder.getByteBuffer());
    }

    private void buildQuad(BufferBuilder builder, double x1, double z1, double x2, double z2) {
        builder.pos(x1, BOTTOM, z1).endVertex();
        builder.pos(x1, TOP, z1).endVertex();
        builder.pos(x2, TOP, z2).endVertex();
        builder.pos(x2, BOTTOM, z2).endVertex();
    }

    private void buildHalf(BufferBuilder builder, double adjacent, double opposite, boolean invert) {
        if (invert) {
            adjacent = -adjacent;
            opposite = -opposite;
        }
        buildQuad(builder, adjacent, -opposite, opposite, -adjacent);
        buildQuad(builder, adjacent, opposite, adjacent, -opposite);
        buildQuad(builder, opposite, adjacent, adjacent, opposite);
        buildQuad(builder, -opposite, adjacent, opposite, adjacent);
    }

    private void buildOctagonalPrism(BufferBuilder builder, double adjacent, double opposite) {
        buildHalf(builder, adjacent, opposite, false);
        buildHalf(builder, adjacent, opposite, true);
    }

    private void buildRegularOctagonalPrism(BufferBuilder builder, double radius) {
        buildOctagonalPrism(builder, radius * COS_22_5, radius * SIN_22_5);
    }

    private void buildBottomPlane(BufferBuilder builder, int radius) {
        for (int x = -radius; x <= radius; x += 64) {
            for (int z = -radius; z <= radius; z += 64) {
                builder.pos(x + 64, BOTTOM, z).endVertex();
                builder.pos(x, BOTTOM, z).endVertex();
                builder.pos(x, BOTTOM, z + 64).endVertex();
                builder.pos(x + 64, BOTTOM, z + 64).endVertex();
            }
        }
    }

    private void buildHorizon(int radius, BufferBuilder builder) {
        if (radius > 256) {
            radius = 256;
        }
        buildRegularOctagonalPrism(builder, radius);
        // Vanilla skyVBO / glSkyList already drew the y = +16 top plane immediately prior;
        // draw the y = -16 bottom plane so looking below the horizon above sea level is also seamless.
        buildBottomPlane(builder, 384);
    }

    public void renderHorizon() {
        int rd = Minecraft.getMinecraft().gameSettings.renderDistanceChunks;
        if (currentRenderDistance != rd || buffer == null) {
            currentRenderDistance = rd;
            rebuildBuffer();
        }

        // GL_MODELVIEW is already positioned at the sky camera origin inside RenderGlobal.renderSky
        buffer.bindBuffer();
        GlStateManager.glEnableClientState(GL11.GL_VERTEX_ARRAY);
        GlStateManager.glVertexPointer(3, GL11.GL_FLOAT, 12, 0);
        buffer.drawArrays(GL11.GL_QUADS);
        buffer.unbindBuffer();
        GlStateManager.glDisableClientState(GL11.GL_VERTEX_ARRAY);
    }

    public void destroy() {
        if (buffer != null) {
            buffer.deleteGlBuffers();
            buffer = null;
        }
    }
}
