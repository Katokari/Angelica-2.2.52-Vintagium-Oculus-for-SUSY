package com.gtnewhorizons.angelica.mixins.early;

import com.gtnewhorizons.angelica.dynamiclights.DynamicLights;
import com.gtnewhorizons.angelica.dynamiclights.IDynamicLightSource;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class MixinEntity_DynamicLights implements IDynamicLightSource {

    @Shadow public World world;
    @Shadow public double posX;
    @Shadow public double posY;
    @Shadow public double posZ;
    @Shadow public boolean isDead;
    @Shadow public abstract float getEyeHeight();

    @Unique private int angelica$luminance = 0;
    @Unique private int angelica$lastLuminance = 0;
    @Unique private double angelica$prevX;
    @Unique private double angelica$prevY;
    @Unique private double angelica$prevZ;
    @Unique private LongOpenHashSet angelica$trackedLitChunkPos = new LongOpenHashSet();

    @Override
    public double angelica$getDynamicLightX() {
        return this.posX;
    }

    @Override
    public double angelica$getDynamicLightY() {
        return this.posY + this.getEyeHeight();
    }

    @Override
    public double angelica$getDynamicLightZ() {
        return this.posZ;
    }

    @Override
    public int angelica$getLuminance() {
        return this.angelica$luminance;
    }

    @Override
    public void angelica$resetDynamicLight() {
        this.angelica$lastLuminance = 0;
        this.angelica$luminance = 0;
    }

    @Inject(method = "onUpdate", at = @At("TAIL"))
    private void angelica$onDynamicLightTick(CallbackInfo ci) {
        if (this.world == null || !this.world.isRemote) {
            return;
        }
        if (this.isDead) {
            angelica$setDynamicLightEnabled(false);
            return;
        }
        if (!DynamicLights.isEnabled()) {
            return;
        }
        int lum = DynamicLights.getLuminanceFromEntity((Entity) (Object) this);
        if (lum > 0) {
            angelica$setDynamicLightEnabled(true);
        } else if (this.angelica$luminance > 0) {
            angelica$setDynamicLightEnabled(false);
        }
    }

    @Inject(method = "setDead", at = @At("HEAD"))
    private void angelica$onEntityDead(CallbackInfo ci) {
        if (this.world != null && this.world.isRemote) {
            angelica$setDynamicLightEnabled(false);
        }
    }

    @Unique
    private void angelica$setDynamicLightEnabled(boolean enabled) {
        if (enabled) {
            DynamicLights.get().addLightSource(this);
        } else {
            this.angelica$resetDynamicLight();
            DynamicLights.get().removeLightSource(this);
        }
    }

    @Override
    public boolean angelica$updateDynamicLight() {
        if (!DynamicLights.isEnabled() || this.isDead) {
            return false;
        }
        double deltaX = this.posX - this.angelica$prevX;
        double deltaY = this.posY - this.angelica$prevY;
        double deltaZ = this.posZ - this.angelica$prevZ;

        int luminance = DynamicLights.getLuminanceFromEntity((Entity) (Object) this);

        if (Math.abs(deltaX) > 0.1D || Math.abs(deltaY) > 0.1D || Math.abs(deltaZ) > 0.1D || luminance != this.angelica$lastLuminance) {
            this.angelica$prevX = this.posX;
            this.angelica$prevY = this.posY;
            this.angelica$prevZ = this.posZ;
            this.angelica$luminance = luminance;
            this.angelica$lastLuminance = luminance;

            LongOpenHashSet newPos = new LongOpenHashSet();
            if (luminance > 0) {
                BlockPos eyeBlockPos = new BlockPos(
                    MathHelper.floor(this.posX),
                    MathHelper.floor(this.posY + this.getEyeHeight()),
                    MathHelper.floor(this.posZ));
                DynamicLights.updateTrackedChunks(eyeBlockPos, this.angelica$trackedLitChunkPos, newPos);
            }
            angelica$scheduleTrackedChunksRebuild();
            this.angelica$trackedLitChunkPos = newPos;
            return true;
        }
        return false;
    }

    @Override
    public void angelica$scheduleTrackedChunksRebuild() {
        if (this.angelica$trackedLitChunkPos == null || this.angelica$trackedLitChunkPos.isEmpty()) {
            return;
        }
        LongIterator iter = this.angelica$trackedLitChunkPos.iterator();
        while (iter.hasNext()) {
            DynamicLights.scheduleChunkRebuild(iter.nextLong(), true);
        }
    }
}
