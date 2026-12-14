package me.jellysquid.mods.sodium.client.model.light;

/**
 * Zero-overhead bridge allowing Angelica 1.12.2's DynamicLights module to illuminate
 * Sodium/Vintagium chunk meshes during smooth and flat light pipeline evaluation.
 */
public final class DynamicLightHook {

    public interface Provider {
        boolean isActive();
        int getLightmapWithDynamicLight(int x, int y, int z, int lightmap);
        double getDynamicLightLevel(int x, int y, int z);
    }

    private static volatile Provider provider;

    private DynamicLightHook() {}

    public static void setProvider(Provider p) {
        provider = p;
    }

    public static Provider getProvider() {
        return provider;
    }

    public static boolean hasDynamicLightAt(int x, int y, int z) {
        Provider p = provider;
        return p != null && p.isActive() && p.getDynamicLightLevel(x, y, z) > 0.0D;
    }

    public static int apply(int x, int y, int z, int lightmap) {
        Provider p = provider;
        if (p != null && p.isActive()) {
            return p.getLightmapWithDynamicLight(x, y, z, lightmap);
        }
        return lightmap;
    }
}
