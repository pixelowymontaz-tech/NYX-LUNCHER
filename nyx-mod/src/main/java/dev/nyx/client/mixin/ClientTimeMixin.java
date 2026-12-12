package dev.nyx.client.mixin;

import dev.nyx.client.ui.Visuals;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Pora dnia tylko u ciebie (serwer nic nie wie). */
@Mixin(ClientLevel.ClientLevelData.class)
public abstract class ClientTimeMixin {
    @Inject(method = "getDayTime", at = @At("RETURN"), cancellable = true)
    private void nyx$time(CallbackInfoReturnable<Long> cir) {
        cir.setReturnValue(Visuals.dayTime(cir.getReturnValueJ()));
    }
}
