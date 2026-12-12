package dev.nyx.client.ui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;

import java.util.Random;

/** Duży zegar ekranu blokady: cyfry z atlasu Poppins Bold, aberracja chromatyczna i glitch. */
public final class Clock {
    private static final Identifier TEX = Draw.tex("clock");
    private static final int TW = 1426, TH = 165, PAD = 8, GLYPH = TH - PAD * 2;
    private static final int[] U = {0, 147, 238, 368, 505, 657, 803, 945, 1069, 1215, 1353};
    private static final int[] CW = {147, 91, 130, 137, 152, 146, 142, 124, 146, 138, 73};
    private static final float[] ADV = {131, 75, 114, 121, 136, 130, 126, 108, 130, 122, 57};
    private static final float TRACK = -4;
    private static final Random RND = new Random();

    private Clock() {}

    private static int idx(char c) {
        return c == ':' ? 10 : Math.max(0, Math.min(9, c - '0'));
    }

    public static float width(String s, float h) {
        float k = h / GLYPH, w = 0;
        for (int i = 0; i < s.length(); i++) w += (ADV[idx(s.charAt(i))] + (i > 0 ? TRACK : 0)) * k;
        return w;
    }

    /**
     * Rysuje tekst zegara wyśrodkowany w cx; h = wysokość cyfr w px GUI.
     * glitch 0..1: przesunięte paski i mocniejsze rozszczepienie kolorów.
     */
    public static void draw(GuiGraphics g, String s, float cx, float y, float h, float a, float glitch, long seed) {
        float split = h * 0.012f + glitch * h * 0.05f;
        layer(g, s, cx - split, y, h, Draw.alpha(0xFFFF2D55, a * 0.55f), glitch, seed + 1);
        layer(g, s, cx + split, y, h, Draw.alpha(0xFF2DE2FF, a * 0.55f), glitch, seed + 2);
        layer(g, s, cx, y, h, Draw.alpha(0xFFFFFFFF, a), glitch, seed);
    }

    private static void layer(GuiGraphics g, String s, float cx, float y, float h, int color, float glitch, long seed) {
        float k = h / GLYPH;
        float x = cx - width(s, h) / 2;
        int bands = glitch > 0.01f ? 7 : 1;
        RND.setSeed(seed);
        float[] off = new float[bands];
        for (int b = 0; b < bands; b++) {
            off[b] = RND.nextFloat() < 0.45f ? (RND.nextFloat() - 0.5f) * glitch * h * 0.6f : 0;
        }
        for (int i = 0; i < s.length(); i++) {
            int gi = idx(s.charAt(i));
            if (i > 0) x += TRACK * k;
            for (int b = 0; b < bands; b++) {
                int v0 = PAD + GLYPH * b / bands - (b == 0 ? PAD : 0);
                int v1 = PAD + GLYPH * (b + 1) / bands + (b == bands - 1 ? PAD : 0);
                Draw.region(g, TEX, x - PAD * k + off[b], y + (v0 - PAD) * k, CW[gi] * k, (v1 - v0) * k,
                        U[gi], v0, CW[gi], v1 - v0, TW, TH, color);
            }
            x += ADV[gi] * k;
        }
    }
}
