package dev.nyx.client.ui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Wspólny wygląd Nyx: poziomy bieli, wypełnienia, kolory stanu i małe elementy,
 * których używa panel, menu główne, HUD i edytory.
 */
public final class Ui {
    /** Tekst: główny, opis, podpowiedź. */
    public static final int T1 = 0xF5FFFFFF, T2 = 0xA8FFFFFF, T3 = 0x82FFFFFF;
    /** Wypełnienia na szkle: spoczynek, wyraźniejsze, najechanie (dokładane). */
    public static final int FILL = 0x12FFFFFF, FILL_HI = 0x1EFFFFFF, HOVER = 0x0CFFFFFF, LINE = 0x12FFFFFF;
    public static final int INK = 0xFF0B0B0F, GREEN = 0xFF4ADE80, YELLOW = 0xFFFACC15, RED = 0xFFF87171;

    private Ui() {
    }

    public static int accent() {
        return Theme.current().accent() | 0xFF000000;
    }

    /** Kolor znaku na tle w danym kolorze: ciemny na jasnym, biały na ciemnym. */
    public static int on(int bg) {
        float l = ((bg >> 16 & 0xFF) * 0.299f + (bg >> 8 & 0xFF) * 0.587f + (bg & 0xFF) * 0.114f) / 255f;
        return l > 0.58f ? INK : 0xFFFFFFFF;
    }

    /**
     * Przełącznik. Gałka w ruchu lekko się rozciąga.
     *
     * @param k    0..1 – kolor tła (wygaszony → akcent)
     * @param knob sprężyna położenia gałki
     */
    public static void toggle(GuiGraphics g, float x, float y, float w, float h, float k, Draw.Spring knob, float a) {
        k = Math.max(0, Math.min(1, k));
        int accent = accent();
        Draw.rect(g, x, y, x + w, y + h, h / 2, Draw.alpha(Draw.lerpColor(0x26FFFFFF, accent, k), a));
        if (k < 0.99f) Draw.stroke(g, x, y, x + w, y + h, h / 2, Draw.alpha(0x20FFFFFF, a * (1 - k)), Draw.alpha(0x10FFFFFF, a * (1 - k)));
        // gałka biała; ciemna tylko przy prawie białym akcencie, na którym by zniknęła
        boolean pale = (accent >> 16 & 0xFF) > 0xD0 && (accent >> 8 & 0xFF) > 0xD0 && (accent & 0xFF) > 0xD0;
        float d = h - 4, stretch = Math.min(3.5f, Math.abs(knob.v) * 0.4f);
        float kx = x + 2 + (w - h) * Math.max(-0.08f, Math.min(1.08f, knob.x));
        float x0 = Math.max(x + 1.5f, kx - stretch / 2), x1 = Math.min(x + w - 1.5f, kx + d + stretch / 2);
        Draw.shadow(g, x0, y + 2, x1, y + h - 2, d / 2, 2, Draw.alpha(0x48000000, a));
        Draw.rect(g, x0, y + 2, x1, y + h - 2, d / 2, Draw.alpha(Draw.lerpColor(0xFFFFFFFF, pale ? INK : 0xFFFFFFFF, k), a));
    }

    // ── tekst ──

    private record Key(String s, FontDescription f, int size, int max) {
    }

    private static final Map<Key, Component> CLIP = new HashMap<>();
    private static final Map<Key, List<Component>> WRAP = new HashMap<>();

    /** Tekst przycięty z „…” (wynik zapamiętany – mierzenie w pętli co klatkę jest drogie). */
    public static Component clip(String s, FontDescription font, float size, float max) {
        FontDescription f = Fonts.pick(font);
        if (s == null) s = "";
        Key key = new Key(s, f, Math.round(size * 1000), Math.round(max));
        Component hit = CLIP.get(key);
        if (hit != null) return hit;
        Component c = Draw.text(s, f);
        String t = s;
        while (t.length() > 1 && Draw.width(c, size) > max) {
            t = t.substring(0, t.length() - 1);
            c = Draw.text(t.stripTrailing() + "…", f);
        }
        if (CLIP.size() > 600) CLIP.clear();
        CLIP.put(key, c);
        return c;
    }

    /** Tekst złamany na wiersze nie szersze niż max. */
    public static List<Component> wrap(String s, FontDescription font, float size, float max) {
        FontDescription f = Fonts.pick(font);
        Key key = new Key(s, f, Math.round(size * 1000), Math.round(max));
        List<Component> hit = WRAP.get(key);
        if (hit != null) return hit;
        List<Component> out = new ArrayList<>();
        String line = "";
        for (String word : s.split(" ")) {
            String next = line.isEmpty() ? word : line + " " + word;
            if (!line.isEmpty() && Draw.width(Draw.text(next, f), size) > max) {
                out.add(Draw.text(line, f));
                next = word;
            }
            line = next;
        }
        out.add(Draw.text(line, f));
        if (WRAP.size() > 300) WRAP.clear();
        WRAP.put(key, out);
        return out;
    }

    /** Zmiana czcionek albo języka – zmierz od nowa. */
    public static void forget() {
        CLIP.clear();
        WRAP.clear();
    }

    /** Ikona wyśrodkowana w punkcie. */
    public static void icon(GuiGraphics g, String name, float cx, float cy, float size, int color) {
        Draw.image(g, Draw.tex(name), cx - size / 2, cy - size / 2, size, size, 128, 128, color);
    }

    /** Kafelek z ikoną: przygaszony, a po włączeniu (k → 1) w kolorze akcentu. */
    public static void iconTile(GuiGraphics g, String name, float x, float y, float s, float r, float k, float a) {
        int accent = accent();
        Draw.rect(g, x, y, x + s, y + s, r, Draw.alpha(Draw.lerpColor(FILL_HI, accent, k), a));
        icon(g, name, x + s / 2, y + s / 2, s * 0.5f, Draw.alpha(Draw.lerpColor(0xE6FFFFFF, on(accent), k), a));
    }

    /** Korektor muzyki: cztery słupki, w pauzie płaskie. */
    public static void equalizer(GuiGraphics g, float x, float cy, float h, int color, boolean playing) {
        long t = System.currentTimeMillis() % 1_000_000;
        for (int i = 0; i < 4; i++) {
            float k = playing ? 0.25f + 0.75f * (0.5f + 0.5f * (float) Math.sin(t / (130.0 + i * 37) + i * 1.7)) : 0.22f;
            float bh = h * k, bx = x + i * 3.2f;
            Draw.rect(g, bx, cy - bh / 2, bx + 2, cy + bh / 2, 1, color);
        }
    }
}
