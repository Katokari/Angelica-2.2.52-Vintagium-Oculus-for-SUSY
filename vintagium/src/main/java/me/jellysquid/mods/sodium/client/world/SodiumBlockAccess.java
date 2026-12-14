package me.jellysquid.mods.sodium.client.world;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.biome.BiomeColorHelper;

import javax.annotation.Nullable;

/**
 * Contains extensions to the vanilla {@link IBlockAccess}.
 */
public interface SodiumBlockAccess extends IBlockAccess {
    int getBlockTint(BlockPos pos, BiomeColorHelper.ColorResolver resolver);

    @Nullable
    default IBlockState getFluidBlockState(BlockPos pos) {
        return null;
    }
}
