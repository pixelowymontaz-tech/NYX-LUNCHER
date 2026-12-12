package dev.nyx.client.mixin;

import dev.nyx.client.ui.Visuals;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Cząsteczki trafień – tylko efekt u ciebie, atak działa normalnie. */
@Mixin(MultiPlayerGameMode.class)
public abstract class AttackMixin {
    @Inject(method = "attack", at = @At("HEAD"))
    private void nyx$particles(Player player, Entity target, CallbackInfo ci) {
        Visuals.onAttack(target);
    }
}
