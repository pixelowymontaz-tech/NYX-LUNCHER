package dev.nyx.client.mixin;

import dev.nyx.client.ui.HudPack;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Efekty mikstur w stylu Nyx zamiast zwykłych ikon w rogu. */
@Mixin(Gui.class)
public abstract class EffectsMixin {
    @Inject(method = "renderEffects", at = @At("HEAD"), cancellable = true)
    private void nyx$hide(GuiGraphics g, DeltaTracker tracker, CallbackInfo ci) {
        if (HudPack.hidesVanilla()) ci.cancel();
    }
}
