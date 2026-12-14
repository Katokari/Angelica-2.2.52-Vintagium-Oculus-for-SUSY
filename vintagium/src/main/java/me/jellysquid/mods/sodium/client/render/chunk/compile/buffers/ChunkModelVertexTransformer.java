package me.jellysquid.mods.sodium.client.render.chunk.compile.buffers;

import me.jellysquid.mods.sodium.client.model.vertex.transformers.AbstractVertexTransformer;
import me.jellysquid.mods.sodium.client.render.chunk.format.ChunkModelOffset;
import me.jellysquid.mods.sodium.client.render.chunk.format.ModelVertexSink;

public class ChunkModelVertexTransformer extends AbstractVertexTransformer<ModelVertexSink> implements ModelVertexSink {
    /**
     * The translation to be applied to all quads written into this mesh builder.
     */
    private final ChunkModelOffset offset;

    public ChunkModelVertexTransformer(ModelVertexSink delegate, ChunkModelOffset offset) {
        super(delegate);

        this.offset = offset;
    }

    @Override
    public void writeQuad(float x, float y, float z, int color, float u, float v, int light) {
        this.delegate.writeQuad(x + this.offset.x, y + this.offset.y, z + this.offset.z, color, u, v, light);
    }

    @Override
    public void writeQuadExtended(float x, float y, float z, int color, float u, float v, int light,
                                  short entityId, float midU, float midV, int tangent) {
        this.delegate.writeQuadExtended(x + this.offset.x, y + this.offset.y, z + this.offset.z, color, u, v, light,
                entityId, midU, midV, tangent, 0, 0x00007F00);
    }

    @Override
    public void writeQuadExtended(float x, float y, float z, int color, float u, float v, int light,
                                  short entityId, float midU, float midV, int tangent, int midBlock) {
        this.delegate.writeQuadExtended(x + this.offset.x, y + this.offset.y, z + this.offset.z, color, u, v, light,
                entityId, midU, midV, tangent, midBlock, 0x00007F00);
    }

    @Override
    public void writeQuadExtended(float x, float y, float z, int color, float u, float v, int light,
                                  short entityId, float midU, float midV, int tangent, int midBlock, int normal) {
        this.delegate.writeQuadExtended(x + this.offset.x, y + this.offset.y, z + this.offset.z, color, u, v, light,
                entityId, midU, midV, tangent, midBlock, normal);
    }
}
