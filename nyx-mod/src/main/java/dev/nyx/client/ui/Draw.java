package dev.nyx.client.ui;

import dev.nyx.client.compat.G2;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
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
        //#if MC >= 12109
        return new FontDescription.Resource(Identifier.fromNamespaceAndPath("nyx", name));
        //#else
        //$$ return Identifier.fromNamespaceAndPath("nyx", name);
        //#endif
    }

    public static Identifier tex(String path) {
        return Identifier.fromNamespaceAndPath("nyx", "textures/gui/" + path + ".png");
    }

    public static MutableComponent text(String s, FontDescription font) {
        FontDescription f = Fonts.pick(font);
        return Component.literal(s).withStyle(st -> st.withFont(f));
    }

    public static MutableComponent text(Component c, FontDescription font) {
        FontDescription f = Fonts.pick(font);
        return c.copy().withStyle(st -> st.withFont(f));
    }

    // ── napisy HUD: ten sam tekst co klatkę = ten sam obiekt i raz zmierzona szerokość ──
    private static final java.util.Map<FontDescription, java.util.Map<String, Component>> LABELS = new java.util.HashMap<>();
    private static final it.unimi.dsi.fastutil.objects.Reference2FloatOpenHashMap<Component> WIDTHS = new it.unimi.dsi.fastutil.objects.Reference2FloatOpenHashMap<>();
    private static long labelsAt;

    static {
        WIDTHS.defaultReturnValue(-1);
    }

    /** Zapamiętany napis dla HUD-u (tylko wątek renderowania; nie zmieniać zwróconego obiektu). */
    static Component label(String s, FontDescription font) {
        FontDescription f = Fonts.pick(font, true);
        long now = System.currentTimeMillis();
        // co kilka sekund od nowa: liczniki nie zapełniają pamięci, a zmiana czcionki sama się odświeża
        if (now - labelsAt > 5000 || WIDTHS.size() > 500) {
            labelsAt = now;
            forget();
        }
        java.util.Map<String, Component> m = LABELS.computeIfAbsent(f, k -> new java.util.HashMap<>());
        Component c = m.get(s);
        if (c == null) {
            m.put(s, c = text(s, f));
            WIDTHS.put(c, (float) Minecraft.getInstance().font.width(c));
        }
        return c;
    }

    /** Zmiana czcionki – napisy i szerokości od nowa. */
    static void forget() {
        LABELS.clear();
        WIDTHS.clear();
    }

    private static float measure(Component c) {
        float w = WIDTHS.getFloat(c);
        return w >= 0 ? w : Minecraft.getInstance().font.width(c);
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

    /** Płynne zbliżanie wartości do celu (niezależne od FPS). */
    public static float approach(float cur, float target, float speed, float dt) {
        return cur + (target - cur) * (1 - (float) Math.exp(-speed * dt));
    }

    private static float scale() {
        return (float) Minecraft.getInstance().getWindow().getGuiScale();
    }

    private static final Identifier CIRCLE = tex("circle");
    private static final Identifier SOFT = tex("shadow");

    // ── atlas kształtów (tools/gen_shapes.py): ćwiartka koła dla każdego promienia, 1:1 w pikselach ──
    private static final Identifier SHAPES = tex("shapes");
    private static final int ATLAS = 1024, RMAX = 96;
    private static final int[] DISC_U = new int[RMAX + 1], DISC_V = new int[RMAX + 1], RING_U = new int[RMAX + 1], RING_V = new int[RMAX + 1];

    static {
        int x = 0, y = 0, row = 0;
        for (int r = RMAX; r > 0; r--) {
            for (int k = 0; k < 2; k++) {
                int s = r + 2;
                if (x + s > ATLAS) {
                    x = 0;
                    y += row;
                    row = 0;
                }
                row = Math.max(row, s);
                (k == 0 ? DISC_U : RING_U)[r] = x + 1;
                (k == 0 ? DISC_V : RING_V)[r] = y + 1;
                x += s;
            }
        }
    }

    /** Pełny kolor z atlasu – ta sama tekstura co rogi, więc cały kształt idzie w jednej paczce. */
    private static void solid(GuiGraphics g, int x0, int y0, int x1, int y1, int color) {
        if (x1 > x0 && y1 > y0) G2.blit(g, SHAPES, x0, y0, ATLAS - 5f, ATLAS - 5f, x1 - x0, y1 - y0, 2, 2, ATLAS, ATLAS, color);
    }

    /** Cztery rogi z jednej ćwiartki (odbitej w poziomie i pionie); góra i dół mogą mieć inny kolor. */
    private static void quarters(GuiGraphics g, int u, int v, int X0, int Y0, int X1, int Y1, int R, int top, int bottom) {
        G2.blit(g, SHAPES, X0, Y0, u, v, R, R, R, R, ATLAS, ATLAS, top);
        G2.blit(g, SHAPES, X1 - R, Y0, u + R, v, R, R, -R, R, ATLAS, ATLAS, top);
        G2.blit(g, SHAPES, X0, Y1 - R, u, v + R, R, R, R, -R, ATLAS, ATLAS, bottom);
        G2.blit(g, SHAPES, X1 - R, Y1 - R, u + R, v + R, R, R, -R, -R, ATLAS, ATLAS, bottom);
    }

    /** Zaokrąglony prostokąt: ostre, wygładzone rogi w prawdziwych pikselach. */
    public static void rect(GuiGraphics g, float x0, float y0, float x1, float y1, float r, int color) {
        if ((color >>> 24) == 0 || x1 <= x0 || y1 <= y0) {
            return;
        }
        float s = scale();
        int X0 = Math.round(x0 * s), Y0 = Math.round(y0 * s), X1 = Math.round(x1 * s), Y1 = Math.round(y1 * s);
        int R = Math.max(0, Math.min(Math.round(r * s), Math.min((X1 - X0) / 2, (Y1 - Y0) / 2)));
        G2.push(g);
        G2.scale(g, 1 / s, 1 / s);
        if (R == 0) {
            solid(g, X0, Y0, X1, Y1, color);
        } else {
            solid(g, X0 + R, Y0, X1 - R, Y1, color);
            solid(g, X0, Y0 + R, X0 + R, Y1 - R, color);
            solid(g, X1 - R, Y0 + R, X1, Y1 - R, color);
            if (R <= RMAX) quarters(g, DISC_U[R], DISC_V[R], X0, Y0, X1, Y1, R, color, color);
            else corners(g, CIRCLE, X0, Y0, X1, Y1, R, color);
        }
        G2.pop(g);
    }

    /** Cienka krawędź po wewnętrznej stronie kształtu. Górny i dolny kolor – światło padające na szkło z góry. */
    public static void stroke(GuiGraphics g, float x0, float y0, float x1, float y1, float r, int top, int bottom) {
        stroke(g, x0, y0, x1, y1, r, top, bottom, 0);
    }

    /** @param thick grubość w jednostkach GUI (0 = włosowa: 1 piksel, na dużych skalach 2) */
    public static void stroke(GuiGraphics g, float x0, float y0, float x1, float y1, float r, int top, int bottom, float thick) {
        if (((top | bottom) >>> 24) == 0 || x1 <= x0 || y1 <= y0) return;
        float s = scale();
        int X0 = Math.round(x0 * s), Y0 = Math.round(y0 * s), X1 = Math.round(x1 * s), Y1 = Math.round(y1 * s);
        int R = Math.max(1, Math.min(RMAX, Math.min(Math.round(r * s), Math.min((X1 - X0) / 2, (Y1 - Y0) / 2))));
        int n = Math.max(1, thick > 0 ? Math.round(thick * s) : Math.round(s / 3));
        G2.push(g);
        G2.scale(g, 1 / s, 1 / s);
        for (int i = 0; i < n && R > 0; i++, R--, X0++, Y0++, X1--, Y1--) {
            quarters(g, RING_U[R], RING_V[R], X0, Y0, X1, Y1, R, top, bottom);
            solid(g, X0 + R, Y0, X1 - R, Y0 + 1, top);
            solid(g, X0 + R, Y1 - 1, X1 - R, Y1, bottom);
            if (Y1 - Y0 > 2 * R) {
                if (top == bottom) {
                    solid(g, X0, Y0 + R, X0 + 1, Y1 - R, top);
                    solid(g, X1 - 1, Y0 + R, X1, Y1 - R, top);
                } else {
                    g.fillGradient(X0, Y0 + R, X0 + 1, Y1 - R, top, bottom);
                    g.fillGradient(X1 - 1, Y0 + R, X1, Y1 - R, top, bottom);
                }
            }
        }
        G2.pop(g);
    }

    /** Pozioma linia grubości jednego piksela. */
    public static void hairline(GuiGraphics g, float x0, float x1, float y, int color) {
        if ((color >>> 24) == 0 || x1 <= x0) return;
        float s = scale();
        int Y = Math.round(y * s);
        G2.push(g);
        G2.scale(g, 1 / s, 1 / s);
        solid(g, Math.round(x0 * s), Y, Math.round(x1 * s), Y + Math.max(1, Math.round(s / 3)), color);
        G2.pop(g);
    }

    private static void corners(GuiGraphics g, Identifier id, int X0, int Y0, int X1, int Y1, int R, int color) {
        G2.blit(g, id, X0, Y0, 0f, 0f, R, R, 64, 64, 128, 128, color);
        G2.blit(g, id, X1 - R, Y0, 64f, 0f, R, R, 64, 64, 128, 128, color);
        G2.blit(g, id, X0, Y1 - R, 0f, 64f, R, R, 64, 64, 128, 128, color);
        G2.blit(g, id, X1 - R, Y1 - R, 64f, 64f, R, R, 64, 64, 128, 128, color);
    }

    /** Miękki cień pod kształtem – 9 kawałków z rozmytej tekstury. */
    public static void shadow(GuiGraphics g, float x0, float y0, float x1, float y1, float r, float spread, int color) {
        float s = scale();
        float e = spread + r * 0.5f;
        int X0 = Math.round((x0 - e) * s), Y0 = Math.round((y0 - e + spread * 0.35f) * s);
        int X1 = Math.round((x1 + e) * s), Y1 = Math.round((y1 + e + spread * 0.35f) * s);
        int C = Math.min(Math.round((r + spread) * 2 * s), Math.min((X1 - X0) / 2, (Y1 - Y0) / 2));
        if (C <= 0) return;
        G2.push(g);
        G2.scale(g, 1 / s, 1 / s);
        corners(g, SOFT, X0, Y0, X1, Y1, C, color);
        if (X1 - X0 > 2 * C) {
            G2.blit(g, SOFT, X0 + C, Y0, 63f, 0f, X1 - X0 - 2 * C, C, 2, 64, 128, 128, color);
            G2.blit(g, SOFT, X0 + C, Y1 - C, 63f, 64f, X1 - X0 - 2 * C, C, 2, 64, 128, 128, color);
        }
        if (Y1 - Y0 > 2 * C) {
            G2.blit(g, SOFT, X0, Y0 + C, 0f, 63f, C, Y1 - Y0 - 2 * C, 64, 2, 128, 128, color);
            G2.blit(g, SOFT, X1 - C, Y0 + C, 64f, 63f, C, Y1 - Y0 - 2 * C, 64, 2, 128, 128, color);
            if (X1 - X0 > 2 * C) {
                g.fill(X0 + C, Y0 + C, X1 - C, Y1 - C, color);
            }
        }
        G2.pop(g);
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

    /** Ciemny filtr na szkle: okna (gęstszy) i małe elementy (lżejszy). */
    public static final int WINDOW = 0xB40A0A0D, PILL = 0x960C0C10;

    /** Matowe szkło – okno, pigułka, przycisk. */
    public static void frost(GuiGraphics g, float x0, float y0, float x1, float y1, float r, float a) {
        frost(g, x0, y0, x1, y1, r, a, WINDOW);
    }

    /**
     * Matowe szkło: miękki cień, rozmyta tapeta (w menu) albo rozmyty świat (w grze), czarny filtr
     * i krawędź, która jest jaśniejsza u góry – jakby światło padało na taflę z góry.
     */
    public static void frost(GuiGraphics g, float x0, float y0, float x1, float y1, float r, float a, int dark) {
        if (a <= 0.003f || x1 <= x0 || y1 <= y0) return;
        float m = Math.min(x1 - x0, y1 - y0);
        r = Math.min(r, m / 2);
        float spread = Math.max(6, Math.min(20, m * 0.12f));
        shadow(g, x0, y0, x1, y1, r, spread, alpha(0x5A000000, a));
        if (sceneTex != null) {
            body(g, x0, y0, x1, y1, r, 1f, a, (x0 + x1) / 2, (y0 + y1) / 2);
        } else {
            //#if MC >= 12111
            int more = 0x1C;
            //#else
            //$$ int more = 0x38;
            //#endif
            dark = Math.min(0xF6, (dark >>> 24) + more) << 24 | (dark & 0xFFFFFF);
        }
        rect(g, x0, y0, x1, y1, r, alpha(dark, a));
        stroke(g, x0, y0, x1, y1, r, alpha(0x3CFFFFFF, a), alpha(0x12FFFFFF, a));
    }

    /** Karta na szkle: lekko jaśniejsza tafla z cienką krawędzią. */
    public static void card(GuiGraphics g, float x0, float y0, float x1, float y1, float r, float a) {
        rect(g, x0, y0, x1, y1, r, alpha(0x0EFFFFFF, a));
        stroke(g, x0, y0, x1, y1, r, alpha(0x1AFFFFFF, a), alpha(0x0AFFFFFF, a));
    }

    /** Fragment tekstury (u, v, szerokość, wysokość w pikselach tekstury) na prostokącie ekranu. */
    public static void region(GuiGraphics g, Identifier id, float x, float y, float w, float h, float u, float v, int uw, int vh,
                              int texW, int texH, int color) {
        float s = scale();
        G2.push(g);
        G2.scale(g, 1 / s, 1 / s);
        G2.blit(g, id, Math.round(x * s), Math.round(y * s), u, v,
                Math.max(1, Math.round(w * s)), Math.max(1, Math.round(h * s)), Math.max(1, uw), Math.max(1, vh), texW, texH, color);
        G2.pop(g);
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
        G2.push(g);
        G2.scale(g, 1 / s, 1 / s);
        for (int i = 0; i < R; i++) {
            double dy = R - i - 0.5;
            int dx = (int) Math.round(R - Math.sqrt(Math.max(0, (double) R * R - dy * dy)));
            strip(g, X0 + dx, Y0 + i, X1 - dx, Y0 + i + 1, cx, cy, lens, ku, kv, s, color);
            strip(g, X0 + dx, Y1 - i - 1, X1 - dx, Y1 - i, cx, cy, lens, ku, kv, s, color);
        }
        strip(g, X0, Y0 + R, X1, Y1 - R, cx, cy, lens, ku, kv, s, color);
        G2.pop(g);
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
        G2.blit(g, sceneTex, x0, y0, u0, v0, x1 - x0, y1 - y0, uw, vh,
                sceneTexW * V, sceneTexH * V, color);
    }

    /** Tekstura rozciągnięta na prostokąt (w pikselach GUI), z kolorem/przezroczystością. */
    public static void image(GuiGraphics g, Identifier id, float x, float y, float w, float h, int texW, int texH, int color) {
        float s = scale();
        G2.push(g);
        G2.scale(g, 1 / s, 1 / s);
        G2.blit(g, id, Math.round(x * s), Math.round(y * s), 0f, 0f,
                Math.round(w * s), Math.round(h * s), texW, texH, texW, texH, color);
        G2.pop(g);
    }

    /** Obraz z zaokrąglonymi rogami (wiersz po wierszu w rogach) i cienką jasną krawędzią. */
    public static void image(GuiGraphics g, Identifier id, float x, float y, float w, float h, int texW, int texH, int color, float r) {
        if ((color >>> 24) == 0) return;
        float s = scale();
        int X0 = Math.round(x * s), Y0 = Math.round(y * s), X1 = Math.round((x + w) * s), Y1 = Math.round((y + h) * s);
        int W = X1 - X0, H = Y1 - Y0;
        if (W <= 0 || H <= 0) return;
        int R = Math.max(0, Math.min(Math.round(r * s), Math.min(W, H) / 2));
        G2.push(g);
        G2.scale(g, 1 / s, 1 / s);
        // rozmiar tekstury podany w pikselach ekranu: 1 jednostka UV = 1 piksel
        for (int i = 0; i < R; i++) {
            double dy = R - i - 0.5;
            int dx = (int) Math.round(R - Math.sqrt(Math.max(0, (double) R * R - dy * dy)));
            G2.blit(g, id, X0 + dx, Y0 + i, dx, i, W - 2 * dx, 1, W - 2 * dx, 1, W, H, color);
            G2.blit(g, id, X0 + dx, Y1 - i - 1, dx, H - i - 1, W - 2 * dx, 1, W - 2 * dx, 1, W, H, color);
        }
        G2.blit(g, id, X0, Y0 + R, 0, R, W, H - 2 * R, W, H - 2 * R, W, H, color);
        G2.pop(g);
        int edge = alpha(0x22FFFFFF, (color >>> 24) / 255f);
        stroke(g, x, y, x + w, y + h, r, edge, edge);
    }

    /** Tekst przeskalowany, wyrównany: align -1 lewo, 0 środek, 1 prawo. */
    public static void string(GuiGraphics g, Component c, float x, float y, float size, int align, int color) {
        var font = Minecraft.getInstance().font;
        float w = measure(c) * size;
        float dx = align == 0 ? -w / 2 : align > 0 ? -w : 0;
        G2.push(g);
        G2.translate(g, x + dx, y);
        G2.scale(g, size, size);
        g.drawString(font, c, 0, 0, color, false);
        G2.pop(g);
    }

    public static float width(Component c, float size) {
        return measure(c) * size;
    }
}
