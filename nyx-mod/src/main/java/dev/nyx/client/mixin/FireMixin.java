package dev.nyx.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.nyx.client.ui.Visuals;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Niższy ogień na ekranie przy podpaleniu. */
@Mixin(ScreenEffectRenderer.class)
public abstract class FireMixin {
    @Inject(method = "renderFire", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", shift = At.Shift.AFTER))
    //#if MC >= 12111
    private static void nyx$lowFire(PoseStack ps, MultiBufferSource buffers, TextureAtlasSprite sprite, CallbackInfo ci) {
    //#else
    //$$ private static void nyx$lowFire(PoseStack ps, MultiBufferSource buffers, CallbackInfo ci) {
    //#endif
        Visuals.fire(ps);
    }
}
