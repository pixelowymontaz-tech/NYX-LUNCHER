package dev.nyx.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.nyx.client.ui.MenuConfig;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** No hurt camera: kamera nie przechyla się po oberwaniu. */
@Mixin(GameRenderer.class)
public abstract class NoHurtCamMixin {
    @Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true)
    private void nyx$noHurtCam(PoseStack ps, float partialTick, CallbackInfo ci) {
        if (MenuConfig.get().noHurtCam) ci.cancel();
    }
}
