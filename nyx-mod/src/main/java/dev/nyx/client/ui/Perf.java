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

    /**
     * Lekki tryb DH: wyłącza najdroższe efekty (SSAO na całym ekranie, przezroczyste LOD-y, chmury i promienie beaconów),
     * obniża gęstość siatki LOD-ów i przejście z vanilli robi w jednym przebiegu zamiast dwóch.
     * Wartości ustawiane przez API nie nadpisują pliku DH – po wyłączeniu wracają ustawienia gracza.
     */
    private static void dhQuality(Class<?> api, Object cfgs, Object g, Class<?> gfx, Method set, boolean light) throws ReflectiveOperationException {
        String E = "com.seibel.distanthorizons.api.enums.";
        Method clear = null;
        try {
            clear = Class.forName("com.seibel.distanthorizons.api.interfaces.config.IDhApiConfigValue").getMethod("clearValue");
        } catch (Exception ignored) {
        }
        Object[][] vals = {
                {gfx.getMethod("transparency"), E + "rendering.EDhApiTransparency", "DISABLED"},
                {gfx.getMethod("horizontalQuality"), E + "config.EDhApiHorizontalQuality", "LOW"},
                {gfx.getMethod("verticalQuality"), E + "config.EDhApiVerticalQuality", "LOW"},
                {gfx.getMethod("maxHorizontalResolution"), E + "config.EDhApiMaxHorizontalResolution", "TWO_BLOCKS"},
        };
        for (Object[] v : vals) {
            try {
                Object cv = ((Method) v[0]).invoke(g);
                if (light) set.invoke(cv, enumValue((String) v[1], (String) v[2]));
                else if (clear != null) clear.invoke(cv);
            } catch (Exception e) {
                System.err.println("[Nyx] DH " + v[2] + ": " + e);
            }
        }
        try {
            Object ao = gfx.getMethod("ambientOcclusion").invoke(g);
            Object gen = gfx.getMethod("genericRendering").invoke(g);
            String I = "com.seibel.distanthorizons.api.interfaces.config.client.";
            Class<?> aoI = Class.forName(I + "IDhApiAmbientOcclusionConfig"), genI = Class.forName(I + "IDhApiGenericRenderingConfig");
            Object[] bools = {aoI.getMethod("enabled").invoke(ao), genI.getMethod("cloudRenderingEnabled").invoke(gen),
                    genI.getMethod("beaconRenderingEnabled").invoke(gen)};
            for (Object cv : bools) {
                if (light) set.invoke(cv, false);
                else if (clear != null) clear.invoke(cv);
            }
        } catch (Exception e) {
            System.err.println("[Nyx] DH SSAO: " + e);
        }
        // przejście vanilla → LOD: tego nie ma w API, więc wprost w konfiguracji DH (bez zapisu do pliku)
        try {
            Object entry = Class.forName("com.seibel.distanthorizons.core.config.Config$Client$Advanced$Graphics$Quality")
                    .getField("vanillaFadeMode").get(null);
            Class<?> ce = Class.forName("com.seibel.distanthorizons.core.config.types.ConfigEntry");
            Method put = ce.getMethod("setWithoutSaving", Object.class);
            if (light) {
                if (dhFadeBefore == null) dhFadeBefore = ce.getMethod("get").invoke(entry);
                put.invoke(entry, enumValue(E + "config.EDhApiMcRenderingFadeMode", "SINGLE_PASS"));
            } else if (dhFadeBefore != null) {
                put.invoke(entry, dhFadeBefore);
                dhFadeBefore = null;
            }
        } catch (Exception e) {
            System.err.println("[Nyx] DH fade: " + e);
        }
    }

    private static Object dhFadeBefore;

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object enumValue(String cls, String name) throws ClassNotFoundException {
        return Enum.valueOf((Class) Class.forName(cls), name);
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
            dhQuality(api, cfgs, g, gfx, set, c.dhLight);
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
