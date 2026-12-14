package me.jellysquid.mods.sodium.compat.susy;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.Loader;
import supersymmetry.api.util.RenderMaskManager;

/**
 * Integrates Supersymmetry's {@link RenderMaskManager} multiblock interior masking with
 * Sodium/Vintagium's off-thread chunk mesher and face culling.
 */
public final class SusyCompat {

    public static final boolean SUSY_LOADED = Loader.isModLoaded("susy");

    private SusyCompat() {}

    public static void beginChunkBuild() {
        if (SUSY_LOADED) {
            RenderMaskManager.isBuildingChunk.set(Boolean.TRUE);
        }
    }

    public static void endChunkBuild() {
        if (SUSY_LOADED) {
            RenderMaskManager.isBuildingChunk.set(Boolean.FALSE);
        }
    }

    public static boolean isModelDisabled(BlockPos pos) {
        return SUSY_LOADED && RenderMaskManager.isModelDisabled(pos);
    }

    public static boolean isSideUnmasked(BlockPos pos, EnumFacing dir) {
        return SUSY_LOADED && RenderMaskManager.isModelDisabled(pos.offset(dir));
    }
}
