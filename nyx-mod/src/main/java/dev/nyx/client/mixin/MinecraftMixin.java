package dev.nyx.client.mixin;

import dev.nyx.client.ui.NyxMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Podmienia menu główne Minecrafta na menu Nyx. */
@Mixin(Minecraft.class)
public class MinecraftMixin {
    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private Screen nyx$menu(Screen screen) {
        return screen instanceof TitleScreen ? new NyxMenu() : screen;
    }
}
