package dev.nyx.client.mixin;

import dev.nyx.client.ui.Crosshair;
import dev.nyx.client.ui.MenuConfig;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.function.Function;

/** 1.21.4: podmienia sam rysunek celownika; wskaźnik ataku i celownik F3 zostają vanilla. */
@Mixin(Gui.class)
public abstract class CrosshairMixin {
    @Redirect(method = "renderCrosshair", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Ljava/util/function/Function;Lnet/minecraft/resources/ResourceLocation;IIII)V"))
    private void nyx$crosshair(GuiGraphics g, Function<ResourceLocation, RenderType> type, ResourceLocation sprite, int x, int y, int w, int h) {
        if (MenuConfig.get().crosshair) Crosshair.render(g);
        else g.blitSprite(type, sprite, x, y, w, h);
    }
}
