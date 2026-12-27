package dev.nyx.client.mixin;

import dev.nyx.client.ui.Fonts;
import net.minecraft.client.gui.font.FontManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Po przeładowaniu zasobów (F3+T, paczka serwera) dokłada z powrotem czcionki Nyx. */
@Mixin(FontManager.class)
public abstract class FontManagerMixin {
    @Inject(method = "apply", at = @At("TAIL"))
    private void nyx$again(CallbackInfo ci) {
        Fonts.reloaded();
    }
}
