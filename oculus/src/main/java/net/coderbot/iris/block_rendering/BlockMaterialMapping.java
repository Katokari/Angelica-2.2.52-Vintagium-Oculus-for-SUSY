package net.coderbot.iris.block_rendering;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import net.coderbot.iris.Iris;
import net.coderbot.iris.shaderpack.materialmap.BlockEntry;
import net.coderbot.iris.shaderpack.materialmap.BlockRenderType;
import net.coderbot.iris.shaderpack.materialmap.NamespacedId;
import net.minecraft.block.Block;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.registries.IRegistryDelegate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class BlockMaterialMapping {
    public static Object2IntMap<IBlockState> createBlockStateIdMap(Int2ObjectMap<List<BlockEntry>> blockPropertiesMap) {
        Object2IntMap<IBlockState> blockStateIds = new Object2IntOpenHashMap<>();

        blockPropertiesMap.forEach((intId, entries) -> {
            for (BlockEntry entry : entries) {
                addBlockStates(entry, blockStateIds, intId);
            }
        });

        // Ensure flowing/static liquid counterparts inherit shader material IDs if only one was listed
        copyFluidCounterpart(Blocks.LAVA, Blocks.FLOWING_LAVA, blockStateIds);
        copyFluidCounterpart(Blocks.FLOWING_LAVA, Blocks.LAVA, blockStateIds);
        copyFluidCounterpart(Blocks.WATER, Blocks.FLOWING_WATER, blockStateIds);
        copyFluidCounterpart(Blocks.FLOWING_WATER, Blocks.WATER, blockStateIds);

        // Detect Complementary / EuphoriaPatches voxel ID layout (11110 = generic solid block, 21000..21024 = modded colored lights)
        boolean hasComplementaryVoxelIds = blockPropertiesMap.containsKey(11110) && blockPropertiesMap.containsKey(21000);
        BlockRenderingSettings.INSTANCE.setComplementaryVoxelIds(hasComplementaryVoxelIds);

        if (hasComplementaryVoxelIds) {
            populateComplementaryModdedFallbacks(blockStateIds);
        }

        return blockStateIds;
    }

    private static void copyFluidCounterpart(Block source, Block target, Object2IntMap<IBlockState> idMap) {
        if (source == null || target == null) {
            return;
        }
        int foundId = -1;
        for (IBlockState s : source.getBlockState().getValidStates()) {
            if (idMap.containsKey(s)) {
                foundId = idMap.getInt(s);
                break;
            }
        }
        if (foundId != -1) {
            for (IBlockState t : target.getBlockState().getValidStates()) {
                idMap.putIfAbsent(t, foundId);
            }
        }
    }

    @SuppressWarnings("deprecation")
    private static void populateComplementaryModdedFallbacks(Object2IntMap<IBlockState> idMap) {
        int mappedLights = 0;
        int mappedSolids = 0;
        for (Block block : ForgeRegistries.BLOCKS.getValuesCollection()) {
            if (block == null || block == Blocks.AIR) {
                continue;
            }
            for (IBlockState state : block.getBlockState().getValidStates()) {
                if (idMap.containsKey(state)) {
                    continue;
                }
                try {
                    int lightVal = state.getLightValue();
                    if (lightVal > 0) {
                        idMap.put(state, resolveComplementaryLightId(state));
                        mappedLights++;
                    } else if (state.isFullCube() && state.isOpaqueCube()) {
                        idMap.put(state, 11110);
                        mappedSolids++;
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        Iris.logger.info("[VoxelMapping] Auto-mapped {} modded light states and {} modded solid states for Colored Lighting",
                mappedLights, mappedSolids);
    }

    @SuppressWarnings("deprecation")
    private static int resolveComplementaryLightId(IBlockState state) {
        try {
            MapColor mc = state.getMaterial().getMaterialMapColor();
            if (mc != null) {
                if (mc == MapColor.RED || mc == MapColor.TNT || mc == MapColor.NETHERRACK || mc == MapColor.RED_STAINED_HARDENED_CLAY) return 21004;
                if (mc == MapColor.ADOBE || mc == MapColor.ORANGE_STAINED_HARDENED_CLAY) return 21006;
                if (mc == MapColor.YELLOW || mc == MapColor.GOLD || mc == MapColor.SAND || mc == MapColor.YELLOW_STAINED_HARDENED_CLAY) return 21008;
                if (mc == MapColor.LIME || mc == MapColor.LIME_STAINED_HARDENED_CLAY) return 21010;
                if (mc == MapColor.GREEN || mc == MapColor.EMERALD || mc == MapColor.FOLIAGE || mc == MapColor.GREEN_STAINED_HARDENED_CLAY) return 21012;
                if (mc == MapColor.CYAN || mc == MapColor.DIAMOND || mc == MapColor.CYAN_STAINED_HARDENED_CLAY) return 21014;
                if (mc == MapColor.LIGHT_BLUE || mc == MapColor.ICE || mc == MapColor.LIGHT_BLUE_STAINED_HARDENED_CLAY) return 21016;
                if (mc == MapColor.BLUE || mc == MapColor.LAPIS || mc == MapColor.WATER || mc == MapColor.BLUE_STAINED_HARDENED_CLAY) return 21018;
                if (mc == MapColor.PURPLE || mc == MapColor.PURPLE_STAINED_HARDENED_CLAY) return 21020;
                if (mc == MapColor.MAGENTA || mc == MapColor.MAGENTA_STAINED_HARDENED_CLAY) return 21022;
                if (mc == MapColor.PINK || mc == MapColor.PINK_STAINED_HARDENED_CLAY) return 21024;
                if (mc == MapColor.BROWN || mc == MapColor.DIRT || mc == MapColor.WOOD || mc == MapColor.BROWN_STAINED_HARDENED_CLAY) return 21002;
            }
        } catch (Throwable ignored) {
        }
        return 21000;
    }

    public static Map<IRegistryDelegate<Block>, BlockRenderType> createBlockTypeMap(Map<NamespacedId, BlockRenderType> blockPropertiesMap) {
        Map<IRegistryDelegate<Block>, BlockRenderType> blockTypeIds = new Object2ObjectOpenHashMap<>();

        blockPropertiesMap.forEach((id, blockType) -> {
            ResourceLocation resourceLocation = new ResourceLocation(id.getNamespace(), id.getName());
            Block block = ForgeRegistries.BLOCKS.getValue(resourceLocation);

            if (block == null || block == Blocks.AIR) {
                return;
            }

            blockTypeIds.put(block.delegate, blockType);
        });

        // Complementary / EuphoriaPatches moves glass and glass_pane to TRANSLUCENT so gbuffers_water runs DoConnectedGlass,
        // but on <1.13 its block.properties gates layer.translucent behind IS_ANGELICA.
        if (BlockRenderingSettings.INSTANCE.hasComplementaryVoxelIds()) {
            if (Blocks.GLASS != null && Blocks.GLASS.delegate != null) {
                blockTypeIds.putIfAbsent(Blocks.GLASS.delegate, BlockRenderType.TRANSLUCENT);
            }
            if (Blocks.GLASS_PANE != null && Blocks.GLASS_PANE.delegate != null) {
                blockTypeIds.putIfAbsent(Blocks.GLASS_PANE.delegate, BlockRenderType.TRANSLUCENT);
            }
        }

        return blockTypeIds;
    }

    @SuppressWarnings("deprecation")
    private static void addBlockStates(BlockEntry entry, Object2IntMap<IBlockState> idMap, int intId) {
        // Entries with TileEntity NBT predicates (e.g. ForgeMultipart:block[parts.id=...]) cannot be statically
        // mapped across all states without false-matching unpowered/unrelated multiparts; dynamic emission handles them.
        if (entry.hasNbtFilter()) {
            return;
        }

        NamespacedId id = entry.getId();
        ResourceLocation resourceLocation;
        try {
            resourceLocation = new ResourceLocation(id.getNamespace(), id.getName());
        } catch (Exception e) {
            return;
        }

        Block block = ForgeRegistries.BLOCKS.getValue(resourceLocation);
        if (block == null || block == Blocks.AIR) {
            return;
        }

        Set<Integer> metas = entry.getMetas();
        Map<String, String> propertyPredicates = entry.getPropertyPredicates();

        if (!metas.isEmpty()) {
            for (IBlockState state : block.getBlockState().getValidStates()) {
                try {
                    int stateMeta = block.getMetaFromState(state);
                    if (metas.contains(stateMeta)) {
                        idMap.putIfAbsent(state, intId);
                    }
                } catch (Throwable ignored) {
                }
            }
            for (Integer meta : metas) {
                if (meta != null && meta >= 0 && meta < 16) {
                    try {
                        IBlockState fromMeta = block.getStateFromMeta(meta);
                        if (fromMeta != null) {
                            idMap.putIfAbsent(fromMeta, intId);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
            return;
        }

        if (propertyPredicates.isEmpty()) {
            for (IBlockState state : block.getBlockState().getValidStates()) {
                idMap.putIfAbsent(state, intId);
            }
            return;
        }

        Map<IProperty<?>, String> properties = new HashMap<>();
        BlockStateContainer stateManager = block.getBlockState();

        propertyPredicates.forEach((key, value) -> {
            IProperty<?> property = stateManager.getProperty(key);
            if (property == null) {
                return;
            }
            properties.put(property, value);
        });

        if (properties.isEmpty()) {
            return;
        }

        for (IBlockState state : stateManager.getValidStates()) {
            if (checkState(state, properties)) {
                idMap.putIfAbsent(state, intId);
            }
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static boolean checkState(IBlockState state, Map<IProperty<?>, String> expectedValues) {
        for (Map.Entry<IProperty<?>, String> condition : expectedValues.entrySet()) {
            IProperty property = condition.getKey();
            String expectedValue = condition.getValue();
            String actualValue = property.getName(state.getValue(property));
            if (!expectedValue.equals(actualValue)) {
                return false;
            }
        }
        return true;
    }
}
