package dev.nyx.client.ui;

import net.minecraft.client.Minecraft;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * Flashback: w trakcie oglądania / eksportu powtórki wszystkie mody Nyx są wyłączone (czysty obraz),
 * a po wyjściu z powtórki wracają dokładnie te, które były włączone.
 */
public final class ReplayGuard {
    private static Method isInReplay;
    private static boolean looked, inReplay;

    private ReplayGuard() {
    }

    private static boolean replay() {
        if (!looked) {
            looked = true;
            try {
                isInReplay = Class.forName("com.moulberry.flashback.Flashback").getMethod("isInReplay");
            } catch (Throwable ignored) {
                // brak Flashbacka
            }
        }
        if (isInReplay == null) return false;
        try {
            return (boolean) isInReplay.invoke(null);
        } catch (Throwable e) {
            return false;
        }
    }

    public static void tick(Minecraft mc) {
        MenuConfig c = MenuConfig.get();
        boolean now = replay();
        if (now && !inReplay) {
            // wejście w powtórkę: zapamiętaj i wyłącz włączone mody (zapis na wypadek zamknięcia gry w trakcie)
            List<String> off = new ArrayList<>();
            for (Modules.Module m : Modules.ALL) {
                if (m.enabled()) {
                    off.add(m.id());
                    m.set().accept(false);
                }
            }
            c.replayOff = String.join(",", off);
            MenuConfig.save();
        } else if (!now && c.replayOff != null && !c.replayOff.isEmpty()) {
            // wyjście z powtórki (albo gra zamknięta w trakcie) – przywróć
            for (String id : c.replayOff.split(",")) {
                Modules.Module m = Modules.get(id);
                if (m != null) m.set().accept(true);
            }
            c.replayOff = "";
            MenuConfig.save();
        }
        inReplay = now;
    }
}
