package dev.nyx.client.mixin;

import dev.nyx.client.ui.Visuals;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Pogoda tylko u ciebie – dotyczy wyłącznie świata po stronie klienta. */
@Mixin(Level.class)
public abstract class WeatherMixin {
    @Inject(method = "getRainLevel", at = @At("RETURN"), cancellable = true)
    private void nyx$rain(float partial, CallbackInfoReturnable<Float> cir) {
        if ((Object) this instanceof ClientLevel) cir.setReturnValue(Visuals.rain(cir.getReturnValueF()));
    }

    @Inject(method = "getThunderLevel", at = @At("RETURN"), cancellable = true)
    private void nyx$thunder(float partial, CallbackInfoReturnable<Float> cir) {
        if ((Object) this instanceof ClientLevel) cir.setReturnValue(Visuals.thunder(cir.getReturnValueF()));
    }
}
