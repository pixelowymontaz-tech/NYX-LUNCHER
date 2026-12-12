package dev.nyx.client.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;

/** Rysowanie Nyx: zaokrąglone kształty w prawdziwych pikselach, czcionki, tekstury. */
public final class Draw {
    public static final FontDescription REGULAR = font("regular");
    public static final FontDescription SEMIBOLD = font("semibold");
    public static final FontDescription BOLD = font("bold");
    public static final FontDescription CLOCK = font("clock");

    private Draw() {}

    private static FontDescription font(String name) {
        return new FontDescription.Resource(Identifier.fromNamespaceAndPath("nyx", name));
    }

    public static Identifier tex(String path) {
        return Identifier.fromNamespaceAndPath("nyx", "textures/gui/" + path + ".png");
    }

    public static MutableComponent text(String s, FontDescription f) {
        return Component.literal(s).withStyle(st -> st.withFont(f));
    }

    public static MutableComponent text(Component c, FontDescription f) {
        return c.copy().withStyle(st -> st.withFont(f));
    }

    public static int alpha(int argb, float a) {
        int base = (argb >>> 24) & 0xFF;
        int na = Math.max(0, Math.min(255, Math.round(base * a)));
        return (na << 24) | (argb & 0xFFFFFF);
    }

    public static int withAlpha(int rgb, int a) {
        return (Math.max(0, Math.min(255, a)) << 24) | (rgb & 0xFFFFFF);
    }

    public static float ease(float t) {
        t = Math.max(0, Math.min(1, t));
        return 1 - (float) Math.pow(1 - t, 3);
    }

    /** Płynne zbliżanie wartości do celu (niezależne od FPS). */
    /** Sprężyna: wartość + prędkość, z lekkim „przestrzeleniem” (żywe animacje). */
    public static final class Spring {
        public float x, v;

        public Spring(float x) {
            this.x = x;
        }

        public float update(float target, float dt, float stiffness, float damping) {
            int steps = Math.max(1, (int) Math.ceil(dt / 0.008f));
            float h = dt / steps;
            for (int i = 0; i < steps; i++) {
                float acc = (target - x) * stiffness - v * damping;
                v += acc * h;
                x += v * h;
            }
            return x;
        }
    }

    /** Wygładzanie z przestrzeleniem (pojawianie się elementów). */
    public static float back(float t) {
        t = Math.max(0, Math.min(1, t));
        float c = 1.7f;
        return 1 + (c + 1) * (float) Math.pow(t - 1, 3) + c * (float) Math.pow(t - 1, 2);
    }

    /** Płynne przejście między dwoma kolorami ARGB. */
    public static int lerpColor(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int out = 0;
        for (int sh = 0; sh <= 24; sh += 8) {
            int ca = (a >>> sh) & 0xFF, cb = (b >>> sh) & 0xFF;
            out |= Math.round(ca + (cb - ca) * t) << sh;
        }
        return out;
    }

    public static float approach(float cur, float target, float speed, float dt) {
        return cur + (target - cur) * (1 - (float) Math.exp(-speed * dt));
    }

    private static float scale() {
        return (float) Minecraft.getInstance().getWindow().getGuiScale();
    }

    private static final Identifier CIRCLE = tex("circle");
    private static final Identifier SOFT = tex("shadow");

    /** Zaokrąglony prostokąt: 4 rogi z tekstury koła + 3 wypełnienia (szybkie, wygładzone). */
    public static void rect(GuiGraphics g, float x0, float y0, float x1, float y1, float r, int color) {
        if ((color >>> 24) == 0 || x1 <= x0 || y1 <= y0) {
            return;
        }
        float s = scale();
        int X0 = Math.round(x0 * s), Y0 = Math.round(y0 * s), X1 = Math.round(x1 * s), Y1 = Math.round(y1 * s);
        int R = Math.max(0, Math.min(Math.round(r * s), Math.min((X1 - X0) / 2, (Y1 - Y0) / 2)));
        g.pose().pushMatrix();
        g.pose().scale(1 / s, 1 / s);
        if (R == 0) {
            g.fill(X0, Y0, X1, Y1, color);
        } else {
            g.fill(X0 + R, Y0, X1 - R, Y1, color);
            g.fill(X0, Y0 + R, X0 + R, Y1 - R, color);
            g.fill(X1 - R, Y0 + R, X1, Y1 - R, color);
            corners(g, CIRCLE, X0, Y0, X1, Y1, R, color);
        }
        g.pose().popMatrix();
    }

    private static void corners(GuiGraphics g, Identifier id, int X0, int Y0, int X1, int Y1, int R, int color) {
        g.blit(RenderPipelines.GUI_TEXTURED, id, X0, Y0, 0f, 0f, R, R, 64, 64, 128, 128, color);
        g.blit(RenderPipelines.GUI_TEXTURED, id, X1 - R, Y0, 64f, 0f, R, R, 64, 64, 128, 128, color);
        g.blit(RenderPipelines.GUI_TEXTURED, id, X0, Y1 - R, 0f, 64f, R, R, 64, 64, 128, 128, color);
        g.blit(RenderPipelines.GUI_TEXTURED, id, X1 - R, Y1 - R, 64f, 64f, R, R, 64, 64, 128, 128, color);
    }

    /** Miękki cień pod kształtem – 9 kawałków z rozmytej tekstury. */
    public static void shadow(GuiGraphics g, float x0, float y0, float x1, float y1, float r, float spread, int color) {
        float s = scale();
        float e = spread + r * 0.5f;
        int X0 = Math.round((x0 - e) * s), Y0 = Math.round((y0 - e + spread * 0.35f) * s);
        int X1 = Math.round((x1 + e) * s), Y1 = Math.round((y1 + e + spread * 0.35f) * s);
        int C = Math.min(Math.round((r + spread) * 2 * s), Math.min((X1 - X0) / 2, (Y1 - Y0) / 2));
        if (C <= 0) return;
        g.pose().pushMatrix();
        g.pose().scale(1 / s, 1 / s);
        corners(g, SOFT, X0, Y0, X1, Y1, C, color);
        if (X1 - X0 > 2 * C) {
            g.blit(RenderPipelines.GUI_TEXTURED, SOFT, X0 + C, Y0, 63f, 0f, X1 - X0 - 2 * C, C, 2, 64, 128, 128, color);
            g.blit(RenderPipelines.GUI_TEXTURED, SOFT, X0 + C, Y1 - C, 63f, 64f, X1 - X0 - 2 * C, C, 2, 64, 128, 128, color);
        }
        if (Y1 - Y0 > 2 * C) {
            g.blit(RenderPipelines.GUI_TEXTURED, SOFT, X0, Y0 + C, 0f, 63f, C, Y1 - Y0 - 2 * C, 64, 2, 128, 128, color);
            g.blit(RenderPipelines.GUI_TEXTURED, SOFT, X1 - C, Y0 + C, 64f, 63f, C, Y1 - Y0 - 2 * C, 64, 2, 128, 128, color);
            if (X1 - X0 > 2 * C) {
                g.fill(X0 + C, Y0 + C, X1 - C, Y1 - C, color);
            }
        }
        g.pose().popMatrix();
    }

    /** Szklana pigułka/karta: ciemne półprzezroczyste tło, cienka jasna krawędź u góry. */
    public static void glass(GuiGraphics g, float x0, float y0, float x1, float y1, float r, float a) {
        shadow(g, x0, y0, x1, y1, r, 8, alpha(0x70000000, a));
        rect(g, x0, y0, x1, y1, r, alpha(0x30FFFFFF, a));
        rect(g, x0 + 0.5f, y0 + 0.5f, x1 - 0.5f, y1 - 0.5f, r - 0.5f, alpha(0xB8140A12, a));
        rect(g, x0 + 0.5f, y0 + 0.5f, x1 - 0.5f, y0 + (y1 - y0) * 0.5f, r - 0.5f, alpha(0x0CFFFFFF, a));
    }

    // ── liquid glass ──
    private static Identifier sceneTex;
    private static float sceneX, sceneY, sceneW, sceneH;
    private static int sceneTexW, sceneTexH;

    /** Ustawia rozmyte tło, które „prześwituje” przez szkło (wywołuje menu przy rysowaniu tła). */
    public static void scene(Identifier blurTex, int texW, int texH, float x, float y, float w, float h) {
        sceneTex = blurTex;
        sceneTexW = texW;
        sceneTexH = texH;
        sceneX = x;
        sceneY = y;
        sceneW = w;
        sceneH = h;
    }

    public static void clearScene() {
        sceneTex = null;
    }

    /** Pozycja myszy (dla efektów najechania). */
    public static float mouseX = -1000, mouseY = -1000;

    public static boolean hasScene() {
        return sceneTex != null;
    }

    /** Stary alias – wszystko jest teraz z matowego szkła. */
    public static void liquid(GuiGraphics g, float x0, float y0, float x1, float y1, float r, float a, int tint) {
        frost(g, x0, y0, x1, y1, r, a);
    }

    /**
     * Frosted glass: pod panelem mocno rozmyta tapeta, na niej czarny półprzezroczysty filtr,
     * cienka jasna krawędź i delikatny połysk u góry. W grze (bez sceny) – samo ciemne szkło.
     */
    public static void frost(GuiGraphics g, float x0, float y0, float x1, float y1, float r, float a) {
        frost(g, x0, y0, x1, y1, r, a, 0xA00A0A0E);
    }

    public static void frost(GuiGraphics g, float x0, float y0, float x1, float y1, float r, float a, int dark) {
        if (a <= 0.003f || x1 <= x0 || y1 <= y0) return;
        r = Math.min(r, Math.min(x1 - x0, y1 - y0) / 2);
        shadow(g, x0, y0, x1, y1, r, 10, alpha(0x46000000, a));
        rect(g, x0 - 0.5f, y0 - 0.5f, x1 + 0.5f, y1 + 0.5f, r + 0.5f, alpha(0x26FFFFFF, a));
        if (sceneTex != null) {
            body(g, x0, y0, x1, y1, r, 1f, a, (x0 + x1) / 2, (y0 + y1) / 2);
            rect(g, x0, y0, x1, y1, r, alpha(dark, a));
        } else {
            rect(g, x0, y0, x1, y1, r, alpha(Math.min(0xFF, ((dark >>> 24) + 0x28)) << 24 | (dark & 0xFFFFFF), a));
        }
        rect(g, x0 + 0.5f, y0 + 0.5f, x1 - 0.5f, y0 + Math.min(y1 - y0, Math.max(r, 6)) , Math.max(0, r - 0.5f), alpha(0x08FFFFFF, a));
    }

    /** Fragment tekstury (u, v, szerokość, wysokość w pikselach tekstury) na prostokącie ekranu. */
    public static void region(GuiGraphics g, Identifier id, float x, float y, float w, float h, float u, float v, int uw, int vh,
                              int texW, int texH, int color) {
        float s = scale();
        g.pose().pushMatrix();
        g.pose().scale(1 / s, 1 / s);
        g.blit(RenderPipelines.GUI_TEXTURED, id, Math.round(x * s), Math.round(y * s), u, v,
                Math.max(1, Math.round(w * s)), Math.max(1, Math.round(h * s)), Math.max(1, uw), Math.max(1, vh), texW, texH, color);
        g.pose().popMatrix();
    }

    /** Wypełnia zaokrąglony kształt rozmytym tłem przez „soczewkę” o danym powiększeniu. */
    private static void body(GuiGraphics g, float x0, float y0, float x1, float y1, float r, float lens, float a, float lcx, float lcy) {
        float s = scale();
        int X0 = Math.round(x0 * s), Y0 = Math.round(y0 * s), X1 = Math.round(x1 * s), Y1 = Math.round(y1 * s);
        int R = Math.max(0, Math.min(Math.round(r * s), Math.min((X1 - X0) / 2, (Y1 - Y0) / 2)));
        float cx = lcx * s, cy = lcy * s;
        final int V = 64;
        float ku = sceneTexW * V / (sceneW * s), kv = sceneTexH * V / (sceneH * s);
        int color = alpha(0xFFFFFFFF, a);
        g.pose().pushMatrix();
        g.pose().scale(1 / s, 1 / s);
        for (int i = 0; i < R; i++) {
            double dy = R - i - 0.5;
            int dx = (int) Math.round(R - Math.sqrt(Math.max(0, (double) R * R - dy * dy)));
            strip(g, X0 + dx, Y0 + i, X1 - dx, Y0 + i + 1, cx, cy, lens, ku, kv, s, color);
            strip(g, X0 + dx, Y1 - i - 1, X1 - dx, Y1 - i, cx, cy, lens, ku, kv, s, color);
        }
        strip(g, X0, Y0 + R, X1, Y1 - R, cx, cy, lens, ku, kv, s, color);
        g.pose().popMatrix();
    }

    private static void strip(GuiGraphics g, int x0, int y0, int x1, int y1, float cx, float cy, float lens,
                              float ku, float kv, float s, int color) {
        if (x1 <= x0 || y1 <= y0) return;
        final int V = 64;
        // punkt ekranu → punkt tła (powiększenie wokół środka panelu)
        float qx0 = cx + (x0 - cx) * lens, qy0 = cy + (y0 - cy) * lens;
        float qx1 = cx + (x1 - cx) * lens, qy1 = cy + (y1 - cy) * lens;
        float u0 = (qx0 - sceneX * s) * ku, v0 = (qy0 - sceneY * s) * kv;
        int uw = Math.max(1, Math.round((qx1 - qx0) * ku)), vh = Math.max(1, Math.round((qy1 - qy0) * kv));
        g.blit(RenderPipelines.GUI_TEXTURED, sceneTex, x0, y0, u0, v0, x1 - x0, y1 - y0, uw, vh,
                sceneTexW * V, sceneTexH * V, color);
    }

    /** Tekstura rozciągnięta na prostokąt (w pikselach GUI), z kolorem/przezroczystością. */
    public static void image(GuiGraphics g, Identifier id, float x, float y, float w, float h, int texW, int texH, int color) {
        float s = scale();
        g.pose().pushMatrix();
        g.pose().scale(1 / s, 1 / s);
        g.blit(RenderPipelines.GUI_TEXTURED, id, Math.round(x * s), Math.round(y * s), 0f, 0f,
                Math.round(w * s), Math.round(h * s), texW, texH, texW, texH, color);
        g.pose().popMatrix();
    }

    /** Tekst przeskalowany, wyrównany: align -1 lewo, 0 środek, 1 prawo. */
    public static void string(GuiGraphics g, Component c, float x, float y, float size, int align, int color) {
        var font = Minecraft.getInstance().font;
        float w = font.width(c) * size;
        float dx = align == 0 ? -w / 2 : align > 0 ? -w : 0;
        g.pose().pushMatrix();
        g.pose().translate(x + dx, y);
        g.pose().scale(size, size);
        g.drawString(font, c, 0, 0, color, false);
        g.pose().popMatrix();
    }

    public static float width(Component c, float size) {
        return Minecraft.getInstance().font.width(c) * size;
    }
}
