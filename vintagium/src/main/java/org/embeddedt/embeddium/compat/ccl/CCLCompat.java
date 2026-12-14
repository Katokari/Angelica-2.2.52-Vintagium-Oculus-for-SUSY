package org.embeddedt.embeddium.compat.ccl;

import codechicken.lib.render.block.BlockRenderingRegistry;
import me.jellysquid.mods.sodium.client.model.quad.properties.ModelQuadFacing;
import me.jellysquid.mods.sodium.client.render.chunk.compile.buffers.ChunkModelBuffers;
import me.jellysquid.mods.sodium.client.render.chunk.format.ModelVertexSink;
import me.jellysquid.mods.sodium.client.render.pipeline.BlockRenderer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.renderer.vertex.VertexFormat;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import org.lwjgl.opengl.GL11;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.nio.IntBuffer;

public class CCLCompat {
	private static final boolean CCL_LOADED = Loader.isModLoaded("codechickenlib");
    private static final ThreadLocal<BufferBuilder> CCL_BUILDERS = CCL_LOADED ? ThreadLocal.withInitial(() -> new BufferBuilder(200 * 1024)) : null;
    private static final VertexFormat FORMAT = DefaultVertexFormats.BLOCK;

    private static final MethodHandle CCL_RENDER;

    static {
        try {
            CCL_RENDER = CCL_LOADED ? MethodHandles.publicLookup().unreflect(ObfuscationReflectionHelper.findMethod(BlockRenderingRegistry.class, "renderBlock", void.class, IBlockAccess.class, BlockPos.class, IBlockState.class, BufferBuilder.class)) : null;
        } catch (Throwable e) {
            throw new RuntimeException(e);
        }
    }

    public static boolean canHandle(EnumBlockRenderType type) {
        return CCL_LOADED && BlockRenderingRegistry.canHandle(type);
    }

    public static boolean pumpIntoBuffer(BufferBuilder builder, ModelVertexSink sink,
                                         IBlockAccess world, BlockPos pos, IBlockState state) {
        IntBuffer theVertexData = builder.getByteBuffer().asIntBuffer();
        int stride = FORMAT.getIntegerSize();
        int numVerts = theVertexData.limit() / stride;
        if (numVerts <= 0) {
            return false;
        }

        sink.ensureCapacity(numVerts);

        int emission = 0;
        try {
            emission = Math.max(0, Math.min(15, state.getLightValue(world, pos)));
        } catch (Throwable ignored) {
        }
        short entityId = BlockRenderer.getEntityId(world, state, pos, emission);

        int quadVerts = numVerts & ~3;
        for (int q = 0; q < quadVerts; q += 4) {
            int o0 = (q) * stride;
            int o1 = (q + 1) * stride;
            int o2 = (q + 2) * stride;
            int o3 = (q + 3) * stride;

            float x0 = Float.intBitsToFloat(theVertexData.get(o0));
            float y0 = Float.intBitsToFloat(theVertexData.get(o0 + 1));
            float z0 = Float.intBitsToFloat(theVertexData.get(o0 + 2));
            int c0 = theVertexData.get(o0 + 3);
            float u0 = Float.intBitsToFloat(theVertexData.get(o0 + 4));
            float v0 = Float.intBitsToFloat(theVertexData.get(o0 + 5));
            int l0 = theVertexData.get(o0 + 6);

            float x1 = Float.intBitsToFloat(theVertexData.get(o1));
            float y1 = Float.intBitsToFloat(theVertexData.get(o1 + 1));
            float z1 = Float.intBitsToFloat(theVertexData.get(o1 + 2));
            int c1 = theVertexData.get(o1 + 3);
            float u1 = Float.intBitsToFloat(theVertexData.get(o1 + 4));
            float v1 = Float.intBitsToFloat(theVertexData.get(o1 + 5));
            int l1 = theVertexData.get(o1 + 6);

            float x2 = Float.intBitsToFloat(theVertexData.get(o2));
            float y2 = Float.intBitsToFloat(theVertexData.get(o2 + 1));
            float z2 = Float.intBitsToFloat(theVertexData.get(o2 + 2));
            int c2 = theVertexData.get(o2 + 3);
            float u2 = Float.intBitsToFloat(theVertexData.get(o2 + 4));
            float v2 = Float.intBitsToFloat(theVertexData.get(o2 + 5));
            int l2 = theVertexData.get(o2 + 6);

            float x3 = Float.intBitsToFloat(theVertexData.get(o3));
            float y3 = Float.intBitsToFloat(theVertexData.get(o3 + 1));
            float z3 = Float.intBitsToFloat(theVertexData.get(o3 + 2));
            int c3 = theVertexData.get(o3 + 3);
            float u3 = Float.intBitsToFloat(theVertexData.get(o3 + 4));
            float v3 = Float.intBitsToFloat(theVertexData.get(o3 + 5));
            int l3 = theVertexData.get(o3 + 6);

            float midU = (u0 + u1 + u2 + u3) * 0.25f;
            float midV = (v0 + v1 + v2 + v3) * 0.25f;

            // True geometric normal from quad diagonals (v2 - v0) x (v3 - v1)
            float dx1 = x2 - x0, dy1 = y2 - y0, dz1 = z2 - z0;
            float dx2 = x3 - x1, dy2 = y3 - y1, dz2 = z3 - z1;
            float nx = dy1 * dz2 - dz1 * dy2;
            float ny = dz1 * dx2 - dx1 * dz2;
            float nz = dx1 * dy2 - dy1 * dx2;
            float lenSq = nx * nx + ny * ny + nz * nz;
            if (lenSq > 1.0e-8f) {
                float invLen = (float) (1.0 / Math.sqrt(lenSq));
                nx *= invLen; ny *= invLen; nz *= invLen;
            } else {
                nx = 0.0f; ny = 1.0f; nz = 0.0f;
            }
            int bnx = Math.max(-127, Math.min(127, Math.round(nx * 127.0f)));
            int bny = Math.max(-127, Math.min(127, Math.round(ny * 127.0f)));
            int bnz = Math.max(-127, Math.min(127, Math.round(nz * 127.0f)));
            int normal = (bnx & 0xFF) | ((bny & 0xFF) << 8) | ((bnz & 0xFF) << 16);

            // Orthogonal tangent
            float ex1 = x1 - x0, ey1 = y1 - y0, ez1 = z1 - z0;
            float ex2 = x2 - x0, ey2 = y2 - y0, ez2 = z2 - z0;
            float du1 = u1 - u0, dv1 = v1 - v0;
            float du2 = u2 - u0, dv2 = v2 - v0;
            float denom = du1 * dv2 - du2 * dv1;
            int tangent = (127) | (127 << 24);
            if (Math.abs(denom) >= 1.0e-8f) {
                float r = 1.0f / denom;
                float tx = (dv2 * ex1 - dv1 * ex2) * r;
                float ty = (dv2 * ey1 - dv1 * ey2) * r;
                float tz = (dv2 * ez1 - dv1 * ez2) * r;
                float dot = tx * nx + ty * ny + tz * nz;
                tx -= nx * dot; ty -= ny * dot; tz -= nz * dot;
                float tLenSq = tx * tx + ty * ty + tz * tz;
                if (tLenSq > 1.0e-8f) {
                    float invTLen = (float) (1.0 / Math.sqrt(tLenSq));
                    tx *= invTLen; ty *= invTLen; tz *= invTLen;
                    float bx = (du1 * ex2 - du2 * ex1) * r;
                    float by = (du1 * ey2 - du2 * ey1) * r;
                    float bz = (du1 * ez2 - du2 * ez1) * r;
                    float cx = ny * tz - nz * ty;
                    float cy = nz * tx - nx * tz;
                    float cz = nx * ty - ny * tx;
                    int tw = (cx * bx + cy * by + cz * bz) < 0.0f ? -127 : 127;
                    int btx = Math.max(-127, Math.min(127, Math.round(tx * 127.0f)));
                    int bty = Math.max(-127, Math.min(127, Math.round(ty * 127.0f)));
                    int btz = Math.max(-127, Math.min(127, Math.round(tz * 127.0f)));
                    tangent = (btx & 0xFF) | ((bty & 0xFF) << 8) | ((btz & 0xFF) << 16) | ((tw & 0xFF) << 24);
                }
            }

            sink.writeQuadExtended(x0, y0, z0, c0, u0, v0, l0, entityId, midU, midV, tangent,
                    BlockRenderer.encodeMidBlock(x0, y0, z0, emission), normal);
            sink.writeQuadExtended(x1, y1, z1, c1, u1, v1, l1, entityId, midU, midV, tangent,
                    BlockRenderer.encodeMidBlock(x1, y1, z1, emission), normal);
            sink.writeQuadExtended(x2, y2, z2, c2, u2, v2, l2, entityId, midU, midV, tangent,
                    BlockRenderer.encodeMidBlock(x2, y2, z2, emission), normal);
            sink.writeQuadExtended(x3, y3, z3, c3, u3, v3, l3, entityId, midU, midV, tangent,
                    BlockRenderer.encodeMidBlock(x3, y3, z3, emission), normal);
        }

        for (int i = quadVerts; i < numVerts; i++) {
            int vOff = i * stride;
            float x = Float.intBitsToFloat(theVertexData.get(vOff));
            float y = Float.intBitsToFloat(theVertexData.get(vOff + 1));
            float z = Float.intBitsToFloat(theVertexData.get(vOff + 2));
            int color = theVertexData.get(vOff + 3);
            float u = Float.intBitsToFloat(theVertexData.get(vOff + 4));
            float v = Float.intBitsToFloat(theVertexData.get(vOff + 5));
            int light = theVertexData.get(vOff + 6);
            sink.writeQuadExtended(x, y, z, color, u, v, light, entityId, u, v, (127) | (127 << 24),
                    BlockRenderer.encodeMidBlock(x, y, z, emission), 0x00007F00);
        }

        sink.flush();
        return true;
    }

    public static boolean renderBlock(IBlockAccess world, BlockPos pos, IBlockState state, ChunkModelBuffers buffers) {
        BufferBuilder builder = CCL_BUILDERS.get();

        builder.begin(GL11.GL_QUADS, FORMAT);

        builder.setTranslation(-pos.getX(), -pos.getY(), -pos.getZ());

        try {
            // flag is needed for the methodhandle to work
            //noinspection unused
            boolean flag = (boolean)CCL_RENDER.invokeExact(world, pos, state, builder);
        } catch(Throwable e) {
            if(e instanceof RuntimeException) {
                throw (RuntimeException)e;
            } else {
                throw new RuntimeException(e);
            }
        } finally {
            builder.finishDrawing();
        }

        return pumpIntoBuffer(builder, buffers.getSink(ModelQuadFacing.UNASSIGNED), world, pos, state);
    }
	
}
