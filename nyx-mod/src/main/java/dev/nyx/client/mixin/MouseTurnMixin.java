package dev.nyx.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.nyx.client.ui.FreeLook;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Free look: mysz obraca kamerę zamiast gracza. */
@Mixin(MouseHandler.class)
public abstract class MouseTurnMixin {
    @WrapOperation(method = "turnPlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
    private void nyx$turn(LocalPlayer player, double dx, double dy, Operation<Void> op) {
        if (FreeLook.active()) FreeLook.turn(dx, dy);
        else op.call(player, dx, dy);
    }
}
