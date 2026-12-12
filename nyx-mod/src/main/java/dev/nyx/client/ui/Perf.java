package dev.nyx.client.ui;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;

import java.lang.reflect.Method;

/**
 * Wydajność: mało prawdziwych chunków + dużo „fake chunków” (Distant Horizons – daleki teren jako lekkie LOD-y)
 * i FPS bez limitu. Distant Horizons jest ustawiany przez jego API (refleksja – mod jest opcjonalny).
 */
public final class Perf {
    private static boolean dhDone;
    private static int wait;

    private Perf() {
    }

    public static boolean dhInstalled() {
        return FabricLoader.getInstance().isModLoaded("distanthorizons");
    }

    /** Co tick: pierwsze nałożenie ustawień i konfiguracja DH, gdy jego API jest gotowe. */
    public static void tick(Minecraft mc) {
        MenuConfig c = MenuConfig.get();
        if (!c.perfApplied && mc.options != null && mc.getOverlay() == null) {
            applyOptions(mc);
            c.perfApplied = true;
            MenuConfig.save();
        }
        if (!dhDone && dhInstalled() && ++wait % 40 == 0) dhDone = applyDh();
    }

    /** Prawdziwe chunki i limit FPS w opcjach Minecrafta. */
    public static void applyOptions(Minecraft mc) {
        MenuConfig c = MenuConfig.get();
        Options o = mc.options;
        o.renderDistance().set(Math.max(2, Math.min(32, c.realDistance)));
        o.simulationDistance().set(Math.max(5, Math.min(12, c.realDistance)));
        if (c.unlimitedFps) {
            o.framerateLimit().set(260);
            o.enableVsync().set(false);
        }
        o.save();
    }

    public static void apply() {
        Minecraft mc = Minecraft.getInstance();
        applyOptions(mc);
        if (dhInstalled()) applyDh();
    }

    /** Zasięg i włączenie fake chunków w Distant Horizons. Zwraca false, gdy API nie jest jeszcze gotowe. */
    public static boolean applyDh() {
        MenuConfig c = MenuConfig.get();
        try {
            Object cfgs = Class.forName("com.seibel.distanthorizons.api.DhApi$Delayed").getField("configs").get(null);
            if (cfgs == null) return false;
            Class<?> api = Class.forName("com.seibel.distanthorizons.api.interfaces.config.IDhApiConfig");
            Class<?> gfx = Class.forName("com.seibel.distanthorizons.api.interfaces.config.client.IDhApiGraphicsConfig");
            Class<?> val = Class.forName("com.seibel.distanthorizons.api.interfaces.config.IDhApiConfigValue");
            Object g = api.getMethod("graphics").invoke(cfgs);
            Method set = val.getMethod("setValue", Object.class);
            set.invoke(gfx.getMethod("chunkRenderDistance").invoke(g), Math.max(32, Math.min(512, c.farDistance)));
            set.invoke(gfx.getMethod("renderingEnabled").invoke(g), c.farChunks);
            // mniej wątków = dużo mniej RAM-u i CPU (domyślnie DH bierze prawie wszystkie rdzenie)
            try {
                Class<?> mt = Class.forName("com.seibel.distanthorizons.api.interfaces.config.client.IDhApiMultiThreadingConfig");
                Object m = api.getMethod("multiThreading").invoke(cfgs);
                set.invoke(mt.getMethod("threadCount").invoke(m), 2);
                set.invoke(mt.getMethod("threadRuntimeRatio").invoke(m), 0.5);
            } catch (Exception e) {
                System.err.println("[Nyx] Distant Horizons wątki: " + e);
            }
            return true;
        } catch (ClassNotFoundException e) {
            return true;
        } catch (Exception e) {
            System.err.println("[Nyx] Distant Horizons: " + e);
            return true;
        }
    }
}
