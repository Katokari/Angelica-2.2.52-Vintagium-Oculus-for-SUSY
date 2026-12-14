package net.coderbot.iris.compat.sodium.mixin;

import com.gtnewhorizons.angelica.config.AngelicaGuiConfig;
import me.jellysquid.mods.sodium.client.gui.SodiumOptionsGUI;
import me.jellysquid.mods.sodium.client.gui.widgets.FlatButtonWidget;
import me.jellysquid.mods.sodium.client.util.Dim2i;
import net.coderbot.iris.gui.screen.ShaderPackScreen;
import net.minecraft.client.gui.GuiScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * Adds "Shader Packs..." and "Angelica..." buttons to Vintagium's video settings screen.
 */
@Mixin(value = SodiumOptionsGUI.class, remap = false)
public abstract class MixinSodiumOptionsGUI extends GuiScreen {

    @SuppressWarnings({ "rawtypes", "unchecked" })
    @Inject(method = "rebuildGUI", at = @At("RETURN"))
    private void iris$addShaderAndAngelicaButtons(CallbackInfo ci) {
        int y = this.height - 26;

        FlatButtonWidget shaderButton = new FlatButtonWidget(
                new Dim2i(6, y, 100, 20),
                "Shader Packs...",
                () -> this.mc.displayGuiScreen(new ShaderPackScreen(this))
        );

        FlatButtonWidget angelicaButton = new FlatButtonWidget(
                new Dim2i(110, y, 82, 20),
                "Angelica...",
                () -> this.mc.displayGuiScreen(new AngelicaGuiConfig(this))
        );

        try {
            java.lang.reflect.Field childrenField = SodiumOptionsGUI.class.getDeclaredField("children");
            childrenField.setAccessible(true);
            List children = (List) childrenField.get(this);
            children.add(shaderButton);
            children.add(angelicaButton);

            java.lang.reflect.Field drawableField = SodiumOptionsGUI.class.getDeclaredField("drawable");
            drawableField.setAccessible(true);
            List drawable = (List) drawableField.get(this);
            drawable.add(shaderButton);
            drawable.add(angelicaButton);
        } catch (Exception e) {
            net.coderbot.iris.Iris.logger.error("Failed to add Shader/Angelica buttons to Sodium options", e);
        }
    }
}
