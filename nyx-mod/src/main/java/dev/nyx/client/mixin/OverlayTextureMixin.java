package dev.nyx.client.mixin;

import dev.nyx.client.ui.Visuals;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Kolor trafienia: przejmij teksturę nakładki obrażeń, żeby móc ją przemalować. */
@Mixin(OverlayTexture.class)
public abstract class OverlayTextureMixin {
    @Shadow
    @Final
    private DynamicTexture texture;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void nyx$init(CallbackInfo ci) {
        Visuals.setOverlay(texture);
    }
}
