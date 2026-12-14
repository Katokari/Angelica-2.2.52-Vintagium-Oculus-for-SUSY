package com.gtnewhorizons.angelica.mixins.early;

import com.gtnewhorizons.angelica.dynamiclights.DynamicLights;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(World.class)
public abstract class MixinWorld_DynamicLights {

    @Shadow @Final public boolean isRemote;
    @Shadow public abstract IBlockState getBlockState(BlockPos pos);

    @Inject(method = "getCombinedLight(Lnet/minecraft/util/math/BlockPos;I)I", at = @At("RETURN"), cancellable = true)
    private void angelica$injectDynamicCombinedLight(BlockPos pos, int lightValue, CallbackInfoReturnable<Integer> cir) {
        if (!this.isRemote) {
            return;
        }
        DynamicLights dl = DynamicLights.get();
        if (!dl.isActive()) {
            return;
        }
        if (!this.getBlockState(pos).isOpaqueCube()) {
            int vanilla = cir.getReturnValueI();
            int modified = dl.getLightmapWithDynamicLight(pos.getX(), pos.getY(), pos.getZ(), vanilla);
            if (modified != vanilla) {
                cir.setReturnValue(modified);
            }
        }
    }
}
