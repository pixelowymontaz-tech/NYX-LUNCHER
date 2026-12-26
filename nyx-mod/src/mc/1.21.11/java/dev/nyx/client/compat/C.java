package dev.nyx.client.compat;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.SharedConstants;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.GraphicsPreset;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.network.EventLoopGroupHolder;

import net.minecraft.world.entity.player.PlayerSkin;
import java.util.function.BiConsumer;

/** Drobne różnice API między wersjami gry (tu: 1.21.11). */
public final class C {
    private C() {
    }

    public static String gpu() {
        return RenderSystem.getDevice().getRenderer();
    }

    public static long window(Minecraft mc) {
        return mc.getWindow().handle();
    }

    public static String gameVersion() {
        return SharedConstants.getCurrentVersion().name();
    }

    public static void graphics(Options o, boolean fancy) {
        o.applyGraphicsPreset(fancy ? GraphicsPreset.FANCY : GraphicsPreset.FAST);
    }

    /** Grafika pod komputer (0 słaby … 2 mocny); onlyLower: nic nie podnosi ponad to, co gracz ma ustawione. */
    public static void tune(Options o, int tier, boolean onlyLower) {
        smoothTextures(o);
        boolean leaves = tier == 2;
        o.cutoutLeaves().set(leaves && (!onlyLower || o.cutoutLeaves().get()));
        o.improvedTransparency().set(false);
        int rain = tier == 0 ? 5 : 10;
        o.weatherRadius().set(onlyLower ? Math.min(rain, o.weatherRadius().get()) : rain);
    }

    /** RGSS (włącza je preset „Fancy”) próbkuje tekstury świata kilka razy na piksel – mocno obciąża kartę. */
    public static void smoothTextures(Options o) {
        o.textureFiltering().set(net.minecraft.client.TextureFilteringMethod.NONE);
    }

    /** Opcje, których starsze wersje nie mają: przezroczystość i zasięg pogody. */
    public static void extraOptions(Options o, int weatherRadius) {
        o.improvedTransparency().set(false);
        o.weatherRadius().set(weatherRadius);
    }

    public static boolean debugScreen(Minecraft mc) {
        return mc.debugEntries.isOverlayVisible();
    }

    public static String keyPath(ResourceKey<?> key) {
        return key.identifier().getPath();
    }

    public static DynamicTexture texture(String name, int w, int h) {
        return new DynamicTexture(() -> name, w, h, false);
    }

    /** Tekstura rozciągana gładko (tu decyduje próbnik w przebiegu, więc nic nie trzeba robić). */
    public static void smooth(DynamicTexture t) {
    }

    public static void ping(ServerStatusPinger p, ServerData d, Runnable changed, Runnable done) throws Exception {
        p.pingServer(d, changed, done, EventLoopGroupHolder.remote(Minecraft.getInstance().options.useNativeTransport()));
    }

    public static void hud(String id, BiConsumer<GuiGraphics, DeltaTracker> render) {
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("nyx", id), render::accept);
    }

    public static java.util.function.Supplier<PlayerSkin> skin(Minecraft mc) {
        return mc.getSkinManager().createLookup(mc.getGameProfile(), false);
    }

    /** Nowa warstwa GUI (1.21.6+): to, co dalej, rysuje się nad wszystkim wcześniej. */
    public static void layer(GuiGraphics g) {
        g.nextStratum();
    }

    /** Ta sama skórka z inną peleryną (elytra bez własnej tekstury użyje peleryny). */
    public static PlayerSkin withCape(PlayerSkin s, Identifier cape) {
        return new PlayerSkin(s.body(), new net.minecraft.core.ClientAsset.ResourceTexture(cape, cape), s.elytra(), s.model(), s.secure());
    }

}
