package dev.nyx.client.mixin;

import dev.nyx.client.ui.Loading;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Proste ekrany komunikatów („Zapisywanie świata…”) i tło ekranu łączenia w stylu Nyx. */
@Mixin(Screen.class)
public abstract class ScreenMixin {
    @Inject(method = "renderBackground", at = @At("HEAD"), cancellable = true)
    private void nyx$bg(GuiGraphics g, int mx, int my, float delta, CallbackInfo ci) {
        Object self = this;
        if (Loading.enabled() && (self instanceof ConnectScreen || self instanceof GenericMessageScreen)) ci.cancel();
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void nyx$render(GuiGraphics g, int mx, int my, float delta, CallbackInfo ci) {
        Object self = this;
        if (Loading.enabled() && self instanceof GenericMessageScreen s) {
            Loading.render(s, g, mx, my, s.getTitle(), null, -1, false);
            ci.cancel();
        }
    }
}
