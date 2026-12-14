package net.coderbot.iris.gl.buffer;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL43;

import java.util.Collections;

public class ShaderStorageBufferHolder {
    private int cachedWidth;
    private int cachedHeight;
    private ShaderStorageBuffer[] buffers;
    private boolean destroyed;

    public ShaderStorageBufferHolder(Int2ObjectMap<ShaderStorageInfo> overrides, int width, int height) {
        this.destroyed = false;
        this.cachedWidth = width;
        this.cachedHeight = height;
        int maxIdx = Collections.max(overrides.keySet());
        this.buffers = new ShaderStorageBuffer[maxIdx + 1];
        try {
            for (Int2ObjectMap.Entry<ShaderStorageInfo> entry : overrides.int2ObjectEntrySet()) {
                int index = entry.getIntKey();
                ShaderStorageInfo bufferInfo = entry.getValue();
                buffers[index] = new ShaderStorageBuffer(index, bufferInfo);
                if (bufferInfo.relative()) {
                    buffers[index].resizeIfRelative(width, height);
                } else {
                    buffers[index].allocateFixed();
                }
            }
        } catch (RuntimeException e) {
            destroyBuffers();
            throw e;
        } finally {
            GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, 0);
        }
    }

    public void hasResizedScreen(int width, int height) {
        if (buffers == null || destroyed) {
            return;
        }
        if (width != cachedWidth || height != cachedHeight) {
            cachedWidth = width;
            cachedHeight = height;
            for (ShaderStorageBuffer buffer : buffers) {
                if (buffer != null) {
                    buffer.resizeIfRelative(width, height);
                }
            }
            GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, 0);
        }
    }

    public void setupBuffers() {
        if (destroyed || buffers == null) {
            return;
        }
        for (ShaderStorageBuffer buffer : buffers) {
            if (buffer != null) {
                buffer.bind();
            }
        }
    }

    public void destroyBuffers() {
        if (buffers != null) {
            for (ShaderStorageBuffer buffer : buffers) {
                if (buffer != null) {
                    buffer.destroy();
                }
            }
            buffers = null;
        }
        destroyed = true;
    }
}
