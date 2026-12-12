package dev.nyx.client.mixin;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import dev.nyx.client.ui.Hearts;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Własne serca w pasku życia (zwykłe, puste i absorpcja; trucizna/wither/zamrożenie zostają vanilla). */
@Mixin(Gui.class)
public abstract class HeartMixin {
    @Redirect(method = "renderHeart", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private void nyx$heart(GuiGraphics g, RenderPipeline pipeline, Identifier sprite, int x, int y, int w, int h) {
        if (!Hearts.hudHeart(g, sprite, x, y)) g.blitSprite(pipeline, sprite, x, y, w, h);
    }
}
