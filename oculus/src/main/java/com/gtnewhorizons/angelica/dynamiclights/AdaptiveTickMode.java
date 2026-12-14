package com.gtnewhorizons.angelica.dynamiclights;

/**
 * Defines tick modes for adaptive dynamic light updates.
 */
public enum AdaptiveTickMode {
    REAL_TIME(1),
    SLOW(5),
    SLOWER(10),
    BACKGROUND(20);

    private final int delay;

    AdaptiveTickMode(int delay) {
        this.delay = delay;
    }

    public int getDelay() {
        return delay;
    }

    public boolean shouldTickThisFrame(int worldTick, int sourceHash) {
        if (delay <= 1) {
            return true;
        }
        return (worldTick % delay) == Math.abs(sourceHash % delay);
    }
}
