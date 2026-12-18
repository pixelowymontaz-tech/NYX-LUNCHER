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

    /** 0 = słaby, 1 = średni, 2 = mocny komputer. */
    public static int tier() {
        int cores = Runtime.getRuntime().availableProcessors();
        long ramGb = Runtime.getRuntime().maxMemory() >> 30;
        String g = gpu().toLowerCase(Locale.ROOT);
        boolean dedicated = g.contains("nvidia") || g.contains("geforce") || g.contains("rtx") || g.contains("gtx")
                || g.contains("radeon rx") || g.contains(" rx ") || g.contains("arc a") || g.contains("arc b");
        boolean weakGpu = g.contains("intel") && !g.contains("arc") || g.contains("vega 3") || g.contains("vega 6") || g.contains("radeon(tm) graphics")
                || g.contains("llvmpipe") || g.contains("microsoft basic");
        int score = 0;
        if (cores >= 6) score++;
        if (cores >= 10) score++;
        if (ramGb >= 4) score++;
        if (dedicated) score += 2;
        if (weakGpu) score -= 2;
        return score >= 4 ? 2 : score >= 2 ? 1 : 0;
    }

    public static String summary() {
        int cores = Runtime.getRuntime().availableProcessors();
        long ramMb = Runtime.getRuntime().maxMemory() >> 20;
        String g = gpu();
        if (g.length() > 34) g = g.substring(0, 33) + "…";
        return cores + " CPU · " + String.format(Locale.ROOT, "%.1f", ramMb / 1024f) + " GB · " + g;
    }

    /** Ustawienia dobrane do komputera (najlepszy wygląd przy płynnej grze). */
    public static void apply(Minecraft mc) {
        if (mc.options == null) return;
        MenuConfig c = MenuConfig.get();
        Options o = mc.options;
        int t = tier();
        C.graphics(o, t != 0);
        // zasięg pod FPS: każdy chunk więcej to dużo więcej geometrii do narysowania
        c.realDistance = t == 0 ? 8 : t == 1 ? 10 : 12;
        // Distant Horizons (fake chunki) zabiera najwięcej FPS – na słabszych komputerach wyłączony, na mocnych krótszy
        if (t < 2) c.farChunks = false;
        else c.farDistance = Math.min(c.farDistance, 96);
        // motion blur: jakość pod komputer, na słabym wyłączony
        c.mbQuality = Math.min(c.mbQuality, t);
        if (t == 0) {
            c.motionBlur = false;
            c.auraOthers = false;
        }
        o.entityDistanceScaling().set(t == 0 ? 0.75 : 1.0);
        o.biomeBlendRadius().set(t == 0 ? 0 : t == 1 ? 1 : 2);
        o.mipmapLevels().set(t == 0 ? 2 : 4);
        o.cloudStatus().set(t == 2 ? CloudStatus.FAST : CloudStatus.OFF);
        o.particles().set(t == 0 ? ParticleStatus.DECREASED : ParticleStatus.ALL);
        o.entityShadows().set(t > 0);
        o.ambientOcclusion().set(true);
        C.extraOptions(o, t == 0 ? 5 : 10);
        o.inactivityFpsLimit().set(InactivityFpsLimit.AFK);
        c.unlimitedFps = true;
        Perf.applyOptions(mc);
        if (Perf.dhInstalled()) Perf.applyDh();
        c.autoOptDone = true;
        MenuConfig.save();
        System.out.println("[Nyx] Auto-optymalizacja: poziom " + t + " (" + summary() + ")");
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
        c.farChunks = false;
        c.adaptive = false;
        c.unlimitedFps = true;
        c.autoOptDone = true;
        Perf.applyOptions(mc);
        if (Perf.dhInstalled()) Perf.applyDh();
        MenuConfig.save();
        System.out.println("[Nyx] Tryb Maks FPS (" + summary() + ")");
    }

    public static void tick(Minecraft mc) {
        MenuConfig c = MenuConfig.get();
        if (c.autoOpt && !c.autoOptDone && mc.options != null && mc.getOverlay() == null && mc.level != null) apply(mc);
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
