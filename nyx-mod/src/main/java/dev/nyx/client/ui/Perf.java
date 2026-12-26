package dev.nyx.client.ui;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;

import java.nio.file.Files;
import java.nio.file.Path;

/** Wydajność: zasięg prawdziwych chunków i FPS bez limitu. */
public final class Perf {
    private Perf() {
    }

    /** Ustawienia Nyx są wspólne dla wszystkich instalacji, a opcje Minecrafta osobne – stąd znacznik w każdej z nich. */
    private static final Path DONE = FabricLoader.getInstance().getConfigDir().resolve("nyx-perf-applied");
    private static boolean checked;

    /** Co tick: pierwsze nałożenie ustawień. */
    public static void tick(Minecraft mc) {
        if (checked || mc.options == null || mc.getOverlay() != null) return;
        checked = true;
        MenuConfig c = MenuConfig.get();
        if (!c.perfApplied) {
            // nie podnoś zasięgu komuś, kto gra na mniejszym
            c.realDistance = Math.min(c.realDistance, mc.options.renderDistance().get());
            applyOptions(mc);
            c.perfApplied = true;
            MenuConfig.save();
        } else if (!Files.exists(DONE)) {
            if (c.unlimitedFps && mc.options.enableVsync().get() && mc.options.framerateLimit().get() == 120) {
                // nowa instalacja z domyślnymi opcjami Minecrafta: V-Sync trzymałby FPS na odświeżaniu monitora
                mc.options.framerateLimit().set(260);
                mc.options.enableVsync().set(false);
                mc.options.save();
            }
            AutoOpt.repair(mc);
        }
        try {
            if (!Files.exists(DONE)) Files.createFile(DONE);
        } catch (Exception ignored) {
        }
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
    }
}
