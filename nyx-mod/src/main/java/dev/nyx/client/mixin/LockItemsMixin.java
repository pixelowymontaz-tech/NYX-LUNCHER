package dev.nyx.client.mixin;

import dev.nyx.client.ui.LockItems;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lock items: zablokowanego slotu paska nie da się ruszyć w ekwipunku. */
@Mixin(MultiPlayerGameMode.class)
public abstract class LockItemsMixin {
    @Inject(method = "handleInventoryMouseClick", at = @At("HEAD"), cancellable = true)
    private void nyx$lock(int containerId, int slotId, int button, ClickType type, Player player, CallbackInfo ci) {
        if (!LockItems.canClick(containerId, slotId, button, type)) ci.cancel();
    }
}
