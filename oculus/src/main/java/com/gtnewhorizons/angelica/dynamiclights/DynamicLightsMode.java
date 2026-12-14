package com.gtnewhorizons.angelica.dynamiclights;

public enum DynamicLightsMode {
    OFF(0, false),
    SLOW(500, true),
    FAST(250, true),
    REALTIME(50, true);

    private final int delay;
    private final boolean enabled;

    DynamicLightsMode(int delay, boolean enabled) {
        this.delay = delay;
        this.enabled = enabled;
    }

    public int getDelay() {
        return this.delay;
    }

    public boolean isEnabled() {
        return this.enabled;
    }

    public static DynamicLightsMode fromName(String name) {
        if (name == null) {
            return REALTIME;
        }
        for (DynamicLightsMode mode : values()) {
            if (mode.name().equalsIgnoreCase(name.trim())) {
                return mode;
            }
        }
        return REALTIME;
    }
}
