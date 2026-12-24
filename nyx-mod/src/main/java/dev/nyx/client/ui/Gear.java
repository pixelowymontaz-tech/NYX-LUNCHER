package dev.nyx.client.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static dev.nyx.client.ui.Shape3D.*;

/**
 * Katalog kosmetyków 3D: 50 modeli budowanych w kodzie. Układ każdego modelu w pikselach postaci, Y w górę, przód = −Z:
 * głowa – zero w szyi (czubek 8), ręka – zero pod dłonią (+X na zewnątrz), stopa – zero na ziemi, szyja – zero na górze tułowia (w dół ujemne).
 */
public final class Gear {
    /** Miejsce na postaci; w każdym nosi się jedną rzecz. */
    public enum Slot {HEAD, FACE, NECK, HANDS, FEET}

    interface Build {
        void at(Shape3D s, int c);
    }

    public record Piece(String id, String cat, Slot slot, int color, boolean single, Build build) {
    }

    /** Kategorie w przebieralni. */
    public static final String[] CATS = {"hats", "crowns", "face", "neck", "hands", "feet"};
    /** Kolory do wyboru; 0 = oryginalny. */
    public static final int[] COLORS = {0, 0xFF24242B, 0xFFF2F2F5, 0xFFE0263C, 0xFFFF7A1A, 0xFFFFC62E, 0xFF35B45A, 0xFF1FB6D9, 0xFF2F62E8, 0xFF8A4BF0, 0xFFFF5FA8};

    public static final List<Piece> ALL = new ArrayList<>();
    private static final Map<String, Piece> BY_ID = new ConcurrentHashMap<>();
    private static final Map<String, Shape3D> CACHE = new ConcurrentHashMap<>();

    private Gear() {
    }

    public static Piece get(String id) {
        return id == null || id.isEmpty() ? null : BY_ID.get(id);
    }

    public static int color(Piece p, int variant) {
        return variant <= 0 || variant >= COLORS.length ? p.color : COLORS[variant];
    }

    /** Model (z pamięci); {@code detail} 1 – panel, 0.5 – świat z bliska, 0.3 – z daleka. */
    public static Shape3D shape(Piece p, int variant, float detail) {
        return CACHE.computeIfAbsent(p.id + "|" + variant + "|" + detail, k -> {
            Shape3D s = new Shape3D(detail);
            s.mat(Mat.CLOTH);
            p.build.at(s, color(p, variant));
            return s;
        });
    }

    private static void add(String id, String cat, Slot slot, int color, Build b) {
        Piece p = new Piece(id, cat, slot, color, id.equals("watch"), b);
        ALL.add(p);
        BY_ID.put(id, p);
    }

    // ── faktury (kafelki atlasu 4×4) ──

    static final int PLAIN = 0, COTTON = 1, KNIT = 2, LEATHER = 3, FELT = 4, STRAW = 5, BRUSHED = 6, FUR = 7, WOOD = 8, TWILL = 9, HAMMER = 10, CARBON = 11, STONE = 12, SCALES = 13;

    /** Atlas faktur: jasność mnoży kolor wierzchołka. */
    public static int[] atlas(int size) {
        int[] px = new int[size * size];
        int t = size / 4;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                float u = (x % t + 0.5f) / t, v = (y % t + 0.5f) / t;
                float k = Math.max(0, Math.min(1, detail(y / t * 4 + x / t, u, v)));
                int c = Math.round(k * 255);
                px[y * size + x] = 0xFF000000 | c << 16 | c << 8 | c;
            }
        }
        return px;
    }

    private static float detail(int tile, float u, float v) {
        double T = Math.PI * 2;
        float n = fbm(u * 8, v * 8, 8), f = fbm(u * 32, v * 32, 32);
        return switch (tile) {
            case COTTON -> 0.92f + 0.05f * (float) (Math.sin(u * T * 40) * Math.sin(v * T * 40)) + 0.04f * n;
            case KNIT -> {
                // oczka w kształcie V
                float cu = u * 40, cv = v * 20 + Math.abs(frac(cu) - 0.5f) * 1.1f;
                yield 0.66f + 0.34f * (float) Math.pow(Math.sin(Math.PI * frac(cu)), 0.7) * (0.72f + 0.28f * (float) Math.sin(T * cv));
            }
            case LEATHER -> 0.84f + 0.14f * n - 0.10f * (Math.abs(f - 0.5f) < 0.05f ? 1 : 0) + 0.06f * f;
            case FELT -> 0.86f + 0.13f * f + 0.05f * n;
            case STRAW -> {
                float a = u * 36, b = v * 18;
                boolean over = (((int) a + (int) b) & 1) == 0;
                float r = over ? (float) Math.sin(Math.PI * frac(b)) : (float) Math.sin(Math.PI * frac(a));
                yield 0.68f + 0.30f * r + 0.06f * f;
            }
            case BRUSHED -> 0.90f + 0.10f * fbm(u * 4, v * 64, 64);
            case FUR -> 0.80f + 0.22f * fbm(u * 40, v * 12, 40);
            case WOOD -> 0.78f + 0.2f * (float) Math.abs(Math.sin((v * 6 + n * 1.6f) * Math.PI));
            case TWILL -> 0.90f + 0.07f * (float) Math.sin((u * 40 + v * 24) * T) + 0.05f * n;
            case HAMMER -> 0.82f + 0.24f * fbm(u * 16, v * 16, 16);
            case CARBON -> (((int) (u * 40) + (int) (v * 24)) & 1) == 0 ? 0.72f + 0.28f * frac(u * 40) : 0.72f + 0.28f * frac(v * 24);
            case STONE -> 0.70f + 0.32f * n - (Math.abs(n - 0.5f) < 0.018f ? 0.25f : 0);
            case SCALES -> {
                float b = v * 12, a = u * 24 + (((int) b & 1) == 0 ? 0 : 0.5f);
                float dx = frac(a) - 0.5f, dy = 1 - frac(b);
                yield 0.60f + 0.40f * Math.min(1, (float) Math.sqrt(Math.max(0, 1 - (dx * dx * 2 + dy * dy * 0.7f))));
            }
            default -> 1;
        };
    }

    private static float frac(float x) {
        return x - (float) Math.floor(x);
    }

    private static float hash(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFFFF) / (float) 0xFFFFFF;
    }

    private static float noise(float x, float y, int per) {
        int xi = (int) Math.floor(x), yi = (int) Math.floor(y);
        float fx = x - xi, fy = y - yi;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        int x0 = Math.floorMod(xi, per), x1 = Math.floorMod(xi + 1, per), y0 = Math.floorMod(yi, per), y1 = Math.floorMod(yi + 1, per);
        float a = hash(x0, y0), b = hash(x1, y0), c = hash(x0, y1), e = hash(x1, y1);
        return a + (b - a) * fx + (c - a) * fy + (a - b - c + e) * fx * fy;
    }

    private static float fbm(float x, float y, int per) {
        return noise(x, y, per) * 0.57f + noise(x * 2, y * 2, per * 2) * 0.29f + noise(x * 4, y * 4, per * 4) * 0.14f;
    }

    // ── wspólne kształty ──

    static final int GOLD = 0xFFFFC23A, SILVER = 0xFFD5DAE4, STEEL = 0xFF9AA2B2, WHITE = 0xFFF6F6F8, INK = 0xFF17171C;
    private static final float TAU = (float) (Math.PI * 2);

    /** Czapka przylegająca do głowy: kwadratowa u dołu, okrągła na górze. */
    private static Shape3D dome(Shape3D s, float y0, float R, float h) {
        return s.loft(32, r(y0, R, 12), r((y0 + 8.6f) / 2, R + 0.06f, 11), r(8.6f, R, 9), r(8.6f + h * 0.55f, R * 0.86f, 5), r(8.6f + h * 0.88f, R * 0.5f, 3), r(8.6f + h, 0, 2.5f));
    }

    /** Opaska wokół głowy (zewnętrzna strona i zaokrąglone brzegi). */
    private static Shape3D band(Shape3D s, float y0, float y1, float R, float t, float p) {
        float m = Math.min(0.18f, (y1 - y0) / 4);
        return s.loft(32, 1, r(y0, R - 0.1f, p), r(y0, R + t - m * 0.5f, p), r(y0 + m, R + t, p), r(y1 - m, R + t, p), r(y1, R + t - m * 0.5f, p), r(y1, R - 0.1f, p));
    }

    private static Mod shaggy(float amp, int freq) {
        return (p, a) -> {
            float k = 1 + amp * (hash(Math.round(a * freq), Math.round((p[1] + 3) * 7)) - 0.4f);
            p[0] *= k;
            p[2] *= k;
        };
    }

    private static Shape3D pompom(Shape3D s, float x, float y, float z, float R, int c) {
        s.mat(Mat.CLOTH).tile(FUR).col(c);
        s.mod((p, a) -> {
            float k = 1 + 0.16f * (hash(Math.round(a * 9), Math.round(p[1] * 11)) - 0.5f);
            for (int i = 0; i < 3; i++) p[i] *= k;
        });
        return s.ball(x, y, z, R, R, R, 18, 12).tile(PLAIN);
    }

    private static Shape3D star5(Shape3D s, float x, float y, float z, float R, float d, int face, int side) {
        s.push().move(x, y, z);
        s.extrude(star(5, R, R * 0.45f), 0, d, 0.18f, face, side);
        return s.pop();
    }

    /** Płomień: kropla ze szpicem, od czerwieni po jasny środek. */
    private static void flame(Shape3D s, float x, float y, float z, float R, float h, float leanX, float leanZ, int lo, int mid, int hi) {
        s.part(Mat.GLOW, Anim.FLICKER, x, y, z, 7 + hash(Math.round(x * 9), Math.round(z * 9)) * 5);
        s.push().move(x, y, z);
        s.loft(10, 2, r(0, R * 0.45f, 2).c(hi), r(h * 0.22f, R, 2).at(leanX * 0.1f, leanZ * 0.1f).c(hi), r(h * 0.55f, R * 0.62f, 2).at(leanX * 0.5f, leanZ * 0.5f).c(mid),
                r(h * 0.82f, R * 0.24f, 2).at(leanX * 0.5f, leanZ * 0.5f).c(lo), r(h, 0, 2).at(leanX, leanZ).c(lo));
        s.pop();
    }

    private static float[][] shift(float[][] o, float x, float y, float z) {
        float[][] n = new float[o.length][];
        for (int i = 0; i < o.length; i++) n[i] = new float[]{o[i][0] + x, o[i][1] + y, z};
        return n;
    }

    /** Oprawka okularów: rurka po obrysie, szkło w środku. */
    private static void lens(Shape3D s, float[][] o, float x, float y, float z, float w, Mat fm, int frame, int glass) {
        s.mat(fm).tile(PLAIN).col(frame).pipe(8, true, w, w, shift(o, x, y, z));
        s.mat(Mat.GLASS);
        s.push().move(x, y, z + 0.02f);
        s.extrude(o, 0, 0.12f, 0.02f, glass, glass);
        s.pop();
    }

    /** Zauszniki od oprawki za ucho. */
    private static void temples(Shape3D s, float x, float y, float z, float w, Mat m, int c) {
        s.mat(m).tile(PLAIN).col(c);
        s.both(() -> s.pipe(6, false, w, w * 0.8f, v(x, y, z), v(4.72f, y, z + 0.35f), v(4.78f, y, z + 1.2f), v(4.78f, y, -0.6f), v(4.74f, y - 0.35f, 0.5f), v(4.7f, y - 1.2f, 1.1f)));
    }

    /** Cholewka buta: zaokrąglony nos z przodu, u góry kwadrat wokół nogi. {@code top} – wysokość. */
    private static Shape3D upper(Shape3D s, float top, float nose, int c, int lining) {
        float f = nose;
        return s.loft(24, r(0.7f, 2.5f, 2.5f + f / 2, 3.4f).at(0, -f / 2).c(c), r(1.35f, 2.56f, 2.52f + f / 2, 3.2f).at(0, -f / 2).c(c),
                r(2.1f, 2.5f, 2.5f + f * 0.36f, 4).at(0, -f * 0.36f).c(c), r(2.75f, 2.46f, 2.5f + f * 0.12f, 7).at(0, -f * 0.12f).c(c), r(3.3f, 2.5f, 2.52f, 10).c(c),
                r(top, 2.62f, 2.66f, 10).c(c), r(top + 0.22f, 2.5f, 2.54f, 10).c(lining), r(top - 0.1f, 2.34f, 2.36f, 10).c(lining));
    }

    private static Shape3D sole(Shape3D s, float h, float grow, float nose, int c, int edge) {
        float w = 2.62f + grow, l = 2.62f + grow + nose / 2, z = -nose / 2;
        s.loft(24, 1, r(0.02f, w - 0.12f, l - 0.12f, 3.4f).at(0, z).c(c), r(0.14f, w, l, 3.4f).at(0, z).c(c), r(h * 0.6f, w, l, 3.4f).at(0, z).c(c), r(h * 0.6f, w + 0.05f, l + 0.05f, 3.4f).at(0, z).c(edge),
                r(h - 0.1f, w + 0.03f, l + 0.03f, 3.4f).at(0, z).c(edge), r(h, w - 0.14f, l - 0.14f, 3.4f).at(0, z).c(edge));
        return s.disc(24, r(0.02f, w - 0.12f, l - 0.12f, 3.4f).at(0, z).c(c), false);
    }

    private static void laces(Shape3D s, int n, float y0, float z0, float y1, float z1, int c) {
        s.mat(Mat.CLOTH).tile(COTTON).col(c);
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f), y = y0 + (y1 - y0) * t, z = z0 + (z1 - z0) * t;
            s.pipe(5, false, 0.15f, 0.15f, v(-1.15f, y - 0.12f, z + 0.12f), v(-0.5f, y + 0.12f, z - 0.05f), v(0.5f, y + 0.12f, z - 0.05f), v(1.15f, y - 0.12f, z + 0.12f));
        }
        float y = y1 + 0.12f, z = z1 - 0.12f;
        s.both(() -> {
            s.pipe(5, true, 0.12f, 0.12f, v(0.05f, y, z), v(0.65f, y + 0.4f, z - 0.15f), v(1.15f, y + 0.12f, z - 0.2f), v(0.7f, y - 0.2f, z - 0.2f));
            s.pipe(5, false, 0.11f, 0.11f, v(0.05f, y, z - 0.05f), v(0.4f, y - 0.4f, z - 0.4f), v(0.62f, y - 0.85f, z - 0.55f));
        });
    }

    // ── katalog ──

    static {
        hats();
        crowns();
        face();
        neck();
        hands();
        feet();
    }

    private static void hats() {
        add("cap", "hats", Slot.HEAD, 0xFF6A4BF2, (s, c) -> {
            s.tile(TWILL).col(c);
            dome(s, 5.5f, 4.95f, 2.0f);
            for (int i = 0; i < 6; i++) {
                double a = TAU * i / 6 + TAU / 12;
                float[][] pts = new float[9][];
                for (int k = 0; k < 9; k++) {
                    float t = k / 8f, y = t < 0.5f ? 5.7f + t * 6.2f : 8.8f + (float) Math.sin((t - 0.5f) * Math.PI) * 1.82f, R = t < 0.5f ? 5.0f : 5.0f * (float) Math.cos((t - 0.5f) * Math.PI * 0.94f);
                    float[] q = superPoint(R, R, t < 0.5f ? 11 : 11 - 8 * (t - 0.5f) * 2, a);
                    pts[k] = v(q[0], y, q[2]);
                }
                s.tile(PLAIN).col(sh(c, 0.72f)).pipe(4, false, 0.07f, 0.07f, pts);
            }
            s.col(sh(c, 0.85f)).ball(0, 10.6f, 0, 0.5f, 0.28f, 0.5f, 12, 6);
            visor(s, c, sh(c, 0.55f), 4.6f, 1.15f);
            s.mat(Mat.SATIN).tile(PLAIN);
            star5(s, 0, 7.75f, -5.12f, 1.35f, 0.34f, WHITE, 0xFFC9C9D6);
        });
        add("beanie", "hats", Slot.HEAD, 0xFFE24B5B, (s, c) -> {
            s.tile(KNIT).col(c);
            dome(s, 5.6f, 5.0f, 2.7f);
            s.col(sh(c, 1.12f)).loft(32, 2, r(4.7f, 4.8f, 11), r(4.75f, 5.4f, 10), r(5.6f, 5.62f, 9), r(6.7f, 5.5f, 10), r(6.95f, 4.95f, 11));
            pompom(s, 0, 12.1f, 0, 1.75f, WHITE);
            s.mat(Mat.CLOTH).tile(LEATHER);
            s.push().move(0, 5.75f, -5.62f);
            s.extrude(round(16, 1.2f, 0.6f, 6), 0, 0.2f, 0.06f, 0xFF9A6236, 0xFF6E4322);
            s.pop();
        });
        add("bucket", "hats", Slot.HEAD, 0xFF5E7F4C, (s, c) -> {
            s.tile(TWILL).col(c);
            s.loft(32, r(6.3f, 5.05f, 11), r(8.6f, 4.95f, 9), r(9.7f, 4.6f, 5), r(9.95f, 4.3f, 4.5f), r(9.95f, 4.3f, 4.5f));
            s.disc(32, r(9.95f, 4.3f, 4.5f), true);
            int d = sh(c, 0.78f);
            s.loft(32, r(6.5f, 5.0f, 11).c(c), r(5.7f, 6.1f, 6).c(c), r(4.6f, 7.3f, 3.6f).c(c), r(4.6f, 7.3f, 3.6f), r(4.4f, 7.2f, 3.6f).c(d), r(5.5f, 5.95f, 6).c(d), r(6.2f, 4.9f, 11).c(d));
            s.col(sh(c, 1.3f)).tile(PLAIN);
            for (float[] q : new float[][]{{5.62f, 6.28f, 5.6f}, {5.18f, 6.72f, 4.6f}, {4.8f, 7.12f, 3.9f}}) s.pipe(4, true, 0.05f, 0.05f, loop(48, q[0], q[1], q[1], q[2]));
            s.pipe(4, true, 0.05f, 0.05f, loop(48, 9.72f, 4.62f, 4.62f, 4.9f));
            s.mat(Mat.METAL).col(SILVER);
            s.both(() -> {
                for (int i = 0; i < 2; i++) s.push().move(5.05f, 7.9f, -0.9f + i * 1.8f).rot(0, 90, 0).pipe(6, true, 0.1f, 0.1f, shift(round(12, 0.3f, 0.3f, 2), 0, 0, 0)).pop();
            });
        });
        add("cowboy", "hats", Slot.HEAD, 0xFF9B6237, (s, c) -> {
            int d = sh(c, 0.72f);
            Mod curl = (p, a) -> {
                float k = Math.max(0, Math.abs(p[0]) - 4.6f) / 4.2f;
                p[1] += k * k * 3.4f;
                if (Math.abs(p[0]) > 4.6f) p[0] *= 1 - 0.10f * k * k;
                p[1] -= Math.max(0, Math.abs(p[2]) - 5) * 0.16f;
            };
            s.tile(LEATHER);
            s.mod(curl).brim(48, 6.5f, 0.42f, 4.9f, 11, 8.8f, 8.2f, 2.2f, c, d);
            s.mod((p, a) -> {
                // wgniecenie z przodu i rowek na środku
                float up = Math.max(0, Math.min(1, (p[1] - 9.2f) / 3));
                p[1] -= up * 1.5f * (float) Math.exp(-p[0] * p[0] * 1.1f);
                if (p[2] < 0) p[0] *= 1 - 0.22f * up * Math.min(1, -p[2] / 3);
            });
            s.col(c).loft(32, r(6.4f, 5.0f, 11), r(8.6f, 4.92f, 9), r(10.6f, 4.3f, 4.5f, 4), r(12.2f, 3.7f, 4.2f, 3), r(12.85f, 2.6f, 3.2f, 2.6f), r(12.9f, 0, 0, 2.4f));
            s.col(0xFF3A2416).tile(PLAIN);
            band(s, 6.7f, 7.7f, 5.0f, 0.18f, 11);
            s.mat(Mat.METAL).tile(PLAIN);
            star5(s, 0, 7.25f, -5.42f, 0.95f, 0.3f, GOLD, 0xFFB87A14);
            s.col(SILVER);
            for (int i = 0; i < 16; i++) {
                float[] q = superPoint(5.2f, 5.2f, 11, TAU * i / 16);
                if (q[2] < -4.5f && Math.abs(q[0]) < 2) continue;
                s.ball(q[0], 7.2f, q[2], 0.22f, 0.22f, 0.22f, 8, 5);
            }
        });
        add("tophat", "hats", Slot.HEAD, 0xFF1E1E26, (s, c) -> {
            s.mat(Mat.SATIN).tile(FELT);
            s.mod((p, a) -> p[1] += Math.max(0, Math.abs(p[0]) - 5) * 0.28f - Math.max(0, Math.abs(p[2]) - 5) * 0.08f);
            s.brim(40, 6.5f, 0.45f, 4.9f, 11, 7.4f, 7.2f, 2.6f, sh(c, 1.05f), sh(c, 0.7f));
            s.col(c).loft(32, r(6.4f, 5.0f, 11), r(8.6f, 4.92f, 9), r(11.5f, 4.75f, 4.5f), r(14.6f, 5.15f, 3.2f), r(14.95f, 5.0f, 3.2f), r(14.95f, 5.0f, 3.2f));
            s.disc(32, r(14.95f, 5.0f, 3.2f), true);
            s.col(0xFFC2213A).tile(COTTON);
            band(s, 6.75f, 8.7f, 5.0f, 0.12f, 10.5f);
            s.mat(Mat.METAL).tile(PLAIN).col(GOLD);
            s.pipe(8, true, 0.2f, 0.2f, shift(round(24, 1.25f, 0.95f, 8), 0, 7.7f, -5.3f));
            s.pipe(6, false, 0.14f, 0.14f, v(0, 6.8f, -5.35f), v(0, 8.6f, -5.35f));
        });
        add("wizard", "hats", Slot.HEAD, 0xFF3A3FB8, (s, c) -> {
            int d = sh(c, 0.62f);
            s.tile(FELT);
            s.mod((p, a) -> p[1] += 0.45f * (float) Math.sin(a * 3 + 0.6f) * Math.max(0, (float) Math.hypot(p[0], p[2]) - 5) / 4);
            s.brim(48, 6.4f, 0.42f, 4.9f, 11, 9, 9, 2, c, d);
            s.col(c).loft(32, r(6.4f, 5.0f, 11), r(8.7f, 4.7f, 7), r(11.2f, 3.6f, 3).at(0, 0.2f), r(13.6f, 2.9f, 2).at(-0.2f, 0.5f).tilt(4, 10), r(15.7f, 2.05f, 2).at(-0.9f, 0.9f).tilt(8, 28),
                    r(17.2f, 1.3f, 2).at(-2.2f, 1.1f).tilt(8, 55), r(17.6f, 0.65f, 2).at(-3.8f, 1.1f).tilt(5, 82), r(17.1f, 0, 2).at(-5.0f, 1.0f).tilt(0, 100));
            s.col(0xFF5B3318).tile(LEATHER);
            band(s, 6.7f, 7.9f, 4.98f, 0.14f, 10);
            s.mat(Mat.METAL).tile(PLAIN).col(GOLD).pipe(8, true, 0.18f, 0.18f, shift(round(20, 1.0f, 0.8f, 8), 0, 7.3f, -5.3f));
            s.mat(Mat.GLOW);
            float[][] st = {{-28, 9.7f, 0.85f}, {20, 11.6f, 0.7f}, {38, 9.3f, 0.62f}, {-10, 13.4f, 0.55f}, {-75, 11.0f, 0.75f}, {85, 10.6f, 0.8f}, {150, 10.2f, 0.85f}, {-150, 12.0f, 0.7f}, {4, 9.2f, 0.4f}};
            for (float[] q : st) {
                float k = q[1] < 11.2f ? (q[1] - 8.7f) / 2.5f : (q[1] - 11.2f) / 2.4f;
                float R = q[1] < 11.2f ? 4.7f - k * 1.1f : 3.6f - k * 0.7f, p = q[1] < 11.2f ? 7 - 4 * k : 3 - k, off = q[1] < 11.2f ? 0.2f * k : 0.2f + 0.3f * k;
                float[] z = superPoint(R + 0.12f, R + 0.12f, p, Math.toRadians(q[0] - 90));
                s.push().move(z[0], q[1], z[2] + off).rot(0, -q[0], 0).rot(-20, 0, 0);
                star5(s, 0, 0, 0, q[2], 0.24f, 0xFFFFDD66, 0xFFFFB52E);
                s.pop();
            }
        });
        add("santa", "hats", Slot.HEAD, 0xFFD3202F, (s, c) -> {
            s.tile(FELT).col(c);
            s.loft(32, r(6.6f, 5.0f, 11), r(8.8f, 4.95f, 8), r(10.8f, 4.0f, 3.5f).at(-0.2f, 0.1f), r(12.4f, 3.0f, 2.2f).at(-1.1f, 0.2f).tilt(0, 22), r(13.1f, 2.2f, 2).at(-2.8f, 0).tilt(0, 55),
                    r(12.4f, 1.6f, 2).at(-4.7f, -0.4f).tilt(0, 95), r(10.4f, 1.1f, 2).at(-6.0f, -0.8f).tilt(0, 140), r(8.6f, 0.6f, 2).at(-6.4f, -1).tilt(0, 165));
            s.tile(FUR).col(WHITE);
            s.mod(shaggy(0.05f, 7));
            s.loft(40, r(5.3f, 4.85f, 11), r(5.2f, 5.6f, 9), r(6.3f, 6.0f, 8), r(7.4f, 5.6f, 9), r(7.5f, 4.85f, 11));
            pompom(s, -6.6f, 7.5f, -1, 1.55f, WHITE);
        });
        add("party", "hats", Slot.HEAD, 0xFFFF4FA0, (s, c) -> {
            int b = 0xFF35C8F0, y = 0xFFFFD63D;
            s.mat(Mat.SATIN).tile(PLAIN);
            s.paint((u, v) -> {
                float f = frac(u * 2 + 0.01f) * 3;
                return f < 1 ? c : f < 2 ? y : b;
            });
            // paski skręcają się razem z siatką, więc są gładkie
            s.mod((p, a) -> {
                float t = (p[1] - 8.4f) * 0.42f, co = (float) Math.cos(t), si = (float) Math.sin(t), px = p[0];
                p[0] = px * co - p[2] * si;
                p[2] = px * si + p[2] * co;
            });
            s.loft(96, 8, r(8.45f, 3.7f, 2.4f), r(12, 1.98f, 2), r(16, 0.05f, 2));
            for (int i = 0; i < 28; i++) {
                double a = TAU * i / 28;
                float[] q = superPoint(3.75f, 3.75f, 2.4f, a);
                s.mat(Mat.CLOTH).col(i % 3 == 0 ? y : i % 3 == 1 ? c : b).ball(q[0], 8.55f, q[2], 0.5f, 0.42f, 0.5f, 7, 5);
            }
            for (int i = 0; i < 30; i++) {
                double a = i * 2.399963;
                float up = 1 - 2 * (i + 0.5f) / 30, rr = (float) Math.sqrt(1 - up * up);
                s.mat(Mat.SATIN).col(i % 3 == 0 ? y : i % 3 == 1 ? c : b).pipe(4, false, 0.14f, 0.02f, v(0, 16, 0), v(rr * (float) Math.cos(a) * 1.7f, 16.1f + up * 1.6f, rr * (float) Math.sin(a) * 1.7f));
            }
        });
        add("chef", "hats", Slot.HEAD, 0xFFF7F7F9, (s, c) -> {
            s.tile(COTTON).col(sh(c, 0.94f));
            s.loft(32, 2, r(6.0f, 4.85f, 11), r(6.0f, 5.1f, 11), r(9.4f, 5.05f, 7), r(9.7f, 4.9f, 7));
            s.col(c).mod((p, a) -> {
                float k = Math.max(0, Math.min(1, (p[1] - 9.3f) / 1.6f)), f = 1 + 0.075f * k * (float) Math.sin(a * 12) * Math.max(0, 1 - Math.max(0, p[1] - 12.8f) / 1.6f);
                p[0] *= f;
                p[2] *= f;
                p[1] += k * 0.35f * (float) Math.sin(a * 3 + 1);
            });
            s.loft(96, r(9.3f, 4.95f, 6), r(10.2f, 5.6f, 3), r(11.7f, 6.7f, 2.3f), r(13.4f, 6.4f, 2.2f), r(14.5f, 4.4f, 2.1f), r(14.75f, 2, 2), r(14.6f, 0, 2));
        });
        add("pirate", "hats", Slot.HEAD, 0xFF25222B, (s, c) -> {
            Mod fold = (p, a) -> {
                float d = (float) Math.hypot(p[0], p[2]), k = Math.max(0, Math.min(1, (d - 5.1f) / 2.6f));
                // trzy zagięte boki: przód i dwa z tyłu
                float w = 0.5f - 0.5f * (float) Math.cos(3 * (a + Math.PI / 2 + Math.PI / 3));
                p[1] += k * (0.3f + 4.6f * w);
                float in = 1 - 0.27f * k * w;
                p[0] *= in;
                p[2] *= in;
            };
            s.tile(FELT).mod(fold).brim(48, 6.6f, 0.4f, 4.9f, 11, 7.9f, 7.9f, 2, c, sh(c, 0.85f));
            s.col(c);
            dome(s, 6.4f, 4.95f, 3.0f);
            float[][] rim = loop(60, 6.6f, 7.9f, 7.9f, 2);
            for (int i = 0; i < 60; i++) fold.at(rim[i], TAU * i / 60);
            s.mat(Mat.METAL).tile(PLAIN).col(GOLD).pipe(6, true, 0.24f, 0.24f, rim);
            s.push().move(0, 9.4f, -6.35f).rot(6, 0, 0);
            s.mat(Mat.SATIN).col(WHITE);
            s.push().rot(0, 0, 32).pipe(6, false, 0.24f, 0.24f, v(-2.3f, -0.5f, 0.1f), v(2.3f, -0.5f, 0.1f)).pop();
            s.push().rot(0, 0, -32).pipe(6, false, 0.24f, 0.24f, v(-2.3f, -0.5f, 0.1f), v(2.3f, -0.5f, 0.1f)).pop();
            s.both(() -> {
                s.ball(1.75f, 0.85f, 0.1f, 0.36f).ball(2.2f, 0.45f, 0.1f, 0.34f);
                s.ball(1.75f, -1.75f, 0.1f, 0.36f).ball(2.2f, -1.3f, 0.1f, 0.34f);
            });
            s.ball(0, 0.35f, -0.05f, 1.2f, 1.05f, 0.6f, 16, 10).box(0, -0.75f, -0.1f, 0.68f, 0.45f, 0.4f, 0.18f);
            s.mat(Mat.CLOTH).col(INK);
            s.both(() -> s.ball(0.45f, 0.25f, -0.5f, 0.33f, 0.36f, 0.24f, 10, 7).box(0.24f, -0.9f, -0.46f, 0.05f, 0.24f, 0.08f, 0.02f));
            s.ball(0, -0.2f, -0.58f, 0.14f, 0.2f, 0.12f, 8, 5);
            s.pop();
        });
        add("sombrero", "hats", Slot.HEAD, 0xFFE0A94E, (s, c) -> {
            int R = 0xFFD8343F, G = 0xFF1E9E6A, B = 0xFF2C62C9;
            Mod up = (p, a) -> {
                float d = Math.max(0, (float) Math.hypot(p[0], p[2]) - 6.5f);
                p[1] += d * d * 0.10f;
            };
            s.tile(STRAW).mod(up).loft(56, 4, r(6.5f, 4.9f, 11).c(c), r(6.2f, 7.4f, 2.6f).c(c), r(6.2f, 10.4f, 2).c(c), r(6.3f, 11.4f, 2).c(R), r(6.1f, 11.6f, 2).c(R), r(5.9f, 11.3f, 2).c(sh(c, 0.7f)), r(5.8f, 7.4f, 2.6f).c(sh(c, 0.7f)),
                    r(6.1f, 4.8f, 11).c(sh(c, 0.7f)));
            s.col(c).loft(32, r(6.3f, 5.0f, 11), r(8.7f, 4.85f, 7), r(11.2f, 3.6f, 3), r(13.4f, 2.7f, 2), r(14.4f, 1.5f, 2), r(14.6f, 0, 2));
            s.tile(COTTON).col(R);
            band(s, 6.6f, 8.2f, 4.98f, 0.16f, 10.5f);
            for (int i = 0; i < 24; i++) {
                float[] q = superPoint(5.2f, 5.2f, 10, TAU * i / 24);
                s.col(i % 2 == 0 ? 0xFFFFE08A : G).ball(q[0], 7.4f, q[2], 0.42f, 0.42f, 0.42f, 8, 5);
            }
            for (int k = 0; k < 3; k++) {
                float rr = 8.2f + k * 1.05f, y = 6.46f + (float) Math.pow(Math.max(0, rr - 6.5f), 2) * 0.10f;
                float[][] zig = new float[72][];
                for (int i = 0; i < 72; i++) {
                    double a = TAU * i / 72;
                    float q = rr + (i % 2 == 0 ? 0.22f : -0.22f);
                    zig[i] = v(q * (float) Math.cos(a), y + (q - rr) * 0.6f, q * (float) Math.sin(a));
                }
                s.col(k == 0 ? B : k == 1 ? R : G).pipe(4, true, 0.13f, 0.13f, zig);
            }
            for (int i = 0; i < 20; i++) {
                double a = TAU * i / 20;
                float y = 6.05f + 4.9f * 4.9f * 0.10f;
                s.col(i % 3 == 0 ? R : i % 3 == 1 ? 0xFFFFD24A : G).ball(11.35f * (float) Math.cos(a), y - 0.35f, 11.35f * (float) Math.sin(a), 0.48f, 0.48f, 0.48f, 8, 6);
            }
        });
        add("viking", "hats", Slot.HEAD, 0xFFB4BBC9, (s, c) -> {
            int brass = 0xFFC98F35;
            s.mat(Mat.METAL).tile(HAMMER).col(c);
            dome(s, 5.4f, 5.05f, 2.4f);
            s.col(brass).tile(BRUSHED);
            band(s, 5.2f, 6.7f, 5.05f, 0.28f, 11);
            for (int k = 0; k < 2; k++) {
                s.push().rot(0, k * 90, 0);
                s.sheet(3, 16, 0.3f, brass, brass, (a, t) -> {
                    float ang = (float) Math.PI * t, R = 5.12f, p = 5.2f;
                    float co = (float) Math.cos(ang), si = (float) Math.sin(ang), q = 1 / (float) Math.pow(Math.pow(Math.abs(co), p) + Math.pow(Math.abs(si), p), 1 / p);
                    return v((a - 0.5f) * 1.5f, Math.max(6.5f, 6.4f + si * q * 4.65f), co * q * R);
                });
                s.pop();
            }
            s.sheet(3, 5, 0.34f, brass, brass, (a, t) -> v((a - 0.5f) * (1.5f + 0.7f * t), 5.6f - t * 3.0f, -5.35f));
            s.col(GOLD);
            for (int i = 0; i < 20; i++) {
                float[] q = superPoint(5.34f, 5.34f, 11, TAU * (i + 0.5f) / 20);
                s.ball(q[0], 5.95f, q[2], 0.26f, 0.26f, 0.26f, 8, 5);
            }
            s.ball(0, 11.05f, 0, 0.75f, 0.6f, 0.75f, 12, 8);
            s.both(() -> {
                s.mat(Mat.SATIN).tile(WOOD);
                float[][] k = curve(15, v(4.7f, 7.4f, 0), v(8.6f, 7.2f, -0.2f), v(10.2f, 9.8f, -0.5f), v(8.4f, 14.4f, -0.8f));
                float[] rad = new float[15];
                for (int i = 0; i < 15; i++) rad[i] = 1.32f * (float) Math.pow(1 - i / 14f, 0.75) + 0.02f;
                s.paint((u, t) -> mix(0xFFF3E6CB, 0xFF6B4A2E, Math.max(0, t * 1.5f - 0.5f))).pipe(14, false, rad, k);
                s.mat(Mat.METAL).tile(PLAIN).col(brass).push().move(5.35f, 7.35f, 0).rot(0, 0, -90).loft(16, 1, r(-0.4f, 1.55f, 2), r(0.3f, 1.6f, 2), r(0.5f, 1.4f, 2)).pop();
            });
        });
        add("propeller", "hats", Slot.HEAD, 0xFFE63946, (s, c) -> {
            int[] pal = {c, 0xFFFFD23F, 0xFF2E86F0, 0xFF3BB273};
            s.tile(TWILL).paint((u, t) -> pal[(int) (frac(u + 0.0625f) * 8) % 4]);
            dome(s, 5.5f, 4.95f, 2.2f);
            visor(s, 0xFF2E86F0, 0xFF1B4F94, 3.4f, 0.9f);
            s.mat(Mat.METAL).tile(PLAIN).col(SILVER).pipe(8, false, 0.2f, 0.16f, v(0, 10.4f, 0), v(0, 12.6f, 0));
            s.part(Mat.SATIN, Anim.SPIN, 0, 12, 0, 7).tile(PLAIN);
            for (int k = 0; k < 2; k++) {
                int col = k == 0 ? 0xFFFFD23F : c;
                s.push().rot(0, k * 180, 0);
                s.sheet(8, 4, 0.18f, col, col, (a, t) -> {
                    float w = 1.35f * (float) Math.sin(Math.PI * Math.min(1, 0.12f + a * 0.95f)), q = t - 0.5f;
                    return v(0.2f + a * 4.6f, 12.35f + q * w * 0.9f, q * w * 1.5f);
                });
                s.pop();
            }
            s.col(0xFFE63946).ball(0, 12.4f, 0, 0.55f);
        });
        add("grad", "hats", Slot.HEAD, 0xFF34374C, (s, c) -> {
            s.tile(FELT).col(c);
            dome(s, 5.9f, 4.95f, 0.8f);
            s.push().rot(0, 45, 0).col(sh(c, 1.04f)).box(0, 9.7f, 0, 5.7f, 0.26f, 5.7f, 0.12f).pop();
            s.mat(Mat.METAL).tile(PLAIN).col(GOLD).ball(0, 10.05f, 0, 0.55f, 0.32f, 0.55f, 12, 6);
            s.mat(Mat.SATIN).col(0xFFFFC23A);
            s.pipe(6, false, 0.13f, 0.13f, curve(14, v(0, 10.15f, 0), v(4, 10.2f, -1), v(7.0f, 10.4f, -1.6f), v(7.1f, 8.6f, -1.6f), v(7.1f, 7.6f, -1.6f)));
            s.ball(7.1f, 7.5f, -1.6f, 0.5f, 0.55f, 0.5f, 10, 6);
            for (int i = 0; i < 12; i++) {
                double a = TAU * i / 12;
                float x = (float) Math.cos(a), z = (float) Math.sin(a);
                s.pipe(4, false, 0.13f, 0.09f, v(7.1f + x * 0.3f, 7.2f, -1.6f + z * 0.3f), v(7.1f + x * 0.5f, 6.2f, -1.6f + z * 0.5f), v(7.1f + x * 0.62f, 4.8f, -1.6f + z * 0.62f));
            }
        });
        add("headphones", "hats", Slot.HEAD, 0xFF23232C, (s, c) -> {
            float[][] arc = curveArc(5.55f, 5.35f, 4.4f);
            s.mat(Mat.SATIN).tile(PLAIN).col(c).pipe(10, false, 0.62f, 0.62f, arc);
            s.mat(Mat.CLOTH).tile(LEATHER).col(sh(c, 1.18f)).pipe(8, false, 0.6f, 0.6f, java.util.Arrays.copyOfRange(curveArc(5.15f, 5.0f, 4.4f), 7, 18));
            s.both(() -> {
                s.push().move(4.6f, 3.9f, 0).rot(0, 0, -90);
                s.mat(Mat.CLOTH).tile(LEATHER).col(sh(c, 0.8f)).loft(28, r(-0.25f, 2.1f, 2.5f, 2.6f), r(0, 2.55f, 2.95f, 2.6f), r(0.5f, 2.6f, 3.0f, 2.6f), r(0.9f, 2.3f, 2.7f, 2.6f));
                s.mat(Mat.SATIN).tile(PLAIN).col(c).loft(28, 1, r(0.8f, 2.35f, 2.75f, 2.6f), r(1.6f, 2.25f, 2.65f, 2.6f), r(1.95f, 1.9f, 2.3f, 2.6f), r(1.95f, 1.5f, 1.9f, 2.4f));
                s.disc(28, r(1.86f, 1.6f, 2.0f, 2.4f).c(sh(c, 0.6f)), true);
                s.mat(Mat.GLOW).col(0xFF8E5BFF).paint((u, t) -> hsv(0.55f + 0.33f * (float) Math.abs(Math.sin(t * Math.PI)), 0.72f, 1));
                float[][] ring = loop(32, 1.95f, 1.62f, 2.02f, 2.4f);
                s.pipe(8, true, 0.2f, 0.2f, ring);
                s.pop();
            });
            s.mat(Mat.SATIN).tile(PLAIN).col(c).pipe(6, false, 0.17f, 0.15f, curve(12, v(-5.6f, 2.2f, -1.6f), v(-6.0f, 0.6f, -4.0f), v(-4.2f, 0.7f, -6.2f), v(-2.0f, 1.2f, -6.1f)));
            s.mat(Mat.CLOTH).tile(FUR).col(INK).ball(-1.9f, 1.2f, -6.1f, 0.62f, 0.45f, 0.45f, 12, 8);
        });
        add("straw", "hats", Slot.HEAD, 0xFFEBC468, (s, c) -> {
            s.tile(STRAW).mod((p, a) -> p[1] += 0.25f * (float) Math.sin(a * 4) * Math.max(0, (float) Math.hypot(p[0], p[2]) - 5) / 4);
            s.brim(56, 6.4f, 0.4f, 4.9f, 11, 9.4f, 9.4f, 2, c, sh(c, 0.75f));
            s.col(c).loft(32, r(6.4f, 5.0f, 11), r(8.6f, 4.95f, 8), r(10.2f, 4.3f, 4), r(11.0f, 2.8f, 2.6f), r(11.2f, 0, 2));
            s.mat(Mat.SATIN).tile(COTTON).col(0xFFD5202F);
            band(s, 6.6f, 8.0f, 4.98f, 0.14f, 10);
            s.tile(PLAIN).col(sh(c, 0.6f)).mat(Mat.CLOTH);
            float[][] rim = loop(64, 6.4f, 9.42f, 9.42f, 2);
            for (int i = 0; i < 64; i++) rim[i][1] += 0.25f * (float) Math.sin(TAU * i / 64 * 4) * 1.1f;
            s.pipe(5, true, 0.22f, 0.22f, rim);
        });
    }

    private static float[][] curveArc(float rx, float ry, float y) {
        float[][] o = new float[25][];
        for (int i = 0; i < 25; i++) {
            double a = Math.PI * i / 24;
            float co = (float) Math.cos(a), si = (float) Math.sin(a), p = 4.2f, k = 1 / (float) Math.pow(Math.pow(Math.abs(co), p) + Math.pow(si, p), 1 / p);
            o[i] = v(co * k * rx, y + si * k * ry, 0);
        }
        return o;
    }

    private static void visor(Shape3D s, int top, int under, float len, float curl) {
        s.mat(Mat.CLOTH).tile(TWILL);
        s.sheet(16, 8, 0.36f, top, under, (a, t) -> {
            float x = (a - 0.5f) * 2, e = (float) Math.sqrt(Math.max(0, 1 - x * x * 0.92f));
            return v(x * 4.7f * (1 - 0.05f * t), 5.95f - t * 0.55f - x * x * curl * (0.35f + 0.65f * t), -4.55f - t * len * e + x * x * 0.2f);
        });
    }

    // ── korony i aureole ──

    /** Obręcz z zębami; {@code n} zębów wysokich na {@code h}. */
    private static void crownRing(Shape3D s, float y0, float y1, float R, int n, float h, float pow, int c, int in) {
        s.mod((p, a) -> {
            if (p[1] < y1 - 0.3f) return;
            float w = 1 - Math.abs(frac(n * a / TAU + 0.5f) * 2 - 1);
            p[1] += h * (float) Math.pow(w, pow);
            float out = 1 + 0.07f * w;
            p[0] *= out;
            p[2] *= out;
        });
        s.loft(n * 8, 1, r(y0, R - 0.32f, 10).c(in), r(y0, R, 10).c(c), r(y1 - 0.8f, R, 10).c(c), r(y1, R + 0.06f, 10).c(c), r(y1, R - 0.3f, 10).c(in), r(y0 + 0.2f, R - 0.32f, 10).c(in));
    }

    private static void crowns() {
        add("crown", "crowns", Slot.HEAD, 0xFFFFC22E, (s, c) -> {
            s.mat(Mat.METAL).tile(BRUSHED);
            crownRing(s, 7.0f, 9.4f, 5.15f, 8, 2.7f, 1.0f, c, sh(c, 0.6f));
            s.tile(PLAIN).col(sh(c, 1.06f)).pipe(8, true, 0.3f, 0.3f, loop(48, 7.15f, 5.2f, 5.2f, 10));
            s.pipe(6, true, 0.16f, 0.16f, loop(48, 8.75f, 5.18f, 5.18f, 10));
            int[] g = {0xFFFF2E4E, 0xFF2E7BFF, 0xFF1FD07A, 0xFFB04BFF};
            for (int i = 0; i < 8; i++) {
                double a = TAU * i / 8;
                float[] q = superPoint(5.2f, 5.2f, 10, a), o = superPoint(5.5f, 5.5f, 10, a);
                s.mat(Mat.METAL).col(c).ball(o[0], 12.15f, o[2], 0.44f);
                float yaw = (float) Math.toDegrees(Math.atan2(q[0], q[2]));
                s.push().move(q[0], 7.95f, q[2]).rot(0, yaw, 0).rot(90, 0, 0);
                s.mat(Mat.GEM).col(g[i % 4]).gem(0, 0.1f, 0, i % 2 == 0 ? 0.66f : 0.55f, 0.7f);
                s.pop();
                float[] m = superPoint(5.2f, 5.2f, 10, a + TAU / 16);
                s.mat(Mat.SATIN).col(0xFFFFF4E0).ball(m[0], 7.95f, m[2], 0.3f, 0.3f, 0.3f, 9, 6);
            }
        });
        add("royal", "crowns", Slot.HEAD, 0xFFB3152F, (s, c) -> {
            s.tile(FUR).mod(shaggy(0.035f, 9)).paint((u, t) -> frac(u * 14) < 0.13f && Math.abs(t - 0.5f) < 0.14f ? 0xFF2A2A30 : 0xFFF7F4EC);
            s.loft(56, r(6.3f, 4.85f, 11), r(6.2f, 5.6f, 9), r(7.0f, 5.95f, 9), r(7.9f, 5.6f, 9), r(8.0f, 4.85f, 11));
            s.tile(FELT).col(c).mod((p, a) -> {
                float k = 1 + 0.10f * (float) Math.abs(Math.sin(a * 2)) * Math.min(1, Math.max(0, (p[1] - 8.4f) / 2));
                p[0] *= k;
                p[2] *= k;
            });
            s.loft(48, r(7.8f, 4.9f, 10), r(9.4f, 5.1f, 5), r(11.3f, 4.6f, 2.6f), r(12.7f, 2.8f, 2), r(13.0f, 0, 2));
            s.mat(Mat.METAL).tile(BRUSHED);
            crownRing(s, 7.7f, 9.0f, 5.25f, 8, 1.3f, 0.8f, GOLD, 0xFFA97312);
            s.tile(PLAIN).col(GOLD);
            for (int i = 0; i < 4; i++) {
                s.push().rot(0, i * 90, 0).mat(Mat.METAL).tile(PLAIN).col(GOLD);
                s.pipe(8, false, 0.36f, 0.3f, curve(14, v(0, 9.2f, -5.35f), v(0, 13.2f, -6.4f), v(0, 14.4f, -3.2f), v(0, 13.2f, 0)));
                for (int k = 1; k < 6; k++) {
                    float t = k / 6.2f;
                    float[] q = curve(14, v(0, 9.2f, -5.35f), v(0, 13.2f, -6.4f), v(0, 14.4f, -3.2f), v(0, 13.2f, 0))[Math.round(t * 13)];
                    s.mat(Mat.SATIN).col(0xFFFFF6E6).ball(q[0], q[1] + 0.32f, q[2] - 0.2f, 0.25f, 0.25f, 0.25f, 8, 5).mat(Mat.METAL).col(GOLD);
                }
                s.pop();
                float[] q = superPoint(5.3f, 5.3f, 10, TAU * i / 4);
                s.push().move(q[0], 8.45f, q[2]).rot(0, (float) Math.toDegrees(Math.atan2(q[0], q[2])), 0).rot(90, 0, 0).mat(Mat.GEM).col(i % 2 == 0 ? 0xFF1F9BFF : 0xFF22D07A).gem(0, 0.1f, 0, 0.62f, 0.6f).pop();
            }
            s.mat(Mat.METAL).col(GOLD).ball(0, 14.1f, 0, 1.0f, 1.0f, 1.0f, 16, 10);
            s.pipe(8, true, 0.18f, 0.18f, loop(20, 14.1f, 1.02f, 1.02f, 2));
            s.box(0, 15.9f, 0, 0.24f, 0.95f, 0.24f, 0.08f).box(0, 16.1f, 0, 0.75f, 0.24f, 0.24f, 0.08f);
        });
        add("icecrown", "crowns", Slot.HEAD, 0xFF7FD8FF, (s, c) -> {
            int deep = mix(c, 0xFF1D4FC4, 0.55f), tip = mix(c, WHITE, 0.75f);
            s.mat(Mat.GEM).tile(PLAIN).flat().loft(16, 1, r(7.0f, 4.8f, 10).c(deep), r(7.1f, 5.35f, 9).c(deep), r(8.5f, 5.5f, 9).c(c), r(8.9f, 4.8f, 10).c(tip));
            for (int i = 0; i < 16; i++) {
                double a = TAU * i / 16 - Math.PI / 2;
                float[] q = superPoint(5.15f, 5.15f, 8, a);
                float front = 0.5f + 0.5f * (float) Math.cos(TAU * i / 16), h = i % 2 == 0 ? 4.2f + 3.6f * front * front : 2.6f + 1.2f * front;
                s.shard(q[0], 8.0f, q[2], i % 2 == 0 ? 0.92f : 0.66f, h, q[2] * -2.6f, q[0] * 0f - q[0] * 2.6f, deep, tip);
                if (i % 2 == 1) s.shard(q[0] * 1.06f, 8.0f, q[2] * 1.06f, 0.42f, 1.7f, q[2] * -7f, -q[0] * 7f, c, tip);
            }
            s.mat(Mat.GLOW);
            s.push().move(0, 8.0f, -5.55f).rot(-90, 0, 0).col(0xFFE8FBFF).gem(0, 0.05f, 0, 0.85f, 0.7f).pop();
        });
        add("firecrown", "crowns", Slot.HEAD, 0xFFFF5A1F, (s, c) -> {
            s.mat(Mat.METAL).tile(STONE);
            crownRing(s, 7.0f, 8.5f, 5.2f, 12, 0.9f, 1.0f, 0xFF3A3038, 0xFF1C161B);
            s.mat(Mat.GLOW).tile(PLAIN).col(c).pipe(6, true, 0.13f, 0.13f, loop(48, 7.75f, 5.24f, 5.24f, 10));
            int mid = mix(c, 0xFFFFA51F, 0.5f), hi = mix(mid, 0xFFFFE27A, 0.7f);
            for (int i = 0; i < 14; i++) {
                double a = TAU * i / 14 - Math.PI / 2;
                float[] q = superPoint(4.95f, 4.95f, 7, a);
                float h = 3.4f + 2.3f * hash(i, 3) + (i % 2 == 0 ? 1.0f : 0);
                flame(s, q[0], 8.2f, q[2], 0.95f, h, (hash(i, 7) - 0.5f) * 1.4f, (hash(i, 9) - 0.5f) * 1.4f, c, mid, hi);
            }
            for (int i = 0; i < 6; i++) {
                double a = TAU * i / 6;
                flame(s, 2.9f * (float) Math.cos(a), 8.6f, 2.9f * (float) Math.sin(a), 0.85f, 3.0f + 1.5f * hash(i, 5), 0.3f, -0.2f, c, mid, hi);
            }
        });
        add("flowers", "crowns", Slot.HEAD, 0xFFFF7FB4, (s, c) -> {
            s.tile(PLAIN);
            for (int k = 0; k < 2; k++) {
                float[][] vine = loop(56, 7.6f, 5.15f, 5.15f, 7);
                for (int i = 0; i < 56; i++) {
                    vine[i][1] += 0.28f * (float) Math.sin(TAU * i / 56 * 9 + k * Math.PI);
                    float f = 1 + 0.05f * (float) Math.cos(TAU * i / 56 * 9 + k * Math.PI);
                    vine[i][0] *= f;
                    vine[i][2] *= f;
                }
                s.col(k == 0 ? 0xFF4C7A34 : 0xFF6B4F2C).pipe(5, true, 0.2f, 0.2f, vine);
            }
            int[] pal = {c, 0xFFFFF3F7, 0xFFFFD45E, 0xFFB98BFF, 0xFFFF9466};
            for (int i = 0; i < 14; i++) {
                double a = TAU * i / 14 - Math.PI / 2;
                float[] q = superPoint(5.35f, 5.35f, 6, a);
                float big = i % 2 == 0 ? 1 : 0.72f;
                int pc = pal[i % 2 == 0 ? i / 2 % 5 : (i / 2 + 2) % 5];
                s.push().move(q[0], 7.75f + (i % 2 == 0 ? 0.15f : -0.35f), q[2]).rot(0, (float) Math.toDegrees(Math.atan2(q[0], q[2])), 0).rot(62, 0, 0).scale(big, big, big);
                for (int layer = 0; layer < 2; layer++) {
                    int L = layer;
                    for (int p = 0; p < 6; p++) {
                        s.push().rot(0, p * 60 + layer * 30, 0);
                        s.sheet(4, 4, 0, pc, pc, (x, t) -> {
                            float w = (float) Math.sin(Math.PI * Math.min(1, 0.18f + t * 0.80f)) * (L == 0 ? 0.62f : 0.46f), k = (x - 0.5f) * 2;
                            return v(k * w, 0.1f + L * 0.22f + t * t * (L == 0 ? 0.35f : 0.75f) + k * k * 0.14f, 0.15f + t * (L == 0 ? 1.45f : 0.95f));
                        });
                        s.pop();
                        recolor(s, 4, 4, pc, layer);
                    }
                }
                s.col(0xFFFFC52E).ball(0, 0.42f, 0, 0.36f, 0.28f, 0.36f, 9, 6);
                s.pop();
                float[] l = superPoint(5.3f, 5.3f, 6, a + TAU / 28);
                s.push().move(l[0], 7.7f, l[2]).rot(0, (float) Math.toDegrees(Math.atan2(l[0], l[2])) + (i % 2 == 0 ? 35 : -35), 0).rot(-25, 0, 0);
                s.sheet(4, 5, 0, 0xFF5FA843, 0xFF3C7430, (x, t) -> v((x - 0.5f) * 1.5f * (float) Math.sin(Math.PI * Math.min(1, 0.06f + t * 0.94f)), Math.abs(x - 0.5f) * 0.35f, t * 2.1f));
                s.pop();
            }
        });
        add("halo", "crowns", Slot.HEAD, 0xFFFFE07A, (s, c) -> {
            s.part(Mat.GLOW, Anim.BOB, 0, 0, 0, 1.8f).tile(PLAIN).col(mix(c, WHITE, 0.18f));
            s.push().move(0, 12.1f, 0).rot(-8, 0, 0);
            s.pipe(12, true, 0.52f, 0.52f, loop(56, 0, 4.2f, 4.2f, 2));
            s.col(c).pipe(6, true, 0.13f, 0.13f, loop(56, 0, 5.35f, 5.35f, 2));
            s.pop();
            s.part(Mat.GLOW, Anim.SPIN, 0, 12.1f, 0, 0.9f).col(0xFFFFFBE2);
            for (int i = 0; i < 8; i++) {
                double a = TAU * i / 8;
                float R = 5.35f, k = i % 2 == 0 ? 0.62f : 0.36f;
                s.push().move(R * (float) Math.cos(a), 12.1f + 0.7f * (float) Math.sin(a), R * (float) Math.sin(a)).rot(0, 90 - (float) Math.toDegrees(a), 0);
                s.extrude(star(4, k, k * 0.28f), 0, 0.16f, 0.1f, 0xFFFFFDF0, c);
                s.pop();
            }
        });
        add("horns", "crowns", Slot.HEAD, 0xFFB4122B, (s, c) -> s.both(() -> {
            float[][] k = curve(20, v(2.6f, 7.6f, -2.4f), v(4.4f, 10.6f, -3.6f), v(7.8f, 12.0f, -1.6f), v(5.6f, 15.8f, -2.8f));
            float[] rad = new float[20];
            for (int i = 0; i < 20; i++) {
                float t = i / 19f;
                rad[i] = 1.32f * (float) Math.pow(1 - t, 0.72) * (1 + (i % 2 == 0 ? 0.07f : -0.07f)) + 0.01f;
            }
            s.mat(Mat.SATIN).tile(STONE).paint((u, t) -> mix(sh(c, 0.42f), mix(c, 0xFFFF7A4A, t * 0.8f), Math.min(1, t * 1.5f))).pipe(14, false, rad, k);
            s.mat(Mat.METAL).tile(PLAIN).col(0xFF2B2630).push().move(2.95f, 8.5f, -2.6f).rot(-14, 0, -26).loft(18, 1, r(-0.5f, 1.5f, 2), r(0.05f, 1.52f, 2), r(0.25f, 1.36f, 2)).pop();
            s.mat(Mat.GLOW).col(mix(c, 0xFFFF6A3A, 0.6f)).push().move(3.05f, 8.72f, -2.68f).rot(-14, 0, -26).pipe(6, true, 0.1f, 0.1f, loop(24, 0, 1.34f, 1.34f, 2)).pop();
        }));
        add("catears", "crowns", Slot.HEAD, 0xFF2A2A33, (s, c) -> {
            s.mat(Mat.SATIN).tile(PLAIN).col(sh(c, 0.9f)).pipe(8, false, 0.3f, 0.3f, curveArc(4.95f, 5.0f, 3.9f));
            s.both(() -> {
                s.push().move(3.05f, 8.7f, 0).rot(0, 12, -14);
                s.mat(Mat.CLOTH).tile(FUR);
                Sheet ear = (a, t) -> {
                    float x = (a - 0.5f) * 2, w = 1.85f * (1 - (float) Math.pow(t, 1.35));
                    return v(x * w + t * 0.35f, t * 4.0f, 0.75f - x * x * 1.1f * (1 - t * 0.6f) + 0.1f * t);
                };
                s.sheet(10, 10, 0.4f, c, c, ear);
                s.tile(FELT).sheet(8, 8, 0.12f, 0xFFFFA3C4, 0xFFFFA3C4, (a, t) -> {
                    float[] q = ear.at(0.5f + (a - 0.5f) * 0.66f, 0.06f + t * 0.72f);
                    q[2] -= 0.24f;
                    return q;
                });
                s.pop();
            });
        });
    }

    /** Ostatni płatek (2 strony + krawędź): kolor od środka do brzegu. */
    private static void recolor(Shape3D s, int ns, int nt, int c, int layer) {
        s.gradientLast(sh(c, layer == 0 ? 0.72f : 0.86f), sh(c, layer == 0 ? 1.0f : 1.15f));
    }

    // ── okulary i maski ──

    private static float[][] teardrop(int n, float w, float h) {
        float[][] o = new float[n][];
        for (int i = 0; i < n; i++) {
            double a = TAU * i / n;
            float x = (float) Math.cos(a), y = (float) Math.sin(a), k = y < 0 ? 1 - 0.20f * -y : 1;
            o[i] = new float[]{(float) (Math.signum(x) * Math.pow(Math.abs(x), 0.8)) * w * k - (y < 0 ? -y * 0.18f * w : 0), (float) (Math.signum(y) * Math.pow(Math.abs(y), y > 0 ? 0.65 : 0.95)) * h * (y > 0 ? 0.8f : 1.15f)};
        }
        return o;
    }

    private static void face() {
        float Z = -4.85f;
        add("shades", "face", Slot.FACE, 0xFF15151B, (s, c) -> {
            float[][] o = round(28, 1.72f, 1.22f, 4.5f);
            for (float[] p : o) {
                p[0] *= 1 + 0.10f * p[1];
                if (p[1] > 0.6f) p[1] += Math.max(0, p[0]) * 0.12f;
            }
            s.both(() -> lens(s, o, 2.15f, 3.75f, Z, 0.32f, Mat.SATIN, c, 0xE81A1B26));
            s.mat(Mat.SATIN).col(c).pipe(8, false, 0.28f, 0.28f, v(-0.6f, 4.25f, Z), v(0, 4.45f, Z - 0.1f), v(0.6f, 4.25f, Z));
            temples(s, 4.0f, 4.45f, Z, 0.3f, Mat.SATIN, c);
            s.mat(Mat.METAL).col(SILVER).both(() -> s.ball(3.75f, 4.7f, Z - 0.3f, 0.16f, 0.11f, 0.1f, 8, 5));
        });
        add("aviators", "face", Slot.FACE, 0xFFE8B23C, (s, c) -> {
            float[][] o = teardrop(32, 1.85f, 1.45f);
            s.both(() -> {
                s.mat(Mat.METAL).tile(PLAIN).col(c).pipe(8, true, 0.17f, 0.17f, shift(o, 2.2f, 3.75f, Z));
                s.mat(Mat.GLASS).push().move(2.2f, 3.75f, Z + 0.02f).extrude(o, 0, 0.1f, 0.02f, 0xE6402E1C, 0xE6402E1C).pop();
            });
            s.mat(Mat.METAL).col(c).pipe(6, false, 0.14f, 0.14f, v(-1.2f, 4.95f, Z), v(0, 5.0f, Z - 0.12f), v(1.2f, 4.95f, Z));
            s.pipe(6, false, 0.14f, 0.14f, v(-0.6f, 3.95f, Z), v(0, 4.3f, Z - 0.12f), v(0.6f, 3.95f, Z));
            temples(s, 4.0f, 4.4f, Z, 0.16f, Mat.METAL, c);
        });
        add("hearts", "face", Slot.FACE, 0xFFFF3E86, (s, c) -> {
            float[][] o = heart(36, 1.95f);
            s.both(() -> lens(s, o, 2.2f, 3.75f, Z, 0.32f, Mat.SATIN, c, 0xB0000000 | mix(c, 0xFF7A1040, 0.35f) & 0xFFFFFF));
            s.mat(Mat.SATIN).col(c).pipe(8, false, 0.26f, 0.26f, v(-0.6f, 4.1f, Z), v(0, 4.35f, Z - 0.1f), v(0.6f, 4.1f, Z));
            temples(s, 4.0f, 4.3f, Z, 0.26f, Mat.SATIN, c);
        });
        add("pixel", "face", Slot.FACE, 0xFF0E0E12, (s, c) -> {
            String[] rows = {"XXXXXXXXXXXXXX", ".XWWXXX.XWWXXX", ".XXWXXX.XXWXXX", "..XXXX...XXXX."};
            float u = 0.72f;
            s.mat(Mat.SATIN).tile(PLAIN);
            for (int y = 0; y < 4; y++) {
                for (int x = 0; x < 14; ) {
                    char k = rows[y].charAt(x);
                    int e = x;
                    while (e < 14 && rows[y].charAt(e) == k) e++;
                    if (k != '.') s.col(k == 'W' ? WHITE : c).box(((x + e) / 2f - 7) * u, 5.0f - y * u, Z + 0.05f, (e - x) * u / 2, u / 2, 0.36f, 0.01f);
                    x = e;
                }
            }
            s.col(c).both(() -> s.box(4.78f, 5.0f, -2.2f, 0.24f, u / 2, 2.6f, 0.02f));
        });
        add("glasses3d", "face", Slot.FACE, 0xFFF4F4F6, (s, c) -> {
            s.mat(Mat.CLOTH).tile(COTTON).col(c);
            s.box(0, 5.0f, Z, 4.55f, 0.42f, 0.16f, 0.06f).box(0, 2.45f, Z, 4.55f, 0.36f, 0.16f, 0.06f).box(0, 3.7f, Z, 0.55f, 1.2f, 0.16f, 0.06f);
            s.both(() -> s.box(4.2f, 3.7f, Z, 0.36f, 1.2f, 0.16f, 0.06f).box(4.74f, 4.6f, -2.1f, 0.12f, 0.75f, 2.8f, 0.05f));
            s.mat(Mat.GLASS).tile(PLAIN);
            s.col(0xCCFF1E3A).box(-2.2f, 3.72f, Z, 1.68f, 0.92f, 0.07f, 0.02f).col(0xCC12C8F4).box(2.2f, 3.72f, Z, 1.68f, 0.92f, 0.07f, 0.02f);
        });
        add("ski", "face", Slot.FACE, 0xFFFF7A2B, (s, c) -> {
            s.tile(KNIT).col(0xFF1C1D26);
            s.loft(32, 1, r(3.0f, 4.65f, 12), r(3.0f, 4.86f, 12), r(4.7f, 4.86f, 12), r(4.7f, 4.65f, 12));
            Sheet f = (a, t) -> {
                float x = (a - 0.5f) * 2, y = (t - 0.5f) * 2;
                float sx = x * (float) Math.sqrt(Math.max(0, 1 - Math.pow(Math.abs(y), 4) * 0.32)), dip = Math.max(0, 1 - Math.abs(x) * 3.2f) * (y < 0 ? 0.75f : 0.12f) * -y;
                return v(sx * 4.3f, 3.75f + y * 1.85f * (1 - 0.10f * x * x) + dip, -5.75f + x * x * 0.95f);
            };
            s.mat(Mat.METAL).tile(PLAIN).paint((a, t) -> hsv(0.92f - 0.42f * (a * 0.7f + t * 0.45f), 0.72f, 1)).sheet(20, 10, 0.22f, 0, 0, f);
            s.mat(Mat.SATIN).col(c);
            float[][] rim = new float[56][];
            for (int i = 0; i < 56; i++) {
                float[] q = superPoint(0.5f, 0.5f, 9, TAU * i / 56);
                rim[i] = f.at(0.5f + q[0], 0.5f + q[2]);
                rim[i][2] += 0.12f;
            }
            s.pipe(10, true, 0.46f, 0.46f, rim);
            s.mat(Mat.CLOTH).col(INK);
            float[][] foam = new float[56][];
            for (int i = 0; i < 56; i++) foam[i] = v(rim[i][0] * 0.97f, 3.75f + (rim[i][1] - 3.75f) * 0.95f, rim[i][2] + 0.62f);
            s.pipe(8, true, 0.42f, 0.42f, foam);
        });
        add("monocle", "face", Slot.FACE, 0xFFF0B93A, (s, c) -> {
            float x = -2.05f, y = 3.65f;
            s.mat(Mat.METAL).tile(PLAIN).col(c).pipe(10, true, 0.26f, 0.26f, shift(round(32, 1.6f, 1.6f, 2), x, y, Z));
            s.mat(Mat.GLASS).push().move(x, y, Z).extrude(round(32, 1.5f, 1.5f, 2), 0, 0.12f, 0.02f, 0x55CFE9FF, 0x55CFE9FF).pop();
            s.mat(Mat.METAL).col(c).ball(x - 1.62f, y - 0.4f, Z, 0.26f);
            float[][] k = curve(26, v(x - 1.65f, y - 0.6f, Z), v(x - 2.5f, y - 3.2f, Z - 0.5f), v(x - 2.8f, y - 6.5f, -3.0f), v(x - 2.75f, y - 3.4f, -0.4f));
            for (int i = 0; i < 25; i++) s.ball(k[i][0], k[i][1], k[i][2], 0.17f, 0.17f, 0.17f, 6, 4);
            s.mat(Mat.CLOTH).tile(FUR).col(0xFF3A2719);
            s.both(() -> s.pipe(8, false, new float[]{0.32f, 0.4f, 0.36f, 0.24f, 0.05f}, v(0.05f, 1.75f, -4.75f), v(0.9f, 1.5f, -4.9f), v(1.8f, 1.35f, -4.9f), v(2.6f, 1.75f, -4.85f), v(2.75f, 2.35f, -4.8f)));
        });
        add("cyber", "face", Slot.FACE, 0xFF20E3FF, (s, c) -> {
            s.mat(Mat.METAL).tile(CARBON);
            int d = 0xFF2A2C38;
            Sheet w = (a, t) -> {
                float x = (a - 0.5f) * 2, X = x * 6.6f, ax = Math.abs(X);
                float z = ax < 4.2f ? -5.15f - (1 - ax / 4.2f) * 0.55f : -5.15f + (ax - 4.2f) * 1.9f, xx = Math.signum(X) * Math.min(4.95f, ax);
                return v(xx, 3.75f + (t - 0.5f) * (2.9f - 1.1f * Math.max(0, ax - 4.2f) / 2.4f), z);
            };
            s.sheet(26, 4, 0.5f, d, d, w);
            s.mat(Mat.GLOW).tile(PLAIN);
            s.paint((a, t) -> mix(sh(c, 0.85f), WHITE, 0.3f * (1 - Math.abs(a - 0.5f) * 2)));
            s.sheet(26, 2, 0.16f, c, c, (a, t) -> {
                float[] q = w.at(0.1f + a * 0.8f, 0.34f + t * 0.34f);
                q[2] -= 0.28f;
                if (Math.abs(q[0]) > 4.8f) q[0] += Math.signum(q[0]) * 0.26f;
                return q;
            });
            s.col(c).both(() -> s.pipe(5, false, 0.09f, 0.09f, v(1.2f, 5.0f, -5.72f), v(2.6f, 5.0f, -5.52f), v(3.2f, 4.75f, -5.48f)));
            s.mat(Mat.METAL).tile(BRUSHED).both(() -> {
                s.push().move(4.95f, 3.8f, 0.2f).rot(0, 0, -90).col(0xFF3B3E4D).loft(20, 1, r(-0.3f, 1.5f, 2), r(0.3f, 1.5f, 2), r(0.55f, 1.2f, 2), r(0.55f, 0.8f, 2)).disc(20, r(0.5f, 0.85f, 2), true).pop();
                s.col(d).box(4.95f, 3.75f, -1.6f, 0.2f, 0.7f, 1.6f, 0.08f);
            });
            s.mat(Mat.GLOW).tile(PLAIN).col(c).both(() -> s.push().move(5.52f, 3.8f, 0.2f).rot(0, 0, -90).pipe(6, true, 0.12f, 0.12f, loop(20, 0, 0.95f, 0.95f, 2)).pop());
        });
        add("stars", "face", Slot.FACE, 0xFFFFC928, (s, c) -> {
            float[][] o = star(5, 2.2f, 1.28f);
            s.both(() -> lens(s, o, 2.35f, 3.7f, Z, 0.32f, Mat.METAL, c, 0xD8261A3E));
            s.mat(Mat.METAL).col(c).pipe(8, false, 0.25f, 0.25f, v(-0.75f, 3.9f, Z), v(0, 4.2f, Z - 0.1f), v(0.75f, 3.9f, Z));
            temples(s, 4.4f, 4.35f, Z, 0.25f, Mat.METAL, c);
        });
    }

    // ── szyja ──

    private static void neck() {
        add("chain", "neck", Slot.NECK, 0xFFFFC22E, (s, c) -> {
            float[][] k = new float[34][];
            for (int i = 0; i < 34; i++) {
                double a = TAU * (i + 0.5f) / 34 - Math.PI / 2;
                float x = 3.35f * (float) Math.cos(a), q = (float) Math.sin(a), f = Math.max(0, -q);
                k[i] = v(x * (1 - 0.18f * f * f), 0.32f - 4.6f * (float) Math.pow(f, 1.4), q < 0 ? -2.62f - 0.18f * f : 2.3f * (float) Math.sqrt(q) - 2.3f * (1 - (float) Math.sqrt(q)));
            }
            s.mat(Mat.METAL).tile(PLAIN);
            for (int i = 0; i < 34; i++) {
                float[] a = k[i], b = k[(i + 1) % 34];
                float dx = b[0] - a[0], dy = b[1] - a[1], dz = b[2] - a[2], l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                s.push().move((a[0] + b[0]) / 2, (a[1] + b[1]) / 2, (a[2] + b[2]) / 2).rot(-(float) Math.toDegrees(Math.asin(dy / l)), (float) Math.toDegrees(Math.atan2(dx, dz)), i % 2 == 0 ? 38 : -38);
                s.col(i % 2 == 0 ? c : sh(c, 0.9f)).pipe(6, true, 0.17f, 0.17f, loop(12, 0, 0.42f, l * 0.72f, 2.4f));
                s.pop();
            }
            s.push().move(0, -5.7f, -3.0f);
            s.col(c).extrude(round(36, 1.75f, 1.75f, 2), 0, 0.5f, 0.12f, sh(c, 0.62f), c);
            s.pipe(8, true, 0.22f, 0.22f, shift(round(36, 1.7f, 1.7f, 2), 0, 0, -0.2f));
            s.pipe(6, true, 0.17f, 0.17f, shift(round(12, 0.4f, 0.4f, 2), 0, 1.95f, 0));
            star5(s, 0, 0, -0.3f, 1.25f, 0.34f, sh(c, 1.1f), c);
            s.mat(Mat.GEM).col(0xFFE9F6FF).push().move(0, 0, -0.5f).rot(-90, 0, 0).gem(0, 0, 0, 0.42f, 0.35f).pop();
            s.pop();
        });
        add("scarf", "neck", Slot.NECK, 0xFFC4303F, (s, c) -> {
            int w = 0xFFF4EFE4;
            s.tile(KNIT).paint((u, t) -> frac(u * 9) < 0.28f ? w : c);
            s.mod((p, a) -> p[1] += 0.18f * (float) Math.sin(a * 5));
            s.loft(40, r(-1.9f, 4.2f, 2.35f, 6), r(-1.8f, 4.75f, 3.1f, 5), r(-0.7f, 5.05f, 3.9f, 4.5f), r(0.5f, 5.05f, 4.7f, 5), r(1.0f, 4.75f, 4.75f, 7), r(0.7f, 4.2f, 4.2f, 9));
            s.tile(KNIT).col(c).ball(1.9f, -1.4f, -3.7f, 1.35f, 1.15f, 0.85f, 16, 10);
            float[][] tails = {{1.3f, 6.6f, 0.30f, -3.2f}, {2.7f, 5.1f, 0.85f, -3.05f}};
            for (float[] q : tails) {
                Sheet f = (a, t) -> v(q[0] + (a - 0.5f) * (1.7f + 0.7f * t) + q[2] * t * 0.9f, -1.8f - t * q[1], q[3] - 0.45f + 0.5f * t + 0.16f * (float) Math.sin(t * 6 + a * 2));
                s.paint((a, t) -> t > 0.62f && t < 0.72f || t > 0.80f && t < 0.90f ? w : c).sheet(6, 20, 0.42f, c, c, f);
                for (int i = 0; i < 7; i++) {
                    float[] b = f.at((i + 0.5f) / 7, 1);
                    s.tile(PLAIN).col(i % 2 == 0 ? c : w).pipe(4, false, 0.15f, 0.1f, b, v(b[0] + 0.05f, b[1] - 0.95f, b[2]));
                }
                s.tile(KNIT);
            }
        });
        add("bowtie", "neck", Slot.NECK, 0xFFD01F3C, (s, c) -> {
            s.push().move(0, -1.35f, -2.95f);
            s.both(() -> s.mat(Mat.SATIN).tile(COTTON).col(c).push().rot(0, 0, -90).mod((p, a) -> p[2] += 0.12f * (float) Math.sin(p[0] * 4) * Math.min(1, p[1]))
                    .loft(28, r(0.2f, 0.5f, 0.38f, 2.4f), r(1.3f, 1.05f, 0.62f, 3), r(2.6f, 1.55f, 0.55f, 3.6f), r(3.3f, 1.62f, 0.34f, 4), r(3.45f, 1.45f, 0.12f, 4), r(3.3f, 0, 0, 3)).pop());
            s.col(sh(c, 0.82f)).box(0, 0, -0.12f, 0.62f, 0.72f, 0.58f, 0.3f);
            s.tile(PLAIN).col(WHITE);
            s.both(() -> {
                for (float[] q : new float[][]{{1.2f, 0.35f, 0.62f}, {1.9f, -0.45f, 0.62f}, {2.5f, 0.6f, 0.58f}, {2.95f, -0.5f, 0.5f}, {2.75f, 1.15f, 0.42f}, {2.35f, -1.1f, 0.4f}}) s.ball(q[0], q[1], -q[2] + 0.06f, 0.2f, 0.2f, 0.12f, 9, 5);
            });
            s.pop();
        });
    }

    // ── ręce ──

    private static void hands() {
        add("watch", "hands", Slot.HANDS, 0xFFFFC531, (s, c) -> {
            s.mat(Mat.METAL).tile(PLAIN);
            for (int i = 0; i < 22; i++) {
                float[] q = superPoint(2.42f, 2.42f, 6, TAU * (i + 0.5f) / 22);
                float yaw = (float) Math.toDegrees(Math.atan2(q[0], q[2]));
                s.push().move(q[0], 3.4f, q[2]).rot(0, yaw, 0);
                s.col(sh(c, 0.88f)).box(0, 0, 0, 0.36f, 0.85f, 0.18f, 0.08f).col(sh(c, 1.12f)).box(0, 0, 0.1f, 0.34f, 0.3f, 0.18f, 0.08f);
                s.pop();
            }
            s.push().move(2.5f, 3.4f, 0).rot(0, 0, -90);
            s.col(c).loft(32, 1, r(-0.1f, 1.7f, 2), r(0.5f, 1.85f, 2), r(0.75f, 1.75f, 2), r(0.75f, 1.45f, 2), r(0.6f, 1.42f, 2));
            s.mat(Mat.SATIN).disc(32, r(0.62f, 1.46f, 2).c(0xFF10203E), true);
            s.mat(Mat.METAL).col(WHITE);
            for (int i = 0; i < 12; i++) {
                s.push().rot(0, i * 30, 0).box(1.18f, 0.66f, 0, i % 3 == 0 ? 0.2f : 0.11f, 0.05f, i % 3 == 0 ? 0.08f : 0.05f, 0.01f).pop();
            }
            s.push().rot(0, 35, 0).box(0.4f, 0.70f, 0, 0.45f, 0.04f, 0.08f, 0.01f).pop();
            s.push().rot(0, 155, 0).box(0.5f, 0.74f, 0, 0.6f, 0.04f, 0.055f, 0.01f).pop();
            s.col(0xFFFF3B4A);
            s.part(Mat.SATIN, Anim.NONE, 0, 0, 0, 0).push().rot(0, 265, 0).box(0.45f, 0.78f, 0, 0.75f, 0.03f, 0.03f, 0.01f).pop();
            s.ball(0, 0.76f, 0, 0.13f);
            s.mat(Mat.METAL).col(c).push().move(0, 0.35f, -1.95f).rot(90, 0, 0).loft(12, 1, r(-0.25f, 0.28f, 2), r(0.25f, 0.28f, 2)).disc(12, r(0.25f, 0.28f, 2), true).disc(12, r(-0.25f, 0.28f, 2), false).pop();
            s.mat(Mat.GEM).tile(PLAIN).col(0xFFEFF8FF);
            for (int i = 0; i < 24; i++) {
                double a = TAU * i / 24;
                s.gem(1.62f * (float) Math.cos(a), 0.78f, 1.62f * (float) Math.sin(a), 0.17f, 0.2f);
            }
            s.pop();
        });
        add("beads", "hands", Slot.HANDS, 0xFF1FC7B6, (s, c) -> {
            int[][] rows = {{c, WHITE, c, 0xFFFFC52E}, {0xFF2B2B34, 0xFF2B2B34, 0xFF2B2B34, 0xFFE0384A}, {0xFFC98B4E, 0xFF8E5A2C, 0xFFC98B4E, 0xFF8E5A2C}};
            for (int k = 0; k < 3; k++) {
                s.mat(k == 2 ? Mat.CLOTH : Mat.SATIN).tile(k == 2 ? WOOD : PLAIN);
                for (int i = 0; i < 20; i++) {
                    float[] q = superPoint(2.55f, 2.55f, 5, TAU * (i + (k % 2) * 0.5f) / 20);
                    s.col(rows[k][i % 4]).ball(q[0], 2.5f + k * 0.98f + 0.10f * (float) Math.sin(TAU * i / 20 + k), q[2], 0.49f, 0.49f, 0.49f, 10, 7);
                }
            }
            s.mat(Mat.METAL).tile(PLAIN).col(GOLD).pipe(6, false, 0.09f, 0.09f, v(2.95f, 2.3f, 0.3f), v(3.05f, 1.6f, 0.3f));
            s.push().move(3.08f, 0.95f, 0.3f).rot(0, 90, 0);
            star5(s, 0, 0, 0, 0.75f, 0.24f, GOLD, 0xFFB87A14);
            s.pop();
        });
        add("spikes", "hands", Slot.HANDS, 0xFF1E1D24, (s, c) -> {
            s.tile(LEATHER).col(c);
            s.loft(24, 1, r(2.1f, 2.2f, 11), r(2.1f, 2.5f, 10), r(2.3f, 2.62f, 9), r(5.1f, 2.62f, 9), r(5.3f, 2.5f, 10), r(5.3f, 2.2f, 11));
            s.mat(Mat.METAL).tile(PLAIN);
            for (int k = 0; k < 2; k++) {
                for (int i = 0; i < 12; i++) {
                    float[] q = superPoint(2.6f, 2.6f, 9, TAU * (i + 0.5f) / 12);
                    s.push().move(q[0], 3.0f + k * 1.4f, q[2]).rot(0, (float) Math.toDegrees(Math.atan2(q[0], q[2])), 0).rot(90, 0, 0);
                    s.col(SILVER).loft(12, 1, r(-0.05f, 0.52f, 2), r(0.14f, 0.5f, 2), r(0.14f, 0.42f, 2), r(1.45f, 0.02f, 2)).pop();
                }
            }
            s.col(0xFFB9BECB).pipe(6, true, 0.1f, 0.1f, loop(32, 2.2f, 2.58f, 2.58f, 9)).pipe(6, true, 0.1f, 0.1f, loop(32, 5.2f, 2.58f, 2.58f, 9));
        });
        add("boxing", "hands", Slot.HANDS, 0xFFD81F33, (s, c) -> {
            s.mat(Mat.SATIN).tile(LEATHER).col(c);
            s.loft(32, r(-1.9f, 0, 2.2f), r(-1.75f, 1.7f, 1.9f, 2.4f).at(0, -0.3f), r(-0.6f, 3.1f, 3.4f, 2.7f).at(0, -0.4f), r(1.2f, 3.35f, 3.6f, 2.9f).at(0, -0.35f), r(2.9f, 2.95f, 3.0f, 3.4f).at(0, -0.1f),
                    r(3.9f, 2.62f, 2.62f, 6), r(4.3f, 2.6f, 2.6f, 8));
            s.pipe(14, false, new float[]{0.6f, 1.02f, 1.18f, 1.12f, 0.75f, 0.05f}, v(-1.4f, 3.3f, -2.3f), v(-1.9f, 2.4f, -3.1f), v(-2.0f, 1.2f, -3.6f), v(-1.7f, 0.1f, -3.8f), v(-1.3f, -0.8f, -3.7f), v(-1.1f, -1.3f, -3.6f));
            s.col(WHITE).loft(32, r(3.9f, 2.4f, 10), r(3.95f, 2.85f, 7), r(4.6f, 2.98f, 7), r(6.3f, 2.98f, 8), r(6.7f, 2.8f, 9), r(6.6f, 2.3f, 11));
            s.tile(PLAIN).col(c).pipe(6, true, 0.16f, 0.16f, loop(32, 5.35f, 3.0f, 3.0f, 8));
            s.mat(Mat.CLOTH).col(WHITE);
            for (int i = 0; i < 4; i++) {
                float y = 4.1f - i * 0.75f, z = 2.95f + i * 0.10f;
                s.pipe(5, false, 0.13f, 0.13f, v(-0.7f, y, z - 0.05f), v(0.7f, y - 0.6f, z + 0.12f)).pipe(5, false, 0.13f, 0.13f, v(0.7f, y, z - 0.05f), v(-0.7f, y - 0.6f, z + 0.12f));
            }
            s.push().move(3.3f, 1.2f, -0.35f).rot(0, -90, 0).mat(Mat.METAL);
            star5(s, 0, 0, 0, 1.1f, 0.3f, GOLD, 0xFFB87A14);
            s.pop();
        });
        add("runes", "hands", Slot.HANDS, 0xFF9B6BFF, (s, c) -> {
            int hi = mix(c, WHITE, 0.45f);
            s.part(Mat.GLOW, Anim.SPIN, 0, 3, 0, 1.3f).tile(PLAIN);
            s.col(c).pipe(6, true, 0.10f, 0.10f, loop(48, 3.75f, 3.85f, 3.85f, 2)).pipe(6, true, 0.10f, 0.10f, loop(48, 2.25f, 3.85f, 3.85f, 2));
            float[][][] glyph = {{{-0.3f, -0.5f, 0.3f, 0.5f}, {-0.3f, 0.5f, 0.3f, 0}, {-0.3f, -0.5f, -0.3f, 0.5f}}, {{0, -0.5f, 0, 0.5f}, {0, 0.5f, 0.38f, 0.15f}, {0, 0.5f, -0.38f, 0.15f}}, {{-0.3f, -0.5f, -0.3f, 0.5f}, {0.3f, -0.5f, 0.3f, 0.5f}, {-0.3f, 0.2f, 0.3f, -0.2f}},
                    {{-0.35f, 0, 0, 0.5f}, {0, 0.5f, 0.35f, 0}, {0.35f, 0, 0, -0.5f}, {0, -0.5f, -0.35f, 0}}};
            for (int i = 0; i < 12; i++) {
                double a = TAU * i / 12;
                s.push().move(3.85f * (float) Math.cos(a), 3, 3.85f * (float) Math.sin(a)).rot(0, 90 - (float) Math.toDegrees(a), 0);
                for (float[] l : glyph[i % 4]) s.col(hi).pipe(4, false, 0.10f, 0.10f, v(l[0], l[1], 0), v(l[2], l[3], 0));
                s.pop();
            }
            s.part(Mat.GLOW, Anim.SPIN, 0, 3, 0, -2.1f).col(hi);
            s.push().move(0, 3, 0).rot(28, 0, 14).pipe(6, true, 0.09f, 0.09f, loop(48, 0, 3.2f, 3.2f, 2));
            for (int i = 0; i < 3; i++) {
                double a = TAU * i / 3;
                s.ball(3.2f * (float) Math.cos(a), 0, 3.2f * (float) Math.sin(a), 0.36f, 0.36f, 0.36f, 10, 7);
            }
            s.pop();
            s.part(Mat.GEM, Anim.BOB, 0, 0, 0, 2.2f).col(c).push().move(3.55f, 5.9f, 0);
            s.flat().loft(6, 1, r(-0.9f, 0, 2).c(sh(c, 0.7f)), r(0, 0.5f, 2).c(c), r(1.1f, 0, 2).c(hi)).pop();
        });
        add("gauntlet", "hands", Slot.HANDS, 0xFFA9B1C2, (s, c) -> {
            int d = sh(c, 0.55f);
            s.mat(Mat.METAL).tile(HAMMER).col(c);
            s.loft(24, 2, r(3.2f, 2.4f, 10), r(3.4f, 2.65f, 8), r(5.4f, 2.85f, 7), r(7.4f, 3.35f, 6), r(7.8f, 3.4f, 6), r(7.75f, 3.1f, 6).c(d), r(6.6f, 2.5f, 8).c(d));
            s.tile(PLAIN).col(GOLD).pipe(8, true, 0.2f, 0.2f, loop(32, 7.75f, 3.4f, 3.4f, 6)).pipe(6, true, 0.16f, 0.16f, loop(32, 3.45f, 2.68f, 2.68f, 8));
            s.tile(BRUSHED);
            for (int k = 0; k < 3; k++) {
                float y = 2.9f - k * 1.0f;
                s.col(k % 2 == 0 ? c : sh(c, 0.86f)).loft(24, 1, r(y - 0.9f, 2.42f - k * 0.02f, 9), r(y - 0.75f, 2.62f, 8), r(y + 0.1f, 2.56f, 8), r(y + 0.3f, 2.36f, 10));
            }
            s.col(sh(c, 0.9f)).loft(24, 1, r(-0.18f, 2.0f, 6), r(-0.1f, 2.4f, 7), r(0.5f, 2.55f, 8)).disc(24, r(-0.18f, 2.02f, 6), false);
            for (int i = 0; i < 4; i++) s.tile(PLAIN).col(SILVER).push().move(2.55f, 0.55f, -1.5f + i).rot(0, 0, -90).loft(8, 1, r(-0.1f, 0.42f, 2), r(1.05f, 0, 2)).pop();
            s.push().move(3.0f, 5.7f, 0).rot(0, 0, -84);
            s.col(GOLD).pipe(8, true, 0.2f, 0.2f, loop(24, 0.05f, 1.0f, 1.0f, 2));
            s.mat(Mat.GEM).col(0xFFFF2A4D).gem(0, 0.05f, 0, 0.92f, 0.8f).pop();
        });
        add("flamehands", "hands", Slot.HANDS, 0xFF2F8BFF, (s, c) -> {
            int hi = mix(c, WHITE, 0.62f), mid = mix(c, 0xFF5FD9FF, 0.4f);
            s.mat(Mat.GLASS).tile(PLAIN).loft(20, 2, r(-0.6f, 0, 3).c(c & 0x90FFFFFF), r(-0.5f, 2.3f, 5).c(c & 0x90FFFFFF), r(1.2f, 2.65f, 6).c(c & 0x80FFFFFF), r(3.2f, 2.55f, 7).c(c & 0x40FFFFFF), r(4.6f, 2.45f, 8).c(c & 0x05FFFFFF));
            for (int k = 0; k < 2; k++) {
                for (int i = 0; i < 9; i++) {
                    double a = TAU * (i + k * 0.5f) / 9;
                    float[] q = superPoint(2.45f, 2.45f, 5, a);
                    float h = (k == 0 ? 3.6f : 2.6f) + 1.7f * hash(i, 11 + k);
                    flame(s, q[0], -0.6f + k * 1.9f, q[2], k == 0 ? 0.92f : 0.68f, h, q[0] * 0.22f, q[2] * 0.22f, sh(c, 0.8f), mid, hi);
                }
            }
            for (int i = 0; i < 6; i++) s.part(Mat.GLOW, Anim.FLICKER, 0, 4, 0, 5).col(mid).ball((hash(i, 1) - 0.5f) * 6, 5.4f + hash(i, 2) * 3, (hash(i, 3) - 0.5f) * 6, 0.2f, 0.26f, 0.2f, 7, 5);
        });
    }

    // ── buty ──

    private static void feet() {
        add("sneakers", "feet", Slot.FEET, 0xFF2F6BFF, (s, c) -> {
            s.mat(Mat.CLOTH).tile(COTTON);
            upper(s, 3.5f, 2.0f, WHITE, sh(c, 0.7f));
            s.mat(Mat.SATIN).tile(PLAIN);
            sole(s, 1.05f, 0.08f, 2.0f, WHITE, c);
            // nakładki: nos, zapiętek i pas z boku
            s.col(c).loft(24, 2, r(0.95f, 2.2f, 1.6f, 3).at(0, -3.25f), r(1.35f, 2.3f, 1.5f, 3).at(0, -3.2f), r(1.95f, 1.75f, 1.1f, 2.6f).at(0, -3.0f), r(2.12f, 0, 0, 2.4f).at(0, -2.9f));
            s.box(0, 2.35f, 2.4f, 1.6f, 1.3f, 0.32f, 0.2f);
            s.both(() -> {
                for (int i = 0; i < 3; i++) s.pipe(6, false, 0.2f, 0.2f, v(2.56f, 1.15f, -1.7f + i * 0.95f), v(2.62f, 1.9f, -1.25f + i * 0.95f), v(2.5f, 2.9f, -0.75f + i * 0.95f));
            });
            s.mat(Mat.CLOTH).tile(COTTON).col(sh(c, 1.1f)).sheet(4, 6, 0.32f, WHITE, WHITE, (a, t) -> v((a - 0.5f) * 1.9f, 2.55f + t * 1.9f, -3.05f + t * 0.55f - t * t * 0.2f));
            laces(s, 4, 2.35f, -3.35f, 3.4f, -2.85f, c);
        });
        add("hightops", "feet", Slot.FEET, 0xFFD42A36, (s, c) -> {
            s.mat(Mat.CLOTH).tile(TWILL);
            upper(s, 5.6f, 2.0f, c, sh(c, 0.6f));
            s.mat(Mat.SATIN).tile(PLAIN);
            sole(s, 1.1f, 0.06f, 2.0f, WHITE, WHITE);
            s.col(sh(c, 0.8f)).pipe(5, true, 0.09f, 0.09f, shiftLoop(loop(40, 0.72f, 2.72f, 3.72f, 3.4f), -1));
            s.col(WHITE).loft(24, 2, r(0.95f, 2.25f, 1.65f, 3).at(0, -3.2f), r(1.4f, 2.32f, 1.5f, 3).at(0, -3.15f), r(1.95f, 1.8f, 1.1f, 2.6f).at(0, -2.95f), r(2.12f, 0, 0, 2.4f).at(0, -2.85f));
            s.push().move(2.68f, 4.35f, 0.1f).rot(0, 90, 0);
            s.extrude(round(28, 1.05f, 1.05f, 2), 0, 0.2f, 0.06f, WHITE, WHITE);
            s.extrude(star(5, 0.82f, 0.36f), 0.12f, 0.16f, 0.05f, 0xFF2742A8, 0xFF2742A8);
            s.pop();
            s.mat(Mat.CLOTH).tile(COTTON).sheet(4, 6, 0.3f, sh(c, 0.85f), sh(c, 0.85f), (a, t) -> v((a - 0.5f) * 1.8f, 2.4f + t * 4.0f, -3.15f + Math.min(1, t * 3) * 0.45f));
            laces(s, 6, 2.35f, -3.4f, 5.4f, -2.88f, WHITE);
        });
        add("cowboyboots", "feet", Slot.FEET, 0xFF8A4F28, (s, c) -> {
            int d = sh(c, 0.6f), l = sh(c, 1.35f);
            s.mat(Mat.SATIN).tile(LEATHER).col(c);
            s.mod((p, a) -> {
                // wcięcie V z przodu i z tyłu cholewy
                if (p[1] > 6.9f) p[1] += 0.75f * Math.abs((float) Math.cos(a)) - 0.45f;
            });
            s.loft(32, r(0.8f, 2.4f, 3.75f, 2.7f).at(0, -1.25f), r(1.5f, 2.5f, 3.65f, 2.7f).at(0, -1.15f), r(2.3f, 2.5f, 3.0f, 3.6f).at(0, -0.5f), r(3.2f, 2.45f, 2.5f, 8), r(5.2f, 2.55f, 2.6f, 9), r(7.6f, 2.8f, 2.85f, 7), r(7.75f, 2.6f, 2.65f, 7).c(d),
                    r(6.6f, 2.35f, 2.4f, 9).c(d));
            s.mat(Mat.CLOTH).tile(WOOD).col(0xFF3A2416);
            s.loft(24, 1, r(0.45f, 2.45f, 3.8f, 2.7f).at(0, -1.3f), r(0.5f, 2.62f, 3.95f, 2.7f).at(0, -1.3f), r(0.85f, 2.62f, 3.95f, 2.7f).at(0, -1.3f), r(0.95f, 2.4f, 3.7f, 2.7f).at(0, -1.25f)).disc(24, r(0.45f, 2.45f, 3.8f, 2.7f).at(0, -1.3f), false);
            s.box(0, 0.35f, 1.5f, 2.2f, 0.36f, 1.1f, 0.08f);
            s.mat(Mat.SATIN).tile(PLAIN).col(l);
            s.both(() -> {
                for (int i = 0; i < 2; i++) {
                    float k = i * 0.55f;
                    s.pipe(5, false, 0.09f, 0.09f, curve(16, v(2.52f, 3.6f + k, -1.4f), v(2.6f, 5.0f + k, 1.8f), v(2.75f, 6.2f + k, -2.6f), v(2.78f, 6.6f + k * 0.6f, 1.5f)));
                }
            });
            s.pipe(5, false, 0.1f, 0.1f, curve(16, v(-2.3f, 1.7f, -2.4f), v(-1.0f, 2.8f, -4.5f), v(1.0f, 2.8f, -4.5f), v(2.3f, 1.7f, -2.4f)));
            s.mat(Mat.METAL).col(SILVER);
            s.pipe(6, false, 0.17f, 0.17f, curve(18, v(2.6f, 1.9f, -1.2f), v(3.0f, 1.8f, 3.6f), v(-3.0f, 1.8f, 3.6f), v(-2.6f, 1.9f, -1.2f)));
            s.pipe(6, false, 0.15f, 0.13f, v(0, 1.85f, 2.4f), v(0, 1.75f, 3.7f));
            s.part(Mat.METAL, Anim.NONE, 0, 0, 0, 0).push().move(0, 1.75f, 4.1f).rot(0, 90, 0).extrude(star(8, 1.0f, 0.5f), 0, 0.16f, 0.1f, GOLD, 0xFFB87A14).pop();
        });
        add("hermes", "feet", Slot.FEET, 0xFFFFC43A, (s, c) -> {
            s.mat(Mat.METAL).tile(BRUSHED).col(c);
            s.loft(24, 1, r(0.02f, 2.5f, 3.4f, 3.2f).at(0, -0.9f), r(0.15f, 2.65f, 3.55f, 3.2f).at(0, -0.9f), r(0.6f, 2.65f, 3.55f, 3.2f).at(0, -0.9f), r(0.7f, 2.4f, 3.3f, 3.2f).at(0, -0.9f)).disc(24, r(0.7f, 2.45f, 3.35f, 3.2f).at(0, -0.9f), true);
            s.tile(PLAIN);
            for (int k = 0; k < 3; k++) {
                float z = -3.4f + k * 1.35f, h = 1.35f + k * 0.55f;
                s.pipe(6, false, 0.27f, 0.27f, curve(12, v(-2.5f, 0.6f, z + 0.3f), v(-2.6f, h + 1.1f, z), v(2.6f, h + 1.1f, z), v(2.5f, 0.6f, z + 0.3f)));
            }
            for (int k = 0; k < 3; k++) s.pipe(6, true, 0.23f, 0.23f, loop(32, 2.7f + k * 1.15f, 2.48f + k * 0.03f, 2.48f + k * 0.03f, 9));
            s.mat(Mat.GEM).col(0xFF26C6FF).push().move(0, 2.7f, -2.6f).rot(-90, 0, 0).gem(0, 0.1f, 0, 0.55f, 0.5f).pop();
            s.part(Mat.SATIN, Anim.FLAP, 2.6f, 3.4f, 0.8f, 5).tile(FUR);
            for (int row = 0; row < 2; row++) {
                int n = row == 0 ? 6 : 4;
                for (int i = 0; i < n; i++) {
                    float t = i / (n - 1f), len = (row == 0 ? 5.6f : 3.2f) - t * (row == 0 ? 2.6f : 1.2f), ang = 58 - t * 68, x = 2.7f + row * 0.16f;
                    s.push().move(x, 3.5f - t * 0.9f, 0.7f + t * 0.1f).rot(-ang, 0, 0);
                    int w = row == 0 ? 0xFFF7F5EE : 0xFFFFFFFF;
                    s.paint((a, k) -> mix(row(w), 0xFFFFE3A0, Math.max(0, k * 1.6f - 0.9f))).sheet(3, 8, 0.12f, w, w, (a, k) -> {
                        float wd = 0.62f * (float) Math.pow(Math.sin(Math.PI * Math.min(1, 0.14f + k * 0.86f)), 0.55);
                        return v(0.25f + k * k * 1.1f + Math.abs(a - 0.5f) * 0.12f, (a - 0.5f) * 2 * wd - k * k * 0.7f, k * len);
                    });
                    s.pop();
                }
            }
            s.mat(Mat.METAL).tile(PLAIN).col(c).ball(2.75f, 3.3f, 0.7f, 0.55f, 0.75f, 0.6f, 12, 8);
        });
        add("rockets", "feet", Slot.FEET, 0xFFE4E7EE, (s, c) -> {
            int red = 0xFFE2303C, dark = 0xFF2B2E3A;
            s.mat(Mat.METAL).tile(BRUSHED);
            upper(s, 5.4f, 1.9f, c, dark);
            s.mat(Mat.SATIN).tile(PLAIN);
            sole(s, 0.95f, 0.1f, 1.9f, dark, red);
            s.mat(Mat.METAL).col(red).pipe(8, true, 0.26f, 0.26f, loop(32, 5.5f, 2.66f, 2.7f, 9)).pipe(8, true, 0.2f, 0.2f, loop(32, 3.3f, 2.62f, 2.64f, 9));
            s.col(red).loft(24, 2, r(0.95f, 2.25f, 1.6f, 3).at(0, -3.1f), r(1.4f, 2.32f, 1.45f, 3).at(0, -3.05f), r(1.95f, 1.8f, 1.05f, 2.6f).at(0, -2.85f), r(2.12f, 0, 0, 2.4f).at(0, -2.75f));
            // dysza na zewnątrz i druga z tyłu
            float[][] at = {{3.75f, 0.2f}, {0, 3.75f}};
            for (int i = 0; i < 2; i++) {
                float x = at[i][0], z = at[i][1];
                s.push().move(x, 0, z);
                s.mat(Mat.METAL).tile(BRUSHED).col(c).loft(20, r(1.7f, 0.95f, 2), r(2.4f, 1.12f, 2), r(4.4f, 1.12f, 2), r(5.4f, 0.75f, 2).c(red), r(6.1f, 0, 2).c(red));
                s.tile(PLAIN).col(dark).loft(20, 1, r(0.9f, 1.05f, 2), r(1.75f, 0.7f, 2), r(1.75f, 0.55f, 2), r(1.0f, 0.88f, 2));
                s.col(red).pipe(6, true, 0.14f, 0.14f, loop(20, 2.9f, 1.13f, 1.13f, 2));
                s.pop();
                s.col(dark).box(i == 0 ? 2.75f : 0, 3.2f, i == 0 ? 0.2f : 2.75f, i == 0 ? 0.5f : 0.4f, 0.5f, i == 0 ? 0.4f : 0.5f, 0.1f);
                s.part(Mat.GLOW, Anim.FLICKER, x, 1.3f, z, 18).push().move(x, 1.3f, z).rot(180, 0, 0);
                s.loft(12, 2, r(0, 0.62f, 2).c(0xFFFFFBE0), r(0.7f, 0.7f, 2).c(0xFFFFD75A), r(1.7f, 0.42f, 2).c(0xFFFF7A1F), r(2.7f, 0, 2).c(0xFFFF3A1A)).pop();
            }
        });
        add("bunny", "feet", Slot.FEET, 0xFFF9C4D6, (s, c) -> {
            s.tile(FUR).col(c);
            s.mod(shaggy(0.03f, 8));
            s.loft(32, r(0.05f, 2.3f, 3.6f, 2.6f).at(0, -1.2f), r(0.3f, 2.8f, 4.1f, 2.5f).at(0, -1.25f), r(1.4f, 3.0f, 4.2f, 2.4f).at(0, -1.2f), r(2.5f, 2.75f, 3.5f, 2.8f).at(0, -0.75f), r(3.3f, 2.65f, 2.75f, 6).at(0, -0.1f), r(3.9f, 2.85f, 2.85f, 7),
                    r(4.4f, 2.7f, 2.7f, 8), r(4.2f, 2.25f, 2.25f, 10));
            s.both(() -> {
                s.tile(FUR);
                s.push().move(1.05f, 2.7f, -2.7f).rot(-22, 0, -14);
                s.sheet(6, 10, 0.55f, c, c, (a, t) -> {
                    float w = 0.85f * (float) Math.pow(Math.sin(Math.PI * Math.min(1, 0.13f + t * 0.87f)), 0.6);
                    return v((a - 0.5f) * 2 * w, t * 4.4f, t * t * 1.2f - (a - 0.5f) * (a - 0.5f) * -0.8f);
                });
                s.tile(FELT).sheet(4, 8, 0.12f, 0xFFFF86AE, 0xFFFF86AE, (a, t) -> {
                    float w = 0.48f * (float) Math.pow(Math.sin(Math.PI * Math.min(1, 0.13f + t * 0.87f)), 0.6), k = 0.1f + t * 0.76f;
                    return v((a - 0.5f) * 2 * w, k * 4.4f, k * k * 1.2f - 0.33f);
                });
                s.pop();
                s.mat(Mat.SATIN).tile(PLAIN).col(INK).ball(1.15f, 1.95f, -4.75f, 0.36f, 0.42f, 0.28f, 12, 8).col(WHITE).ball(1.05f, 2.1f, -4.98f, 0.12f, 0.12f, 0.08f, 7, 5);
                s.mat(Mat.CLOTH).col(0xFFFF9FBE).ball(1.75f, 1.2f, -4.75f, 0.4f, 0.25f, 0.2f, 10, 6);
            });
            s.mat(Mat.SATIN).col(0xFFFF5C93).ball(0, 1.5f, -5.4f, 0.36f, 0.27f, 0.25f, 12, 8);
            s.mat(Mat.CLOTH).tile(PLAIN).col(WHITE).box(0, 0.75f, -5.3f, 0.3f, 0.3f, 0.12f, 0.04f);
            pompom(s, 0, 1.9f, 3.3f, 0.95f, WHITE);
        });
        add("neonshoes", "feet", Slot.FEET, 0xFF19F0C8, (s, c) -> {
            int d = 0xFF17181F;
            s.mat(Mat.SATIN).tile(CARBON);
            upper(s, 4.6f, 2.1f, 0xFF30323F, d);
            s.mat(Mat.SATIN).tile(PLAIN).col(d);
            s.loft(24, 1, r(0.02f, 2.55f, 3.6f, 3.2f).at(0, -1.05f), r(0.12f, 2.7f, 3.78f, 3.2f).at(0, -1.05f), r(0.5f, 2.7f, 3.78f, 3.2f).at(0, -1.05f)).disc(24, r(0.02f, 2.55f, 3.6f, 3.2f).at(0, -1.05f), false);
            s.loft(24, 1, r(0.9f, 2.7f, 3.78f, 3.2f).at(0, -1.05f), r(1.25f, 2.68f, 3.72f, 3.2f).at(0, -1.05f), r(1.4f, 2.45f, 3.45f, 3.2f).at(0, -1.0f));
            s.mat(Mat.GLOW).col(c).loft(24, 1, r(0.48f, 2.62f, 3.7f, 3.2f).at(0, -1.05f), r(0.92f, 2.62f, 3.7f, 3.2f).at(0, -1.05f));
            s.both(() -> {
                s.pipe(6, false, 0.13f, 0.13f, v(2.6f, 1.5f, -2.6f), v(2.62f, 2.3f, -0.6f), v(2.68f, 1.8f, 0.4f), v(2.72f, 3.4f, 1.9f));
                s.pipe(6, false, 0.1f, 0.1f, v(2.68f, 2.6f, -1.2f), v(2.7f, 3.2f, 0.2f), v(2.74f, 2.8f, 0.9f), v(2.74f, 4.2f, 1.9f));
            });
            s.col(c).pipe(6, true, 0.11f, 0.11f, loop(32, 4.55f, 2.68f, 2.72f, 10));
            s.mat(Mat.SATIN).tile(PLAIN).col(0xFF3B3D4C);
            for (int i = 0; i < 3; i++) s.box(0, 2.6f + i * 0.75f, -3.15f + i * 0.28f, 1.35f, 0.24f, 0.3f, 0.12f);
            s.mat(Mat.GLOW).col(mix(c, WHITE, 0.5f));
            for (int i = 0; i < 3; i++) s.box(0.75f, 2.6f + i * 0.75f, -3.44f + i * 0.28f, 0.22f, 0.12f, 0.05f, 0.02f);
        });
    }

    private static int row(int c) {
        return c;
    }

    private static float[][] shiftLoop(float[][] o, float z) {
        for (float[] p : o) p[2] += z;
        return o;
    }
}
