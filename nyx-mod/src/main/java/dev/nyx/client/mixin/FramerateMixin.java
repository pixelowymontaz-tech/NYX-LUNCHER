package dev.nyx.client.mixin;

import com.mojang.blaze3d.platform.FramerateLimitTracker;
import dev.nyx.client.ui.AutoOpt;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Mniej FPS, gdy gra jest w tle. */
@Mixin(FramerateLimitTracker.class)
public abstract class FramerateMixin {
    @Inject(method = "getFramerateLimit", at = @At("RETURN"), cancellable = true)
    private void nyx$background(CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(AutoOpt.limit(cir.getReturnValueI()));
    }
}
