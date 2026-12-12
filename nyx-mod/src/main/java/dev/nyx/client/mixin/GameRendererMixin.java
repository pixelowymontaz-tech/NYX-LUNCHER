package dev.nyx.client.mixin;

import com.mojang.blaze3d.resource.CrossFrameResourcePool;
import dev.nyx.client.ui.MotionBlur;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Motion blur po narysowaniu świata, a przed ręką i HUD-em (one zostają ostre). */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Shadow
    @Final
    private CrossFrameResourcePool resourcePool;

    @Inject(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/CommandEncoder;clearDepthTexture(Lcom/mojang/blaze3d/textures/GpuTexture;D)V"))
    private void nyx$motionBlur(DeltaTracker tracker, CallbackInfo ci) {
        MotionBlur.apply(resourcePool);
    }
}
