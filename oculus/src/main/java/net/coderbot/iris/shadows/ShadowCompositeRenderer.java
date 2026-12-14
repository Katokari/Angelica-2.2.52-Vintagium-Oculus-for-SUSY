package net.coderbot.iris.shadows;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import net.coderbot.iris.gl.IrisRenderSystem;
import net.coderbot.iris.gl.framebuffer.GlFramebuffer;
import net.coderbot.iris.gl.image.GlImage;
import net.coderbot.iris.gl.program.ComputeProgram;
import net.coderbot.iris.gl.program.Program;
import net.coderbot.iris.gl.program.ProgramBuilder;
import net.coderbot.iris.gl.program.ProgramSamplers;
import net.coderbot.iris.gl.program.ProgramUniforms;
import net.coderbot.iris.pipeline.PatchedShaderPrinter;
import net.coderbot.iris.pipeline.transform.PatchShaderType;
import net.coderbot.iris.pipeline.transform.TransformPatcher;
import net.coderbot.iris.postprocess.FullScreenQuadRenderer;
import net.coderbot.iris.samplers.IrisImages;
import net.coderbot.iris.samplers.IrisSamplers;
import net.coderbot.iris.shaderpack.ComputeSource;
import net.coderbot.iris.shaderpack.PackDirectives;
import net.coderbot.iris.shaderpack.ProgramDirectives;
import net.coderbot.iris.shaderpack.ProgramSource;
import net.coderbot.iris.uniforms.CommonUniforms;
import net.coderbot.iris.uniforms.FrameUpdateNotifier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL42;
import org.lwjgl.opengl.GL43;

import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.IntSupplier;

public class ShadowCompositeRenderer {
    private static final int FULL_COMPUTE_BARRIER =
            GL42.GL_SHADER_IMAGE_ACCESS_BARRIER_BIT
                    | GL42.GL_TEXTURE_FETCH_BARRIER_BIT
                    | GL43.GL_SHADER_STORAGE_BARRIER_BIT;

    private final ShadowRenderTargets renderTargets;
    private final ImmutableList<Pass> passes;
    private final IntSupplier noiseTexture;
    private final FrameUpdateNotifier updateNotifier;
    private final Object2ObjectMap<String, IntSupplier> customTextureIds;
    private final Set<GlImage> customImages;
    private final Object2ObjectMap<String, IntSupplier> irisCustomTextures;

    public ShadowCompositeRenderer(PackDirectives packDirectives,
                                   ProgramSource[] sources,
                                   ComputeSource[][] computes,
                                   ShadowRenderTargets renderTargets,
                                   IntSupplier noiseTexture,
                                   FrameUpdateNotifier updateNotifier,
                                   Object2ObjectMap<String, IntSupplier> customTextureIds,
                                   Set<GlImage> customImages,
                                   Object2ObjectMap<String, IntSupplier> irisCustomTextures) {
        this.renderTargets = renderTargets;
        this.noiseTexture = noiseTexture;
        this.updateNotifier = updateNotifier;
        this.customTextureIds = customTextureIds;
        this.customImages = customImages;
        this.irisCustomTextures = irisCustomTextures;

        ImmutableList.Builder<Pass> passesBuilder = ImmutableList.builder();
        ImmutableSet<Integer> emptyFlipped = ImmutableSet.of();

        for (int i = 0; i < sources.length; i++) {
            ProgramSource source = sources[i];
            ComputeSource[] stageComputes = (computes != null && i < computes.length) ? computes[i] : null;

            if (source == null || !source.isValid()) {
                if (hasValidCompute(stageComputes)) {
                    ComputeOnlyPass pass = new ComputeOnlyPass();
                    pass.computes = createComputes(stageComputes, emptyFlipped);
                    passesBuilder.add(pass);
                }
                continue;
            }

            Pass pass = new Pass();
            ProgramDirectives directives = source.getDirectives();
            pass.program = createProgram(source, emptyFlipped);
            pass.computes = hasValidCompute(stageComputes)
                    ? createComputes(stageComputes, emptyFlipped)
                    : new ComputeProgram[0];
            int[] drawBuffers = directives.getDrawBuffers();
            pass.framebuffer = renderTargets.createFramebufferWritingToMain(drawBuffers);
            pass.viewportScale = directives.getViewportScale();
            passesBuilder.add(pass);
        }

        this.passes = passesBuilder.build();
        OpenGlHelper.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, 0);
    }

    private static boolean hasValidCompute(ComputeSource[] sources) {
        if (sources == null) {
            return false;
        }
        for (ComputeSource src : sources) {
            if (src != null && src.getSource().isPresent()) {
                return true;
            }
        }
        return false;
    }

    public boolean hasPasses() {
        return !passes.isEmpty();
    }

    public void renderAll() {
        if (passes.isEmpty()) {
            return;
        }

        // Ensure voxelization imageStore / SSBO writes from shadow.vsh are visible to shadowcomp
        IrisRenderSystem.memoryBarrier(FULL_COMPUTE_BARRIER);

        GlStateManager.disableBlend();
        GlStateManager.disableAlpha();

        Minecraft mc = Minecraft.getMinecraft();
        boolean quadBegun = false;

        for (Pass renderPass : passes) {
            boolean ranCompute = false;
            for (ComputeProgram computeProgram : renderPass.computes) {
                if (computeProgram != null) {
                    ranCompute = true;
                    computeProgram.dispatch(mc.displayWidth, mc.displayHeight);
                }
            }

            if (ranCompute) {
                IrisRenderSystem.memoryBarrier(FULL_COMPUTE_BARRIER);
            }

            Program.unbind();

            if (renderPass instanceof ComputeOnlyPass) {
                continue;
            }

            if (!quadBegun) {
                FullScreenQuadRenderer.INSTANCE.begin();
                quadBegun = true;
            }

            int scaledRes = Math.max(1, (int) (renderTargets.getResolution() * renderPass.viewportScale));
            GlStateManager.viewport(0, 0, scaledRes, scaledRes);
            renderPass.framebuffer.bind();
            renderPass.program.use();
            FullScreenQuadRenderer.INSTANCE.renderQuad();
        }

        if (quadBegun) {
            FullScreenQuadRenderer.end();
        }

        OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, 0);
        GlStateManager.viewport(0, 0, mc.displayWidth, mc.displayHeight);
        ProgramUniforms.clearActiveUniforms();
        ProgramSamplers.clearActiveSamplers();
        GL20.glUseProgram(0);
        IrisRenderSystem.unbindDirtyTextures();
    }

    private Program createProgram(ProgramSource source, ImmutableSet<Integer> flippedAtLeastOnceSnapshot) {
        Map<PatchShaderType, String> transformed = TransformPatcher.patchComposite(
                source.getVertexSource().orElseThrow(NullPointerException::new),
                source.getGeometrySource().orElse(null),
                source.getFragmentSource().orElseThrow(NullPointerException::new));
        String vertex = transformed.get(PatchShaderType.VERTEX);
        String geometry = transformed.get(PatchShaderType.GEOMETRY);
        String fragment = transformed.get(PatchShaderType.FRAGMENT);
        PatchedShaderPrinter.debugPatchedShaders(source.getName(), vertex, geometry, fragment);

        ProgramBuilder builder = ProgramBuilder.begin(source.getName(), vertex, geometry, fragment,
                IrisSamplers.COMPOSITE_RESERVED_TEXTURE_UNITS);

        ProgramSamplers.CustomTextureSamplerInterceptor interceptor =
                ProgramSamplers.customTextureSamplerInterceptor(builder, customTextureIds, flippedAtLeastOnceSnapshot);

        CommonUniforms.addCommonUniforms(builder, source.getParent().getPack().getIdMap(),
                source.getParent().getPackDirectives(), updateNotifier);
        IrisSamplers.addNoiseSampler(interceptor, noiseTexture);
        IrisSamplers.addCustomTextures(interceptor, irisCustomTextures);
        IrisSamplers.addShadowSamplers(interceptor, renderTargets);
        IrisImages.addShadowColorImages(builder, renderTargets);
        IrisImages.addCustomImages(builder, customImages);
        IrisSamplers.addCustomImages(interceptor, customImages);

        return builder.build();
    }

    private ComputeProgram[] createComputes(ComputeSource[] sources, ImmutableSet<Integer> flippedAtLeastOnceSnapshot) {
        if (sources == null) {
            return new ComputeProgram[0];
        }
        ComputeProgram[] programs = new ComputeProgram[sources.length];
        for (int i = 0; i < programs.length; i++) {
            ComputeSource source = sources[i];
            if (source == null || !source.getSource().isPresent()) {
                continue;
            }
            Objects.requireNonNull(flippedAtLeastOnceSnapshot);
            ProgramBuilder builder = ProgramBuilder.beginCompute(source.getName(),
                    source.getSource().orElse(null), IrisSamplers.COMPOSITE_RESERVED_TEXTURE_UNITS);

            ProgramSamplers.CustomTextureSamplerInterceptor interceptor =
                    ProgramSamplers.customTextureSamplerInterceptor(builder, customTextureIds, flippedAtLeastOnceSnapshot);

            CommonUniforms.addCommonUniforms(builder, source.getParent().getPack().getIdMap(),
                    source.getParent().getPackDirectives(), updateNotifier);
            IrisSamplers.addNoiseSampler(interceptor, noiseTexture);
            IrisSamplers.addCustomTextures(interceptor, irisCustomTextures);
            IrisSamplers.addShadowSamplers(interceptor, renderTargets);
            IrisImages.addShadowColorImages(builder, renderTargets);
            IrisImages.addCustomImages(builder, customImages);
            IrisSamplers.addCustomImages(interceptor, customImages);

            programs[i] = builder.buildCompute();
            programs[i].setWorkGroupInfo(source.getWorkGroupRelative(), source.getWorkGroups());
        }
        return programs;
    }

    public void destroy() {
        for (Pass pass : passes) {
            pass.destroy();
        }
    }

    private static class Pass {
        Program program;
        ComputeProgram[] computes;
        GlFramebuffer framebuffer;
        float viewportScale;

        protected void destroy() {
            if (this.program != null) {
                this.program.destroy();
            }
            if (this.computes != null) {
                for (ComputeProgram compute : this.computes) {
                    if (compute != null) {
                        compute.destroy();
                    }
                }
            }
        }
    }

    private static class ComputeOnlyPass extends Pass {
        @Override
        protected void destroy() {
            if (this.computes != null) {
                for (ComputeProgram compute : this.computes) {
                    if (compute != null) {
                        compute.destroy();
                    }
                }
            }
        }
    }
}
