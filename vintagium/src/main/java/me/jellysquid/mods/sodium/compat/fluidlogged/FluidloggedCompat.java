package me.jellysquid.mods.sodium.compat.fluidlogged;

import git.jbredwards.fluidlogged_api.api.util.FluidState;
import it.unimi.dsi.fastutil.shorts.Short2ObjectMap;
import me.jellysquid.mods.sodium.client.util.math.ChunkSectionPos;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.fml.common.Loader;

/**
 * Thread-safe Fluidlogged-API v3.x snapshot helper for Sodium/Vintagium chunk cloning.
 * Snapshots non-empty fluidlogged states on the main thread when {@code ClonedChunkSection}
 * is populated so background chunk build workers never touch live {@code Chunk} capabilities.
 */
public final class FluidloggedCompat {

    public static final boolean FLUIDLOGGED_LOADED = Loader.isModLoaded("fluidlogged_api");

    private FluidloggedCompat() {}

    public static void captureSectionFluids(Chunk chunk, ChunkSectionPos sectionPos, Short2ObjectMap<IBlockState> out) {
        if (!FLUIDLOGGED_LOADED) {
            return;
        }
        final int minX = sectionPos.getMinX();
        final int minY = sectionPos.getMinY();
        final int minZ = sectionPos.getMinZ();
        if (minY < 0 || minY >= 256) {
            return;
        }
        final BlockPos.MutableBlockPos mpos = new BlockPos.MutableBlockPos();
        for (int y = 0; y < 16; y++) {
            final int wy = minY + y;
            for (int z = 0; z < 16; z++) {
                final int wz = minZ + z;
                for (int x = 0; x < 16; x++) {
                    mpos.setPos(minX + x, wy, wz);
                    FluidState fs = FluidState.getFromProvider(chunk, mpos);
                    if (fs != null && !fs.isEmpty()) {
                        IBlockState state = fs.getState();
                        if (state != null) {
                            out.put((short) (x << 8 | z << 4 | y), state);
                        }
                    }
                }
            }
        }
    }
}
