package me.jellysquid.mods.sodium.client.render.chunk.format.sfp;

import me.jellysquid.mods.sodium.client.util.CompatMemoryUtil;

import me.jellysquid.mods.sodium.client.model.vertex.buffer.VertexBufferView;
import me.jellysquid.mods.sodium.client.model.vertex.buffer.VertexBufferWriterUnsafe;
import me.jellysquid.mods.sodium.client.render.chunk.format.DefaultModelVertexFormats;
import me.jellysquid.mods.sodium.client.render.chunk.format.ModelVertexSink;

public class SFPModelVertexBufferWriterUnsafe extends VertexBufferWriterUnsafe implements ModelVertexSink {
    public SFPModelVertexBufferWriterUnsafe(VertexBufferView backingBuffer) {
        super(backingBuffer, DefaultModelVertexFormats.MODEL_VERTEX_SFP);
    }

    @Override
    public void writeQuad(float x, float y, float z, int color, float u, float v, int light) {
        this.writeQuadExtended(x, y, z, color, u, v, light, (short) 0, 0.0f, 0.0f, 0, 0, 0x00007F00);
    }

    @Override
    public void writeQuadExtended(float x, float y, float z, int color, float u, float v, int light,
                                  short entityId, float midU, float midV, int tangent) {
        this.writeQuadExtended(x, y, z, color, u, v, light, entityId, midU, midV, tangent, 0, 0x00007F00);
    }

    @Override
    public void writeQuadExtended(float x, float y, float z, int color, float u, float v, int light,
                                  short entityId, float midU, float midV, int tangent, int midBlock) {
        this.writeQuadExtended(x, y, z, color, u, v, light, entityId, midU, midV, tangent, midBlock, 0x00007F00);
    }

    @Override
    public void writeQuadExtended(float x, float y, float z, int color, float u, float v, int light,
                                  short entityId, float midU, float midV, int tangent, int midBlock, int normal) {
        long i = this.writePointer;

        CompatMemoryUtil.memPutFloat(i, x);
        CompatMemoryUtil.memPutFloat(i + 4, y);
        CompatMemoryUtil.memPutFloat(i + 8, z);
        CompatMemoryUtil.memPutInt(i + 12, color);
        CompatMemoryUtil.memPutFloat(i + 16, u);
        CompatMemoryUtil.memPutFloat(i + 20, v);
        CompatMemoryUtil.memPutInt(i + 24, encodeLightMapTexCoord(light));
        CompatMemoryUtil.memPutShort(i + 28, entityId);
        CompatMemoryUtil.memPutShort(i + 30, (short) 0);
        CompatMemoryUtil.memPutFloat(i + 32, midU);
        CompatMemoryUtil.memPutFloat(i + 36, midV);
        CompatMemoryUtil.memPutInt(i + 40, tangent);
        CompatMemoryUtil.memPutInt(i + 44, midBlock);
        CompatMemoryUtil.memPutInt(i + 48, normal);

        this.advance();
    }

    /**
     * This moves some work out the shader code and simplifies things a bit. In vanilla, the game encodes light map
     * texture coordinates as two un-normalized unsigned shorts in the range 0..255. Using the fixed-function pipeline,
     * it then applies a matrix transformation which normalizes these coordinates and applies a centering offset. This
     * operation has non-zero overhead and complicates shader code a bit.
     *
     * To work around the problem, this function instead normalizes these light map texture coordinates and applies the
     * centering offset, allowing it to be baked into the vertex data itself.
     *
     * @param light The light map value
     * @return The light map texture coordinates as two unsigned shorts with a center offset applied
     */
    private static int encodeLightMapTexCoord(int light) {
        int sl = (light >> 16) & 255;
        sl = (sl << 8) + 2048;

        int bl = light & 255;
        bl = (bl << 8) + 2048;

        return (sl << 16) | bl;
    }
}
