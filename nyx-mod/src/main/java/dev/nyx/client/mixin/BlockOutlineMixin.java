package dev.nyx.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.nyx.client.ui.Visuals;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.state.LevelRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Obrys bloku: kolor, grubość i wypełnienie (ordinal 1 = zwykły obrys; 0 = dodatkowy przy wysokim kontraście). */
@Mixin(LevelRenderer.class)
public abstract class BlockOutlineMixin {
    private static final String HIT = "Lnet/minecraft/client/renderer/LevelRenderer;renderHitOutline(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;DDDLnet/minecraft/client/renderer/state/BlockOutlineRenderState;IF)V";

    @ModifyArg(method = "renderBlockOutline", at = @At(value = "INVOKE", target = HIT, ordinal = 1), index = 6)
    private int nyx$color(int color) {
        return Visuals.outlineColor(color);
    }

    @ModifyArg(method = "renderBlockOutline", at = @At(value = "INVOKE", target = HIT, ordinal = 1), index = 7)
    private float nyx$width(float width) {
        return Visuals.outlineWidth(width);
    }

    @Inject(method = "renderBlockOutline", at = @At(value = "INVOKE", target = HIT, ordinal = 1))
    private void nyx$fill(MultiBufferSource.BufferSource buffers, PoseStack ps, boolean translucent, LevelRenderState state, CallbackInfo ci) {
        Visuals.outlineFill(buffers, ps, state.blockOutlineRenderState);
    }
}
