package dev.nyx.client.mixin;

import dev.nyx.client.ui.Loading;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.TransferState;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Łączenie z serwerem w stylu Nyx: ikona serwera, status i animowany pasek. */
@Mixin(ConnectScreen.class)
public abstract class ConnectScreenMixin {
    @Shadow
    private Component status;

    @Inject(method = "startConnecting", at = @At("HEAD"))
    private static void nyx$start(Screen parent, Minecraft mc, ServerAddress address, ServerData data, boolean quick, TransferState transfer,
                                  CallbackInfo ci) {
        Loading.server = data;
        Loading.reset();
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void nyx$render(GuiGraphics g, int mx, int my, float delta, CallbackInfo ci) {
        if (!Loading.enabled()) return;
        ServerData d = Loading.server;
        Component title = d != null ? Component.translatable("nyx.loading.connect", d.name) : Component.translatable("nyx.loading.connecting");
        Loading.render((ConnectScreen) (Object) this, g, mx, my, title, status, -1, true);
        ci.cancel();
    }
}
