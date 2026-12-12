package dev.nyx.client.mixin;

import dev.nyx.client.ui.Loading;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ekrany postępu (np. pobieranie paczki zasobów serwera) w stylu Nyx. */
@Mixin(ProgressScreen.class)
public abstract class ProgressScreenMixin {
    @Shadow
    private Component header;
    @Shadow
    private Component stage;
    @Shadow
    private int progress;

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void nyx$render(GuiGraphics g, int mx, int my, float delta, CallbackInfo ci) {
        if (!Loading.enabled() || header == null) return;
        Loading.render((ProgressScreen) (Object) this, g, mx, my, header, stage, progress > 0 ? progress / 100f : -1, false);
        ci.cancel();
    }
}
