package com.gtnewhorizons.angelica.blur;

import com.gtnewhorizons.angelica.config.AngelicaConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.shader.Framebuffer;
import org.apache.commons.lang3.ArrayUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.nio.ByteBuffer;

/**
 * Port of GTNewHorizons Angelica 2.2.52 MenuBlur to Minecraft 1.12.2.
 * Uses a half-resolution two-pass separable Gaussian blur GLSL 1.50/3.30 shader.
 */
public final class MenuBlur {

    private static final String VERT_SRC =
        "#version 150\n" +
        "out vec2 v_TexCoord;\n" +
        "void main() {\n" +
        "    vec2 pos = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);\n" +
        "    v_TexCoord = pos;\n" +
        "    gl_Position = vec4(pos * 2.0 - 1.0, 0.0, 1.0);\n" +
        "}\n";

    private static final String FRAG_SRC =
        "#version 150\n" +
        "in vec2 v_TexCoord;\n" +
        "out vec4 fragColor;\n" +
        "uniform sampler2D u_Texture;\n" +
        "uniform vec2 u_Direction;\n" +
        "uniform float u_Radius;\n" +
        "void main() {\n" +
        "    if (u_Radius <= 0.5) {\n" +
        "        fragColor = texture(u_Texture, v_TexCoord);\n" +
        "        return;\n" +
        "    }\n" +
        "    float sigma = max(u_Radius * 0.5, 0.5);\n" +
        "    float twoSigmaSq = 2.0 * sigma * sigma;\n" +
        "    vec4 sum = texture(u_Texture, v_TexCoord);\n" +
        "    float weightSum = 1.0;\n" +
        "    int r = int(ceil(u_Radius));\n" +
        "    for (int i = 1; i <= r; i++) {\n" +
        "        float fi = float(i);\n" +
        "        float w = exp(-(fi * fi) / twoSigmaSq);\n" +
        "        vec2 off = u_Direction * fi;\n" +
        "        sum += texture(u_Texture, v_TexCoord + off) * w;\n" +
        "        sum += texture(u_Texture, v_TexCoord - off) * w;\n" +
        "        weightSum += 2.0 * w;\n" +
        "    }\n" +
        "    fragColor = sum / weightSum;\n" +
        "}\n";

    private static int programId = 0;
    private static int uTextureLoc = -1;
    private static int uDirectionLoc = -1;
    private static int uRadiusLoc = -1;
    private static int emptyVao = 0;
    private static boolean shaderFailed = false;

    private static int horizontalFbo, horizontalTexture, verticalFbo, verticalTexture;
    private static int sourceWidth, sourceHeight, halfWidth, halfHeight;

    private static boolean blurring;
    private static long fadeStartMillis;

    private MenuBlur() {}

    public static boolean isBlurring() {
        return blurring;
    }

    public static void renderBlur() {
        final Minecraft mc = Minecraft.getMinecraft();
        final boolean shouldBlur = shouldBlur(mc);
        if (shouldBlur && !blurring) {
            fadeStartMillis = System.currentTimeMillis();
        }
        blurring = shouldBlur;
        if (!blurring || shaderFailed) {
            return;
        }

        final float radius = (float) Math.floor(AngelicaConfig.menuBlurRadius * getProgress());
        if (radius < 1.0F) {
            return;
        }

        final Framebuffer mainFramebuffer = mc.getFramebuffer();
        if (mainFramebuffer == null || mainFramebuffer.framebufferWidth < 4 || mainFramebuffer.framebufferHeight < 4) {
            return;
        }

        if (programId == 0 && !initShader()) {
            return;
        }

        final int previousProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        final int previousVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        final int previousFilter = mainFramebuffer.framebufferFilter;

        try {
            ensureBlurTargets(mainFramebuffer.framebufferWidth, mainFramebuffer.framebufferHeight);

            GlStateManager.disableBlend();
            GlStateManager.disableDepth();
            GlStateManager.depthMask(false);
            GlStateManager.colorMask(true, true, true, true);
            GlStateManager.disableCull();
            GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);

            GL20.glUseProgram(programId);
            GL20.glUniform1i(uTextureLoc, 0);
            GL30.glBindVertexArray(emptyVao);

            GL20.glUniform1f(uRadiusLoc, radius * 0.5F);

            mainFramebuffer.setFramebufferFilter(GL11.GL_LINEAR);
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, horizontalFbo);
            GlStateManager.viewport(0, 0, halfWidth, halfHeight);
            GlStateManager.bindTexture(mainFramebuffer.framebufferTexture);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
            GL20.glUniform2f(uDirectionLoc, 1.0F / halfWidth, 0.0F);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);

            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, verticalFbo);
            GlStateManager.bindTexture(horizontalTexture);
            GL20.glUniform2f(uDirectionLoc, 0.0F, 1.0F / halfHeight);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);

            mainFramebuffer.bindFramebuffer(true);
            GlStateManager.bindTexture(verticalTexture);
            GL20.glUniform1f(uRadiusLoc, 0.0F);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
        } finally {
            mainFramebuffer.setFramebufferFilter(previousFilter);
            GL30.glBindVertexArray(previousVao);
            GL20.glUseProgram(previousProgram);
            GlStateManager.depthMask(true);
            GlStateManager.enableDepth();
            mainFramebuffer.bindFramebuffer(true);
        }
    }

    public static int getBackgroundColor(int vanillaColor, String configuredColor) {
        if (!blurring) {
            return vanillaColor;
        }
        final int color;
        try {
            color = Integer.parseUnsignedInt(configuredColor, 16);
        } catch (NumberFormatException e) {
            return vanillaColor;
        }

        final float progress = getProgress();
        final int alpha = (int) ((color >>> 24) * progress);
        final int red = (int) ((color >> 16 & 0xFF) * progress);
        final int green = (int) ((color >> 8 & 0xFF) * progress);
        final int blue = (int) ((color & 0xFF) * progress);
        return alpha << 24 | red << 16 | green << 8 | blue;
    }

    private static boolean shouldBlur(Minecraft mc) {
        return AngelicaConfig.enableMenuBlur
            && mc.world != null
            && mc.currentScreen != null
            && !ArrayUtils.contains(AngelicaConfig.menuBlurExcludedGuis, mc.currentScreen.getClass().getName());
    }

    private static float getProgress() {
        if (AngelicaConfig.menuBlurFadeTime <= 0) {
            return 1.0F;
        }
        return Math.min((System.currentTimeMillis() - fadeStartMillis) / (float) AngelicaConfig.menuBlurFadeTime, 1.0F);
    }

    private static boolean initShader() {
        try {
            int vs = compileShader(GL20.GL_VERTEX_SHADER, VERT_SRC);
            int fs = compileShader(GL20.GL_FRAGMENT_SHADER, FRAG_SRC);
            int prog = GL20.glCreateProgram();
            GL20.glAttachShader(prog, vs);
            GL20.glAttachShader(prog, fs);
            GL20.glLinkProgram(prog);
            GL20.glDeleteShader(vs);
            GL20.glDeleteShader(fs);
            if (GL20.glGetProgrami(prog, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
                GL20.glDeleteProgram(prog);
                shaderFailed = true;
                return false;
            }
            programId = prog;
            uTextureLoc = GL20.glGetUniformLocation(prog, "u_Texture");
            uDirectionLoc = GL20.glGetUniformLocation(prog, "u_Direction");
            uRadiusLoc = GL20.glGetUniformLocation(prog, "u_Radius");
            emptyVao = GL30.glGenVertexArrays();
            return true;
        } catch (Throwable t) {
            shaderFailed = true;
            return false;
        }
    }

    private static int compileShader(int type, String src) {
        int shader = GL20.glCreateShader(type);
        GL20.glShaderSource(shader, src);
        GL20.glCompileShader(shader);
        if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            String log = GL20.glGetShaderInfoLog(shader, 2048);
            GL20.glDeleteShader(shader);
            throw new RuntimeException("MenuBlur shader compile failed: " + log);
        }
        return shader;
    }

    private static void ensureBlurTargets(int width, int height) {
        if (horizontalFbo != 0 && width == sourceWidth && height == sourceHeight) {
            return;
        }
        if (horizontalFbo != 0) {
            GL30.glDeleteFramebuffers(horizontalFbo);
            GL30.glDeleteFramebuffers(verticalFbo);
            GlStateManager.deleteTexture(horizontalTexture);
            GlStateManager.deleteTexture(verticalTexture);
        }
        sourceWidth = width;
        sourceHeight = height;
        halfWidth = Math.max((width + 1) / 2, 1);
        halfHeight = Math.max((height + 1) / 2, 1);

        horizontalTexture = createTexture(halfWidth, halfHeight);
        horizontalFbo = createFramebuffer(horizontalTexture);
        verticalTexture = createTexture(halfWidth, halfHeight);
        verticalFbo = createFramebuffer(verticalTexture);
    }

    private static int createTexture(int width, int height) {
        int texture = GlStateManager.generateTexture();
        GlStateManager.bindTexture(texture);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, width, height, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GlStateManager.bindTexture(0);
        return texture;
    }

    private static int createFramebuffer(int colorTexture) {
        int fbo = GL30.glGenFramebuffers();
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, colorTexture, 0);
        int status = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
        if (status != GL30.GL_FRAMEBUFFER_COMPLETE) {
            throw new RuntimeException("Menu blur FBO incomplete: 0x" + Integer.toHexString(status));
        }
        return fbo;
    }
}
