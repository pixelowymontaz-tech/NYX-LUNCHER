package dev.nyx.client.mixin;

import dev.nyx.client.compat.C;
import dev.nyx.client.ui.NyxCapes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Peleryna Nyx na twoim graczu (F5, ekwipunek, elytra). Priorytet wysoki – wygrywa z innymi modami peleryn. */
@Mixin(value = AbstractClientPlayer.class, priority = 1500)
public abstract class CapeMixin {
    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
    private void nyx$cape(CallbackInfoReturnable<PlayerSkin> cir) {
        if ((Object) this != Minecraft.getInstance().player) return;
        Identifier cape = NyxCapes.current();
        PlayerSkin skin = cir.getReturnValue();
        if (cape != null && skin != null) cir.setReturnValue(C.withCape(skin, cape));
    }
}
