package dev.nyx.client.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;

/** Wydajność: zasięg prawdziwych chunków i FPS bez limitu. */
public final class Perf {
    private Perf() {
    }

    /** Co tick: pierwsze nałożenie ustawień. */
    public static void tick(Minecraft mc) {
        MenuConfig c = MenuConfig.get();
        if (!c.perfApplied && mc.options != null && mc.getOverlay() == null) {
            applyOptions(mc);
            c.perfApplied = true;
            MenuConfig.save();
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
