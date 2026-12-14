package net.coderbot.iris.uniforms;

import net.coderbot.iris.gl.uniform.UniformHolder;
import net.coderbot.iris.gl.uniform.UniformUpdateFrequency;
import net.coderbot.iris.uniforms.transforms.SmoothedFloat;
import net.coderbot.iris.vendored.joml.Math;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;

// These expressions are copied directly from BSL and Complementary.

// TODO: Remove once custom uniforms are actually supported, this is just a temporary thing to get BSL & Complementary
// mostly working under Iris.
public class HardcodedCustomUniforms {
    private static final Minecraft client = Minecraft.getMinecraft();
    private static Biome storedBiome;

    public static void addHardcodedCustomUniforms(UniformHolder holder, FrameUpdateNotifier updateNotifier) {
        updateNotifier.addListener(() -> {
            if (Minecraft.getMinecraft().world != null && Minecraft.getMinecraft().getRenderViewEntity() != null) {
                BlockPos pos = Minecraft.getMinecraft().getRenderViewEntity().getPosition();
                storedBiome = Minecraft.getMinecraft().world.getBiome(pos);
            } else {
                storedBiome = null;
            }
        });

        CameraUniforms.CameraPositionTracker tracker = new CameraUniforms.CameraPositionTracker(updateNotifier);

        SmoothedFloat eyeInCave = new SmoothedFloat(6, 12, HardcodedCustomUniforms::getEyeInCave, updateNotifier);
        SmoothedFloat rainStrengthS = rainStrengthS(updateNotifier, 15, 15);
        SmoothedFloat rainStrengthShining = rainStrengthS(updateNotifier, 10, 11);
        SmoothedFloat rainStrengthS2 = rainStrengthS(updateNotifier, 70, 1);

        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "timeAngle", HardcodedCustomUniforms::getTimeAngle);
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "timeBrightness", HardcodedCustomUniforms::getTimeBrightness);
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "moonBrightness", HardcodedCustomUniforms::getMoonBrightness);
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "shadowFade", HardcodedCustomUniforms::getShadowFade);
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "rainStrengthS", rainStrengthS);
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "rainStrengthShiningStars", rainStrengthShining);
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "rainStrengthS2", rainStrengthS2);
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "blindFactor", HardcodedCustomUniforms::getBlindFactor);
        // The following uniforms are Complementary specific, used for the biome check and starter/TAA features.
        SmoothedFloat drySmooth = new SmoothedFloat(20, 10, () -> getRawPrecipitation() == 0 ? 1 : 0, updateNotifier);
        SmoothedFloat rainySmooth = new SmoothedFloat(20, 10, () -> getRawPrecipitation() == 1 ? 1 : 0, updateNotifier);
        SmoothedFloat snowySmooth = new SmoothedFloat(20, 10, () -> getRawPrecipitation() == 2 ? 1 : 0, updateNotifier);
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "isDry", drySmooth);
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "isRainy", rainySmooth);
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "isSnowy", snowySmooth);
        // Complementary Reimagined r5.x + EuphoriaPatches 1.11+ names
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "inDry", drySmooth);
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "inRainy", rainySmooth);
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "inSnowy", snowySmooth);
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "inPaleGarden", () -> 0.0f);
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "isCurrentBiomeModded",
                new SmoothedFloat(8, 8, HardcodedCustomUniforms::getIsCurrentBiomeModded, updateNotifier));
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "worldAgeSmooth", HardcodedCustomUniforms::getWorldAgeSmooth);
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "isEyeInCave", () -> CommonUniforms.isEyeInWater() == 0 ? eyeInCave.getAsFloat() : 0);
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "velocity", () -> getVelocity(tracker));
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "starter", getStarter(tracker, updateNotifier));
        // The following uniforms are Project Reimagined specific.
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "frameTimeSmooth", new SmoothedFloat(5, 5, SystemTimeUniforms.TIMER::getLastFrameTime, updateNotifier));
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "eyeBrightnessM", new SmoothedFloat(5, 5, HardcodedCustomUniforms::getEyeBrightnessM, updateNotifier));
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "eyeBrightnessM2",
                new SmoothedFloat(2, 2, () -> getEyeSkyBrightness() > 239.0f ? 1.0f : 0.0f, updateNotifier));
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "eyeBrightnessXM",
                new SmoothedFloat(5, 5, () -> getEyeBlockBrightness() / 240.0f, updateNotifier));
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "eyeBrightnessXM2",
                new SmoothedFloat(2, 2, () -> getEyeBlockBrightness() > 239.0f ? 1.0f : 0.0f, updateNotifier));
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "rainFactor", rainStrengthS);
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "thunderFactor",
                new SmoothedFloat(15, 15, HardcodedCustomUniforms::getThunderStrength, updateNotifier));

        // Frame modulo custom uniforms required by Complementary ACT ping-pong floodfill & WSR
        // (framemod8 is already registered by SystemTimeUniforms + ProgramUniforms float conversion)
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "framemod2", () -> (float) (SystemTimeUniforms.COUNTER.getAsInt() % 2));
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "framemod4", () -> (float) (SystemTimeUniforms.COUNTER.getAsInt() % 4));
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "framemod600", () -> (float) (SystemTimeUniforms.COUNTER.getAsInt() % 600));

        // Complementary r5.10 + EuphoriaPatches 1.11 custom uniforms
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "isSneaking",
                new SmoothedFloat(2.0f, 0.5f, HardcodedCustomUniforms::getSneakFactor, updateNotifier));
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "isSprinting",
                new SmoothedFloat(15.0f, 0.5f, HardcodedCustomUniforms::getSprintFactor, updateNotifier));
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "isShockwave",
                new SmoothedFloat(5.0f, 0.0f, HardcodedCustomUniforms::getSneakFactor, updateNotifier));
        holder.uniform1b(UniformUpdateFrequency.PER_FRAME, "isOnGround",
                () -> client.player != null && client.player.onGround);
        holder.uniform2f(UniformUpdateFrequency.PER_FRAME, "viewSize",
                () -> new net.coderbot.iris.vendored.joml.Vector2f(
                        Math.max(1, net.coderbot.iris.compat.MainRenderTarget.getWidth()),
                        Math.max(1, net.coderbot.iris.compat.MainRenderTarget.getHeight())));
        holder.uniform2f(UniformUpdateFrequency.PER_FRAME, "texelSize",
                () -> new net.coderbot.iris.vendored.joml.Vector2f(
                        1.0f / Math.max(1, net.coderbot.iris.compat.MainRenderTarget.getWidth()),
                        1.0f / Math.max(1, net.coderbot.iris.compat.MainRenderTarget.getHeight())));
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "inLushCave", () -> 0.0f);
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "inSand",
                new SmoothedFloat(15, 15, () -> (biomeNameContains("desert") || biomeNameContains("beach")) ? 1.0f : 0.0f, updateNotifier));
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "inRedSand",
                new SmoothedFloat(15, 15, () -> (biomeNameContains("mesa") || biomeNameContains("badlands")) ? 1.0f : 0.0f, updateNotifier));
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "inForest",
                new SmoothedFloat(15, 15, () -> biomeNameContains("forest") ? 1.0f : 0.0f, updateNotifier));
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "inJungle",
                new SmoothedFloat(15, 15, () -> biomeNameContains("jungle") ? 1.0f : 0.0f, updateNotifier));
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "inVanillaEnd",
                new SmoothedFloat(15, 15, () -> getIsCurrentBiomeModded() == 0.0f ? 1.0f : 0.0f, updateNotifier));
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "lightningFlashOptifine", () -> 0.0f);
        SmoothedFloat shaderStartV = new SmoothedFloat(0.0f, 1.0e14f,
                () -> SystemTimeUniforms.TIMER.getFrameTimeCounter() > 4.5f ? 1.0f : 0.0f, updateNotifier);
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "shaderStart",
                new SmoothedFloat(0.0f, 1.0e14f, () -> (float) SystemTimeUniforms.COUNTER.getAsInt(), updateNotifier));
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "shaderStartSmooth",
                new SmoothedFloat(20.0f, 20.0f, shaderStartV, updateNotifier));
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "waterAltitude", () -> {
            if (CommonUniforms.isEyeInWater() != 1) {
                return 61.9f;
            }
            return getEyeSkyBrightness() < 224.0f ? 61.9f : (float) (tracker.getCurrentCameraPositionY() - 1.0);
        });
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "worldTimeSmooth",
                () -> (float) getWorldDayTime() + CapturedRenderingState.INSTANCE.getTickDelta());

        // BSL biome category uniforms
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "isJungle", new SmoothedFloat(5, 5, () -> biomeNameContains("jungle") ? 1 : 0, updateNotifier));
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "isMushroom", new SmoothedFloat(5, 5, () -> biomeNameContains("mushroom") ? 1 : 0, updateNotifier));
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "isSavanna", new SmoothedFloat(5, 5, () -> biomeNameContains("savanna") ? 1 : 0, updateNotifier));
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "isSwamp", new SmoothedFloat(5, 5, () -> biomeNameContains("swamp") ? 1 : 0, updateNotifier));
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "isCold", new SmoothedFloat(5, 5, () -> {
            if (storedBiome == null) return 0f;
            return storedBiome.getDefaultTemperature() < 0.2f ? 1f : 0f;
        }, updateNotifier));
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "isMesa", new SmoothedFloat(5, 5, () -> biomeNameContains("mesa") || biomeNameContains("badlands") ? 1 : 0, updateNotifier));
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "isDesert", new SmoothedFloat(5, 5, () -> biomeNameContains("desert") ? 1 : 0, updateNotifier));

        // The following uniforms are Sildur's specific.
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "inSwamp", new SmoothedFloat(5, 5, () -> {
            if (storedBiome == null) {
                return 0;
            } else {
                // Check for swamp biome in 1.12.2
                return storedBiome.getBiomeName().toLowerCase().contains("swamp") ? 1 : 0;
            }
        }, updateNotifier));
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "BiomeTemp", () -> {
            if (storedBiome == null || client.getRenderViewEntity() == null) {
                return 0;
            } else {
                return storedBiome.getTemperature(client.getRenderViewEntity().getPosition());
            }
        });

        // The following uniforms are specific to Super Duper Vanilla Shaders.
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "day", HardcodedCustomUniforms::getDay);
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "night", HardcodedCustomUniforms::getNight);
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "dawnDusk", HardcodedCustomUniforms::getDawnDusk);
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "shdFade", HardcodedCustomUniforms::getShdFade);
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "isPrecipitationRain", new SmoothedFloat(6, 6, () -> (getRawPrecipitation() == 1 && tracker.getCurrentCameraPosition().y < 96.0f) ? 1 : 0, updateNotifier));

        // The following uniforms are specific to AstralEX, and require an active player.
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "touchmybody", new SmoothedFloat(0f, 0.1f, HardcodedCustomUniforms::getHurtFactor, updateNotifier));
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "sneakSmooth", new SmoothedFloat(2.0f, 0.9f, HardcodedCustomUniforms::getSneakFactor, updateNotifier));
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "burningSmooth", new SmoothedFloat(1.0f, 2.0f, HardcodedCustomUniforms::getBurnFactor, updateNotifier));
        SmoothedFloat smoothSpeed = new SmoothedFloat(1.0f, 1.5f, () -> getVelocity(tracker) / SystemTimeUniforms.TIMER.getLastFrameTime(), updateNotifier);
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "effectStrength", () -> getHyperSpeedStrength(smoothSpeed));
    }

    private static float getHyperSpeedStrength(SmoothedFloat smoothSpeed) {
        return (float) (1.0f - Math.exp(-smoothSpeed.getAsFloat() * 0.003906f));
    }

    private static float getBurnFactor() {
        return Minecraft.getMinecraft().player != null && Minecraft.getMinecraft().player.isBurning() ? 1.0f : 0f;
    }

    private static float getSneakFactor() {
        return Minecraft.getMinecraft().player != null && Minecraft.getMinecraft().player.isSneaking() ? 1.0f : 0f;
    }

    private static float getSprintFactor() {
        return Minecraft.getMinecraft().player != null && Minecraft.getMinecraft().player.isSprinting() ? 1.0f : 0f;
    }

    private static float getThunderStrength() {
        if (client.world == null) {
            return 0.0f;
        }
        return Math.clamp(0.0f, 1.0f, client.world.getThunderStrength(CapturedRenderingState.INSTANCE.getTickDelta()));
    }

    private static float getEyeBlockBrightness() {
        if (client.getRenderViewEntity() == null || client.world == null) {
            return 0.0f;
        }
        BlockPos eyeBlockPos = new BlockPos(
                client.getRenderViewEntity().posX,
                client.getRenderViewEntity().posY + client.getRenderViewEntity().getEyeHeight(),
                client.getRenderViewEntity().posZ
        );
        return client.world.getLightFor(EnumSkyBlock.BLOCK, eyeBlockPos) * 16.0f;
    }

    private static float getHurtFactor() {
        EntityPlayer player = Minecraft.getMinecraft().player;
        if (player == null) return 0f;
        return player.hurtTime > 0 || player.deathTime > 0 ? 0.4f : 0f;
    }

    private static float getEyeInCave() {
        if (client.getRenderViewEntity() == null) return 0.0f;
        if (client.getRenderViewEntity().posY + client.getRenderViewEntity().getEyeHeight() < 5.0) {
            return 1.0f - getEyeSkyBrightness() / 240F;
        }
        return 0.0f;
    }

    private static float getEyeBrightnessM() {
        return getEyeSkyBrightness() / 240F;
    }

    private static float getEyeSkyBrightness() {
        if (client.getRenderViewEntity() == null || client.world == null) {
            return 0;
        }

        BlockPos eyeBlockPos = new BlockPos(
            client.getRenderViewEntity().posX,
            client.getRenderViewEntity().posY + client.getRenderViewEntity().getEyeHeight(),
            client.getRenderViewEntity().posZ
        );

        int skyLight = client.world.getLightFor(EnumSkyBlock.SKY, eyeBlockPos);

        return skyLight * 16;
    }

    private static float getVelocity(CameraUniforms.CameraPositionTracker tracker) {
        float difX = (float) (tracker.getCurrentCameraPosition().x - tracker.getPreviousCameraPosition().x);
        float difY = (float) (tracker.getCurrentCameraPosition().y - tracker.getPreviousCameraPosition().y);
        float difZ = (float) (tracker.getCurrentCameraPosition().z - tracker.getPreviousCameraPosition().z);
        return Math.sqrt(difX * difX + difY * difY + difZ * difZ);
    }

    private static SmoothedFloat getStarter(CameraUniforms.CameraPositionTracker tracker, FrameUpdateNotifier notifier) {
        return new SmoothedFloat(20, 20, new SmoothedFloat(0, 31536000, () -> getMoving(tracker), notifier), notifier);
    }

    private static float getMoving(CameraUniforms.CameraPositionTracker tracker) {
        float difX = (float) (tracker.getCurrentCameraPosition().x - tracker.getPreviousCameraPosition().x);
        float difY = (float) (tracker.getCurrentCameraPosition().y - tracker.getPreviousCameraPosition().y);
        float difZ = (float) (tracker.getCurrentCameraPosition().z - tracker.getPreviousCameraPosition().z);
        float difSum = Math.abs(difX) + Math.abs(difY) + Math.abs(difZ);
        return (difSum > 0.0F && difSum < 1.0F) ? 1 : 0;
    }

    private static float getTimeAngle() {
        return getWorldDayTime() / 24000F;
    }

    private static int getWorldDayTime() {
        World world = Minecraft.getMinecraft().world;
        if (world == null) return 0;
        long timeOfDay = world.getWorldTime();
        // In 1.12.2, just use mod directly - no fixed time OptionalLong
        long dayTime = timeOfDay % 24000L;
        return (int) dayTime;
    }

    private static float getTimeBrightness() {
        return (float) java.lang.Math.max(java.lang.Math.sin(getTimeAngle() * java.lang.Math.PI * 2.0), 0.0);
    }

    private static float getMoonBrightness() {
        return (float) java.lang.Math.max(java.lang.Math.sin(getTimeAngle() * java.lang.Math.PI * (-2.0)), 0.0);
    }

    private static float getShadowFade() {
        return (float) Math.clamp(0.0, 1.0, 1.0 - (java.lang.Math.abs(java.lang.Math.abs(CelestialUniforms.getSunAngle() - 0.5) - 0.25) - 0.23) * 100.0);
    }

    private static SmoothedFloat rainStrengthS(FrameUpdateNotifier updateNotifier, float halfLifeUp, float halfLifeDown) {
        return new SmoothedFloat(halfLifeUp, halfLifeDown, CommonUniforms::getRainStrength, updateNotifier);
    }

    private static float getRawPrecipitation() {
        if (storedBiome == null) {
            return 0;
        }
        boolean isColdEnoughForSnow = storedBiome.isSnowyBiome()
                || (client.getRenderViewEntity() != null
                && storedBiome.getTemperature(client.getRenderViewEntity().getPosition()) < 0.15F);
        // 1.12.2 biome precipitation check (also respects Serene Seasons temperature hooks)
        if (!storedBiome.canRain() && !isColdEnoughForSnow) {
            return 0; // Dry
        } else if (isColdEnoughForSnow) {
            return 2; // Snow
        } else {
            return 1; // Rain
        }
    }

    private static float getIsCurrentBiomeModded() {
        if (storedBiome == null || storedBiome.getRegistryName() == null) {
            return 0.0f;
        }
        return "minecraft".equals(storedBiome.getRegistryName().getNamespace()) ? 0.0f : 1.0f;
    }

    private static float getWorldAgeSmooth() {
        World world = client.world;
        if (world == null) {
            return 0.0f;
        }
        return (float) (world.getTotalWorldTime() % 2400000L) + CapturedRenderingState.INSTANCE.getTickDelta();
    }

    private static boolean biomeNameContains(String name) {
        if (storedBiome == null) return false;
        return storedBiome.getBiomeName().toLowerCase().contains(name);
    }

    private static float getBlindFactor() {
        float blindFactorSqrt = (float) Math.clamp(0.0, 1.0, CommonUniforms.getBlindness() * 2.0 - 1.0);
        return blindFactorSqrt * blindFactorSqrt;
    }

    private static float frac(float value) {
        return java.lang.Math.abs(value % 1);
    }

    private static float getAdjTime() {
        return Math.abs(((((WorldTimeUniforms.getWorldDayTime()) / 1000.0f) + 6.0f) % 24.0f) - 12.0f);
    }

    private static float getDay() {
        return Math.clamp(0.0f, 1.0f, 5.4f - getAdjTime());
    }

    private static float getNight() {
        return Math.clamp(0.0f, 1.0f, getAdjTime() - 6.0f);
    }

    private static float getDawnDusk() {
        return (1.0f - getDay()) - getNight();
    }


    private static float getShdFade() {
        return (float) Math.clamp(0.0, 1.0, 1.0 - (Math.abs(Math.abs(CelestialUniforms.getSunAngle() - 0.5) - 0.25) - 0.225) * 40.0);
    }
}
