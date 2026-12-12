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

/** Peleryny Nyx: twoja (F5, ekwipunek, elytra) i innych graczy z Nyxem. Priorytet wysoki – wygrywa z innymi modami peleryn. */
@Mixin(value = AbstractClientPlayer.class, priority = 1500)
public abstract class CapeMixin {
    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
    private void nyx$cape(CallbackInfoReturnable<PlayerSkin> cir) {
        AbstractClientPlayer self = (AbstractClientPlayer) (Object) this;
        Identifier cape;
        if (self == Minecraft.getInstance().player) {
            cape = NyxCapes.current();
        } else {
            // inni gracze z Nyxem: peleryna z serwera kosmetyków
            dev.nyx.client.ui.Cosmetics.Remote r = dev.nyx.client.ui.Cosmetics.forPlayer(self.getUUID());
            cape = r == null ? null : NyxCapes.byId(r.cape());
        }
        PlayerSkin skin = cir.getReturnValue();
        if (cape != null && skin != null) cir.setReturnValue(C.withCape(skin, cape));
    }
}
