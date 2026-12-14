package me.jellysquid.mods.sodium.client.render.chunk.format.hfp;

import me.jellysquid.mods.sodium.client.model.vertex.buffer.VertexBufferView;
import me.jellysquid.mods.sodium.client.model.vertex.buffer.VertexBufferWriterUnsafe;
import me.jellysquid.mods.sodium.client.render.chunk.format.DefaultModelVertexFormats;
import me.jellysquid.mods.sodium.client.render.chunk.format.ModelVertexSink;
import me.jellysquid.mods.sodium.client.render.chunk.format.ModelVertexUtil;
import me.jellysquid.mods.sodium.client.util.CompatMemoryUtil;

public class HFPModelVertexBufferWriterUnsafe extends VertexBufferWriterUnsafe implements ModelVertexSink {
    public HFPModelVertexBufferWriterUnsafe(VertexBufferView backingBuffer) {
        super(backingBuffer, DefaultModelVertexFormats.MODEL_VERTEX_HFP);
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
        this.writeQuadInternal(
                ModelVertexUtil.denormalizeVertexPositionFloatAsShort(x),
                ModelVertexUtil.denormalizeVertexPositionFloatAsShort(y),
                ModelVertexUtil.denormalizeVertexPositionFloatAsShort(z),
                color,
                ModelVertexUtil.denormalizeVertexTextureFloatAsShort(u),
                ModelVertexUtil.denormalizeVertexTextureFloatAsShort(v),
                ModelVertexUtil.encodeLightMapTexCoord(light),
                entityId, midU, midV, tangent, midBlock, normal
        );
    }

    private void writeQuadInternal(short x, short y, short z, int color, short u, short v, int light,
                                   short entityId, float midU, float midV, int tangent, int midBlock, int normal) {
        long i = this.writePointer;

        CompatMemoryUtil.memPutShort(i, x);
        CompatMemoryUtil.memPutShort(i + 2, y);
        CompatMemoryUtil.memPutShort(i + 4, z);
        CompatMemoryUtil.memPutInt(i + 8, color);
        CompatMemoryUtil.memPutShort(i + 12, u);
        CompatMemoryUtil.memPutShort(i + 14, v);
        CompatMemoryUtil.memPutInt(i + 16, light);
        CompatMemoryUtil.memPutShort(i + 20, entityId);
        CompatMemoryUtil.memPutShort(i + 22, (short) 0);
        CompatMemoryUtil.memPutFloat(i + 24, midU);
        CompatMemoryUtil.memPutFloat(i + 28, midV);
        CompatMemoryUtil.memPutInt(i + 32, tangent);
        CompatMemoryUtil.memPutInt(i + 36, midBlock);
        CompatMemoryUtil.memPutInt(i + 40, normal);

        this.advance();
    }

}
