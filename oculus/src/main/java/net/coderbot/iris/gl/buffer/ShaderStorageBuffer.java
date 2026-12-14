package net.coderbot.iris.gl.buffer;

import net.coderbot.iris.gl.GLDebug;
import net.coderbot.iris.gl.IrisRenderSystem;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL43;
import org.lwjgl.opengl.KHRDebug;

public class ShaderStorageBuffer {
    protected final int index;
    protected final ShaderStorageInfo info;
    protected int id;

    public ShaderStorageBuffer(int index, ShaderStorageInfo info) {
        this.id = GL15.glGenBuffers();
        GLDebug.nameObject(KHRDebug.GL_BUFFER, id, "SSBO " + index);
        this.index = index;
        this.info = info;
    }

    public final int getIndex() {
        return index;
    }

    public final long getSize() {
        return info.size();
    }

    public int getId() {
        return id;
    }

    public void allocateFixed() {
        IrisRenderSystem.allocateAndClearSSBO(index, id, info.size());
    }

    public void bind() {
        GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, index, id);
    }

    public void resizeIfRelative(int width, int height) {
        if (!info.relative()) {
            return;
        }
        GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, index, 0);
        GL15.glDeleteBuffers(id);
        this.id = GL15.glGenBuffers();
        GLDebug.nameObject(KHRDebug.GL_BUFFER, id, "SSBO " + index);
        long newWidth = (long) (width * info.scaleX());
        long newHeight = (long) (height * info.scaleY());
        long finalSize = Math.max(16L, (newHeight * newWidth) * info.size());
        IrisRenderSystem.allocateAndClearSSBO(index, id, finalSize);
    }

    protected void destroy() {
        GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, index, 0);
        if (id != 0) {
            GL15.glDeleteBuffers(id);
            id = 0;
        }
    }
}
