package org.embeddedt.embeddium.compat.architecturecraft;

import me.jellysquid.mods.sodium.client.SodiumClientMod;
import me.jellysquid.mods.sodium.client.model.quad.properties.ModelQuadFacing;
import me.jellysquid.mods.sodium.client.render.chunk.compile.buffers.ChunkModelBuffers;
import me.jellysquid.mods.sodium.client.render.pipeline.context.ChunkRenderCacheLocal;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraftforge.fml.common.Loader;
import org.embeddedt.embeddium.compat.ccl.CCLCompat;
import org.lwjgl.opengl.GL11;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;

/**
 * Bridges ArchitectureCraft's {@code ICustomRenderer} / {@code RenderTargetWorld} world terrain
 * pipeline into Vintagium's chunk mesher. In vanilla, ArchitectureCraft replaces
 * {@code Minecraft.blockRenderDispatcher} with {@code CustomBlockDispatcher}, which renders world
 * blocks through {@code RenderTargetWorld} into a {@code DefaultVertexFormats.BLOCK}
 * {@code BufferBuilder} (computing smooth AO, block tint colors, world lightmaps, and expanding
 * triangles such as roof gables into quads). Note that {@code RenderTargetBaked} cannot be used for
 * world terrain because it writes {@code DefaultVertexFormats.ITEM} into a big-endian buffer
 * without lightmaps and reverses vertex color order.
 */
public final class ArchitectureCraftCompat {
    private static final boolean ARCH_LOADED = Loader.isModLoaded("architecturecraft");
    private static final ThreadLocal<BufferBuilder> ARCH_BUILDERS =
            ARCH_LOADED ? ThreadLocal.withInitial(() -> new BufferBuilder(64 * 1024)) : null;

    private static volatile boolean initialized = false;
    private static volatile boolean available = false;

    private static Object renderingManager;
    private static Class<?> blockArchitectureClass;
    private static Class<?> tileShapeClass;
    private static MethodHandle mhBlockNeedsCustomRendering;
    private static MethodHandle mhGetCustomRenderer;
    private static MethodHandle mhNewRenderTargetWorld;
    private static MethodHandle mhBlockCenterAtPos;
    private static MethodHandle mhRenderBlock;
    private static MethodHandle mhTargetEnd;
    private static MethodHandle mhGetBaseBlockState;

    private ArchitectureCraftCompat() {
    }

    private static synchronized void ensureInitialized() {
        if (initialized) {
            return;
        }
        initialized = true;
        if (!ARCH_LOADED) {
            return;
        }
        try {
            ClassLoader cl = ArchitectureCraftCompat.class.getClassLoader();
            Class<?> clientProxyCls = Class.forName("com.elytradev.architecture.client.proxy.ClientProxy", true, cl);
            Class<?> renderingMgrCls = Class.forName("com.elytradev.architecture.client.render.RenderingManager", true, cl);
            Class<?> customRendererCls = Class.forName("com.elytradev.architecture.client.render.ICustomRenderer", true, cl);
            Class<?> renderTargetBaseCls = Class.forName("com.elytradev.architecture.client.render.target.RenderTargetBase", true, cl);
            Class<?> renderTargetWorldCls = Class.forName("com.elytradev.architecture.client.render.target.RenderTargetWorld", true, cl);
            Class<?> trans3Cls = Class.forName("com.elytradev.architecture.common.helpers.Trans3", true, cl);
            blockArchitectureClass = Class.forName("com.elytradev.architecture.common.block.BlockArchitecture", true, cl);

            Field rmField = clientProxyCls.getField("RENDERING_MANAGER");
            renderingManager = rmField.get(null);

            MethodHandles.Lookup lookup = MethodHandles.publicLookup();
            mhBlockNeedsCustomRendering = lookup.findVirtual(
                    renderingMgrCls, "blockNeedsCustomRendering",
                    MethodType.methodType(boolean.class, Block.class));
            mhGetCustomRenderer = lookup.findVirtual(
                    renderingMgrCls, "getCustomRenderer",
                    MethodType.methodType(customRendererCls, IBlockAccess.class, BlockPos.class, IBlockState.class));
            mhNewRenderTargetWorld = lookup.findConstructor(
                    renderTargetWorldCls,
                    MethodType.methodType(void.class, IBlockAccess.class, BlockPos.class, BufferBuilder.class, TextureAtlasSprite.class));
            mhBlockCenterAtPos = lookup.findStatic(
                    trans3Cls, "blockCenter",
                    MethodType.methodType(trans3Cls, BlockPos.class));
            mhRenderBlock = lookup.findVirtual(
                    customRendererCls, "renderBlock",
                    MethodType.methodType(void.class, IBlockAccess.class, BlockPos.class, IBlockState.class,
                            renderTargetBaseCls, BlockRenderLayer.class, trans3Cls));
            mhTargetEnd = lookup.findVirtual(
                    renderTargetWorldCls, "end",
                    MethodType.methodType(boolean.class));

            try {
                tileShapeClass = Class.forName("com.elytradev.architecture.common.tile.TileShape", true, cl);
                mhGetBaseBlockState = lookup.findVirtual(
                        tileShapeClass, "getBaseBlockState",
                        MethodType.methodType(IBlockState.class));
            } catch (Throwable ignored) {
                tileShapeClass = null;
                mhGetBaseBlockState = null;
            }

            available = renderingManager != null;
        } catch (Throwable t) {
            available = false;
            SodiumClientMod.logger().error("Failed to initialize ArchitectureCraft compatibility hook", t);
        }
    }

    public static boolean canHandle(Block block) {
        if (!ARCH_LOADED || block == null) {
            return false;
        }
        if (!initialized) {
            ensureInitialized();
        }
        if (!available) {
            return false;
        }
        if (blockArchitectureClass != null && blockArchitectureClass.isInstance(block)) {
            return true;
        }
        try {
            return (boolean) mhBlockNeedsCustomRendering.invoke(renderingManager, block);
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean renderBlock(ChunkRenderCacheLocal cache, IBlockAccess slice, BlockPos pos,
                                      IBlockState state, BlockRenderLayer layer, ChunkModelBuffers buffers) {
        if (!available) {
            return false;
        }
        IBlockAccess localWorld = cache.getLocalSlice();
        BufferBuilder builder = ARCH_BUILDERS.get();
        BlockPos immutablePos = pos.toImmutable();

        builder.begin(GL11.GL_QUADS, DefaultVertexFormats.BLOCK);
        builder.setTranslation(-immutablePos.getX(), -immutablePos.getY(), -immutablePos.getZ());

        boolean produced = false;
        try {
            Object customRenderer = mhGetCustomRenderer.invoke(renderingManager, localWorld, immutablePos, state);
            if (customRenderer != null) {
                Object targetWorld = mhNewRenderTargetWorld.invoke(localWorld, immutablePos, builder, (TextureAtlasSprite) null);
                Object trans = mhBlockCenterAtPos.invoke(immutablePos);
                mhRenderBlock.invoke(customRenderer, localWorld, immutablePos, state, targetWorld, layer, trans);
                produced = (boolean) mhTargetEnd.invoke(targetWorld);
            }
        } catch (Throwable t) {
            SodiumClientMod.logger().warn("ArchitectureCraft failed to render block at {} ({})", immutablePos, state, t);
            produced = false;
        } finally {
            builder.finishDrawing();
        }

        if (!produced) {
            return false;
        }

        IBlockState materialState = resolveMaterialState(localWorld, immutablePos, state);
        return CCLCompat.pumpIntoBuffer(builder, buffers.getSink(ModelQuadFacing.UNASSIGNED), localWorld, immutablePos, materialState);
    }

    private static IBlockState resolveMaterialState(IBlockAccess world, BlockPos pos, IBlockState fallback) {
        if (tileShapeClass != null && mhGetBaseBlockState != null) {
            try {
                TileEntity te = world.getTileEntity(pos);
                if (te != null && tileShapeClass.isInstance(te)) {
                    IBlockState base = (IBlockState) mhGetBaseBlockState.invoke(te);
                    if (base != null) {
                        return base;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return fallback;
    }
}
