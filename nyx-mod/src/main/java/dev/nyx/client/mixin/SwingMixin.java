package dev.nyx.client.mixin;

import dev.nyx.client.ui.Visuals;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Prędkość animacji machania – tylko twoja postać, tylko wygląd. */
@Mixin(LivingEntity.class)
public abstract class SwingMixin {
    @Inject(method = "getCurrentSwingDuration", at = @At("RETURN"), cancellable = true)
    private void nyx$swing(CallbackInfoReturnable<Integer> cir) {
        if ((Object) this == Minecraft.getInstance().player) cir.setReturnValue(Visuals.swingDuration(cir.getReturnValueI()));
    }
}
