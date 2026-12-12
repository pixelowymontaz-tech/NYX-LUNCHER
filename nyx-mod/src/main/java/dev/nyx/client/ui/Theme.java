package dev.nyx.client.ui;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * Motyw Nyx: tło (wbudowana scena albo zdjęcie z folderu tapet),
 * kolor akcentu, kolor płatków i paneli.
 */
public record Theme(String id, Component name, int accent, int petal, int panel,
                    Identifier bg, int bgW, int bgH, Identifier blur, int blurW, int blurH) {
    public static final List<Theme> BUILTIN = List.of(
            builtin("mono", 0xFFE5E5E5, 0xFFFFFFFF, 0xFF161616, 761),
            builtin("sakura", 0xFFF472B6, 0xFFFFC4DA, 0xFF2A1220, 761),
            builtin("frost", 0xFF7DD3FC, 0xFFE0F2FE, 0xFF0E1A2A, 761),
            builtin("gold", 0xFFFBBF24, 0xFFFFE7A3, 0xFF2A1E0C, 761),
            builtin("forest", 0xFF86EFAC, 0xFFE2FCD0, 0xFF0E2014, 761),
            builtin("portal_blue", 0xFF93C5FD, 0xFFC7DCFF, 0xFF0E1626, 756),
            builtin("portal_pink", 0xFFF0ABFC, 0xFFF5D0FE, 0xFF22102A, 756),
            builtin("portal_gold", 0xFFFCD34D, 0xFFFFE7A3, 0xFF261A0C, 756),
            builtin("portal_green", 0xFF86EFAC, 0xFFD1FAE5, 0xFF0C1E14, 756));
    private static Theme current;

    private static Theme builtin(String id, int accent, int petal, int panel, int h) {
        return new Theme(id, Component.translatable("nyx.theme." + id), accent, petal, panel,
                Draw.tex("bg_" + id), 1344, h, Draw.tex("bg_" + id + "_blur"), 672, h / 2);
    }

    /** Wbudowane motywy + zdjęcia z folderu tapet. */
    public static List<Theme> all() {
        List<Theme> l = new ArrayList<>(Wallpapers.loaded());
        l.addAll(BUILTIN);
        return l;
    }

    public static Theme current() {
        String savedId = MenuConfig.get().theme;
        if (current == null || !current.id.equals(savedId)) {
            // zapisany motyw może być zdjęciem, które jeszcze się wczytuje
            current = all().stream().filter(t -> t.id.equals(savedId)).findFirst().orElse(BUILTIN.get(0));
        }
        return current;
    }

    public static void set(Theme t) {
        current = t;
        MenuConfig.get().theme = t.id;
        MenuConfig.save();
    }
}
