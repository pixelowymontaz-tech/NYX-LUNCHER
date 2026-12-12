package dev.nyx.client.mixin;

import dev.nyx.client.ui.Hearts;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.function.Function;

/** 1.21.4: własne serca w pasku życia (zwykłe, puste i absorpcja). */
@Mixin(Gui.class)
public abstract class HeartMixin {
    @Redirect(method = "renderHeart", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Ljava/util/function/Function;Lnet/minecraft/resources/ResourceLocation;IIII)V"))
    private void nyx$heart(GuiGraphics g, Function<ResourceLocation, RenderType> type, ResourceLocation sprite, int x, int y, int w, int h) {
        if (!Hearts.hudHeart(g, sprite, x, y)) g.blitSprite(type, sprite, x, y, w, h);
    }
}
