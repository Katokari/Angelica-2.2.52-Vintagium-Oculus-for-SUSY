package com.gtnewhorizons.angelica;

import com.gtnewhorizons.angelica.config.AngelicaConfig;
import com.gtnewhorizons.angelica.dynamiclights.DynamicLights;
import com.gtnewhorizons.angelica.zoom.Zoom;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.event.ConfigChangedEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.File;

@Mod(
    modid = AngelicaMod.MODID,
    name = AngelicaMod.NAME,
    version = AngelicaMod.VERSION,
    clientSideOnly = true,
    acceptableRemoteVersions = "*",
    guiFactory = "com.gtnewhorizons.angelica.config.AngelicaGuiFactory"
)
public class AngelicaMod {

    public static final String MODID = "angelica";
    public static final String NAME = "Angelica";
    public static final String VERSION = "2.2.52";
    public static final String KEY_CATEGORY = "key.categories.angelica";

    public static final Logger LOGGER = LogManager.getLogger(NAME);

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        File cfgFile = new File(event.getModConfigurationDirectory(), "angelica.cfg");
        AngelicaConfig.init(cfgFile);
        DynamicLights.init();
        MinecraftForge.EVENT_BUS.register(this);
        LOGGER.info("Initialized Angelica {} (1.12.2 Supersymmetry Port)", VERSION);
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        Zoom.init();
    }

    @SubscribeEvent
    public void onConfigChanged(ConfigChangedEvent.OnConfigChangedEvent event) {
        if (MODID.equals(event.getModID())) {
            AngelicaConfig.syncConfig(false);
        }
    }
}
