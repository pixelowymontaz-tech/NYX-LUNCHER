package dev.nyx.client.mixin;

import dev.nyx.client.ui.Loading;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ekran wczytywania świata (singleplayer i wejście na serwer) w stylu Nyx; portale zostają zwykłe. */
@Mixin(LevelLoadingScreen.class)
public abstract class LevelLoadingScreenMixin {
    @Shadow
    private float smoothedProgress;
    @Shadow
    private LevelLoadingScreen.Reason reason;

    private boolean nyx$on() {
        return Loading.enabled() && reason == LevelLoadingScreen.Reason.OTHER;
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void nyx$render(GuiGraphics g, int mx, int my, float delta, CallbackInfo ci) {
        if (!nyx$on()) return;
        boolean sp = Minecraft.getInstance().isLocalServer();
        Component title = Component.translatable(sp ? "nyx.loading.world" : "nyx.loading.server");
        Component status = Component.translatable(sp ? "nyx.loading.terrain" : "nyx.loading.download");
        Loading.render((LevelLoadingScreen) (Object) this, g, mx, my, title, status, Math.max(0, Math.min(1, smoothedProgress)), !sp);
        ci.cancel();
    }

    @Inject(method = "renderBackground", at = @At("HEAD"), cancellable = true)
    private void nyx$bg(GuiGraphics g, int mx, int my, float delta, CallbackInfo ci) {
        if (nyx$on()) ci.cancel();
    }
}
