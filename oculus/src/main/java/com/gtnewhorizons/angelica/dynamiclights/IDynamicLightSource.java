package com.gtnewhorizons.angelica.dynamiclights;

public interface IDynamicLightSource {
    double angelica$getDynamicLightX();
    double angelica$getDynamicLightY();
    double angelica$getDynamicLightZ();
    int angelica$getLuminance();
    void angelica$resetDynamicLight();
    boolean angelica$updateDynamicLight();
    void angelica$scheduleTrackedChunksRebuild();
}
