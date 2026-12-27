package dev.nyx.client.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import dev.nyx.client.ui.HudPack;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Licznik CPS: tylko liczy wciśnięcia ataku i użycia, niczego nie klika. */
@Mixin(KeyMapping.class)
public abstract class KeyPressMixin {
    @Inject(method = "set", at = @At("HEAD"))
    private static void nyx$count(InputConstants.Key key, boolean held, CallbackInfo ci) {
        if (held) HudPack.pressed(key.getName());
    }
}
