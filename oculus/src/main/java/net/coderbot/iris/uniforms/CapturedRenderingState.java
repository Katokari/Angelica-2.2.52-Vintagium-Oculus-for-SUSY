package net.coderbot.iris.uniforms;

import net.coderbot.iris.vendored.joml.Matrix4f;
import net.coderbot.iris.gl.state.ValueUpdateNotifier;
import net.coderbot.iris.vendored.joml.Vector3d;
import net.minecraft.client.Minecraft;

public class CapturedRenderingState {
    public static final CapturedRenderingState INSTANCE = new CapturedRenderingState();

    private static final Vector3d ZERO_VECTOR_3d = new Vector3d();

    private Matrix4f gbufferModelView = new Matrix4f();
    private Matrix4f gbufferProjection = new Matrix4f();
    private Vector3d fogColor;
    private float tickDelta;
    private int currentRenderedBlockEntity;
    private Runnable blockEntityIdListener = null;

    private int currentRenderedEntity = -1;
    private Runnable entityIdListener = null;

    private int currentRenderedItem = 0;
    private Runnable itemIdListener = null;

    private CapturedRenderingState() {
    }

    public Matrix4f getGbufferModelView() {
        return gbufferModelView;
    }

    public void setGbufferModelView(Matrix4f gbufferModelView) {
        this.gbufferModelView = new Matrix4f(gbufferModelView);
    }

    public Matrix4f getGbufferProjection() {
        return gbufferProjection;
    }

    public void setGbufferProjection(Matrix4f gbufferProjection) {
        this.gbufferProjection = new Matrix4f(gbufferProjection);
    }

    public Vector3d getFogColor() {
        if (Minecraft.getMinecraft().world == null || fogColor == null) {
            return ZERO_VECTOR_3d;
        }

        return fogColor;
    }

    public void setFogColor(float red, float green, float blue) {
        fogColor = new Vector3d(red, green, blue);
    }

    public float getTickDelta() {
        return tickDelta;
    }

    public void setTickDelta(float tickDelta) {
        this.tickDelta = tickDelta;
    }

    public void setCurrentBlockEntity(int entity) {
        this.currentRenderedBlockEntity = entity;

        if (this.blockEntityIdListener != null) {
            this.blockEntityIdListener.run();
        }
    }

    public int getCurrentRenderedBlockEntity() {
        return currentRenderedBlockEntity;
    }

    public void setCurrentEntity(int entity) {
        this.currentRenderedEntity = entity;

        if (this.entityIdListener != null) {
            this.entityIdListener.run();
        }
    }

    public ValueUpdateNotifier getEntityIdNotifier() {
        return listener -> this.entityIdListener = listener;
    }

    public ValueUpdateNotifier getBlockEntityIdNotifier() {
        return listener -> this.blockEntityIdListener = listener;
    }

    public int getCurrentRenderedEntity() {
        return currentRenderedEntity;
    }

    public void setCurrentRenderedItem(int item) {
        this.currentRenderedItem = item;

        if (this.itemIdListener != null) {
            this.itemIdListener.run();
        }
    }

    public int getCurrentRenderedItem() {
        return currentRenderedItem;
    }

    public ValueUpdateNotifier getItemIdNotifier() {
        return listener -> this.itemIdListener = listener;
    }
}
