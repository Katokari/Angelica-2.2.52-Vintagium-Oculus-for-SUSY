package com.gtnewhorizons.angelica.dynamiclights;

import baubles.api.BaublesApi;
import baubles.api.cap.IBaublesItemHandler;
import com.gtnewhorizons.angelica.config.AngelicaConfig;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import me.jellysquid.mods.sodium.client.model.light.DynamicLightHook;
import me.jellysquid.mods.sodium.client.render.SodiumWorldRenderer;
import net.irisshaders.iris.api.v0.IrisApi;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.ICamera;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.entity.item.EntityEnderCrystal;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityTNTPrimed;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.monster.EntityBlaze;
import net.minecraft.entity.monster.EntityCreeper;
import net.minecraft.entity.monster.EntityMagmaCube;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityFireball;
import net.minecraft.entity.projectile.EntitySpectralArrow;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fml.common.Loader;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Set;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * Port of GTNewHorizons Angelica 2.2.52 Dynamic Lights to Minecraft 1.12.2 + Vintagium/Sodium.
 */
public class DynamicLights implements DynamicLightHook.Provider {

    private static DynamicLights instance;

    public static DynamicLightsMode Mode = DynamicLightsMode.REALTIME;
    public static boolean ShaderForce = false;
    public static boolean FrustumCullingEnabled = true;
    public static boolean AdaptiveTickingEnabled = true;

    private static final boolean BAUBLES_LOADED = Loader.isModLoaded("baubles");
    private static final double MAX_RADIUS = 7.75D;
    private static final double MAX_RADIUS_SQUARED = MAX_RADIUS * MAX_RADIUS;

    private final Set<IDynamicLightSource> dynamicLightSources = new ObjectOpenHashSet<>();
    private volatile IDynamicLightSource[] lightSourceArray = new IDynamicLightSource[0];
    private final ReentrantReadWriteLock lightSourcesLock = new ReentrantReadWriteLock();
    private volatile int lightSourceCount = 0;
    private final ChunkRebuildManager chunkRebuildManager = new ChunkRebuildManager();
    private long lastUpdate = System.currentTimeMillis();

    private DynamicLights() {
        DynamicLightHook.setProvider(this);
    }

    public static DynamicLights get() {
        if (instance == null) {
            instance = new DynamicLights();
        }
        return instance;
    }

    public static void init() {
        get();
    }

    public static boolean isEnabled() {
        return AngelicaConfig.enableDynamicLights
            && Mode.isEnabled()
            && (ShaderForce || !IrisApi.getInstance().isShaderPackInUse());
    }

    @Override
    public boolean isActive() {
        return isEnabled() && this.lightSourceCount > 0;
    }

    public boolean hasLightSources() {
        return this.lightSourceCount > 0;
    }

    private void rebuildLightSourceArray() {
        this.lightSourceArray = this.dynamicLightSources.toArray(new IDynamicLightSource[0]);
    }

    public void updateAll(@Nullable ICamera camera) {
        if (!isEnabled()) {
            if (this.lightSourceCount > 0) {
                clearLightSources();
            }
            return;
        }

        final long now = System.currentTimeMillis();
        if (now >= this.lastUpdate + Mode.getDelay()) {
            this.lastUpdate = now;

            double cameraX = 0.0D, cameraY = 0.0D, cameraZ = 0.0D;
            double lookDirX = 0.0D, lookDirZ = 1.0D;
            int worldTick = 0;

            if (AdaptiveTickingEnabled) {
                final Minecraft mc = Minecraft.getMinecraft();
                Entity view = mc.getRenderViewEntity();
                if (mc.world != null && view != null) {
                    cameraX = view.posX;
                    cameraY = view.posY + view.getEyeHeight();
                    cameraZ = view.posZ;
                    worldTick = (int) (mc.world.getTotalWorldTime() & 0x7FFFFFFF);
                    double yawRad = Math.toRadians(view.rotationYaw);
                    lookDirX = -Math.sin(yawRad);
                    lookDirZ = Math.cos(yawRad);
                }
            }

            IDynamicLightSource[] snapshot = this.lightSourceArray;
            for (IDynamicLightSource lightSource : snapshot) {
                if (AdaptiveTickingEnabled) {
                    AdaptiveTickMode tickMode = AdaptiveTickCalculator.calculate(
                        lightSource, cameraX, cameraY, cameraZ, lookDirX, lookDirZ);
                    if (!tickMode.shouldTickThisFrame(worldTick, lightSource.hashCode())) {
                        continue;
                    }
                }
                lightSource.angelica$updateDynamicLight();
            }
        }

        this.chunkRebuildManager.processVisible(FrustumCullingEnabled ? camera : null);
    }

    public void addLightSource(@NotNull IDynamicLightSource lightSource) {
        this.lightSourcesLock.writeLock().lock();
        try {
            if (this.dynamicLightSources.add(lightSource)) {
                this.lightSourceCount = this.dynamicLightSources.size();
                rebuildLightSourceArray();
            }
        } finally {
            this.lightSourcesLock.writeLock().unlock();
        }
    }

    public void removeLightSource(@NotNull IDynamicLightSource lightSource) {
        this.lightSourcesLock.writeLock().lock();
        try {
            if (this.dynamicLightSources.remove(lightSource)) {
                this.lightSourceCount = this.dynamicLightSources.size();
                rebuildLightSourceArray();
                lightSource.angelica$scheduleTrackedChunksRebuild();
            }
        } finally {
            this.lightSourcesLock.writeLock().unlock();
        }
    }

    public void clearLightSources() {
        this.lightSourcesLock.writeLock().lock();
        try {
            for (IDynamicLightSource it : this.dynamicLightSources) {
                if (it.angelica$getLuminance() > 0) {
                    it.angelica$resetDynamicLight();
                }
                it.angelica$scheduleTrackedChunksRebuild();
            }
            this.dynamicLightSources.clear();
            this.lightSourceCount = 0;
            this.lightSourceArray = new IDynamicLightSource[0];
        } finally {
            this.lightSourcesLock.writeLock().unlock();
        }
        this.chunkRebuildManager.clear();
    }

    @Override
    public double getDynamicLightLevel(int x, int y, int z) {
        double result = 0.0D;
        IDynamicLightSource[] snapshot = this.lightSourceArray;
        for (IDynamicLightSource lightSource : snapshot) {
            result = maxDynamicLightLevel(x, y, z, lightSource, result);
        }
        return MathHelper.clamp(result, 0.0D, 15.0D);
    }

    public static double maxDynamicLightLevel(int x, int y, int z, @NotNull IDynamicLightSource lightSource, double currentLightLevel) {
        final int luminance = lightSource.angelica$getLuminance();
        if (luminance > 0) {
            final double dx = x - lightSource.angelica$getDynamicLightX() + 0.5D;
            final double dy = y - lightSource.angelica$getDynamicLightY() + 0.5D;
            final double dz = z - lightSource.angelica$getDynamicLightZ() + 0.5D;

            final double distanceSquared = dx * dx + dy * dy + dz * dz;
            if (distanceSquared <= MAX_RADIUS_SQUARED) {
                final double multiplier = 1.0D - Math.sqrt(distanceSquared) / MAX_RADIUS;
                final double lightLevel = multiplier * (double) luminance;
                if (lightLevel > currentLightLevel) {
                    return lightLevel;
                }
            }
        }
        return currentLightLevel;
    }

    @Override
    public int getLightmapWithDynamicLight(int x, int y, int z, int lightmap) {
        return getLightmapWithDynamicLight(getDynamicLightLevel(x, y, z), lightmap);
    }

    public int getLightmapWithDynamicLight(double dynamicLightLevel, int lightmap) {
        if (dynamicLightLevel > 0.0D) {
            final int blockLevel = (lightmap & 0xFFFF) >> 4;
            if (dynamicLightLevel > blockLevel) {
                final int luminance = (int) (dynamicLightLevel * 16.0D);
                lightmap &= 0xFFF00000;
                lightmap |= luminance & 0x000FFFFF;
            }
        }
        return lightmap;
    }

    public static void scheduleChunkRebuild(int chunkX, int chunkY, int chunkZ, boolean immediate) {
        if (chunkY < 0 || chunkY >= 16) {
            return;
        }
        if (!immediate && FrustumCullingEnabled && instance != null) {
            instance.chunkRebuildManager.requestRebuild(chunkX, chunkY, chunkZ);
        } else {
            SodiumWorldRenderer renderer = SodiumWorldRenderer.getInstance();
            if (renderer != null) {
                renderer.scheduleRebuildForChunk(chunkX, chunkY, chunkZ, false);
            }
        }
    }

    public static void scheduleChunkRebuild(long packedPos, boolean immediate) {
        scheduleChunkRebuild(
            ChunkRebuildManager.unpackX(packedPos),
            ChunkRebuildManager.unpackY(packedPos),
            ChunkRebuildManager.unpackZ(packedPos),
            immediate);
    }

    public static void updateTrackedChunks(BlockPos blockPos, @Nullable LongOpenHashSet oldSet, @Nullable LongOpenHashSet newSet) {
        final int chunkX = blockPos.getX() >> 4;
        final int chunkY = blockPos.getY() >> 4;
        final int chunkZ = blockPos.getZ() >> 4;

        final EnumFacing dirX = ((blockPos.getX() & 15) >= 8) ? EnumFacing.EAST : EnumFacing.WEST;
        final EnumFacing dirY = ((blockPos.getY() & 15) >= 8) ? EnumFacing.UP : EnumFacing.DOWN;
        final EnumFacing dirZ = ((blockPos.getZ() & 15) >= 8) ? EnumFacing.SOUTH : EnumFacing.NORTH;

        for (int i = 0; i < 8; i++) {
            int cx = chunkX + ((i & 1) != 0 ? dirX.getXOffset() : 0);
            int cy = chunkY + ((i & 2) != 0 ? dirY.getYOffset() : 0);
            int cz = chunkZ + ((i & 4) != 0 ? dirZ.getZOffset() : 0);
            if (cy < 0 || cy >= 16) {
                continue;
            }
            long packed = ChunkRebuildManager.packChunkPos(cx, cy, cz);
            if (oldSet == null || !oldSet.remove(packed)) {
                scheduleChunkRebuild(cx, cy, cz, false);
            }
            if (newSet != null) {
                newSet.add(packed);
            }
        }
    }

    public static int getLuminanceFromEntity(@NotNull Entity entity) {
        if (entity.isBurning()) {
            return 15;
        }
        if (entity instanceof EntityLightningBolt) {
            return 15;
        }
        if (entity instanceof EntityBlaze || entity instanceof EntityFireball || entity instanceof EntityTNTPrimed) {
            return 15;
        }
        if (entity instanceof EntityEnderCrystal) {
            return 14;
        }
        if (entity instanceof EntitySpectralArrow) {
            return 12;
        }
        if (entity instanceof EntityMagmaCube) {
            return ((EntityMagmaCube) entity).squishFactor > 0.6F ? 13 : 8;
        }
        if (entity instanceof EntityXPOrb) {
            return 7;
        }
        if (entity instanceof EntityCreeper) {
            EntityCreeper creeper = (EntityCreeper) entity;
            if (creeper.getCreeperState() > 0 || creeper.getPowered()) {
                return 15;
            }
        }
        if (entity instanceof EntityItem) {
            return getLuminanceFromItemStack(((EntityItem) entity).getItem(), entity.isInsideOfMaterial(net.minecraft.block.material.Material.WATER));
        }

        int luminance = 0;
        boolean inWater = entity.isInsideOfMaterial(net.minecraft.block.material.Material.WATER);

        if (entity instanceof EntityLivingBase) {
            EntityLivingBase living = (EntityLivingBase) entity;
            for (ItemStack equipment : living.getEquipmentAndArmor()) {
                if (!equipment.isEmpty()) {
                    luminance = Math.max(luminance, getLuminanceFromItemStack(equipment, inWater));
                }
            }
            if (BAUBLES_LOADED && living instanceof EntityPlayer) {
                luminance = Math.max(luminance, getBaublesLuminance((EntityPlayer) living, inWater));
            }
        }
        return luminance;
    }

    private static int getBaublesLuminance(EntityPlayer player, boolean inWater) {
        int maxLum = 0;
        try {
            IBaublesItemHandler handler = BaublesApi.getBaublesHandler(player);
            if (handler != null) {
                int slots = handler.getSlots();
                for (int i = 0; i < slots; i++) {
                    ItemStack stack = handler.getStackInSlot(i);
                    if (!stack.isEmpty()) {
                        maxLum = Math.max(maxLum, getLuminanceFromItemStack(stack, inWater));
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return maxLum;
    }

    @SuppressWarnings("deprecation")
    public static int getLuminanceFromItemStack(@NotNull ItemStack stack, boolean submergedInWater) {
        if (stack.isEmpty()) {
            return 0;
        }
        Item item = stack.getItem();
        if (item instanceof ItemBlock) {
            Block block = ((ItemBlock) item).getBlock();
            if (submergedInWater && (block == Blocks.TORCH || block == Blocks.REDSTONE_TORCH || block == Blocks.FIRE)) {
                return 0;
            }
            try {
                IBlockState state = block.getStateFromMeta(stack.getMetadata());
                int light = state.getLightValue();
                if (light > 0) {
                    return light;
                }
            } catch (Throwable ignored) {
                int light = block.getDefaultState().getLightValue();
                if (light > 0) {
                    return light;
                }
            }
        }

        if (item == Items.LAVA_BUCKET) {
            return 15;
        }
        if (item == Items.BLAZE_ROD || item == Items.BLAZE_POWDER) {
            return submergedInWater ? 0 : 10;
        }
        if (item == Items.GLOWSTONE_DUST || item == Items.PRISMARINE_CRYSTALS || item == Items.NETHER_STAR) {
            return 12;
        }
        if (item == Items.MAGMA_CREAM) {
            return 8;
        }

        // Check Forge fluid containers (e.g. GregTech / Forge universal buckets / cells holding hot/glowing fluids)
        try {
            FluidStack fluid = FluidUtil.getFluidContained(stack);
            if (fluid != null && fluid.getFluid() != null) {
                int fluidLum = fluid.getFluid().getLuminosity(fluid);
                if (fluidLum > 0) {
                    return Math.min(15, fluidLum);
                }
            }
        } catch (Throwable ignored) {
        }

        return 0;
    }
}
