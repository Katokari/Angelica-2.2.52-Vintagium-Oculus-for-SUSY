package me.jellysquid.mods.sodium.client.render.pipeline;

import me.jellysquid.mods.sodium.client.model.light.LightMode;
import me.jellysquid.mods.sodium.client.model.light.LightPipeline;
import me.jellysquid.mods.sodium.client.model.light.LightPipelineProvider;
import me.jellysquid.mods.sodium.client.model.light.data.QuadLightData;
import me.jellysquid.mods.sodium.client.model.quad.ModelQuadView;
import me.jellysquid.mods.sodium.client.model.quad.blender.BiomeColorBlender;
import me.jellysquid.mods.sodium.client.model.quad.properties.ModelQuadFacing;
import me.jellysquid.mods.sodium.client.model.quad.properties.ModelQuadOrientation;
import me.jellysquid.mods.sodium.client.render.chunk.compile.buffers.ChunkModelBuffers;
import me.jellysquid.mods.sodium.client.render.chunk.data.ChunkRenderData;
import me.jellysquid.mods.sodium.client.render.chunk.format.ModelVertexSink;
import me.jellysquid.mods.sodium.client.util.color.ColorABGR;
import me.jellysquid.mods.sodium.client.util.rand.XoRoShiRoRandom;
import me.jellysquid.mods.sodium.client.world.biome.BlockColorsExtended;
import me.jellysquid.mods.sodium.common.util.DirectionUtil;
import me.jellysquid.mods.sodium.compat.susy.SusyCompat;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.color.IBlockColor;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.List;
import java.util.Random;

public class BlockRenderer {
    private final Random random = new XoRoShiRoRandom();

    private final BlockColorsExtended blockColors;

    private final QuadLightData cachedQuadLightData = new QuadLightData();

    private final BiomeColorBlender biomeColorBlender;
    private final LightPipelineProvider lighters;

    private final boolean useAmbientOcclusion;

    public BlockRenderer(Minecraft client, LightPipelineProvider lighters, BiomeColorBlender biomeColorBlender) {
        this.blockColors = (BlockColorsExtended) client.getBlockColors();
        this.biomeColorBlender = biomeColorBlender;

        this.lighters = lighters;

        this.useAmbientOcclusion = Minecraft.isAmbientOcclusionEnabled();
    }

    public boolean renderModel(IBlockAccess world, IBlockState state, BlockPos pos, IBakedModel model, ChunkModelBuffers buffers, boolean cull, long seed) {
        return this.renderModel(world, state, state, pos, model, buffers, cull, seed);
    }

    public boolean renderModel(IBlockAccess world, IBlockState cleanState, IBlockState state, BlockPos pos, IBakedModel model, ChunkModelBuffers buffers, boolean cull, long seed) {
        int emission = 0;
        try {
            emission = Math.max(0, Math.min(15, cleanState.getLightValue(world, pos)));
        } catch (Throwable ignored) {
        }
        LightMode mode = (this.useAmbientOcclusion && model.isAmbientOcclusion(state) && emission == 0) ? LightMode.SMOOTH : LightMode.FLAT;
        LightPipeline lighter = this.lighters.getLighter(mode);
        Vec3d offset = cleanState.getOffset(world, pos);
        short entityId = getEntityId(world, cleanState, pos, emission);

        boolean rendered = false;

        // Use Sodium's default render path
        
        for (EnumFacing dir : DirectionUtil.ALL_DIRECTIONS) {
            this.random.setSeed(seed);

            List<BakedQuad> sided = model.getQuads(state, dir, this.random.nextLong());

            if (sided.isEmpty()) {
                continue;
            }

            if (!cull || SusyCompat.isSideUnmasked(pos, dir) || state.shouldSideBeRendered(world, pos, dir)) {
                this.renderQuadList(world, state, pos, lighter, offset, buffers, sided, dir, entityId, emission);

                rendered = true;
            }
        }

        this.random.setSeed(seed);

        List<BakedQuad> all = model.getQuads(state, null, this.random.nextLong());

        if (!all.isEmpty()) {
            this.renderQuadList(world, state, pos, lighter, offset, buffers, all, null, entityId, emission);

            rendered = true;
        }

        return rendered;
    }

    private void renderQuadList(IBlockAccess world, IBlockState state, BlockPos pos, LightPipeline lighter, Vec3d offset,
                                ChunkModelBuffers buffers, List<BakedQuad> quads, EnumFacing cullFace,
                                short entityId, int emission) {
    	ModelQuadFacing facing = cullFace == null ? ModelQuadFacing.UNASSIGNED : ModelQuadFacing.fromDirection(cullFace);
        IBlockColor colorizer = null;

        ModelVertexSink sink = buffers.getSink(facing);
        sink.ensureCapacity(quads.size() * 4);

        ChunkRenderData.Builder renderData = buffers.getRenderData();

        // This is a very hot allocation, iterate over it manually
        // noinspection ForLoopReplaceableByForEach
        for (int i = 0, quadsSize = quads.size(); i < quadsSize; i++) {
            BakedQuad quad = quads.get(i);

            QuadLightData light = this.cachedQuadLightData;
            // TODO: Does null mean we should treat it as non-axis-aligned?
            EnumFacing quadFace = quad.getFace();
            if (quadFace == null) {
                quadFace = EnumFacing.DOWN;
            }
            lighter.calculate((ModelQuadView) quad, pos, light, cullFace, quadFace, quad.shouldApplyDiffuseLighting());

            if (quad.hasTintIndex() && colorizer == null) {
                if (this.blockColors.hasColorProvider(state)) {
                    colorizer = this.blockColors.getColorProvider(state);
                }
            }

            this.renderQuad(world, state, pos, sink, offset, colorizer, quad, light, renderData, entityId, emission);
        }

        sink.flush();
    }

    private void renderQuad(IBlockAccess world, IBlockState state, BlockPos pos, ModelVertexSink sink, Vec3d offset,
                            IBlockColor colorProvider, BakedQuad bakedQuad, QuadLightData light, ChunkRenderData.Builder renderData,
                            short entityId, int emission) {
        ModelQuadView src = (ModelQuadView) bakedQuad;

        ModelQuadOrientation order = ModelQuadOrientation.orient(light.br);

        int[] colors = null;

        if (bakedQuad.hasTintIndex() && colorProvider != null) {
            colors = this.biomeColorBlender.getColors(colorProvider, world, state, pos, src);
        }

        // Compute extended vertex data for shader packs (midTexCoord, true geometric normal, orthogonal tangent)
        float midU = (src.getTexU(0) + src.getTexU(1) + src.getTexU(2) + src.getTexU(3)) * 0.25f;
        float midV = (src.getTexV(0) + src.getTexV(1) + src.getTexV(2) + src.getTexV(3)) * 0.25f;
        int normal = computeNormal(src, bakedQuad.getFace());
        int tangent = computeTangent(src, normal, bakedQuad.getFace());

        for (int dstIndex = 0; dstIndex < 4; dstIndex++) {
            int srcIndex = order.getVertexIndex(dstIndex);

            float x = src.getX(srcIndex) + (float) offset.x;
            float y = src.getY(srcIndex) + (float) offset.y;
            float z = src.getZ(srcIndex) + (float) offset.z;

            int color = ColorABGR.mul(colors != null ? colors[srcIndex] : src.getColor(srcIndex), light.br[srcIndex]);

            float u = src.getTexU(srcIndex);
            float v = src.getTexV(srcIndex);

            int lm = light.lm[srcIndex];
            int midBlock = encodeMidBlock(x, y, z, emission);

            sink.writeQuadExtended(x, y, z, color, u, v, lm, entityId, midU, midV, tangent, midBlock, normal);
        }

        TextureAtlasSprite sprite = src.rubidium$getSprite();

        if (sprite != null) {
            renderData.addSprite(sprite);
        }
    }

    // Reflection-based access to Iris/Oculus BlockRenderingSettings to avoid compile-time dependency
    private static final Object BLOCK_RENDERING_SETTINGS_INSTANCE;
    private static final MethodHandle GET_BLOCK_STATE_IDS;
    private static final MethodHandle HAS_COMPLEMENTARY_VOXEL_IDS;
    private static final MethodHandle GET_BLOCK_RENDER_LAYER_OVERRIDE;

    static {
        Object instance = null;
        MethodHandle getBlockStateIds = null;
        MethodHandle hasComplementaryVoxelIds = null;
        MethodHandle getBlockRenderLayerOverride = null;
        try {
            Class<?> clazz = Class.forName("net.coderbot.iris.block_rendering.BlockRenderingSettings");
            instance = clazz.getField("INSTANCE").get(null);
            getBlockStateIds = MethodHandles.lookup().findVirtual(clazz, "getBlockStateIds",
                    MethodType.methodType(Object2IntMap.class));
            hasComplementaryVoxelIds = MethodHandles.lookup().findVirtual(clazz, "hasComplementaryVoxelIds",
                    MethodType.methodType(boolean.class));
            getBlockRenderLayerOverride = MethodHandles.lookup().findVirtual(clazz, "getBlockRenderLayerOverride",
                    MethodType.methodType(net.minecraft.util.BlockRenderLayer.class, net.minecraft.block.Block.class));
        } catch (Throwable ignored) {
            // Iris/Oculus not present
        }
        BLOCK_RENDERING_SETTINGS_INSTANCE = instance;
        GET_BLOCK_STATE_IDS = getBlockStateIds;
        HAS_COMPLEMENTARY_VOXEL_IDS = hasComplementaryVoxelIds;
        GET_BLOCK_RENDER_LAYER_OVERRIDE = getBlockRenderLayerOverride;
    }

    public static boolean canBlockRenderInLayer(net.minecraft.block.Block block, IBlockState state, net.minecraft.util.BlockRenderLayer layer) {
        if (GET_BLOCK_RENDER_LAYER_OVERRIDE != null && BLOCK_RENDERING_SETTINGS_INSTANCE != null && block != null) {
            try {
                net.minecraft.util.BlockRenderLayer override = (net.minecraft.util.BlockRenderLayer)
                        GET_BLOCK_RENDER_LAYER_OVERRIDE.invoke(BLOCK_RENDERING_SETTINGS_INSTANCE, block);
                if (override != null) {
                    if (layer == override) {
                        return true;
                    }
                    net.minecraft.util.BlockRenderLayer baseLayer = block.getRenderLayer();
                    return layer != baseLayer && block.canRenderInLayer(state, layer);
                }
            } catch (Throwable ignored) {
            }
        }
        return block.canRenderInLayer(state, layer);
    }

    public static short getEntityId(IBlockState state) {
        return getEntityId(null, state, null, 0);
    }

    @SuppressWarnings({"unchecked", "deprecation"})
    public static short getEntityId(IBlockAccess world, IBlockState state, BlockPos pos, int emission) {
        if (GET_BLOCK_STATE_IDS == null || BLOCK_RENDERING_SETTINGS_INSTANCE == null || state == null) {
            return 0;
        }
        try {
            Object2IntMap<IBlockState> blockStateIds = (Object2IntMap<IBlockState>) GET_BLOCK_STATE_IDS.invoke(BLOCK_RENDERING_SETTINGS_INSTANCE);
            if (blockStateIds == null) {
                return 0;
            }
            int rawId = blockStateIds.getOrDefault(state, 0);
            if (rawId == 0 && state instanceof net.minecraftforge.common.property.IExtendedBlockState) {
                IBlockState clean = ((net.minecraftforge.common.property.IExtendedBlockState) state).getClean();
                if (clean != null) {
                    rawId = blockStateIds.getOrDefault(clean, 0);
                }
            }
            if (rawId == 0) {
                // Unwrap custom state wrappers such as CTM's CTMExtendedState that wrap vanilla/modded states
                try {
                    net.minecraft.block.Block block = state.getBlock();
                    if (block != null) {
                        IBlockState canonical = block.getStateFromMeta(block.getMetaFromState(state));
                        if (canonical != null && canonical != state) {
                            rawId = blockStateIds.getOrDefault(canonical, 0);
                            if (rawId == 0 && world != null && pos != null) {
                                IBlockState actual = canonical.getActualState(world, pos);
                                if (actual != null && actual != canonical) {
                                    rawId = blockStateIds.getOrDefault(actual, 0);
                                }
                            }
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            if (emission > 0 && (rawId <= 0 || rawId == 11110) && HAS_COMPLEMENTARY_VOXEL_IDS != null) {
                boolean compIds = (boolean) HAS_COMPLEMENTARY_VOXEL_IDS.invoke(BLOCK_RENDERING_SETTINGS_INSTANCE);
                if (compIds) {
                    return resolveDynamicComplementaryLightId(world, state, pos);
                }
            }
            return (short) rawId;
        } catch (Throwable e) {
            return 0;
        }
    }

    private static short resolveDynamicComplementaryLightId(IBlockAccess world, IBlockState state, BlockPos pos) {
        try {
            net.minecraft.block.material.MapColor mc = (world != null && pos != null)
                    ? state.getMapColor(world, pos)
                    : null;
            if (mc != null) {
                if (mc == net.minecraft.block.material.MapColor.RED || mc == net.minecraft.block.material.MapColor.TNT || mc == net.minecraft.block.material.MapColor.NETHERRACK || mc == net.minecraft.block.material.MapColor.RED_STAINED_HARDENED_CLAY) return 21004;
                if (mc == net.minecraft.block.material.MapColor.ADOBE || mc == net.minecraft.block.material.MapColor.ORANGE_STAINED_HARDENED_CLAY) return 21006;
                if (mc == net.minecraft.block.material.MapColor.YELLOW || mc == net.minecraft.block.material.MapColor.GOLD || mc == net.minecraft.block.material.MapColor.SAND || mc == net.minecraft.block.material.MapColor.YELLOW_STAINED_HARDENED_CLAY) return 21008;
                if (mc == net.minecraft.block.material.MapColor.LIME || mc == net.minecraft.block.material.MapColor.LIME_STAINED_HARDENED_CLAY) return 21010;
                if (mc == net.minecraft.block.material.MapColor.GREEN || mc == net.minecraft.block.material.MapColor.EMERALD || mc == net.minecraft.block.material.MapColor.FOLIAGE || mc == net.minecraft.block.material.MapColor.GREEN_STAINED_HARDENED_CLAY) return 21012;
                if (mc == net.minecraft.block.material.MapColor.CYAN || mc == net.minecraft.block.material.MapColor.DIAMOND || mc == net.minecraft.block.material.MapColor.CYAN_STAINED_HARDENED_CLAY) return 21014;
                if (mc == net.minecraft.block.material.MapColor.LIGHT_BLUE || mc == net.minecraft.block.material.MapColor.ICE || mc == net.minecraft.block.material.MapColor.LIGHT_BLUE_STAINED_HARDENED_CLAY) return 21016;
                if (mc == net.minecraft.block.material.MapColor.BLUE || mc == net.minecraft.block.material.MapColor.LAPIS || mc == net.minecraft.block.material.MapColor.WATER || mc == net.minecraft.block.material.MapColor.BLUE_STAINED_HARDENED_CLAY) return 21018;
                if (mc == net.minecraft.block.material.MapColor.PURPLE || mc == net.minecraft.block.material.MapColor.PURPLE_STAINED_HARDENED_CLAY) return 21020;
                if (mc == net.minecraft.block.material.MapColor.MAGENTA || mc == net.minecraft.block.material.MapColor.MAGENTA_STAINED_HARDENED_CLAY) return 21022;
                if (mc == net.minecraft.block.material.MapColor.PINK || mc == net.minecraft.block.material.MapColor.PINK_STAINED_HARDENED_CLAY) return 21024;
                if (mc == net.minecraft.block.material.MapColor.BROWN || mc == net.minecraft.block.material.MapColor.DIRT || mc == net.minecraft.block.material.MapColor.WOOD || mc == net.minecraft.block.material.MapColor.BROWN_STAINED_HARDENED_CLAY) return 21002;
            }
        } catch (Throwable ignored) {
        }
        return 21000;
    }

    /**
     * Encodes Iris's at_midBlock vertex attribute as 4 non-normalized signed bytes:
     * xyz = clamp(round((0.5 - localPos) * 64), -128, 127), w = blockLightEmission (0..15).
     */
    public static int encodeMidBlock(float localX, float localY, float localZ, int emission) {
        int mbX = Math.max(-128, Math.min(127, Math.round((0.5f - localX) * 64.0f)));
        int mbY = Math.max(-128, Math.min(127, Math.round((0.5f - localY) * 64.0f)));
        int mbZ = Math.max(-128, Math.min(127, Math.round((0.5f - localZ) * 64.0f)));
        int em = Math.max(0, Math.min(15, emission));
        return (mbX & 0xFF) | ((mbY & 0xFF) << 8) | ((mbZ & 0xFF) << 16) | ((em & 0xFF) << 24);
    }

    /**
     * Computes a packed unit normal vector (3x normalized signed byte) from the quad's diagonal cross product
     * (v2 - v0) x (v3 - v1), falling back to EnumFacing if degenerate.
     */
    public static int computeNormal(ModelQuadView q, EnumFacing fallbackFace) {
        float x0 = q.getX(0), y0 = q.getY(0), z0 = q.getZ(0);
        float x1 = q.getX(1), y1 = q.getY(1), z1 = q.getZ(1);
        float x2 = q.getX(2), y2 = q.getY(2), z2 = q.getZ(2);
        float x3 = q.getX(3), y3 = q.getY(3), z3 = q.getZ(3);

        float dx1 = x2 - x0, dy1 = y2 - y0, dz1 = z2 - z0;
        float dx2 = x3 - x1, dy2 = y3 - y1, dz2 = z3 - z1;

        float nx = dy1 * dz2 - dz1 * dy2;
        float ny = dz1 * dx2 - dx1 * dz2;
        float nz = dx1 * dy2 - dy1 * dx2;

        float lenSq = nx * nx + ny * ny + nz * nz;
        if (lenSq > 1.0e-8f) {
            float invLen = (float) (1.0 / Math.sqrt(lenSq));
            nx *= invLen;
            ny *= invLen;
            nz *= invLen;
        } else if (fallbackFace != null) {
            nx = fallbackFace.getXOffset();
            ny = fallbackFace.getYOffset();
            nz = fallbackFace.getZOffset();
        } else {
            nx = 0.0f;
            ny = 1.0f;
            nz = 0.0f;
        }

        int bx = Math.max(-127, Math.min(127, Math.round(nx * 127.0f)));
        int by = Math.max(-127, Math.min(127, Math.round(ny * 127.0f)));
        int bz = Math.max(-127, Math.min(127, Math.round(nz * 127.0f)));
        return (bx & 0xFF) | ((by & 0xFF) << 8) | ((bz & 0xFF) << 16);
    }

    /**
     * Computes a packed tangent vector (4x normalized signed byte, w = handedness ±127) from quad positions & UVs
     * (matching Iris NormalHelper.computeTangent), falling back to computeTangent(face) when UVs are degenerate.
     */
    public static int computeTangent(ModelQuadView q, int packedNormal, EnumFacing fallbackFace) {
        float nx = ((byte) (packedNormal & 0xFF)) / 127.0f;
        float ny = ((byte) ((packedNormal >> 8) & 0xFF)) / 127.0f;
        float nz = ((byte) ((packedNormal >> 16) & 0xFF)) / 127.0f;

        float x0 = q.getX(0), y0 = q.getY(0), z0 = q.getZ(0);
        float dx1 = q.getX(1) - x0, dy1 = q.getY(1) - y0, dz1 = q.getZ(1) - z0;
        float dx2 = q.getX(2) - x0, dy2 = q.getY(2) - y0, dz2 = q.getZ(2) - z0;

        float u0 = q.getTexU(0), v0 = q.getTexV(0);
        float du1 = q.getTexU(1) - u0, dv1 = q.getTexV(1) - v0;
        float du2 = q.getTexU(2) - u0, dv2 = q.getTexV(2) - v0;

        float denom = du1 * dv2 - du2 * dv1;
        if (Math.abs(denom) < 1.0e-8f) {
            dx2 = q.getX(3) - x0; dy2 = q.getY(3) - y0; dz2 = q.getZ(3) - z0;
            du2 = q.getTexU(3) - u0; dv2 = q.getTexV(3) - v0;
            denom = du1 * dv2 - du2 * dv1;
        }

        if (Math.abs(denom) >= 1.0e-8f) {
            float r = 1.0f / denom;
            float tx = (dv2 * dx1 - dv1 * dx2) * r;
            float ty = (dv2 * dy1 - dv1 * dy2) * r;
            float tz = (dv2 * dz1 - dv1 * dz2) * r;

            // Gram-Schmidt orthogonalize against normal
            float dot = tx * nx + ty * ny + tz * nz;
            tx -= nx * dot;
            ty -= ny * dot;
            tz -= nz * dot;

            float tLenSq = tx * tx + ty * ty + tz * tz;
            if (tLenSq > 1.0e-8f) {
                float invTLen = (float) (1.0 / Math.sqrt(tLenSq));
                tx *= invTLen;
                ty *= invTLen;
                tz *= invTLen;

                float bx = (du1 * dx2 - du2 * dx1) * r;
                float by = (du1 * dy2 - du2 * dy1) * r;
                float bz = (du1 * dz2 - du2 * dz1) * r;

                // cross(normal, tangent) . bitangent determines handedness
                float cx = ny * tz - nz * ty;
                float cy = nz * tx - nx * tz;
                float cz = nx * ty - ny * tx;
                int tw = (cx * bx + cy * by + cz * bz) < 0.0f ? -127 : 127;

                int btx = Math.max(-127, Math.min(127, Math.round(tx * 127.0f)));
                int bty = Math.max(-127, Math.min(127, Math.round(ty * 127.0f)));
                int btz = Math.max(-127, Math.min(127, Math.round(tz * 127.0f)));
                return (btx & 0xFF) | ((bty & 0xFF) << 8) | ((btz & 0xFF) << 16) | ((tw & 0xFF) << 24);
            }
        }

        return computeTangent(fallbackFace);
    }

    /**
     * Computes a fallback packed tangent vector for the given face direction.
     */
    static int computeTangent(EnumFacing face) {
        int tx, ty, tz;
        if (face == null) {
            tx = 127; ty = 0; tz = 0;
        } else {
            switch (face) {
                case NORTH:
                    tx = -127; ty = 0; tz = 0;
                    break;
                case SOUTH:
                case UP:
                case DOWN:
                    tx = 127; ty = 0; tz = 0;
                    break;
                case EAST:
                    tx = 0; ty = 0; tz = -127;
                    break;
                case WEST:
                    tx = 0; ty = 0; tz = 127;
                    break;
                default:
                    tx = 127; ty = 0; tz = 0;
                    break;
            }
        }
        return (tx & 0xFF) | ((ty & 0xFF) << 8) | ((tz & 0xFF) << 16) | (127 << 24);
    }

    private LightMode getLightingMode(IBlockState state, IBakedModel model, IBlockAccess world, BlockPos pos) {
        if (this.useAmbientOcclusion && model.isAmbientOcclusion(state) && state.getLightValue(world, pos) == 0) {
            return LightMode.SMOOTH;
        } else {
            return LightMode.FLAT;
        }
    }
}
