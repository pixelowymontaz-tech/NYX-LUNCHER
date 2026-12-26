package dev.nyx.client.ui;

import dev.nyx.client.compat.C;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.InactivityFpsLimit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.server.level.ParticleStatus;

import java.util.Locale;

/**
 * Automatyczna optymalizacja: dobiera ustawienia Minecrafta do komputera (procesor, RAM, karta),
 * opcjonalnie pilnuje docelowego FPS (adaptacyjny zasięg) i ogranicza FPS gdy okno jest w tle.
 */
public final class AutoOpt {
    public static final int[] TARGETS = {60, 90, 144, 240};
    private static long lastSample;
    private static int bad, good;
    private static String gpu;

    private AutoOpt() {
    }

    public static String gpu() {
        if (gpu == null) {
            try {
                gpu = C.gpu();
            } catch (Throwable t) {
                gpu = "";
            }
        }
        return gpu;
    }

    /** 0 = słaby, 1 = średni, 2 = mocny komputer – decyduje najsłabsza część. */
    public static int tier() {
        int cores = Runtime.getRuntime().availableProcessors();
        return Math.min(gpuClass(gpu()), cores >= 10 ? 2 : cores >= 6 ? 1 : 0);
    }

    /** Klasa karty po nazwie: 0 = zintegrowana, 1 = starsza albo budżetowa (GTX 1050/1650, RX 580…), 2 = mocna. */
    static int gpuClass(String name) {
        String g = name.toLowerCase(Locale.ROOT);
        if (g.isBlank()) return 1;
        if (g.contains("nvidia") || g.contains("geforce")) {
            if (g.matches(".*(geforce mx| gt |quadro [km]).*")) return 0;
            if (g.contains("rtx")) return g.matches(".*rtx (2050|3050).*") ? 1 : 2;
            return g.matches(".*gtx (1070|1080).*") ? 2 : 1;
        }
        if (g.contains("arc")) return g.matches(".*arc(\\(tm\\))? [ab]\\d.*") ? 1 : 0;
        if (g.contains("radeon")) {
            if (g.matches(".* rx (5[67]\\d\\d|6[6-9]\\d\\d|[79]\\d\\d\\d).*")) return 2;
            return g.matches(".*( rx |radeon pro).*") && !g.matches(".*vega \\d( .*|$)") ? 1 : 0;
        }
        return 0;
    }

    public static String summary() {
        int cores = Runtime.getRuntime().availableProcessors();
        long ramMb = Runtime.getRuntime().maxMemory() >> 20;
        String g = gpu();
        if (g.length() > 34) g = g.substring(0, 33) + "…";
        return cores + " CPU · " + String.format(Locale.ROOT, "%.1f", ramMb / 1024f) + " GB · " + g;
    }

    /** Przycisk „Dobierz teraz”: najlepszy wygląd przy płynnej grze. */
    public static void apply(Minecraft mc) {
        apply(mc, false);
    }

    /** onlyLower: dobór przy pierwszym wejściu do świata – może tylko odciążyć grę, nigdy nie podnosi ustawień gracza. */
    private static void apply(Minecraft mc, boolean onlyLower) {
        if (mc.options == null) return;
        MenuConfig c = MenuConfig.get();
        Options o = mc.options;
        int t = tier();
        C.tune(o, t, onlyLower);
        // zasięg pod FPS: każdy chunk więcej to dużo więcej geometrii do narysowania
        c.realDistance = low(onlyLower, distance(t), o.renderDistance().get());
        // motion blur: jakość pod komputer, na słabym wyłączony
        c.mbQuality = Math.min(c.mbQuality, t);
        c.wetQuality = Math.min(c.wetQuality, t);
        if (t == 0) {
            c.motionBlur = false;
            c.wet = false;
            c.atmo = false;
            c.auraOthers = false;
        }
        double ent = t == 0 ? 0.75 : 1.0;
        o.entityDistanceScaling().set(onlyLower ? Math.min(ent, o.entityDistanceScaling().get()) : ent);
        o.biomeBlendRadius().set(low(onlyLower, t == 0 ? 0 : t == 1 ? 1 : 2, o.biomeBlendRadius().get()));
        o.mipmapLevels().set(low(onlyLower, t == 0 ? 2 : 4, o.mipmapLevels().get()));
        if (t < 2 || onlyLower && o.cloudStatus().get() == CloudStatus.OFF) o.cloudStatus().set(CloudStatus.OFF);
        else o.cloudStatus().set(CloudStatus.FAST);
        if (t == 0) {
            if (o.particles().get() == ParticleStatus.ALL) o.particles().set(ParticleStatus.DECREASED);
        } else if (!onlyLower) {
            o.particles().set(ParticleStatus.ALL);
        }
        o.entityShadows().set(t > 0 && (!onlyLower || o.entityShadows().get()));
        if (!onlyLower) o.ambientOcclusion().set(true);
        o.inactivityFpsLimit().set(InactivityFpsLimit.AFK);
        c.unlimitedFps = true;
        Perf.applyOptions(mc);
        c.autoOptDone = true;
        MenuConfig.save();
        System.out.println("[Nyx] Auto-optymalizacja: poziom " + t + " (" + summary() + ")");
    }

    private static int low(boolean onlyLower, int want, int now) {
        return onlyLower ? Math.min(want, now) : want;
    }

    private static int distance(int tier) {
        return tier == 0 ? 8 : tier == 1 ? 10 : 12;
    }

    /**
     * Raz na instalację: cofa to, co starsza wersja włączała sama (RGSS z presetu „Fancy”, 12 chunków na słabszej karcie).
     * Zasięg ustawiony ręcznie na inną wartość zostaje.
     */
    static void repair(Minecraft mc) {
        MenuConfig c = MenuConfig.get();
        if (!c.autoOpt || !c.autoOptDone) return;
        C.smoothTextures(mc.options);
        int t = tier();
        if (t < 2 && c.realDistance == 12 && mc.options.renderDistance().get() == 12) {
            C.tune(mc.options, t, true);
            c.realDistance = distance(t);
            mc.options.renderDistance().set(c.realDistance);
            MenuConfig.save();
        }
        mc.options.save();
    }

    /**
     * Tryb „Maks FPS”: wszystko pod liczbę klatek – szybka grafika, mniejszy zasięg, bez chmur, cieni i ciężkich
     * efektów Nyx. HUD, menu i kosmetyki zostają (są tanie).
     */
    public static void maxFps(Minecraft mc) {
        if (mc.options == null) return;
        MenuConfig c = MenuConfig.get();
        Options o = mc.options;
        C.graphics(o, false);
        c.realDistance = 8;
        o.entityDistanceScaling().set(0.5);
        o.biomeBlendRadius().set(0);
        o.mipmapLevels().set(0);
        o.cloudStatus().set(CloudStatus.OFF);
        o.particles().set(ParticleStatus.MINIMAL);
        o.entityShadows().set(false);
        o.ambientOcclusion().set(false);
        C.extraOptions(o, 3);
        o.inactivityFpsLimit().set(InactivityFpsLimit.AFK);
        try {
            o.menuBackgroundBlurriness().set(0);
        } catch (Throwable ignored) {
        }
        // ciężkie efekty Nyx (pełnoekranowe przejścia, cząsteczki, dodatkowe rysowanie świata)
        c.motionBlur = false;
        c.wet = false;
        c.glass = false;
        c.atmo = false;
        c.guiBlur = false;
        c.petals = false;
        c.glitch = false;
        c.sky = false;
        c.aura = false;
        c.trail = false;
        c.hitParticles = false;
        c.killFx = false;
        c.glossyArmor = false;
        c.outline = false;
        c.wgGlow = false;
        c.adaptive = false;
        c.unlimitedFps = true;
        c.autoOptDone = true;
        Perf.applyOptions(mc);
        MenuConfig.save();
        System.out.println("[Nyx] Tryb Maks FPS (" + summary() + ")");
    }

    public static void tick(Minecraft mc) {
        MenuConfig c = MenuConfig.get();
        if (c.autoOpt && !c.autoOptDone && mc.options != null && mc.getOverlay() == null && mc.level != null) apply(mc, true);
        if (!c.adaptive || mc.level == null || mc.player == null || mc.isPaused() || !mc.isWindowActive()) return;
        long now = System.currentTimeMillis();
        if (now - lastSample < 3000) return;
        lastSample = now;
        int target = TARGETS[Math.max(0, Math.min(TARGETS.length - 1, c.fpsTarget))];
        int fps = mc.getFps();
        int rd = mc.options.renderDistance().get();
        // histereza: zmniejszaj po 2 słabych próbkach, zwiększaj po 4 dobrych – bez ciągłego przeładowywania chunków
        if (fps < target * 0.85f) {
            good = 0;
            if (++bad >= 2) {
                bad = 0;
                if (rd > 6) mc.options.renderDistance().set(rd - 1);
                else if (mc.options.particles().get() == ParticleStatus.ALL) mc.options.particles().set(ParticleStatus.DECREASED);
            }
        } else if (fps > target * 1.3f) {
            bad = 0;
            if (++good >= 4) {
                good = 0;
                if (rd < c.realDistance) mc.options.renderDistance().set(rd + 1);
            }
        } else {
            bad = 0;
            good = 0;
        }
    }

    /** Limit FPS, gdy okno gry nie jest aktywne (oszczędza prąd i grzanie, gdy alt-tabujesz). */
    public static int limit(int vanilla) {
        MenuConfig c = MenuConfig.get();
        Minecraft mc = Minecraft.getInstance();
        if (c.bgFps && !mc.isWindowActive()) return Math.min(vanilla, 30);
        return vanilla;
    }
}
