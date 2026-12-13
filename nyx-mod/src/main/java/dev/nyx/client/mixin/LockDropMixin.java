package dev.nyx.client.mixin;

import dev.nyx.client.ui.LockItems;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lock items: Q / Ctrl+Q nie wyrzuca zablokowanego itemu. */
@Mixin(LocalPlayer.class)
public abstract class LockDropMixin {
    @Inject(method = "drop", at = @At("HEAD"), cancellable = true)
    private void nyx$lock(boolean all, CallbackInfoReturnable<Boolean> cir) {
        if (!LockItems.canDrop()) cir.setReturnValue(false);
    }
}
