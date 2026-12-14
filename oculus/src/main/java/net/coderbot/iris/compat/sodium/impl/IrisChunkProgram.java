package net.coderbot.iris.compat.sodium.impl;

import me.jellysquid.mods.sodium.client.gl.device.RenderDevice;
import me.jellysquid.mods.sodium.client.gl.shader.GlProgram;
import me.jellysquid.mods.sodium.client.render.GameRendererContext;
import net.coderbot.iris.gl.program.ProgramImages;
import net.coderbot.iris.gl.program.ProgramSamplers;
import net.coderbot.iris.gl.program.ProgramUniforms;
import net.coderbot.iris.pipeline.ShadowRenderer;
import net.coderbot.iris.uniforms.CapturedRenderingState;
import net.coderbot.iris.vendored.joml.Matrix4f;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

import java.nio.FloatBuffer;

/**
 * A shader program for terrain rendering that uses Iris's patched gbuffer shaders.
 * Extends GlProgram directly (not ChunkProgram) to avoid requiring Sodium-specific
 * uniforms that may be optimized away in the Iris-patched shader.
 */
public class IrisChunkProgram extends GlProgram {
    private static final FloatBuffer MATRIX_BUFFER = BufferUtils.createFloatBuffer(16);
    private static final FloatBuffer IDENTITY_BUFFER = BufferUtils.createFloatBuffer(16);
    private static final ResourceLocation LIGHTMAP_LOCATION = new ResourceLocation("dynamic/lightmap_1");

    static {
        new Matrix4f().identity().get(IDENTITY_BUFFER);
        IDENTITY_BUFFER.rewind();
    }

    private final int uModelViewProjectionMatrix;
    private final int uModelScale;
    private final int uTextureScale;
    private final int uBlockTex;
    private final int uLightTex;
    // "Externally managed" uniforms
    private final int uIrisModelViewMatrix;
    private final int uIrisNormalMatrix;
    private final int uIrisLightmapTextureMatrix;
    @Nullable
    private final ProgramUniforms irisUniforms;
    @Nullable
    private final ProgramSamplers irisSamplers;
    @Nullable
    private final ProgramImages irisImages;
    private final boolean isShadowPass;

    public IrisChunkProgram(RenderDevice owner, ResourceLocation name, int handle,
                            @Nullable ProgramUniforms irisUniforms, @Nullable ProgramSamplers irisSamplers) {
        this(owner, name, handle, irisUniforms, irisSamplers, null, false);
    }

    public IrisChunkProgram(RenderDevice owner, ResourceLocation name, int handle,
                            @Nullable ProgramUniforms irisUniforms, @Nullable ProgramSamplers irisSamplers,
                            @Nullable ProgramImages irisImages, boolean isShadowPass) {
        super(owner, name, handle);

        this.uModelViewProjectionMatrix = GL20.glGetUniformLocation(handle, "u_ModelViewProjectionMatrix");
        this.uBlockTex = GL20.glGetUniformLocation(handle, "u_BlockTex");
        this.uLightTex = GL20.glGetUniformLocation(handle, "u_LightTex");
        this.uModelScale = GL20.glGetUniformLocation(handle, "u_ModelScale");
        this.uTextureScale = GL20.glGetUniformLocation(handle, "u_TextureScale");
        this.uIrisModelViewMatrix = GL20.glGetUniformLocation(handle, "iris_ModelViewMatrix");
        this.uIrisNormalMatrix = GL20.glGetUniformLocation(handle, "iris_NormalMatrix");
        this.uIrisLightmapTextureMatrix = GL20.glGetUniformLocation(handle, "iris_LightmapTextureMatrix");

        this.irisUniforms = irisUniforms;
        this.irisSamplers = irisSamplers;
        this.irisImages = irisImages;
        this.isShadowPass = isShadowPass;
    }

    public void setup(float modelScale, float textureScale) {
        // 0. Explicitly bind the block atlas (unit 0) and lightmap (unit 1).
        // Use GlStateManager.setActiveTexture so GlStateManager's per-unit cache stays synchronized.
        Minecraft mc = Minecraft.getMinecraft();
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
        mc.getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        GlStateManager.setActiveTexture(OpenGlHelper.lightmapTexUnit);
        mc.renderEngine.bindTexture(LIGHTMAP_LOCATION);
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);

        // 1. Run Iris uniform/sampler/image updates (including voxel_img / wsr_img / puddle_img)
        if (irisUniforms != null) {
            irisUniforms.update();
        }
        if (irisSamplers != null) {
            irisSamplers.update();
        }
        if (irisImages != null) {
            irisImages.update();
        }

        // 2. Set Sodium-specific uniforms
        if (uBlockTex >= 0) GL20.glUniform1i(uBlockTex, 0);
        if (uLightTex >= 0) GL20.glUniform1i(uLightTex, 1);
        if (uModelScale >= 0) GL20.glUniform3f(uModelScale, modelScale, modelScale, modelScale);
        if (uTextureScale >= 0) GL20.glUniform2f(uTextureScale, textureScale, textureScale);
        if (uModelViewProjectionMatrix >= 0) {
            GL20.glUniformMatrix4(uModelViewProjectionMatrix, false,
                    GameRendererContext.getModelViewProjectionMatrix());
        }

        // 3. Override externally-managed matrices directly from captured JOML matrices
        // (avoids synchronous GL11.glGetFloat driver stalls on every terrain render pass).
        if (uIrisModelViewMatrix >= 0 || uIrisNormalMatrix >= 0) {
            Matrix4f mv = (isShadowPass || ShadowRenderer.ACTIVE)
                    ? ShadowRenderer.MODELVIEW
                    : CapturedRenderingState.INSTANCE.getGbufferModelView();
            MATRIX_BUFFER.clear();
            if (mv != null) {
                mv.get(MATRIX_BUFFER);
            } else {
                GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, MATRIX_BUFFER);
            }
            MATRIX_BUFFER.rewind();
            if (uIrisModelViewMatrix >= 0) {
                GL20.glUniformMatrix4(uIrisModelViewMatrix, false, MATRIX_BUFFER);
                MATRIX_BUFFER.rewind();
            }
            if (uIrisNormalMatrix >= 0) {
                GL20.glUniformMatrix4(uIrisNormalMatrix, false, MATRIX_BUFFER);
            }
        }

        // Override iris_LightmapTextureMatrix with pre-computed identity buffer.
        if (uIrisLightmapTextureMatrix >= 0) {
            IDENTITY_BUFFER.rewind();
            GL20.glUniformMatrix4(uIrisLightmapTextureMatrix, false, IDENTITY_BUFFER);
        }
    }
}
