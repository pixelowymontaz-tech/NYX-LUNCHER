package dev.nyx.client.mixin;

import dev.nyx.client.ui.Fonts;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Czcionka nicków na liście graczy. */
@Mixin(PlayerTabOverlay.class)
public abstract class TabFontMixin {
    @Inject(method = "getNameForDisplay", at = @At("RETURN"), cancellable = true)
    private void nyx$font(PlayerInfo info, CallbackInfoReturnable<Component> cir) {
        Component c = cir.getReturnValue(), f = Fonts.nickTab(c);
        if (f != c) cir.setReturnValue(f);
    }
}
