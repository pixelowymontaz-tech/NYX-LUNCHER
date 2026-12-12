package dev.nyx.client.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;

/**
 * Własny celownik: gotowe kształty (z rozmiarem, grubością, odstępem, obrysem) albo narysowany w edytorze.
 * Kształt jest rasteryzowany do maski w pikselach ekranu, więc zawsze jest ostry.
 */
public final class Crosshair {
    public static final String[] STYLES = {"cross", "dot", "circle", "crossdot", "t", "x", "chevron", "square", "custom"};
    public static final int CUSTOM = 8;
    /** Rozmiar siatki edytora. */
    public static final int GRID = 15;

    private static float spread;
    private static long last = System.nanoTime();

    private Crosshair() {
    }

    /** Maska kształtu: kolory ARGB (0 = pusto), kwadrat size×size, środek w size/2. */
    public record Mask(int size, int[] px) {
        int at(int x, int y) {
            return x < 0 || y < 0 || x >= size || y >= size ? 0 : px[y * size + x];
        }
    }

    public static int thickness(MenuConfig c) {
        return 1 + Math.round(Math.max(0, Math.min(1, c.chThickness)) * 4);
    }

    public static int length(MenuConfig c) {
        return 2 + Math.round(Math.max(0, Math.min(1, c.chSize)) * 16);
    }

    public static int gap(MenuConfig c) {
        return Math.round(Math.max(0, Math.min(1, c.chGap)) * 10);
    }

    private static boolean band(int v, int th) {
        return v >= -(th / 2) && v <= (th - 1) / 2;
    }

    /** Zbuduj maskę dla stylu (extraGap – dodatkowy odstęp przy ruchu). */
    public static Mask mask(MenuConfig c, int style, int extraGap, int color) {
        if (style == CUSTOM) {
            int cell = 1 + Math.round(Math.max(0, Math.min(1, c.chSize)) * 3);
            int size = GRID * cell;
            int[] px = new int[size * size];
            int[] src = custom(c);
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    int v = src[(y / cell) * GRID + x / cell];
                    if (v != 0) px[y * size + x] = c.chCustomTint ? color : v;
                }
            }
            return new Mask(size, px);
        }
        int th = thickness(c), len = length(c), gap = gap(c) + extraGap;
        int r = gap + len + th + 1;
        int size = r * 2 + 1;
        int[] px = new int[size * size];
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int dx = x - r, dy = y - r;
                if (inside(style, dx, dy, th, len, gap)) px[y * size + x] = color;
                else if (c.chDot && style != 1 && band(dx, Math.max(1, th)) && band(dy, Math.max(1, th))) px[y * size + x] = color;
            }
        }
        return new Mask(size, px);
    }

    private static boolean inside(int style, int dx, int dy, int th, int len, int gap) {
        int ax = Math.abs(dx), ay = Math.abs(dy);
        boolean hArm = band(dy, th) && ax > gap && ax <= gap + len;
        boolean vArm = band(dx, th) && ay > gap && ay <= gap + len;
        return switch (style) {
            case 1 -> band(dx, th + 1) && band(dy, th + 1);
            case 2 -> {
                double d = Math.sqrt(dx * dx + dy * dy), rr = gap + len / 2.0 + 1;
                yield Math.abs(d - rr) <= th / 2.0;
            }
            case 3 -> hArm || vArm || (band(dx, th) && band(dy, th));
            case 4 -> hArm || (vArm && dy > 0);
            case 5 -> {
                int m = Math.max(ax, ay);
                yield (Math.abs(dx - dy) < th || Math.abs(dx + dy) < th) && m > gap * 0.75 && m <= (gap + len) * 0.75;
            }
            case 6 -> dy > -th && Math.abs(ax - (dy + th / 2)) < th && dy + th / 2 > gap / 2 && dy <= gap / 2 + len * 0.7;
            case 7 -> {
                int s = gap + len / 2 + 1, m = Math.max(ax, ay);
                yield m > s - th && m <= s;
            }
            default -> hArm || vArm;
        };
    }

    public static int[] custom(MenuConfig c) {
        if (c.chCustom == null || c.chCustom.length != GRID * GRID) c.chCustom = defaultCustom();
        return c.chCustom;
    }

    public static int[] defaultCustom() {
        int[] g = new int[GRID * GRID];
        int m = GRID / 2;
        for (int i = 0; i < GRID; i++) {
            if (Math.abs(i - m) >= 2 && Math.abs(i - m) <= 5) {
                g[m * GRID + i] = 0xFFFFFFFF;
                g[i * GRID + m] = 0xFFFFFFFF;
            }
        }
        g[m * GRID + m] = 0xFFF472B6;
        return g;
    }

    /** Narysuj maskę: najpierw obrys (sąsiedzi wypełnionych), potem kolor; poziome odcinki łączone w prostokąty. */
    public static void draw(GuiGraphics g, Mask m, float x0, float y0, float px, boolean outline, int outlineColor, float alpha) {
        int n = m.size();
        if (outline) {
            for (int y = -1; y <= n; y++) {
                int run = -1;
                for (int x = -1; x <= n + 1; x++) {
                    boolean o = x <= n && m.at(x, y) == 0 && near(m, x, y);
                    if (o && run < 0) run = x;
                    if (!o && run >= 0) {
                        fill(g, x0 + run * px, y0 + y * px, x0 + x * px, y0 + (y + 1) * px, Draw.alpha(outlineColor, alpha));
                        run = -1;
                    }
                }
            }
        }
        for (int y = 0; y < n; y++) {
            int run = -1, col = 0;
            for (int x = 0; x <= n; x++) {
                int v = x < n ? m.at(x, y) : 0;
                if (run >= 0 && v != col) {
                    fill(g, x0 + run * px, y0 + y * px, x0 + x * px, y0 + (y + 1) * px, Draw.alpha(col, alpha));
                    run = -1;
                }
                if (v != 0 && run < 0) {
                    run = x;
                    col = v;
                }
            }
        }
    }

    private static boolean near(Mask m, int x, int y) {
        for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) if (m.at(x + i, y + j) != 0) return true;
        return false;
    }

    private static void fill(GuiGraphics g, float x0, float y0, float x1, float y1, int color) {
        g.pose().pushMatrix();
        g.pose().translate(x0, y0);
        g.pose().scale(x1 - x0, y1 - y0);
        g.fill(0, 0, 1, 1, color);
        g.pose().popMatrix();
    }

    private static int cacheKey, cacheSize;
    private static int[] cacheRects;

    /** Prostokąty (x0,y0,x1,y1,kolor) maski – najpierw obrys, potem wypełnienie; poziome odcinki łączone. */
    private static int[] rects(Mask m, boolean outline, int outlineColor) {
        int n = m.size();
        java.util.List<int[]> out = new java.util.ArrayList<>();
        if (outline) {
            for (int y = -1; y <= n; y++) {
                int run = -1;
                for (int x = -1; x <= n + 1; x++) {
                    boolean o = x <= n && m.at(x, y) == 0 && near(m, x, y);
                    if (o && run < 0) run = x;
                    if (!o && run >= 0) {
                        out.add(new int[]{run, y, x, y + 1, outlineColor});
                        run = -1;
                    }
                }
            }
        }
        for (int y = 0; y < n; y++) {
            int run = -1, col = 0;
            for (int x = 0; x <= n; x++) {
                int v = x < n ? m.at(x, y) : 0;
                if (run >= 0 && v != col) {
                    out.add(new int[]{run, y, x, y + 1, col});
                    run = -1;
                }
                if (v != 0 && run < 0) {
                    run = x;
                    col = v;
                }
            }
        }
        int[] r = new int[out.size() * 5];
        for (int i = 0; i < out.size(); i++) System.arraycopy(out.get(i), 0, r, i * 5, 5);
        return r;
    }

    /** Celownik w grze – w miejscu vanilla, w pikselach ekranu. */
    public static void render(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        MenuConfig c = MenuConfig.get();
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        float target = 0;
        if (c.chDynamic && mc.player != null) {
            Vec3 v = mc.player.getDeltaMovement();
            target = (float) Math.min(6, Math.sqrt(v.x * v.x + v.z * v.z) * 22);
            if (!mc.player.onGround()) target += 2;
        }
        spread = Draw.approach(spread, target, 12, dt);
        boolean onTarget = c.chTarget && mc.crosshairPickEntity != null;
        int color = onTarget ? c.chTargetColor : c.chColor;
        int gapPx = Math.round(spread);
        int key = java.util.Objects.hash(c.chStyle, gapPx, color, c.chSize, c.chThickness, c.chGap, c.chDot, c.chCustomTint, c.chOutline,
                c.chOutlineColor, c.chStyle == CUSTOM ? java.util.Arrays.hashCode(custom(c)) : 0);
        if (key != cacheKey || cacheRects == null) {
            // maska i prostokąty liczone tylko przy zmianie wyglądu, nie co klatkę
            cacheKey = key;
            Mask m = mask(c, c.chStyle, gapPx, color | 0xFF000000);
            cacheSize = m.size();
            cacheRects = rects(m, c.chOutline, 0xFF000000 | c.chOutlineColor);
        }
        double s = mc.getWindow().getGuiScale();
        int fw = mc.getWindow().getWidth(), fh = mc.getWindow().getHeight();
        g.pose().pushMatrix();
        g.pose().scale((float) (1 / s), (float) (1 / s));
        int x0 = fw / 2 - cacheSize / 2, y0 = fh / 2 - cacheSize / 2;
        float alpha = Math.max(0.05f, c.chOpacity);
        int[] r = cacheRects;
        for (int i = 0; i < r.length; i += 5) g.fill(x0 + r[i], y0 + r[i + 1], x0 + r[i + 2], y0 + r[i + 3], Draw.alpha(r[i + 4], alpha));
        g.pose().popMatrix();
    }
}
