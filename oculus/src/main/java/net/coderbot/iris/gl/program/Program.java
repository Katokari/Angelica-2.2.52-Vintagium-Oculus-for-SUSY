package net.coderbot.iris.gl.program;

import net.coderbot.iris.gl.GlResource;
import net.minecraft.client.renderer.OpenGlHelper;

public final class Program extends GlResource {
    private static int activeProgramId = 0;
    private static Program activeProgram = null;

    private final ProgramUniforms uniforms;
    private final ProgramSamplers samplers;
    private final ProgramImages images;

    Program(int program, ProgramUniforms uniforms, ProgramSamplers samplers, ProgramImages images) {
        super(program);

        this.uniforms = uniforms;
        this.samplers = samplers;
        this.images = images;
    }

    public static int getActiveProgramId() {
        return activeProgramId;
    }

    public static Program getActiveProgram() {
        return activeProgram;
    }

    public static void unbind() {
        activeProgramId = 0;
        activeProgram = null;
        ProgramUniforms.clearActiveUniforms();
        ProgramSamplers.clearActiveSamplers();
        OpenGlHelper.glUseProgram(0);
    }

    public void use() {
        int id = getGlId();
        activeProgramId = id;
        activeProgram = this;
        OpenGlHelper.glUseProgram(id);

        uniforms.update();
        samplers.update();
        images.update();
    }

    public void destroyInternal() {
        if (activeProgram == this) {
            activeProgram = null;
            activeProgramId = 0;
        }
        OpenGlHelper.glDeleteProgram(getGlId());
    }

    /**
     * @return the OpenGL ID of this program.
     * @deprecated this should be encapsulated eventually
     */
    @Deprecated
    public int getProgramId() {
        return getGlId();
    }

    public int getActiveImages() {
        return images.getActiveImages();
    }
}
