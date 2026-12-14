package net.coderbot.iris.gl;

import net.minecraft.client.renderer.GlStateManager;
import net.coderbot.iris.Iris;
import net.coderbot.iris.gl.sampler.SamplerLimits;
import net.coderbot.iris.gl.state.GlStateManagerHelper;
import net.coderbot.iris.vendored.joml.Vector3i;
import net.minecraft.client.renderer.OpenGlHelper;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.*;
import net.coderbot.iris.compat.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;

/**
 * This class is responsible for abstracting calls to OpenGL and asserting that calls are run on the render thread.
 */
public class IrisRenderSystem {
    private static DSAAccess dsaState;
    private static boolean hasMultibind;
    private static boolean supportsCompute;
    private static boolean supportsImageLoadStore;
    private static boolean supportsSSBO;
    private static boolean hasClearTexImageCore;
    private static boolean hasClearTexImageARB;

    // Reusable render-thread direct scratch buffers to eliminate per-frame off-heap allocations
    private static final IntBuffer SCRATCH_INT_1 = BufferUtils.createIntBuffer(1);
    private static final IntBuffer SCRATCH_INT_16 = BufferUtils.createIntBuffer(16);
    private static final FloatBuffer SCRATCH_FLOAT_16 = BufferUtils.createFloatBuffer(16);
    private static final ByteBuffer ZERO_BYTE_4 = BufferUtils.createByteBuffer(16);

    // Track non-2D texture targets (e.g. GL_TEXTURE_3D for 3D voxel images) and dirty units
    private static final it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap TEXTURE_TARGETS =
            new it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap();
    private static long dirtyUnitsMask = 0L;
    private static long non2DBoundUnitsMask = 0L;

    static {
        TEXTURE_TARGETS.defaultReturnValue(GL11.GL_TEXTURE_2D);
    }

    public static void initRenderer() {
        ContextCapabilities caps = GLContext.getCapabilities();
        if (caps.OpenGL45) {
            dsaState = new DSACore();
            Iris.logger.info("OpenGL 4.5 detected, enabling DSA.");
        } else if (caps.GL_ARB_direct_state_access) {
            dsaState = new DSAARB();
            Iris.logger.info("ARB_direct_state_access detected, enabling DSA.");
        } else {
            dsaState = new DSAUnsupported();
            Iris.logger.info("DSA support not detected.");
        }

        hasMultibind = caps.OpenGL45 || caps.GL_ARB_multi_bind;
        supportsCompute = supportsCompute();
        supportsImageLoadStore = supportsImageLoadStore();
        supportsSSBO = supportsSSBO();
        hasClearTexImageCore = caps.OpenGL44;
        hasClearTexImageARB = caps.GL_ARB_clear_texture;
    }

    public static void registerTextureTarget(int texture, int glTarget) {
        if (texture > 0) {
            if (glTarget == GL11.GL_TEXTURE_2D) {
                TEXTURE_TARGETS.remove(texture);
            } else {
                TEXTURE_TARGETS.put(texture, glTarget);
            }
        }
    }

    public static void unregisterTextureTarget(int texture) {
        if (texture > 0) {
            TEXTURE_TARGETS.remove(texture);
        }
    }

    public static int getTextureTarget(int texture) {
        return texture > 0 ? TEXTURE_TARGETS.get(texture) : GL11.GL_TEXTURE_2D;
    }

    public static void getIntegerv(int pname, int[] params) {
        //RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        GL11.glGetInteger(pname, directIntBuffer(params));
    }

    public static void getFloatv(int pname, float[] params) {
        //RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        GL11.glGetFloat(pname, directFloatBuffer(params));
    }

    public static void generateMipmaps(int texture, int mipmapTarget) {
        //RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        dsaState.generateMipmaps(texture, mipmapTarget);
    }

    public static void bindAttributeLocation(int program, int index, CharSequence name) {
        //RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        GL20.glBindAttribLocation(program, index, name);
    }

    public static void texImage2D(int texture, int target, int level, int internalformat, int width, int height, int border, int format, int type, @Nullable ByteBuffer pixels) {
        //RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        GlStateManager.bindTexture(texture);
        GL11.glTexImage2D(target, level, internalformat, width, height, border, format, type, pixels);
    }

    public static void uniformMatrix4fv(int location, boolean transpose, FloatBuffer matrix) {
        //RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        GL20.glUniformMatrix4(location, transpose, matrix);
    }

    public static void copyTexImage2D(int target, int level, int internalFormat, int x, int y, int width, int height, int border) {
        //RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        GL11.glCopyTexImage2D(target, level, internalFormat, x, y, width, height, border);
    }

    public static void uniform1f(int location, float v0) {
        //RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        GL20.glUniform1f(location, v0);
    }

    public static void uniform1i(int location, int v0) {
        //RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        GL20.glUniform1i(location, v0);
    }

    public static void uniform2f(int location, float v0, float v1) {
        //RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        GL20.glUniform2f(location, v0, v1);
    }

    public static void uniform2i(int location, int v0, int v1) {
        //RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        GL20.glUniform2i(location, v0, v1);
    }

    public static void uniform3f(int location, float v0, float v1, float v2) {
        //RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        GL20.glUniform3f(location, v0, v1, v2);
    }

    public static void uniform3i(int location, int v0, int v1, int v2) {
        GL20.glUniform3i(location, v0, v1, v2);
    }

    public static void uniform4f(int location, float v0, float v1, float v2, float v3) {
        //RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        GL20.glUniform4f(location, v0, v1, v2, v3);
    }

    public static void uniform4i(int location, int v0, int v1, int v2, int v3) {
        //RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        GL20.glUniform4i(location, v0, v1, v2, v3);
    }

    public static int getAttribLocation(int programId, String name) {
        //RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        return GL20.glGetAttribLocation(programId, name);
    }

    public static int getUniformLocation(int programId, String name) {
        //RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        return GL20.glGetUniformLocation(programId, name);
    }

    public static void texParameteriv(int texture, int target, int pname, int[] params) {
        //RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        dsaState.texParameteriv(texture, target, pname, params);
    }

    public static void copyTexSubImage2D(int destTexture, int target, int i, int i1, int i2, int i3, int i4, int width, int height) {
        dsaState.copyTexSubImage2D(destTexture, target, i, i1, i2, i3, i4, width, height);
    }

    public static void texParameteri(int texture, int target, int pname, int param) {
        //RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        dsaState.texParameteri(texture, target, pname, param);
    }

    public static void texParameterf(int texture, int target, int pname, float param) {
        //RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        dsaState.texParameterf(texture, target, pname, param);
    }

    public static String getProgramInfoLog(int program) {
        //RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        return GL20.glGetProgramInfoLog(program, GL20.GL_INFO_LOG_LENGTH);
    }

    public static String getShaderInfoLog(int shader) {
        //RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        return GL20.glGetShaderInfoLog(shader, GL20.GL_INFO_LOG_LENGTH);
    }

    public static void drawBuffers(int framebuffer, int[] buffers) {
        //RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        dsaState.drawBuffers(framebuffer, buffers);
    }

    public static void readBuffer(int framebuffer, int buffer) {
        //RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        dsaState.readBuffer(framebuffer, buffer);
    }

    private static IntBuffer singleton(int val){
        SCRATCH_INT_1.clear();
        SCRATCH_INT_1.put(val).flip();
        return SCRATCH_INT_1;
    }

    /**
     * Populates a direct IntBuffer from an int array, reusing a static scratch buffer for <= 16 elements.
     */
    private static IntBuffer directIntBuffer(int[] values) {
        if (values.length <= 16) {
            SCRATCH_INT_16.clear();
            SCRATCH_INT_16.put(values).flip();
            return SCRATCH_INT_16;
        }
        IntBuffer buf = BufferUtils.createIntBuffer(values.length);
        buf.put(values).flip();
        return buf;
    }

    /**
     * Populates a direct FloatBuffer from a float array, reusing a static scratch buffer for <= 16 elements.
     */
    private static java.nio.FloatBuffer directFloatBuffer(float[] values) {
        if (values.length <= 16) {
            SCRATCH_FLOAT_16.clear();
            SCRATCH_FLOAT_16.put(values).flip();
            return SCRATCH_FLOAT_16;
        }
        java.nio.FloatBuffer buf = BufferUtils.createFloatBuffer(values.length);
        buf.put(values).flip();
        return buf;
    }

    public static String getActiveUniform(int program, int index, int maxLength, IntBuffer sizeBuffer, IntBuffer typeBuffer) {
        //RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);

        // In LWJGL2, glGetActiveUniform has a different signature
        // We use the version that returns the name directly and fills size/type
        IntBuffer lengthBuffer = BufferUtils.createIntBuffer(1);
        ByteBuffer nameBuffer = BufferUtils.createByteBuffer(maxLength);

        GL20.glGetActiveUniform(program, index, lengthBuffer, sizeBuffer, typeBuffer, nameBuffer);

        int nameLength = lengthBuffer.get(0);
        byte[] nameBytes = new byte[nameLength];
        nameBuffer.get(nameBytes);
        return new String(nameBytes);
    }

    public static void readPixels(int x, int y, int width, int height, int format, int type, float[] pixels) {
        //RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        GL11.glReadPixels(x, y, width, height, format, type, directFloatBuffer(pixels));
    }

    public static void bufferData(int target, float[] data, int usage) {
        //RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        GL15.glBufferData(target, directFloatBuffer(data), usage);
    }

    public static int bufferStorage(int target, float[] data, int usage) {
        //RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        return dsaState.bufferStorage(target, data, usage);
    }

    public static void vertexAttrib4f(int index, float v0, float v1, float v2, float v3) {
        //RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        GL20.glVertexAttrib4f(index, v0, v1, v2, v3);
    }

    public static void detachShader(int program, int shader) {
        //RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        GL20.glDetachShader(program, shader);
    }

    public static void framebufferTexture2D(int fb, int fbtarget, int attachment, int target, int texture, int levels) {
        dsaState.framebufferTexture2D(fb, fbtarget, attachment, target, texture, levels);
    }

    public static int getTexParameteri(int texture, int target, int pname) {
        //RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        return dsaState.getTexParameteri(texture, target, pname);
    }

    public static void bindImageTexture(int unit, int texture, int level, boolean layered, int layer, int access, int format) {
        ContextCapabilities caps = GLContext.getCapabilities();
        if (caps.OpenGL42) {
            GL42.glBindImageTexture(unit, texture, level, layered, layer, access, format);
        } else if (caps.GL_ARB_shader_image_load_store) {
            ARBShaderImageLoadStore.glBindImageTexture(unit, texture, level, layered, layer, access, format);
        } else {
            EXTShaderImageLoadStore.glBindImageTextureEXT(unit, texture, level, layered, layer, access, format);
        }
    }

    public static int getMaxImageUnits() {
        ContextCapabilities caps = GLContext.getCapabilities();
        if (caps.OpenGL42) {
            return GlStateManager.glGetInteger(GL42.GL_MAX_IMAGE_UNITS);
        } else if (caps.GL_ARB_shader_image_load_store) {
            return GlStateManager.glGetInteger(ARBShaderImageLoadStore.GL_MAX_IMAGE_UNITS);
        } else if (caps.GL_EXT_shader_image_load_store) {
            return GlStateManager.glGetInteger(EXTShaderImageLoadStore.GL_MAX_IMAGE_UNITS_EXT);
        } else {
            return 0;
        }
    }

    public static boolean supportsImageLoadStore() {
        ContextCapabilities caps = GLContext.getCapabilities();
        return caps.OpenGL42 || caps.GL_ARB_shader_image_load_store || caps.GL_EXT_shader_image_load_store;
    }

    public static boolean supportsSSBO() {
        ContextCapabilities caps = GLContext.getCapabilities();
        return caps.OpenGL43 || caps.GL_ARB_shader_storage_buffer_object;
    }

    public static void clearTexImage(int texture, int glTarget, int level, int format, int pixelType,
                                     int width, int height, int depth) {
        if (hasClearTexImageCore) {
            GL44.glClearTexImage(texture, level, format, pixelType, (ByteBuffer) null);
        } else if (hasClearTexImageARB) {
            ARBClearTexture.glClearTexImage(texture, level, format, pixelType, (ByteBuffer) null);
        } else {
            // Fallback: re-specify empty zeroed buffer
            int bytesPerPixel = 16;
            long totalBytes = (long) width * (long) Math.max(1, height) * (long) Math.max(1, depth) * bytesPerPixel;
            if (totalBytes <= 64L * 1024L * 1024L) {
                ByteBuffer zeros = BufferUtils.createByteBuffer((int) totalBytes);
                GL11.glBindTexture(glTarget, texture);
                if (glTarget == GL12.GL_TEXTURE_3D) {
                    GL12.glTexSubImage3D(glTarget, level, 0, 0, 0, width, height, depth, format, pixelType, zeros);
                } else if (glTarget == GL11.GL_TEXTURE_1D) {
                    GL11.glTexSubImage1D(glTarget, level, 0, width, format, pixelType, zeros);
                } else {
                    GL11.glTexSubImage2D(glTarget, level, 0, 0, width, height, format, pixelType, zeros);
                }
                GL11.glBindTexture(glTarget, 0);
            }
        }
    }

    public static void allocateAndClearSSBO(int index, int bufferId, long size) {
        ContextCapabilities caps = GLContext.getCapabilities();
        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, bufferId);
        if (caps.OpenGL44) {
            GL44.glBufferStorage(GL43.GL_SHADER_STORAGE_BUFFER, size, 0);
        } else if (caps.GL_ARB_buffer_storage) {
            ARBBufferStorage.glBufferStorage(GL43.GL_SHADER_STORAGE_BUFFER, size, 0);
        } else {
            GL15.glBufferData(GL43.GL_SHADER_STORAGE_BUFFER, size, GL15.GL_DYNAMIC_DRAW);
        }
        ZERO_BYTE_4.clear();
        ZERO_BYTE_4.putInt(0, 0);
        ZERO_BYTE_4.limit(1);
        if (caps.OpenGL43) {
            GL43.glClearBufferSubData(GL43.GL_SHADER_STORAGE_BUFFER, GL30.GL_R8, 0, size,
                    GL11.GL_RED, GL11.GL_UNSIGNED_BYTE, ZERO_BYTE_4);
        } else if (caps.GL_ARB_clear_buffer_object) {
            ARBClearBufferObject.glClearBufferSubData(GL43.GL_SHADER_STORAGE_BUFFER, GL30.GL_R8, 0, size,
                    GL11.GL_RED, GL11.GL_UNSIGNED_BYTE, ZERO_BYTE_4);
        }
        GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, index, bufferId);
    }

    public static void getProgramiv(int program, int value, int[] storage) {
        GL20.glGetProgram(program, value, directIntBuffer(storage));
    }

    public static void dispatchCompute(int workX, int workY, int workZ) {
        GL43.glDispatchCompute(workX, workY, workZ);
    }

    public static void dispatchCompute(Vector3i workGroups) {
        GL43.glDispatchCompute(workGroups.x, workGroups.y, workGroups.z);
    }

    public static void memoryBarrier(int barriers) {
        if (supportsCompute) {
            GL42.glMemoryBarrier(barriers);
        }
    }

    public static boolean supportsBufferBlending() {
        return GLContext.getCapabilities().GL_ARB_draw_buffers_blend || GLContext.getCapabilities().OpenGL40;
    }

    public static void disableBufferBlend(int buffer) {
        if (!supportsBufferBlending()) {
            GlStateManager.disableBlend();
            return;
        }
        GL30.glDisablei(GL11.GL_BLEND, buffer);
    }

    public static void enableBufferBlend(int buffer) {
        if (!supportsBufferBlending()) {
            GlStateManager.enableBlend();
            return;
        }
        GL30.glEnablei(GL11.GL_BLEND, buffer);
    }

    public static void blendFuncSeparatei(int buffer, int srcRGB, int dstRGB, int srcAlpha, int dstAlpha) {
        if (!supportsBufferBlending()) {
            GlStateManager.tryBlendFuncSeparate(srcRGB, dstRGB, srcAlpha, dstAlpha);
            return;
        }
        GL40.glBlendFuncSeparatei(buffer, srcRGB, dstRGB, srcAlpha, dstAlpha);
    }

    public static void bindTextureToUnit(int unit, int texture) {
        if (unit >= 0 && unit < 64) {
            if (texture != 0) {
                dirtyUnitsMask |= (1L << unit);
                if (getTextureTarget(texture) != GL11.GL_TEXTURE_2D) {
                    non2DBoundUnitsMask |= (1L << unit);
                }
            }
        }
        dsaState.bindTextureToUnit(unit, texture);
    }

    /**
     * Fast mid-frame unbind for composite/prepare/deferred passes: only unbinds texture units
     * that were actually bound since the last unbind, avoiding 32+ redundant GL calls per stage.
     */
    public static void unbindDirtyTextures() {
        if (dsaState == null) {
            return;
        }
        long mask = dirtyUnitsMask;
        int maxUnits = Math.min(64, SamplerLimits.get().getMaxTextureUnits());
        for (int i = 0; i < maxUnits; i++) {
            long bit = 1L << i;
            if ((mask & bit) == 0L && i >= 3) {
                continue;
            }
            if (i < 8) {
                GlStateManager.setActiveTexture(GL13.GL_TEXTURE0 + i);
                GlStateManager.bindTexture(0);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
                if ((non2DBoundUnitsMask & bit) != 0L) {
                    GL11.glBindTexture(GL12.GL_TEXTURE_3D, 0);
                    GL11.glBindTexture(GL11.GL_TEXTURE_1D, 0);
                }
            } else {
                dsaState.bindTextureToUnit(i, 0);
                if ((non2DBoundUnitsMask & bit) != 0L) {
                    OpenGlHelper.setActiveTexture(GL13.GL_TEXTURE0 + i);
                    GL11.glBindTexture(GL12.GL_TEXTURE_3D, 0);
                    GL11.glBindTexture(GL11.GL_TEXTURE_1D, 0);
                }
            }
        }
        dirtyUnitsMask = 0L;
        non2DBoundUnitsMask = 0L;
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
    }

    /**
     * Unbinds all texture units up to the hardware limit while keeping Minecraft 1.12.2's
     * GlStateManager 8-unit cache (both textureName and fixed-function GL_TEXTURE_2D enable
     * state on secondary units 1..7) completely synchronized with OpenGL.
     *
     * Without disabling GL_TEXTURE_2D on secondary units 1..7 and updating GlStateManager
     * per-unit, mods that enabled GL_TEXTURE_2D on units 2..4 while shaders were off cause
     * fixed-function HUD/GUI/text/overlay draws to multiply against shader render targets.
     */
    public static void unbindAllTextures() {
        if (dsaState == null) {
            return;
        }
        int maxUnits = SamplerLimits.get().getMaxTextureUnits();
        for (int i = 0; i < maxUnits; i++) {
            long bit = i < 64 ? (1L << i) : 0L;
            if (i < 8) {
                GlStateManager.setActiveTexture(GL13.GL_TEXTURE0 + i);
                if (i > 0) {
                    GlStateManager.disableTexture2D();
                }
                GlStateManager.bindTexture(0);
                // Force raw unbind as well in case GlStateManager's cache was already 0 while GL was non-zero
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
                if ((non2DBoundUnitsMask & bit) != 0L) {
                    GL11.glBindTexture(GL12.GL_TEXTURE_3D, 0);
                    GL11.glBindTexture(GL11.GL_TEXTURE_1D, 0);
                }
            } else if (bit == 0L || (dirtyUnitsMask & bit) != 0L || (non2DBoundUnitsMask & bit) != 0L) {
                OpenGlHelper.setActiveTexture(GL13.GL_TEXTURE0 + i);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
                if ((non2DBoundUnitsMask & bit) != 0L) {
                    GL11.glBindTexture(GL12.GL_TEXTURE_3D, 0);
                    GL11.glBindTexture(GL11.GL_TEXTURE_1D, 0);
                }
            }
        }
        dirtyUnitsMask = 0L;
        non2DBoundUnitsMask = 0L;
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
    }

    // These functions are deprecated and unavailable in the core profile.

    @Deprecated
    public static void setupProjectionMatrix(float[] matrix) {
        //RenderSystem.assertThread(RenderSystem::isOnRenderThreadOrInit);
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.pushMatrix();
        GL11.glLoadMatrix(directFloatBuffer(matrix));
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
    }

    @Deprecated
    public static void restoreProjectionMatrix() {
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.popMatrix();
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
    }

    public static void blitFramebuffer(int source, int dest, int offsetX, int offsetY, int width, int height, int offsetX2, int offsetY2, int width2, int height2, int bufferChoice, int filter) {
        dsaState.blitFramebuffer(source, dest, offsetX, offsetY, width, height, offsetX2, offsetY2, width2, height2, bufferChoice, filter);
    }

    public static int createFramebuffer() {
        return dsaState.createFramebuffer();
    }

    public static int createTexture(int target) {
        return dsaState.createTexture(target);
    }

    public static boolean supportsCompute() {
        return GLContext.getCapabilities().OpenGL43 || GLContext.getCapabilities().GL_ARB_compute_shader;
    }

    public interface DSAAccess {
        void generateMipmaps(int texture, int target);

        void texParameteri(int texture, int target, int pname, int param);

        void texParameterf(int texture, int target, int pname, float param);

        void texParameteriv(int texture, int target, int pname, int[] params);

        void readBuffer(int framebuffer, int buffer);

        void drawBuffers(int framebuffer, int[] buffers);

        int getTexParameteri(int texture, int target, int pname);

        void copyTexSubImage2D(int destTexture, int target, int i, int i1, int i2, int i3, int i4, int width, int height);

        void bindTextureToUnit(int unit, int texture);

        int bufferStorage(int target, float[] data, int usage);

        void blitFramebuffer(int source, int dest, int offsetX, int offsetY, int width, int height, int offsetX2, int offsetY2, int width2, int height2, int bufferChoice, int filter);

        void framebufferTexture2D(int fb, int fbtarget, int attachment, int target, int texture, int levels);

        int createFramebuffer();

        int createTexture(int target);
    }

    public static class DSACore extends DSAARB {

    }

    public static class DSAARB extends DSAUnsupported {

        @Override
        public void generateMipmaps(int texture, int target) {
            ARBDirectStateAccess.glGenerateTextureMipmap(texture);
        }

        @Override
        public void texParameteri(int texture, int target, int pname, int param) {
            ARBDirectStateAccess.glTextureParameteri(texture, pname, param);
        }

        @Override
        public void texParameterf(int texture, int target, int pname, float param) {
            ARBDirectStateAccess.glTextureParameterf(texture, pname, param);
        }

        @Override
        public void texParameteriv(int texture, int target, int pname, int[] params) {
            ARBDirectStateAccess.glTextureParameter(texture, pname, directIntBuffer(params));
        }

        @Override
        public void readBuffer(int framebuffer, int buffer) {
            ARBDirectStateAccess.glNamedFramebufferReadBuffer(framebuffer, buffer);
        }

        @Override
        public void drawBuffers(int framebuffer, int[] buffers) {
            ARBDirectStateAccess.glNamedFramebufferDrawBuffers(framebuffer, directIntBuffer(buffers));
        }

        @Override
        public int getTexParameteri(int texture, int target, int pname) {
            return ARBDirectStateAccess.glGetTextureParameteri(texture, pname);
        }

        @Override
        public void copyTexSubImage2D(int destTexture, int target, int i, int i1, int i2, int i3, int i4, int width, int height) {
            ARBDirectStateAccess.glCopyTextureSubImage2D(destTexture, i, i1, i2, i3, i4, width, height);
        }

        @Override
        public void bindTextureToUnit(int unit, int texture) {
            ARBDirectStateAccess.glBindTextureUnit(unit, texture);

            // Manually fix GLStateManager bindings for units 0..7
            GlStateManagerHelper.setTextureName(unit, texture);
        }

        @Override
        public int bufferStorage(int target, float[] data, int usage) {
            int buffer = GL45.glCreateBuffers();
            GL45.glNamedBufferData(buffer, directFloatBuffer(data), usage);
            return buffer;
        }

        @Override
        public void blitFramebuffer(int source, int dest, int offsetX, int offsetY, int width, int height, int offsetX2, int offsetY2, int width2, int height2, int bufferChoice, int filter) {
            ARBDirectStateAccess.glBlitNamedFramebuffer(source, dest, offsetX, offsetY, width, height, offsetX2, offsetY2, width2, height2, bufferChoice, filter);
        }

        @Override
        public void framebufferTexture2D(int fb, int fbtarget, int attachment, int target, int texture, int levels) {
            ARBDirectStateAccess.glNamedFramebufferTexture(fb, attachment, texture, levels);
        }

        @Override
        public int createFramebuffer() {
            return ARBDirectStateAccess.glCreateFramebuffers();
        }

        @Override
        public int createTexture(int target) {
            return ARBDirectStateAccess.glCreateTextures(target);
        }
    }

	/*
	public static void bindTextures(int startingTexture, int[] bindings) {
		if (hasMultibind) {
			ARBMultiBind.glBindTextures(startingTexture, bindings);
		} else if (dsaState != DSAState.NONE) {
			for (int binding : bindings) {
				ARBDirectStateAccess.glBindTextureUnit(startingTexture, binding);
				startingTexture++;
			}
		} else {
			for (int binding : bindings) {
				GlStateManager._activeTexture(startingTexture);
				GlStateManager._bindTexture(binding);
				startingTexture++;
			}
		}
	}
	 */

    public static class DSAUnsupported implements DSAAccess {
        @Override
        public void generateMipmaps(int texture, int target) {
            GlStateManager.bindTexture(texture);
            if (GLContext.getCapabilities().OpenGL30) {
                GL30.glGenerateMipmap(target);
            } else {
                EXTFramebufferObject.glGenerateMipmapEXT(target);
            }
        }

        @Override
        public void texParameteri(int texture, int target, int pname, int param) {
            GlStateManager.bindTexture(texture);
            GL11.glTexParameteri(target, pname, param);
        }

        @Override
        public void texParameterf(int texture, int target, int pname, float param) {
            GlStateManager.bindTexture(texture);
            GL11.glTexParameterf(target, pname, param);
        }

        @Override
        public void texParameteriv(int texture, int target, int pname, int[] params) {
            GlStateManager.bindTexture(texture);
            GL11.glTexParameter(target, pname, directIntBuffer(params));
        }

        @Override
        public void readBuffer(int framebuffer, int buffer) {
            OpenGlHelper.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
            GL11.glReadBuffer(buffer);
        }

        @Override
        public void drawBuffers(int framebuffer, int[] buffers) {
            OpenGlHelper.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
            GL20.glDrawBuffers(directIntBuffer(buffers));
        }

        @Override
        public int getTexParameteri(int texture, int target, int pname) {
            GlStateManager.bindTexture(texture);
            return GL11.glGetTexParameteri(target, pname);
        }

        @Override
        public void copyTexSubImage2D(int destTexture, int target, int i, int i1, int i2, int i3, int i4, int width, int height) {
            int previous = GlStateManagerHelper.getTextureName(GlStateManagerHelper.getActiveTexture());
            GlStateManager.bindTexture(destTexture);
            GL11.glCopyTexSubImage2D(target, i, i1, i2, i3, i4, width, height);
            GlStateManager.bindTexture(previous);
        }

        @Override
        public void bindTextureToUnit(int unit, int texture) {
            int prevUnit = GlStateManagerHelper.getActiveTexture();
            int glTarget = getTextureTarget(texture);
            if (unit >= 0 && unit < 8 && glTarget == GL11.GL_TEXTURE_2D) {
                GlStateManager.setActiveTexture(GL13.GL_TEXTURE0 + unit);
                GlStateManager.bindTexture(texture);
                if (texture == 0) {
                    GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
                }
            } else {
                OpenGlHelper.setActiveTexture(GL13.GL_TEXTURE0 + unit);
                GL11.glBindTexture(glTarget, texture);
                if (unit >= 0 && unit < 8 && glTarget == GL11.GL_TEXTURE_2D) {
                    GlStateManagerHelper.setTextureName(unit, texture);
                }
            }
            if (prevUnit != unit) {
                if (prevUnit >= 0 && prevUnit < 8) {
                    GlStateManager.setActiveTexture(GL13.GL_TEXTURE0 + prevUnit);
                } else if (prevUnit >= 8) {
                    OpenGlHelper.setActiveTexture(GL13.GL_TEXTURE0 + prevUnit);
                }
            }
        }

        @Override
        public int bufferStorage(int target, float[] data, int usage) {
            int buffer = OpenGlHelper.glGenBuffers();
            OpenGlHelper.glBindBuffer(target, buffer);
            bufferData(target, data, usage);
            OpenGlHelper.glBindBuffer(target, 0);

            return buffer;
        }

        @Override
        public void blitFramebuffer(int source, int dest, int offsetX, int offsetY, int width, int height, int offsetX2, int offsetY2, int width2, int height2, int bufferChoice, int filter) {
            OpenGlHelper.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, source);
            OpenGlHelper.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, dest);
            if (GLContext.getCapabilities().OpenGL30) {
                GL30.glBlitFramebuffer(offsetX, offsetY, width, height, offsetX2, offsetY2, width2, height2, bufferChoice, filter);
            } else {
                EXTFramebufferBlit.glBlitFramebufferEXT(offsetX, offsetY, width, height, offsetX2, offsetY2, width2, height2, bufferChoice, filter);
            }
        }

        @Override
        public void framebufferTexture2D(int fb, int fbtarget, int attachment, int target, int texture, int levels) {
            OpenGlHelper.glBindFramebuffer(fbtarget, fb);
            OpenGlHelper.glFramebufferTexture2D(fbtarget, attachment, target, texture, levels);
        }

        @Override
        public int createFramebuffer() {
            int framebuffer = OpenGlHelper.glGenFramebuffers();
            OpenGlHelper.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
            return framebuffer;
        }

        @Override
        public int createTexture(int target) {
            int texture = GlStateManager.generateTexture();
            GlStateManager.bindTexture(texture);
            return texture;
        }
    }
}
