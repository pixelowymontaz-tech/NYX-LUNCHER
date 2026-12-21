package dev.nyx.client.mixin;

import dev.nyx.client.ui.MenuConfig;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Wyłączenie chmur Minecrafta (opcja Nyx) – bez zmiany ustawień gry. */
@Mixin(Options.class)
public abstract class CloudsMixin {
    @Inject(method = "getCloudsType", at = @At("HEAD"), cancellable = true)
    private void nyx$noClouds(CallbackInfoReturnable<CloudStatus> cir) {
        if (MenuConfig.get().noClouds) cir.setReturnValue(CloudStatus.OFF);
    }
}
