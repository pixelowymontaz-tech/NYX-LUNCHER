package dev.nyx.client.mixin;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import dev.nyx.client.ui.Crosshair;
import dev.nyx.client.ui.MenuConfig;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Podmienia sam rysunek celownika; wskaźnik ataku i celownik F3 zostają vanilla. */
@Mixin(Gui.class)
public abstract class CrosshairMixin {
    @Redirect(method = "renderCrosshair", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private void nyx$crosshair(GuiGraphics g, RenderPipeline pipeline, Identifier sprite, int x, int y, int w, int h) {
        if (MenuConfig.get().crosshair) Crosshair.render(g);
        else g.blitSprite(pipeline, sprite, x, y, w, h);
    }
}
