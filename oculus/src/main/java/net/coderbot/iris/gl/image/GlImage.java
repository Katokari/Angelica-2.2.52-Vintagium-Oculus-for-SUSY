package net.coderbot.iris.gl.image;

import net.coderbot.iris.gl.GLDebug;
import net.coderbot.iris.gl.GlResource;
import net.coderbot.iris.gl.IrisRenderSystem;
import net.coderbot.iris.gl.texture.InternalTextureFormat;
import net.coderbot.iris.gl.texture.PixelFormat;
import net.coderbot.iris.gl.texture.PixelType;
import net.coderbot.iris.gl.texture.TextureType;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL14;

public class GlImage extends GlResource {
    protected final String name;
    @Nullable
    protected final String samplerName;
    protected final TextureType target;
    protected final PixelFormat format;
    protected final InternalTextureFormat internalTextureFormat;
    protected final PixelType pixelType;
    private final boolean clear;
    protected int width;
    protected int height;
    protected int depth;

    public GlImage(String name, @Nullable String samplerName, TextureType target, PixelFormat format,
                   InternalTextureFormat internalFormat, PixelType pixelType, boolean clear,
                   int width, int height, int depth) {
        super(GL11.glGenTextures());

        this.name = name;
        this.samplerName = samplerName;
        this.target = target;
        this.format = format;
        this.internalTextureFormat = internalFormat;
        this.pixelType = pixelType;
        this.clear = clear;
        this.width = Math.max(1, width);
        this.height = Math.max(1, height);
        this.depth = Math.max(1, depth);

        int texture = getGlId();
        GLDebug.nameObject(GL11.GL_TEXTURE, texture, name);

        IrisRenderSystem.registerTextureTarget(texture, target.getGlType());

        int glTarget = target.getGlType();
        GL11.glBindTexture(glTarget, texture);
        target.apply(this.width, this.height, this.depth,
                internalFormat.getGlFormat(), format.getGlFormat(), pixelType.getGlFormat(), null);
        setupBound(glTarget, this.width, this.height, this.depth);
        GL11.glBindTexture(glTarget, 0);

        // Always clear initial contents to 0 (critical for persistent ping-pong floodfill_img & voxel_img)
        clear();
    }

    protected void setupBound(int glTarget, int width, int height, int depth) {
        boolean isInteger = internalTextureFormat.getPixelFormat().isInteger();
        int filter = isInteger ? GL11.GL_NEAREST : GL11.GL_LINEAR;
        GL11.glTexParameteri(glTarget, GL11.GL_TEXTURE_MIN_FILTER, filter);
        GL11.glTexParameteri(glTarget, GL11.GL_TEXTURE_MAG_FILTER, filter);
        GL11.glTexParameteri(glTarget, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        if (height > 0 && target != TextureType.TEXTURE_1D) {
            GL11.glTexParameteri(glTarget, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        }
        if (depth > 0 && target == TextureType.TEXTURE_3D) {
            GL11.glTexParameteri(glTarget, GL12.GL_TEXTURE_WRAP_R, GL12.GL_CLAMP_TO_EDGE);
        }
        GL11.glTexParameteri(glTarget, GL12.GL_TEXTURE_MAX_LEVEL, 0);
        GL11.glTexParameteri(glTarget, GL12.GL_TEXTURE_MIN_LOD, 0);
        GL11.glTexParameteri(glTarget, GL12.GL_TEXTURE_MAX_LOD, 0);
        GL11.glTexParameterf(glTarget, GL14.GL_TEXTURE_LOD_BIAS, 0.0F);
    }

    public String getName() {
        return name;
    }

    @Nullable
    public String getSamplerName() {
        return samplerName;
    }

    public TextureType getTarget() {
        return target;
    }

    public boolean shouldClear() {
        return clear;
    }

    public int getId() {
        return getGlId();
    }

    public InternalTextureFormat getInternalFormat() {
        return internalTextureFormat;
    }

    public PixelFormat getFormat() {
        return format;
    }

    public PixelType getPixelType() {
        return pixelType;
    }

    public void clear() {
        IrisRenderSystem.clearTexImage(getGlId(), target.getGlType(), 0,
                format.getGlFormat(), pixelType.getGlFormat(), width, height, depth);
    }

    public void updateNewSize(int width, int height) {
        // Non-relative images have fixed dimensions
    }

    @Override
    protected void destroyInternal() {
        int id = getGlId();
        IrisRenderSystem.unregisterTextureTarget(id);
        GL11.glDeleteTextures(id);
    }

    public static class Relative extends GlImage {
        private final float relativeWidth;
        private final float relativeHeight;

        public Relative(String name, @Nullable String samplerName, PixelFormat format,
                        InternalTextureFormat internalFormat, PixelType pixelType, boolean clear,
                        float relativeWidth, float relativeHeight, int currentWidth, int currentHeight) {
            super(name, samplerName, TextureType.TEXTURE_2D, format, internalFormat, pixelType, clear,
                    Math.max(1, (int) (currentWidth * relativeWidth)),
                    Math.max(1, (int) (currentHeight * relativeHeight)), 1);
            this.relativeWidth = relativeWidth;
            this.relativeHeight = relativeHeight;
        }

        @Override
        public void updateNewSize(int newScreenWidth, int newScreenHeight) {
            this.width = Math.max(1, (int) (newScreenWidth * relativeWidth));
            this.height = Math.max(1, (int) (newScreenHeight * relativeHeight));
            int glTarget = target.getGlType();
            GL11.glBindTexture(glTarget, getGlId());
            target.apply(this.width, this.height, 1,
                    internalTextureFormat.getGlFormat(), format.getGlFormat(), pixelType.getGlFormat(), null);
            setupBound(glTarget, this.width, this.height, 1);
            GL11.glBindTexture(glTarget, 0);
            clear();
        }
    }
}
