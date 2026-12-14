package com.gtnewhorizons.angelica.config;

import com.gtnewhorizons.angelica.AngelicaMod;
import net.minecraft.client.gui.GuiScreen;
import net.minecraftforge.common.config.ConfigElement;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.fml.client.config.GuiConfig;
import net.minecraftforge.fml.client.config.IConfigElement;

import java.util.ArrayList;
import java.util.List;

public class AngelicaGuiConfig extends GuiConfig {

    public AngelicaGuiConfig(GuiScreen parentScreen) {
        super(
            parentScreen,
            getConfigElements(),
            AngelicaMod.MODID,
            false,
            false,
            "Angelica 2.2.52 Configuration"
        );
    }

    private static List<IConfigElement> getConfigElements() {
        List<IConfigElement> list = new ArrayList<>();
        Configuration cfg = AngelicaConfig.getConfiguration();
        if (cfg != null) {
            list.add(new ConfigElement(cfg.getCategory(AngelicaConfig.CAT_DYNAMIC_LIGHTS)));
            list.add(new ConfigElement(cfg.getCategory(AngelicaConfig.CAT_ZOOM)));
            list.add(new ConfigElement(cfg.getCategory(AngelicaConfig.CAT_FPS_REDUCER)));
            list.add(new ConfigElement(cfg.getCategory(AngelicaConfig.CAT_HUD_CACHING)));
            list.add(new ConfigElement(cfg.getCategory(AngelicaConfig.CAT_MENU_BLUR)));
        }
        return list;
    }

    @Override
    public void onGuiClosed() {
        super.onGuiClosed();
        AngelicaConfig.syncConfig(false);
    }
}
