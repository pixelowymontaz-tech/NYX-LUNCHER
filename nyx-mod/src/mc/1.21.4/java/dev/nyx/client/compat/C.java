package dev.nyx.client.compat;

import com.mojang.blaze3d.platform.GlUtil;
import net.minecraft.SharedConstants;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.GraphicsStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceKey;

import net.minecraft.client.resources.PlayerSkin;
import java.util.function.BiConsumer;

/** Drobne różnice API między wersjami gry (tu: 1.21.4). */
public final class C {
    private C() {
    }

    public static String gpu() {
        return GlUtil.getRenderer();
    }

    public static long window(Minecraft mc) {
        return mc.getWindow().getWindow();
    }

    public static String gameVersion() {
        return SharedConstants.getCurrentVersion().getName();
    }

    public static void graphics(Options o, boolean fancy) {
        o.graphicsMode().set(fancy ? GraphicsStatus.FANCY : GraphicsStatus.FAST);
    }

    /** 1.21.4 nie ma osobnej przezroczystości ani zasięgu pogody. */
    public static void extraOptions(Options o, int weatherRadius) {
    }

    public static boolean debugScreen(Minecraft mc) {
        return mc.getDebugOverlay().showDebugScreen();
    }

    public static String keyPath(ResourceKey<?> key) {
        return key.location().getPath();
    }

    public static DynamicTexture texture(String name, int w, int h) {
        return new DynamicTexture(w, h, false);
    }

    public static void ping(ServerStatusPinger p, ServerData d, Runnable changed, Runnable done) throws Exception {
        p.pingServer(d, changed, done);
    }

    public static void hud(String id, BiConsumer<GuiGraphics, DeltaTracker> render) {
        net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback.EVENT.register(render::accept);
    }

    public static java.util.function.Supplier<PlayerSkin> skin(Minecraft mc) {
        return mc.getSkinManager().lookupInsecure(mc.getGameProfile());
    }

    /** 1.21.4 rysuje po kolei: wystarczy domknąć to, co już w buforze, i podnieść warstwę. */
    public static void layer(GuiGraphics g) {
        g.flush();
        g.pose().translate(0, 0, 200);
    }

    /** Ta sama skórka z inną peleryną (elytra bez własnej tekstury użyje peleryny). */
    public static PlayerSkin withCape(PlayerSkin s, net.minecraft.resources.ResourceLocation cape) {
        return new PlayerSkin(s.texture(), s.textureUrl(), cape, s.elytraTexture(), s.model(), s.secure());
    }

    /** Logowanie w sessionserver Mojang (jak przy wejściu na serwer) – potwierdza tożsamość przed serwerem kosmetyków. */
    public static void joinServer(Minecraft mc, String serverId) throws Exception {
        mc.getMinecraftSessionService().joinServer(mc.getUser().getProfileId(), mc.getUser().getAccessToken(), serverId);
    }
}
