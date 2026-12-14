package net.coderbot.iris.gl.buffer;

public final class ShaderStorageInfo {
    private final long size;
    private final boolean relative;
    private final float scaleX;
    private final float scaleY;

    public ShaderStorageInfo(long size, boolean relative, float scaleX, float scaleY) {
        this.size = size;
        this.relative = relative;
        this.scaleX = scaleX;
        this.scaleY = scaleY;
    }

    public long size() { return size; }
    public boolean relative() { return relative; }
    public float scaleX() { return scaleX; }
    public float scaleY() { return scaleY; }

    @Override
    public String toString() {
        return "ShaderStorageInfo{size=" + size + ", relative=" + relative + ", scale=" + scaleX + "x" + scaleY + "}";
    }
}
