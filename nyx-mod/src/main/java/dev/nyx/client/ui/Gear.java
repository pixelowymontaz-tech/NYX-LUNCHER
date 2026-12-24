package dev.nyx.client.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static dev.nyx.client.ui.Shape3D.*;

/**
 * Katalog kosmetyków 3D: 50 modeli budowanych w kodzie, z klocków jak skórka Minecrafta ({@link Voxel}).
 * Układ każdego modelu w pikselach postaci, Y w górę, przód = −Z:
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

    /** Model (z pamięci). {@code detail} (1 – panel, 0.5 – świat z bliska, 0.3 – z daleka) – klocki z daleka tracą tylko malowane cieniowanie. */
    public static Shape3D shape(Piece p, int variant, float detail) {
        float d = p.id.equals("flamehands") ? detail : detail;
        return CACHE.computeIfAbsent(p.id + "|" + variant + "|" + d, k -> {
            Shape3D s = new Shape3D(d);
            s.mat(Mat.CLOTH);
            p.build.at(s, color(p, variant));
            if (d < 1 && !p.id.equals("flamehands")) {
                switch (p.slot) {
                    case HEAD, FACE -> s.trim(4.01f, 0, 8.01f);
                    case HANDS -> s.trim(2.01f, 0, 10);
                    case FEET -> s.trim(2.01f, 0, 12);
                    default -> {
                    }
                }
            }
            return s;
        });
    }

    private static void add(String id, String cat, Slot slot, int color, Build b) {
        Piece p = new Piece(id, cat, slot, color, id.equals("watch"), b);
        ALL.add(p);
        BY_ID.put(id, p);
    }

    // ── faktury: kafelki 4×4, w każdym 32×32 piksele modelu ──

    static final int PLAIN = 0, CLOTH = 1, KNIT = 2, LEATHER = 3, FUR = 4, STRAW = 5, METAL = 6, ICE = 7;

    /** Atlas faktur: jasność mnoży kolor wierzchołka. */
    public static int[] atlas(int size) {
        int[] px = new int[size * size];
        int t = size / 4, cell = t / CELLS;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int c = Math.round(tone(y / t * 4 + x / t, x % t / cell, y % t / cell) * 255);
                px[y * size + x] = 0xFF000000 | c << 16 | c << 8 | c;
            }
        }
        return px;
    }

    /** Kilka odcieni na piksel, jak w teksturach bloków. */
    private static float tone(int tile, int a, int b) {
        float h = hash(a + tile * 57, b + tile * 31);
        int step = (int) (h * 4);
        return switch (tile) {
            case CLOTH -> 0.955f + 0.015f * step;
            case KNIT -> (a & 1) == 0 ? 0.98f + 0.02f * (step & 1) : 0.88f + 0.03f * (step & 1);
            case LEATHER -> 0.90f + 0.033f * step;
            case FUR -> 0.91f + 0.06f * hash(a, b / 2 + 91) + 0.03f * (step & 1);
            case STRAW -> ((a / 2 + b) & 1) == 0 ? 0.99f - 0.03f * (step & 1) : 0.89f + 0.03f * (step & 1);
            case METAL -> {
                // ukośny połysk jak na bloku złota
                int d = Math.floorMod(a + b, 8);
                yield d < 2 ? 1 : d == 2 ? 0.97f : 0.94f + 0.015f * (step & 1);
            }
            case ICE -> Math.floorMod(a + b * 2, 11) == 0 ? 1 : 0.92f + 0.025f * step;
            default -> 1;
        };
    }

    private static float hash(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFFFF) / (float) 0xFFFFFF;
    }

    // ── wspólne ──

    static final int GOLD = 0xFFF9C22E, SILVER = 0xFFD5DAE4, STEEL = 0xFF9AA2B2, WHITE = 0xFFF6F6F8, INK = 0xFF1C1C22, WOOD = 0xFF6B4426, GEM_RED = 0xFFE8203F, DIAMOND = 0xFF5DECE0, EMERALD = 0xFF2BDB6A;
    private static final int[] RAINBOW = {0xFFE63946, 0xFFFF9F1C, 0xFFFFD93D, 0xFF3FC463, 0xFF2D8CFF, 0xFFA24BF0};

    static {
        hats();
        crowns();
        faces();
        necks();
        hands();
        feet();
    }

    /** Odległość komórki od środka siatki (0 = przy osi), taka sama po obu stronach. */
    private static int mid(int i) {
        return i < 0 ? -1 - i : i;
    }

    /** Nowa siatka z pikselem 0,5. */
    private static Voxel px(int tile) {
        return new Voxel(0.5f, tile);
    }

    /** Część zbudowana wokół zera, wstawiona w punkt i obrócona (stopnie). */
    private static void put(Shape3D s, float x, float y, float z, float rx, float ry, float rz, Voxel v) {
        s.push().move(x, y, z).rot(rx, ry, rz);
        v.emit(s);
        s.pop();
    }

    /** Wygięty stożek z coraz cieńszych pudełek (róg): każde doklejone do poprzedniego i obrócone o {@code bend}. */
    private static void horn(Shape3D s, float x, float y, float z, float rx, float rz, float bend, float len, float[] half, int from, int to) {
        s.push().move(x, y, z).rot(rx, 0, rz);
        for (int i = 0; i < half.length; i++) {
            int c = mix(from, to, i / (half.length - 1f));
            float h = half[i];
            // pierścień u nasady segmentu
            px(LEATHER).box(-h, -0.5f, -h, h, len, h, c).box(-h, -0.5f, -h, h, 0, h, sh(c, 0.82f)).emit(s);
            s.move(0, len, 0).rot(0, 0, bend);
        }
        s.pop();
    }

    /** Punkt na kwadratowej obręczy i kierunek na zewnątrz (przód części = −Z patrzy od głowy). */
    private static float[] around(int i, int n, float R) {
        double a = Math.PI * 2 * i / n - Math.PI / 2;
        float[] q = superPoint(R, R, 7, a);
        double nx = Math.signum(q[0]) * Math.pow(Math.abs(q[0] / R), 7), nz = Math.signum(q[2]) * Math.pow(Math.abs(q[2] / R), 7);
        return new float[]{q[0], q[2], (float) Math.toDegrees(Math.atan2(-nx, -nz))};
    }

    /** Pozycja komórki wzdłuż obwodu: na przodzie i tyle X, na bokach Z. */
    private static int along(int x, int z) {
        return mid(x) >= mid(z) ? z : x;
    }

    // ── czapki ──

    private static final String[] N = {"ww..ww", "www.ww", "wwwwww", "ww.www", "ww..ww"};

    private static void hats() {
        add("cap", "hats", Slot.HEAD, 0xFF6A4BF2, (s, c) -> {
            int d = sh(c, 0.72f), l = sh(c, 1.22f);
            Voxel v = px(CLOTH);
            v.layer(5, 6, 9.5f, 1, c).layer(4.5f, 9.5f, 10.5f, 1, c).layer(3.5f, 10.5f, 11, 1, c).layer(1, 11, 11.5f, 1, d);
            // panele zszyte na krzyż, obszycie i otwór na pasek
            v.paint(-5, 6.5f, -5, 5, 11, 5, (x, y, z) -> mid(x) == 0 && z > -8 || mid(z) == 0 ? d : 0).paint(-5, 6, -5, 5, 6.5f, 5, (x, y, z) -> d);
            v.cut(-2, 6, 4, 2, 8.5f, 5).cut(-1.5f, 8.5f, 4, 1.5f, 9, 5).box(-2, 6, 4, 2, 7, 4.5f, d).box(-0.5f, 6, 4.5f, 0.5f, 7, 5, SILVER);
            v.key('w', WHITE).front(-1.5f, 9.5f, -5, N).emit(s);
            Voxel b = px(CLOTH);
            b.box(-4.5f, -0.5f, -4.5f, 4.5f, 0, 0.5f, c).corners(-4.5f, -0.5f, -4.5f, 4.5f, 0, 6, 3);
            b.box(-4.5f, -1, -4, 4.5f, -0.5f, 0.5f, d).corners(-4.5f, -1, -4, 4.5f, -0.5f, 6, 3).box(-3, -1, -3, 3, -0.5f, 0, 0);
            b.paint(-4, -0.5f, -4, 4, 0, 0, (x, y, z) -> z == -6 && mid(x) < 7 || z == -4 && mid(x) < 8 ? l : 0);
            put(s, 0, 6.8f, -4.6f, -11, 0, 0, b);
        });
        add("beanie", "hats", Slot.HEAD, 0xFFE24B5B, (s, c) -> {
            int d = sh(c, 0.72f), w = 0xFFF5EFE6;
            String[] p = {"w.w.w.w.", "...ww...", "..wwww..", ".ww..ww.", "..wwww..", "...ww...", "w.w.w.w."};
            Voxel v = px(CLOTH);
            v.layer(5, 7, 10.5f, 1, (x, y, z) -> {
                int r = 20 - y;
                return r >= 0 && r < p.length && p[r].charAt(Math.floorMod(along(x, z) + 4, 8)) == 'w' ? w : c;
            }).layer(4.5f, 10.5f, 11.5f, 1, c).layer(3.5f, 11.5f, 12, 1, c);
            // ściągacz w prążki
            v.layer(5.5f, 5, 7.5f, 1, (x, y, z) -> (along(x, z) & 1) == 0 ? d : sh(c, 0.92f));
            v.emit(s);
            Voxel b = px(FUR);
            b.ball(0, 13.3f, 0, 2, (x, y, z) -> hash(x * 7 + y, z * 5 + y * 3) < 0.22f ? sh(w, 0.86f) : w).emit(s);
        });
        add("bucket", "hats", Slot.HEAD, 0xFF5E7F4C, (s, c) -> {
            int d = sh(c, 0.74f), l = sh(c, 1.3f);
            Voxel v = px(CLOTH);
            v.layer(5, 7, 10.5f, 1, c).layer(4.5f, 10.5f, 11, 1, c).paint(-5, 7, -5, 5, 8, 5, (x, y, z) -> d);
            // rondo opada coraz niżej, przeszyte jasną nitką
            for (int k = 0; k < 5; k++) {
                float h = 5.5f + k * 0.5f, y = 7 - k * 0.5f;
                int kk = k;
                v.layer(h, y - 0.5f, y + (k == 0 ? 0.5f : 0), 2, (x, yy, z) -> Math.max(mid(x), mid(z)) < h * 2 - 2 && kk > 0 ? 0 : kk == 3 && (along(x, z) & 1) == 0 ? l : c);
            }
            v.key('k', INK).key('e', SILVER).side(4.5f, 9.5f, -1.5f, "e...e.").side(-5, 9.5f, -1.5f, "e...e.");
            // naszywka z żabką
            v.key('g', 0xFF7ED957).key('h', 0xFF5DB83B).key('w', WHITE).key('r', 0xFFFF8FA3).front(-2, 11, -5.5f, ".gg..gg.", "gwkggkwg", "gggggggg", "grhhhhrg", ".gggggg.");
            v.emit(s);
        });
        add("cowboy", "hats", Slot.HEAD, 0xFF9B6237, (s, c) -> {
            int band = 0xFF3A2318, d = sh(c, 0.8f);
            Voxel v = px(LEATHER);
            v.box(-5.5f, 7.5f, -7.5f, 5.5f, 8, 7.5f, c).corners(-5.5f, 7.5f, -7.5f, 5.5f, 8, 7.5f, 2);
            // główka z zagnieceniem
            v.layer(5, 8, 10.5f, 1, c).box(-4.5f, 10.5f, -4.5f, 4.5f, 13, 4.5f, (x, y, z) -> {
                float top = 25.5f - (mid(x) < 2 ? 2 : mid(x) < 4 ? 1 : 0) - (z < 0 ? 0 : z * 0.22f) - (mid(x) == 8 ? 2 : 0) - (mid(z) == 8 ? 2 : 0) - (z < -4 && mid(x) > 4 ? 1 : 0);
                return y < top ? c : 0;
            });
            v.layer(5.5f, 8, 9.5f, 1, (x, y, z) -> y == 17 && Math.floorMod(along(x, z), 3) == 0 ? 0xFFE8D9B5 : band);
            v.solid(METAL).key('g', GOLD).key('h', 0xFFFFE9A0).front(-2, 11, -6, "...gg...", "...gg...", "ggghhggg", ".gghhgg.", "..gggg..", ".gggggg.", ".gg..gg.").emit(s);
            for (int k = -1; k <= 1; k += 2) {
                Voxel b = px(LEATHER);
                b.box(0, 0, -6.5f, 3.5f, 0.5f, 6.5f, c).box(3, 0, -5, 3.5f, 1, 5, d);
                b.cut(2.5f, 0, -6.5f, 3.5f, 1, -5.5f).cut(2.5f, 0, 5.5f, 3.5f, 1, 6.5f).cut(3, 0, -5.5f, 3.5f, 1, -5).cut(3, 0, 5, 3.5f, 1, 5.5f);
                s.push().scale(k, 1, 1);
                put(s, 5.3f, 7.5f, 0, 0, 0, 38, b);
                s.pop();
            }
        });
        add("tophat", "hats", Slot.HEAD, 0xFF2B2B36, (s, c) -> {
            int r = 0xFFC02139;
            s.push().move(0, 7.5f, 0).rot(0, 0, -4);
            Voxel v = px(CLOTH);
            v.layer(7.5f, 0, 0.5f, 3, c).both(7, 0.5f, -4.5f, 7.5f, 1, 4.5f, c);
            v.layer(5, 0.5f, 2, 1, c).layer(4.5f, 2, 7.5f, 1, c).layer(5, 7.5f, 9.5f, 1, c).layer(4, 9.5f, 9.5f, 0, c);
            v.layer(5, 0.5f, 3, 1, (x, y, z) -> y == 1 || y == 5 ? sh(r, 0.72f) : r);
            v.solid(METAL).key('g', GOLD).front(-1.5f, 3.5f, -5.5f, "gggggg", "g....g", "g....g", "g....g", "gggggg").emit(s);
            // karta za wstążką
            Voxel k = px(PLAIN);
            k.key('w', WHITE).key('r', GEM_RED).front(-1.5f, 4.5f, 0, "rwwwww", "wwwwww", "wr..rw".replace('.', 'w'), "wrrrrw", "wwrrww", "wwwwww", "wwwwwr", "wwwwww");
            put(s, 5.1f, 1.8f, -2, 0, -90, 14, k);
            s.pop();
        });
        add("wizard", "hats", Slot.HEAD, 0xFF3F45C8, (s, c) -> {
            int d = sh(c, 0.72f), y = 0xFFFFDF5A;
            Voxel v = px(CLOTH);
            v.layer(8, 7.5f, 8, 4, c).layer(8, 7, 7.5f, 4, (x, yy, z) -> Math.max(mid(x), mid(z)) > 13 ? d : 0);
            v.layer(5, 8, 10.5f, 1, c).solid(LEATHER).layer(5.5f, 8, 9, 1, 0xFF5A3420);
            v.solid(METAL).key('g', GOLD).front(-1.5f, 9.5f, -6, "gggggg", "g....g", "g....g", "gggggg");
            v.glow().key('y', y).front(-4, 10.5f, -5.5f, "y").side(5, 10.5f, -3, "y...y").emit(s);
            // stożek łamie się coraz bardziej do tyłu
            float[] half = {4.5f, 3.5f, 2.5f, 1.5f, 1}, len = {2.5f, 3, 3, 2.5f, 2}, bend = {5, 9, 20, 34, 26};
            String[][] star = {{"y...", "...y", ".y.."}, {"...y...", "..yyy..", ".yyyyy.", "..yyy..", "..y.y.."}, {".y.", "yyy", ".y."}, {"y"}, {}};
            s.push().move(0, 10.5f, 0);
            for (int i = 0; i < 5; i++) {
                float h = half[i], L = len[i];
                s.rot(bend[i], 0, i == 1 ? -5 : i == 3 ? 8 : 0);
                Voxel b = px(CLOTH);
                b.box(-h, -0.5f, -h, h, L, h, c).corners(-h, -0.5f, -h, h, L, h, h > 1 ? 1 : 0).paint(-h, -0.5f, -h, h, 0.5f, h, (x, yy, z) -> d);
                b.glow().key('y', y).front(i == 1 ? -1.5f : i == 0 ? 1.5f : -0.5f, L, -h - 0.5f, star[i]);
                if (i < 3) b.side(h, L - 0.5f, -1, star[2 - i]).side(-h - 0.5f, L - 0.5f, -0.5f, star[(i + 1) % 3]);
                b.emit(s);
                s.move(0, L, 0);
            }
            s.rot(20, 0, 0);
            px(PLAIN).glow().box(-1, 0, -1, 1, 2, 1, y).box(-0.5f, -0.5f, -1.5f, 0.5f, 2.5f, 1.5f, y).box(-1.5f, 0.5f, -0.5f, 1.5f, 1.5f, 0.5f, y).emit(s);
            s.pop();
        });
        add("santa", "hats", Slot.HEAD, 0xFFD3202F, (s, c) -> {
            int w = 0xFFF7F4EF;
            Voxel v = px(CLOTH);
            v.layer(5, 8, 9.5f, 1, c).solid(FUR).layer(6, 6, 8, 2, (x, y, z) -> hash(x * 3 + y, z * 5) < 0.2f ? sh(w, 0.88f) : w).layer(5.5f, 8, 8.5f, 1, (x, y, z) -> hash(x, z) < 0.5f ? w : 0).emit(s);
            float[] half = {4.5f, 4, 3, 2.5f, 2, 1.5f}, bend = {-7, -13, -24, -30, -28, -20};
            s.push().move(0, 9, 0);
            for (int i = 0; i < 6; i++) {
                float h = half[i], L = i == 0 ? 2 : 2.5f;
                s.rot(0, 0, bend[i]);
                Voxel b = px(CLOTH);
                b.box(-h, -1, -h + (i > 1 ? 0.5f : 0), h, L, h - (i > 1 ? 0.5f : 0), c).corners(-h, -1, -h + (i > 1 ? 0.5f : 0), h, L, h - (i > 1 ? 0.5f : 0), 1);
                b.emit(s);
                s.move(0, L, 0);
            }
            px(FUR).ball(0, 1, 0, 2, (x, y, z) -> hash(x * 7 + y, z * 5 + y * 3) < 0.2f ? sh(w, 0.86f) : w).emit(s);
            s.pop();
        });
        add("party", "hats", Slot.HEAD, 0xFFFF4FA0, (s, c) -> {
            int[] p = {c, 0xFFFFD93D, 0xFF35C8F0, WHITE};
            s.push().move(0.5f, 8.4f, -0.5f).rot(-5, 0, -9);
            Voxel v = px(CLOTH);
            for (int k = 0; k < 9; k++) {
                float h = 3.5f - k * 0.38f, y = k;
                v.layer(Math.max(0.5f, Math.round(h * 2) / 2f), y, y + 1, h > 1.5f ? 1 : 0, (x, yy, z) -> {
                    // pasy kręcą się wokół stożka
                    double a = Math.atan2(z + 0.5, x + 0.5) / Math.PI / 2;
                    return p[Math.floorMod((int) Math.floor(a * 8 + yy * 0.42), 4)];
                });
            }
            v.solid(FUR).layer(4, -0.5f, 0.5f, 1, (x, y, z) -> (along(x, z) & 1) == 0 ? WHITE : 0xFFFFD93D).emit(s);
            for (int i = 0; i < 10; i++) put(s, 0, 9, 0, 0, i * 36, 28 + (i & 1) * 34, px(PLAIN).box(-0.5f, 0, 0, 0, 2.5f, 0.5f, RAINBOW[i % 6]));
            s.pop();
        });
        add("chef", "hats", Slot.HEAD, 0xFFF7F7F9, (s, c) -> {
            int d = sh(c, 0.84f);
            Voxel v = px(CLOTH);
            v.layer(5, 6, 10, 1, c).paint(-5, 6, -5, 5, 6.5f, 5, (x, y, z) -> d);
            // puch z głębokimi zakładkami
            v.layer(5.5f, 10, 10.5f, 1, d).layer(6.5f, 10.5f, 11.5f, 3, (x, y, z) -> Math.max(mid(x), mid(z)) == 12 && Math.floorMod(mid(along(x, z)), 4) == 3 ? 0 : c);
            v.layer(7, 11.5f, 14, 4, (x, y, z) -> Math.max(mid(x), mid(z)) == 13 && Math.floorMod(mid(along(x, z)), 4) == 3 ? 0 : c).layer(6.5f, 14, 15, 4, c).layer(5, 15, 15.5f, 3, c);
            v.key('r', 0xFFE0263C).key('h', 0xFFFF6B7A).front(-1.5f, 9.5f, -5.5f, ".r..r.", "rhrrrr", "rrrrrr", ".rrrr.", "..rr..").emit(s);
        });
        add("pirate", "hats", Slot.HEAD, 0xFF2F2B38, (s, c) -> {
            int g = 0xFFE9B436, d = sh(c, 0.8f);
            Voxel v = px(LEATHER);
            v.layer(5, 7.5f, 11, 1, d).box(-8, 7.5f, -5.5f, 8, 8, 5.5f, c).corners(-8, 7.5f, -5.5f, 8, 8, 5.5f, 4).emit(s);
            for (int k = 0; k < 2; k++) {
                Voxel f = px(LEATHER);
                f.box(-8.5f, 0, 0, 8.5f, 6, 0.5f, (x, y, z) -> {
                    int m = mid(x), top = m < 5 ? 11 : m < 9 ? 10 - (m - 5) / 2 : m < 14 ? 7 - (m - 9) / 3 : 5 - (m - 14);
                    return y > top ? 0 : y == top || m == 16 ? g : c;
                });
                if (k == 0) {
                    f.solid(PLAIN).key('w', WHITE).key('k', INK).key('l', 0xFFD9D3C4);
                    f.front(-3.5f, 3.5f, -0.5f, "ww..........ww", ".lww......wwl.", "...lww..wwl...", ".....lwwl.....", "...wwl..lww...", ".wwl......lww.", "ww..........ww");
                    f.front(-2, 5, -0.5f, ".wwwwww.", "wwwwwwww", "wkkwwkkw", "wkkwwkkw", "wwwkkwww", ".wwwwww.", "..wkwk..", "..lwlw..");
                }
                s.push().scale(1, 1, k == 0 ? 1 : -1);
                put(s, 0, 7.6f, -5.6f, -13, 0, 0, f);
                s.pop();
            }
            // pióro
            for (int i = 0; i < 4; i++) put(s, 6 + i * 0.75f, 10 + i * 1.5f, 1 + i * 0.4f, 12, 0, -20 - i * 11, px(FUR).box(-1 + i * 0.1f, 0, 0, 1 - (i == 3 ? 0.5f : 0), 2, 0.5f, i == 3 ? WHITE : 0xFFD6293C).box(-0.5f, 0, 0, 0, 2, 0.5f, 0xFFFFB0A0));
        });
        add("sombrero", "hats", Slot.HEAD, 0xFFE0A94E, (s, c) -> {
            int r = 0xFFD62F3A, g = 0xFF2F9E5B, t = 0xFF1FA7A0;
            Voxel v = px(STRAW);
            Voxel.Paint brim = (x, y, z) -> {
                int q = Math.max(mid(x), mid(z)), a = along(x, z);
                // haft: zygzak między dwoma lamówkami
                if (q == 11 || q == 17) return r;
                if (q >= 13 && q <= 15) return Math.abs(Math.floorMod(a, 6) - 3) == q - 13 ? WHITE : t;
                return c;
            };
            v.layer(9.5f, 7, 7.5f, 5, brim).layer(10.5f, 7.5f, 8, 6, (x, y, z) -> Math.max(mid(x), mid(z)) >= 18 || mid(x) + mid(z) >= 29 ? c : 0);
            v.layer(11, 8, 9, 6, (x, y, z) -> Math.max(mid(x), mid(z)) == 21 || mid(x) + mid(z) >= 36 ? y == 17 ? r : c : 0);
            v.layer(5, 7.5f, 10, 1, c).layer(4.5f, 10, 11.5f, 1, c).layer(4, 11.5f, 13, 1, c).layer(3, 13, 14, 1, c).layer(2, 14, 14.5f, 1, c);
            v.solid(CLOTH).layer(5.5f, 7.5f, 9.5f, 1, (x, y, z) -> y == 15 || y == 18 ? r : Math.floorMod(along(x, z) + y, 4) < 2 ? WHITE : g).paint(-4.5f, 11, -4.5f, 4.5f, 11.5f, 4.5f, (x, y, z) -> r).emit(s);
            for (int i = 0; i < 20; i++) {
                float[] q = around(i, 20, 10.6f);
                put(s, q[0], 6.6f, q[1], 0, q[2], 0, px(FUR).box(-0.5f, 0, -0.5f, 0.5f, 1, 0.5f, i % 3 == 0 ? r : i % 3 == 1 ? WHITE : g));
            }
        });
        add("viking", "hats", Slot.HEAD, 0xFFB4BBC9, (s, c) -> {
            int d = 0xFF8C5A1E;
            Voxel v = px(METAL);
            v.layer(5, 6, 9.5f, 1, c).layer(4.5f, 9.5f, 10.5f, 1, c).layer(3.5f, 10.5f, 11, 1, c);
            // złote żebra na krzyż i obręcz z nitami
            v.box(-1, 7, -5.5f, 1, 10, 5.5f, GOLD).box(-5.5f, 7, -1, 5.5f, 10, 1, GOLD).box(-1, 10, -5, 1, 11, 5, GOLD).box(-5, 10, -1, 5, 11, 1, GOLD).box(-1, 11, -3.5f, 1, 11.5f, 3.5f, GOLD).box(-3.5f, 11, -1, 3.5f, 11.5f, 1, GOLD).box(-0.5f, 11.5f, -0.5f, 0.5f, 13, 0.5f, GOLD);
            v.layer(5.5f, 5.5f, 7, 1, (x, y, z) -> y == 12 && Math.floorMod(along(x, z), 4) == 0 ? 0xFFFFF0B8 : GOLD);
            // osłona nosa i oczu
            v.key('g', GOLD).key('d', d).mirror(5.5f, -5.5f, "gggggggggg", "gg.....ggg", ".gg...gggg", "..ggggg.gd", ".........d", ".........g").emit(s);
            for (int k = -1; k <= 1; k += 2) {
                s.push().scale(k, 1, 1);
                put(s, 5, 8.5f, 0, 0, 0, -78, px(METAL).box(-1.5f, 0, -1.5f, 1.5f, 1, 1.5f, GOLD));
                horn(s, 5.8f, 8.7f, 0, 0, -78, 21, 1.9f, new float[]{1.25f, 1.25f, 1, 1, 0.75f, 0.5f, 0.25f}, 0xFFB89B6C, 0xFFFFF8E8);
                s.pop();
            }
        });
        add("propeller", "hats", Slot.HEAD, 0xFFE63946, (s, c) -> {
            int b = 0xFF2D7DF6, yl = 0xFFFFD02E;
            int[] q = {c, yl, b, 0xFF38B45C};
            Voxel.Paint p = (x, y, z) -> q[(x < 0 ? 0 : 1) + (z < 0 ? 0 : 2)];
            Voxel v = px(CLOTH);
            v.layer(5, 6, 9.5f, 1, p).layer(4.5f, 9.5f, 10.5f, 1, p).layer(3.5f, 10.5f, 11, 1, p).paint(-5, 6, -5, 5, 6.5f, 5, (x, y, z) -> b);
            v.solid(METAL).layer(1, 11, 11.5f, 0, GOLD).box(-0.5f, 11.5f, -0.5f, 0.5f, 13, 0.5f, STEEL).emit(s);
            put(s, 0, 6.8f, -4.6f, -11, 0, 0, px(CLOTH).box(-3.5f, -0.5f, -3.5f, 3.5f, 0, 0.5f, b).corners(-3.5f, -0.5f, -3.5f, 3.5f, 0, 6, 2));
            for (int k = 0; k < 2; k++) {
                s.push().move(0, 13, 0).rot(k == 0 ? 18 : -18, 0, 0);
                float a = k == 0 ? 0.5f : -5.5f;
                px(CLOTH).box(a, 0, -1, a + 5, 0.5f, 1, k == 0 ? yl : c).corners(a, 0, -1, a + 5, 0.5f, 1, 1).emit(s, Anim.SPIN, 0, 0, 0, 6);
                s.pop();
            }
            px(METAL).box(-0.5f, 12.5f, -0.5f, 0.5f, 14, 0.5f, b).box(-1, 13, -0.5f, 1, 13.5f, 0.5f, b).emit(s, Anim.SPIN, 0, 0, 0, 6);
        });
        add("grad", "hats", Slot.HEAD, 0xFF34374C, (s, c) -> {
            px(CLOTH).layer(5, 6, 9, 1, c).paint(-5, 6, -5, 5, 6.5f, 5, (x, y, z) -> GOLD).emit(s);
            s.push().move(0, 9.2f, 0).rot(-3, 0, -5);
            Voxel b = px(CLOTH);
            b.box(-7, 0, -7, 7, 0.5f, 7, (x, y, z) -> Math.max(mid(x), mid(z)) == 12 ? sh(c, 1.18f) : c).solid(METAL).box(-0.5f, 0.5f, -0.5f, 0.5f, 1, 0.5f, GOLD).box(0, 0.5f, -0.5f, 7, 1, 0, GOLD).emit(s);
            // chwost
            put(s, 7.2f, 0.7f, -0.25f, 0, 0, 4, px(METAL).box(-0.5f, -4, 0, 0, 0.5f, 0.5f, GOLD).box(-1, -4.5f, -0.5f, 0.5f, -3.5f, 1, 0xFFFFE08A).box(-1, -7.5f, -0.5f, 0.5f, -4.5f, 1, (x, y, z) -> ((x + z) & 1) == 0 ? GOLD : 0xFFC98A1C));
            s.pop();
        });
        add("headphones", "hats", Slot.HEAD, 0xFF2A2A34, (s, c) -> {
            int l = sh(c, 1.25f);
            Voxel v = px(CLOTH);
            // pałąk schodkami, z miękką podkładką
            v.box(-3.5f, 10, -1, 3.5f, 10.5f, 1, c).both(3.5f, 9.5f, -1, 5, 10, 1, c).both(5, 8.5f, -1, 5.5f, 9.5f, 1, c).both(5.5f, 6, -1, 6, 8.5f, 1, c).box(-3, 9.5f, -1, 3, 10, 1, 0xFF55556A);
            v.both(4.5f, 1, -2.5f, 5.5f, 6, 2.5f, 0xFF3C3C4A).both(5.5f, 0.5f, -3, 7, 6.5f, 3, c).both(7, 1, -2.5f, 7.5f, 6, 2.5f, l);
            for (float y : new float[]{0.5f, 6}) for (float z : new float[]{-3, 2.5f}) v.cut(-7, y, z, -5.5f, y + 0.5f, z + 0.5f).cut(5.5f, y, z, 7, y + 0.5f, z + 0.5f);
            v.both(5.5f, 6, -0.5f, 6, 8.5f, 0.5f, STEEL).emit(s);
            Voxel g = px(PLAIN).glow();
            for (int k = -1; k <= 1; k += 2) {
                float x = k < 0 ? -8 : 7.5f;
                g.box(x, 1, -2.5f, x + 0.5f, 6, 2.5f, (a, y, z) -> {
                    int dy = y < 7 ? 6 - y : y - 7, dz = mid(z), m = Math.max(dy, dz);
                    return m == 4 && dy + dz < 8 || m < 1 ? RAINBOW[Math.floorMod((int) Math.floor(Math.atan2(y - 6.5, z + 0.5) / Math.PI * 3), 6)] : 0;
                });
            }
            g.emit(s);
            px(CLOTH).box(-6, 1, -6.5f, -5.5f, 1.5f, -2.5f, 0xFF3C3C4A).box(-6, 1, -6.5f, -3, 1.5f, -6, 0xFF3C3C4A).solid(FUR).box(-3.5f, 0.5f, -7, -1.5f, 2, -5.5f, 0xFF3C3C4A).emit(s);
            px(PLAIN).glow().box(-3, 1, -7.5f, -2.5f, 1.5f, -7, 0xFFFF3040).emit(s);
        });
        add("straw", "hats", Slot.HEAD, 0xFFEBC468, (s, c) -> {
            int d = sh(c, 0.84f), r = 0xFFD0263A;
            s.push().move(0, 7.5f, 0).rot(-4, 0, 0);
            Voxel v = px(STRAW);
            v.layer(8.5f, 0, 0.5f, 5, (x, y, z) -> {
                int q = Math.max(mid(x), mid(z));
                return q == 16 && hash(x, z) < 0.25f ? 0 : q % 3 == 1 ? d : c;
            });
            v.layer(5, 0.5f, 3, 1, c).layer(4.5f, 3, 4.5f, 1, c).layer(3.5f, 4.5f, 5, 1, c).solid(CLOTH).layer(5.5f, 0.5f, 2.5f, 1, (x, y, z) -> y == 1 || y == 4 ? sh(r, 0.75f) : r).emit(s);
            // końcówki wstążki z tyłu
            put(s, 0.6f, 1.2f, 5.5f, 24, 0, 9, px(CLOTH).box(-1, -4, 0, 0.5f, 0, 0.5f, r).cut(-0.5f, -4, 0, 0, -3.5f, 0.5f));
            put(s, -0.8f, 1.2f, 5.5f, 24, 0, -11, px(CLOTH).box(-0.5f, -3.5f, 0, 1, 0, 0.5f, r).cut(0, -3.5f, 0, 0.5f, -3, 0.5f));
            px(CLOTH).box(-1, 0.5f, 5, 1, 2, 6, sh(r, 1.15f)).emit(s);
            s.pop();
        });
    }

    // ── korony i aureole ──

    private static void crowns() {
        add("crown", "crowns", Slot.HEAD, 0xFFFFC22E, (s, c) -> {
            int d = sh(c, 0.66f), l = sh(c, 1.4f);
            Voxel v = px(METAL);
            v.ring(-5, 7, -5, 5, 9.5f, 5, d).layer(5.5f, 6.5f, 7.5f, 1, (x, y, z) -> Math.max(mid(x), mid(z)) < 9 ? 0 : c).layer(5.5f, 9, 9.5f, 1, (x, y, z) -> Math.max(mid(x), mid(z)) < 9 ? 0 : l);
            v.solid(PLAIN).ring(-5.5f, 7.5f, -5.5f, 5.5f, 9, 5.5f, (x, y, z) -> {
                int a = mid(along(x, z));
                if (Math.max(mid(x), mid(z)) != 10 || a > 7) return 0;
                // rubin pośrodku, dalej szmaragd i diament
                int g = a < 2 ? GEM_RED : a == 4 || a == 5 ? EMERALD : a == 7 ? 0 : 0;
                return g == 0 ? 0 : y == 17 ? sh(g, 1.5f) : g;
            }).emit(s);
            for (int i = 0; i < 16; i++) {
                float[] q = around(i, 16, 4.9f);
                boolean big = i % 4 == 0;
                if ((i & 1) == 1) {
                    // niski ząbek między szpicami
                    put(s, q[0], 9.4f, q[1], -7, q[2], 0, px(METAL).box(-1, 0, -0.5f, 1, 0.5f, 0, c).box(-0.5f, 0.5f, -0.5f, 0.5f, 1, 0, l));
                    continue;
                }
                float h = big ? 3 : 2;
                Voxel p = px(METAL);
                p.box(-1.5f, 0, -0.5f, 1.5f, 1, 0, c).box(-1, 1, -0.5f, 1, h, 0, c).box(-0.5f, h, -0.5f, 0.5f, h + 1, 0, l);
                if (big) p.solid(PLAIN).box(-0.5f, 1, -1, 0.5f, 2, -0.5f, (x, y, z) -> y == 3 ? 0xFF9DF6EF : DIAMOND);
                p.solid(PLAIN).box(-0.5f, h + 1, -1, 0.5f, h + 2, 0, big ? GEM_RED : WHITE);
                put(s, q[0], 9.4f, q[1], -9, q[2], 0, p);
            }
        });
        add("royal", "crowns", Slot.HEAD, 0xFFB3152F, (s, c) -> {
            Voxel v = px(CLOTH);
            v.layer(4.5f, 8, 11, 1, c).layer(4, 11, 12.5f, 1, c).layer(3, 12.5f, 13.5f, 1, c);
            v.solid(FUR).layer(6, 6, 8, 2, (x, y, z) -> y >= 13 && y <= 14 && Math.floorMod(along(x, z) + (y == 13 ? 0 : 0), 5) == 2 ? INK : WHITE);
            v.solid(METAL).layer(5.5f, 8, 9.5f, 1, (x, y, z) -> y == 18 ? 0xFFFFE08A : GOLD);
            v.solid(PLAIN).ring(-6, 8, -6, 6, 9, 6, (x, y, z) -> {
                int a = mid(along(x, z));
                int g = a < 1 ? DIAMOND : a == 3 || a == 4 ? GEM_RED : a == 7 ? EMERALD : 0;
                return g == 0 ? 0 : y == 17 ? sh(g, 1.4f) : g;
            }).emit(s);
            // cztery kabłąki z perłami, wygięte do środka
            for (int i = 0; i < 4; i++) {
                s.push().rot(0, i * 90, 0).move(0, 9.5f, -5);
                float[] len = {2.5f, 2, 2, 2}, b = {-4, 34, 26, 22};
                for (int k = 0; k < 4; k++) {
                    s.rot(b[k], 0, 0);
                    px(METAL).box(-1, -0.5f, -0.5f, 1, len[k], 0.5f, GOLD).solid(PLAIN).box(-0.5f, 0, -1, 0, len[k], -0.5f, (x, y, z) -> (y & 1) == 0 ? 0xFFFFFAF0 : 0).emit(s);
                    s.move(0, len[k], 0);
                }
                s.pop();
            }
            px(METAL).box(-1, 14, -1, 1, 16, 1, GOLD).box(-1.5f, 14.5f, -0.5f, 1.5f, 15.5f, 0.5f, GOLD).box(-0.5f, 14.5f, -1.5f, 0.5f, 15.5f, 1.5f, GOLD).box(-0.5f, 16, -0.5f, 0.5f, 19, 0.5f, GOLD).box(-1.5f, 17, -0.5f, 1.5f, 18, 0.5f, GOLD).solid(PLAIN).box(-0.5f, 17, -1, 0.5f, 18, -0.5f, GEM_RED).emit(s);
        });
        add("icecrown", "crowns", Slot.HEAD, 0xFF7FD8FF, (s, c) -> {
            int d = sh(c, 0.62f);
            px(ICE).ring(-5, 7, -5, 5, 8.5f, 5, d).layer(5.5f, 6.5f, 7.5f, 1, (x, y, z) -> Math.max(mid(x), mid(z)) < 9 ? 0 : sh(c, 0.82f)).emit(s);
            for (int i = 0; i < 16; i++) {
                float[] q = around(i, 16, 4.9f);
                float h = i % 4 == 0 ? 6.5f : i % 2 == 0 ? 4.5f : 2.5f + 1.5f * hash(i, 3), w = i % 4 == 0 ? 1.5f : 1;
                int H = Math.round(h * 2);
                Voxel p = px(ICE);
                p.box(-w, -0.5f, -0.5f, w, h, 0.5f, (x, y, z) -> {
                    // ostrze zwęża się ku górze
                    float k = (y + 1f) / H;
                    return mid(x) + 0.5f > w * 2 * (k < 0.45f ? 1 : 1 - (k - 0.45f) / 0.62f) ? 0 : mix(mix(d, c, Math.min(1, k * 2)), WHITE, Math.max(0, k - 0.35f) * 1.35f);
                });
                if (i % 4 == 0) p.glow().box(-0.5f, 1, -1, 0.5f, 2.5f, -0.5f, 0xFFDDF8FF);
                put(s, q[0], 7.5f, q[1], -8 - 10 * hash(i, 5), q[2], (hash(i, 8) - 0.5f) * 14, p);
            }
        });
        add("firecrown", "crowns", Slot.HEAD, 0xFFFF5A1F, (s, c) -> {
            Voxel v = px(LEATHER);
            v.layer(5.5f, 6.5f, 8.5f, 1, (x, y, z) -> Math.max(mid(x), mid(z)) < 9 ? 0 : 0xFF2E2634);
            v.glow().paint(-5.5f, 6.5f, -5.5f, 5.5f, 8.5f, 5.5f, (x, y, z) -> 0).ring(-5.5f, 7, -5.5f, 5.5f, 8, 5.5f, (x, y, z) -> Math.max(mid(x), mid(z)) == 10 && mid(x) + mid(z) < 20 && Math.floorMod(along(x, z) * (y == 14 ? 1 : 2), 5) == 0 ? sh(c, 1.2f) : 0).emit(s);
            for (int i = 0; i < 16; i++) {
                float[] q = around(i, 16, 4.7f);
                float h = i % 4 == 0 ? 6 : i % 2 == 0 ? 4.5f : 3 + hash(i, 4);
                int H = Math.round(h * 2);
                Voxel f = px(PLAIN).glow();
                f.box(-1.5f, 0, -0.5f, 1.5f, h, 0.5f, (x, y, z) -> {
                    float k = y / (float) H, w = k < 0.3f ? 3 : 3.2f * (1 - (k - 0.3f) / 0.75f);
                    int xx = k > 0.6f ? x - 1 : x;
                    if (mid(xx) + 0.5f > w) return 0;
                    float hot = k + mid(xx) * 0.16f;
                    return hot < 0.25f ? mix(c, 0xFFFFF6C0, 0.9f) : hot < 0.5f ? mix(c, 0xFFFFD84A, 0.75f) : hot < 0.78f ? mix(c, 0xFFFFA02E, 0.4f) : c;
                });
                s.push().move(q[0], 8.4f, q[1]).rot(-6, q[2], (hash(i, 6) - 0.5f) * 16);
                f.emit(s, Anim.FLICKER, 0, 0, 0, 7 + i % 4 * 1.3f);
                s.pop();
            }
        });
        add("flowers", "crowns", Slot.HEAD, 0xFFFF7FB4, (s, c) -> {
            Voxel v = px(LEATHER);
            // dwie splecione gałązki
            v.ring(-5, 7, -5, 5, 8.5f, 5, (x, y, z) -> {
                int a = Math.floorMod(along(x, z), 8);
                return y == 15 ? 0xFF3F7F33 : (a < 4) == (y == 16) ? 0xFF5BA548 : 0;
            }).emit(s);
            int[] p = {c, 0xFFFFD93D, WHITE, 0xFF7C8CFF, 0xFFE8323C};
            for (int i = 0; i < 14; i++) {
                float[] q = around(i, 14, 5.1f);
                int m = p[i % 5], in = i % 5 == 1 ? 0xFFB86A1C : i % 5 == 4 ? INK : 0xFFFFC21E;
                boolean big = i % 2 == 0;
                Voxel f = px(CLOTH);
                f.key('p', m).key('q', sh(m, 0.80f)).key('y', in);
                if (big) f.front(-1.5f, 1.5f, -1, "..pp..", ".pppp.", "qpyypq", "qpyypq", ".pppp.", "..qq..").front(-0.5f, 0.5f, -1.5f, "yy", "yy");
                else f.front(-1, 1, -1, ".pp.", "pyyp", "pyyp", ".qq.");
                put(s, q[0], 7.9f + (big ? 0.3f : 0.8f) * (hash(i, 2) - 0.3f), q[1], 12, q[2], hash(i, 7) * 80, f);
                // listki
                put(s, q[0], 7.7f, q[1], 0, q[2] + 14, i % 2 == 0 ? 50 : -55, px(LEATHER).box(-0.5f, 1, -0.5f, 0.5f, 3, 0, i % 3 == 0 ? 0xFF6FBF4F : 0xFF4B9440).box(-0.5f, 2.5f, -0.5f, 0, 3, 0, 0));
            }
        });
        add("halo", "crowns", Slot.HEAD, 0xFFFFE07A, (s, c) -> {
            int l = mix(c, WHITE, 0.7f);
            s.push().move(0, 12.5f, 0.5f).rot(-12, 0, 0);
            px(PLAIN).glow().layer(5, 0, 1, 4, (x, y, z) -> Math.max(mid(x), mid(z)) < 7 && mid(x) + mid(z) < 11 ? 0 : Math.max(mid(x), mid(z)) == 8 && y == 1 ? l : c).emit(s, Anim.BOB, 0, 0, 0, 2);
            // iskry
            for (int i = 0; i < 5; i++) {
                float[] q = around(i * 3 + 1, 15, 6);
                px(PLAIN).glow().box(q[0], (i % 3) * 1.5f - 1.5f, q[1], q[0] + 0.5f, (i % 3) * 1.5f - 1, q[1] + 0.5f, l).emit(s, Anim.BOB, 0, 0, 0, 2.6f);
            }
            s.pop();
        });
        add("horns", "crowns", Slot.HEAD, 0xFFB4122B, (s, c) -> s.both(() -> {
            px(LEATHER).box(1.5f, 8, -3, 5, 9, 0.5f, 0xFF2A1E26).corners(1.5f, 8, -3, 5, 9, 0.5f, 1).emit(s);
            horn(s, 3.2f, 8.8f, -1.2f, -14, -42, 13, 1.5f, new float[]{1.5f, 1.25f, 1, 1, 0.75f, 0.5f, 0.25f}, sh(c, 0.60f), sh(c, 1.35f));
        }));
        add("catears", "crowns", Slot.HEAD, 0xFF2F2F3A, (s, c) -> {
            int pk = 0xFFFF9DBB, d = sh(c, 0.75f);
            px(CLOTH).box(-5, 9, -0.5f, 5, 9.5f, 0.5f, d).both(4.5f, 5, -0.5f, 5, 9, 0.5f, d).emit(s);
            for (int k = -1; k <= 1; k += 2) {
                Voxel e = px(FUR);
                e.key('k', c).key('d', d).key('p', pk).key('q', sh(pk, 0.82f)).key('w', 0xFFFFE3EC);
                e.front(-2, 4.5f, 0, "...kk...", "...kk...", "..kkkk..", "..kkkk..", ".kkkkkk.", ".kkkkkk.", "kkkkkkkk", "kkkkkkkk", "kkkkkkkk");
                e.front(-2, 4.5f, -0.5f, "...kk...", "...kk...", "..kppk..", "..kppk..", ".kppppk.", ".kppppk.", "kkqppqkk", "kkqwwqkk", "kkwwwwkk").front(-1.5f, 2.5f, 0.5f, "..kk..", ".kkkk.", ".kkkk.", "kkkkkk", "kkkkkk");
                s.push().scale(k, 1, 1);
                put(s, 3, 9.2f, 0, -5, 8, -14, e);
                s.pop();
            }
            // dzwoneczek
            px(METAL).box(4.5f, 7.5f, -1.5f, 5.5f, 8.5f, -0.5f, GOLD).box(5, 7.5f, -1.5f, 5.5f, 8, -1, INK).emit(s);
        });
    }

    // ── okulary ──

    /** Drobna siatka: piksel 0,25 – okulary, biżuteria, buty. */
    private static Voxel fine(int tile) {
        return new Voxel(0.25f, tile);
    }

    /** Kształt (true = w środku) w pikselach postaci. */
    private interface In {
        boolean at(float x, float y);
    }

    /** Kolor w punkcie w pikselach postaci; 0 = nic. */
    private interface Tone {
        int at(float x, float y, float z);
    }

    /** Współrzędna środka komórki siatki 0,25. */
    private static float q(int i) {
        return (i + 0.5f) * 0.25f;
    }

    /** Szkło w oprawce: środek (±cx, cy), obrys {@code in}, grubość oprawki {@code t}; po skosie biegną dwa odblaski. */
    private static void lenses(Shape3D s, float cx, float cy, In in, float t, int tile, int frame, int top, int bottom) {
        Voxel v = fine(tile);
        for (int k = -1; k <= 1; k += 2) {
            float ox = cx * k;
            int kk = k;
            v.box(ox - 3, cy - 3, -5.25f, ox + 3, cy + 3, -4.75f, (x, y, z) -> {
                float X = (q(x) - ox) * kk, Y = q(y) - cy;
                if (!in.at(X, Y)) return 0;
                for (int a = 0; a < 8; a++) if (!in.at(X + t * (float) Math.cos(a * Math.PI / 4), Y + t * (float) Math.sin(a * Math.PI / 4))) return frame;
                return 0;
            });
        }
        v.emit(s);
        Voxel g = fine(PLAIN);
        for (int k = -1; k <= 1; k += 2) {
            float ox = cx * k;
            int kk = k;
            g.box(ox - 3, cy - 3, -5, ox + 3, cy + 3, -4.75f, (x, y, z) -> {
                float X = q(x) - ox, Y = q(y) - cy;
                if (!in.at(X * kk, Y)) return 0;
                // pod oprawką szkła nie ma, żeby krawędzie nie migotały
                for (int a = 0; a < 8; a++) if (!in.at(X * kk + t * (float) Math.cos(a * Math.PI / 4), Y + t * (float) Math.sin(a * Math.PI / 4))) return 0;
                float d = X - Y + 1.1f;
                return mix(mix(bottom, top, Math.max(0, Math.min(1, Y / 3 + 0.5f))), WHITE, d > 0 && d < 0.5f ? 0.62f : d > 0.8f && d < 1.05f ? 0.35f : 0);
            });
        }
        g.emit(s);
    }

    /** Mostek i zauszniki z zagięciem za uchem. */
    private static void arms(Shape3D s, int tile, float y, float bridge, int c) {
        Voxel v = fine(tile);
        v.box(-bridge, y - 0.25f, -5.25f, bridge, y + 0.25f, -4.75f, c).both(4.25f, y - 0.25f, -5.25f, 5, y + 0.25f, -4.75f, c).both(4.75f, y - 0.25f, -4.75f, 5, y + 0.25f, 1.5f, c).both(4.75f, y - 1.25f, 1, 5, y - 0.25f, 1.5f, sh(c, 0.85f));
        v.solid(METAL).both(4.75f, y - 0.25f, -4.5f, 5.25f, y + 0.25f, -4, SILVER).emit(s);
    }

    private static boolean star(float x, float y, float R, float r) {
        double a = Math.atan2(x, y), w = Math.PI / 5, m = Math.abs(a - Math.round(a / (2 * w)) * 2 * w);
        // odcinek od ramienia do wcięcia
        double d = Math.hypot(x, y), px = d * Math.cos(m), py = d * Math.sin(m), ix = r * Math.cos(w), iy = r * Math.sin(w);
        return (R - px) * iy - py * (R - ix) > 0;
    }

    private static void faces() {
        add("shades", "face", Slot.FACE, 0xFF24242E, (s, c) -> {
            lenses(s, 2.35f, 3.6f, (x, y) -> Math.abs(y) < 1.3f && Math.abs(x) < 1.75f + y * 0.16f && !(y < -0.9f && Math.abs(x) > 1.3f), 0.3f, CLOTH, c, 0xFF07080D, 0xFF2C3350);
            Voxel v = fine(CLOTH);
            // gruba górna krawędź
            v.box(-4.75f, 4.5f, -5.5f, 4.75f, 5, -4.75f, c).both(4.25f, 4.5f, -5.5f, 4.75f, 4.75f, -5.25f, SILVER).emit(s);
            arms(s, CLOTH, 4.7f, 0.75f, c);
        });
        add("aviators", "face", Slot.FACE, 0xFFE8B23C, (s, c) -> {
            lenses(s, 2.3f, 3.5f, (x, y) -> y > 0 ? y < 1.3f && Math.abs(x) < 1.95f - (y > 1 ? 0.35f : 0) : (x - 0.15f) * (x - 0.15f) / 3.6f + y * y / 3.2f < 1, 0.28f, METAL, c, 0xFF3A2412, 0xFFB9762E);
            arms(s, METAL, 4.6f, 0.9f, c);
            fine(METAL).box(-0.6f, 3.75f, -5.25f, 0.6f, 4, -4.75f, c).emit(s);
        });
        add("hearts", "face", Slot.FACE, 0xFFFF3E86, (s, c) -> {
            lenses(s, 2.35f, 3.5f, (x, y) -> {
                float X = x / 1.62f, Y = (y + 0.12f) / 1.62f, a = X * X + Y * Y - 1;
                return a * a * a - X * X * Y * Y * Y < 0;
            }, 0.34f, CLOTH, c, mix(c, INK, 0.62f), mix(c, 0xFFFFC0D8, 0.35f));
            arms(s, CLOTH, 4.1f, 0.75f, c);
        });
        add("pixel", "face", Slot.FACE, 0xFF15151B, (s, c) -> {
            Voxel v = px(PLAIN);
            String[] a = {"kkkkkkkkkkkkkkkkkkkk", ".kwkwkkkk..kwkwkkkk.", ".kkwkwkkk..kkwkwkkk.", "..kkwkkk....kkwkkk..", "...kkkk......kkkk..."};
            v.key('k', c).key('w', WHITE).front(-5, 5, -5.5f, a).key('w', c).front(-5, 5, -5, a).both(4.5f, 4.5f, -4.5f, 5, 5, 1.5f, c).both(4.5f, 4, 1, 5, 4.5f, 1.5f, c).emit(s);
        });
        add("glasses3d", "face", Slot.FACE, 0xFFF4F4F6, (s, c) -> {
            Voxel v = fine(CLOTH);
            v.box(-5, 2, -5.25f, 5, 5.25f, -4.75f, (x, y, z) -> {
                float X = Math.abs(q(x)), Y = q(y);
                if (X < 0.9f && Y < 2.9f - X * 0.4f || X > 3.3f && X < 1.35f || X < 0.9f && Y > 4.9f) return 0;
                if (X > 0.9f && X < 3.9f && Y > 2.6f && Y < 4.6f) return 0;
                return c;
            });
            v.solid(PLAIN).box(-4, 2.5f, -5, 4, 4.75f, -4.75f, (x, y, z) -> {
                float X = Math.abs(q(x)), Y = q(y), d = (q(x) < 0 ? X - 2.4f : 2.4f - X) * -1 - Y + 4.1f;
                if (X < 0.9f || X > 3.9f || Y < 2.6f || Y > 4.6f) return 0;
                int g = q(x) < 0 ? 0xFFE3202F : 0xFF19B9E6;
                return d > 0 && d < 0.5f ? mix(g, WHITE, 0.55f) : mix(sh(g, 0.72f), g, (Y - 2.6f) / 2);
            });
            v.solid(CLOTH).both(4.75f, 3.5f, -4.75f, 5, 5, 0.5f, c).both(4.75f, 3, 0.5f, 5, 4.5f, 1.5f, c).both(5, 4, -4, 5.25f, 4.25f, -1, 0xFFE3202F).both(5, 3.75f, -4, 5.25f, 4, -1.5f, 0xFF19B9E6).emit(s);
        });
        add("ski", "face", Slot.FACE, 0xFFFF7A2B, (s, c) -> {
            In in = (x, y) -> Math.abs(x) < 4.4f && Math.abs(y) < 1.75f && Math.abs(x) + Math.abs(y) < 5.6f && !(y < -1.1f + (0.9f - Math.abs(x)) * 0.5f && Math.abs(x) < 1.2f);
            Voxel v = fine(CLOTH);
            v.box(-4.5f, 2, -6, 4.5f, 6, -4.5f, (x, y, z) -> {
                float X = q(x), Y = q(y) - 3.9f;
                if (!in.at(X, Y)) return 0;
                boolean rim = !in.at(X + 0.45f, Y) || !in.at(X - 0.45f, Y) || !in.at(X, Y + 0.45f) || !in.at(X, Y - 0.45f);
                if (rim) return z >= -20 ? 0xFF24242E : c;
                float d = X - Y * 1.2f;
                int g = mix(mix(0xFF23C4FF, 0xFFB23BE8, Math.max(0, Math.min(1, X / 8 + 0.5f))), 0xFFFFA63D, Math.max(0, Math.min(1, -Y / 3.2f + 0.15f)));
                return z != -23 ? 0 : d > -2.6f && d < -1.7f || d > -1.3f && d < -1 || d > 2.4f && d < 2.7f ? mix(g, WHITE, 0.7f) : g;
            });
            // pasek z paskami i sprzączką
            v.ring(-5, 3, -5, 5, 4.75f, 5, (x, y, z) -> z < -18 ? 0 : y == 14 || y == 16 ? c : 0xFF24242E).both(5, 2.75f, -3.5f, 5.25f, 5, -2.5f, 0xFF4A4A5C).emit(s);
        });
        add("monocle", "face", Slot.FACE, 0xFFF0B93A, (s, c) -> {
            Voxel v = fine(METAL);
            v.box(0, 1.5f, -5.25f, 4.5f, 6, -4.75f, (x, y, z) -> {
                double d = Math.hypot(q(x) - 2.1f, q(y) - 3.6f);
                return d < 1.85 && d > 1.4 ? c : 0;
            }).glass().box(0.5f, 2, -5, 3.75f, 5.25f, -4.75f, (x, y, z) -> {
                float X = q(x) - 2.1f, Y = q(y) - 3.6f, d = X - Y + 0.8f;
                return Math.hypot(X, Y) > 1.4 ? 0 : d > 0 && d < 0.5f ? 0xD0FFFFFF : 0x58BFE8FF;
            }).emit(s);
            // łańcuszek zwisa łukiem
            Voxel l = fine(PLAIN);
            for (int i = 0; i < 16; i++) {
                float t = i / 15f, x = 3.9f + 0.75f * (float) Math.sin(t * 2.4f), y = 3.3f - t * 4.2f;
                l.box(x, y, -5, x + 0.25f, y + 0.25f, -4.75f, (i & 1) == 0 ? sh(c, 1.35f) : sh(c, 0.75f));
            }
            l.emit(s);
            Voxel m = fine(LEATHER);
            m.box(-4, 0, -5.5f, 4, 3, -4.75f, (x, y, z) -> {
                float X = Math.abs(q(x)), Y = q(y), mid = X < 1.8f ? 1.75f - X * X * 0.16f : 1.23f + (X - 1.8f) * (X - 1.8f) * 0.5f, w = X < 0.2f ? 0.2f : X < 1.4f ? 0.48f : 0.48f - (X - 1.4f) * 0.17f;
                if (X > 3.7f || Math.abs(Y - mid) > w || z < -21 && X > 1.9f) return 0;
                return ((int) (X * 4 + (Y - mid) * 5 + 20) & 1) == 0 ? 0xFF4A2D1A : 0xFF5E3B22;
            }).emit(s);
        });
        add("cyber", "face", Slot.FACE, 0xFF20E3FF, (s, c) -> {
            int d = 0xFF2B2E3B, e = 0xFF434962;
            Voxel v = fine(METAL);
            v.box(-5, 2.25f, -5.25f, 5, 5.5f, -4.75f, (x, y, z) -> {
                float X = Math.abs(q(x)), Y = q(y);
                return Y < 2.75f && X < 1 || Y > 5.25f && X > 3.5f ? 0 : d;
            }).both(4.75f, 2.5f, -4.75f, 5, 5.25f, -1, d).both(5, 2.5f, -3.5f, 5.75f, 5.25f, -0.5f, e).both(5.75f, 3, -3, 6, 4.75f, -1, d).both(4.75f, 3.5f, -0.5f, 5, 4.5f, 5, INK).box(-5, 3.5f, 4.75f, 5, 4.5f, 5, INK);
            for (int k = 0; k < 3; k++) v.both(5.5f, 3 + k * 0.75f, -0.5f, 5.75f, 3.25f + k * 0.75f, 0, INK);
            v.both(4.25f, 5.25f, -5.5f, 5.25f, 5.75f, -3.5f, e).both(5, 5.25f, -2, 5.25f, 7, -1.75f, STEEL).emit(s);
            Voxel g = fine(PLAIN).glow();
            g.box(-4.5f, 2.75f, -5.5f, 4.5f, 5, -5.25f, (x, y, z) -> {
                float X = q(x), Y = q(y), a = Math.abs(X);
                if (a < 0.9f && Y < 3.1f + (0.9f - a) * 0.3f || a > 4.2f && (Y < 3 || Y > 4.75f)) return 0;
                float w = X - Y * 0.8f;
                int m = (y & 1) == 0 ? sh(c, 0.82f) : c;
                // napisy HUD i celownik
                if (X > 1.6f && X < 3.2f && Y > 3.4f && Y < 4.6f && (Math.abs(X - 2.4f) < 0.13f || Math.abs(Y - 4) < 0.13f || Math.abs(X - 2.4f) > 0.62f && Math.abs(Y - 4) > 0.36f)) return mix(c, WHITE, 0.85f);
                return w > -6 && w < -5 || w > -4.6f && w < -4.3f ? mix(c, WHITE, 0.6f) : m;
            }).both(6, 3.5f, -2.5f, 6.25f, 4.25f, -1.5f, c).both(5, 7, -2, 5.25f, 7.25f, -1.75f, 0xFFFF3050).emit(s);
        });
        add("stars", "face", Slot.FACE, 0xFFFFC928, (s, c) -> {
            lenses(s, 2.45f, 3.6f, (x, y) -> star(x, y + 0.05f, 2.45f, 1.2f), 0.36f, METAL, c, 0xFF2B1846, 0xFF8A4BD0);
            arms(s, METAL, 4.3f, 0.6f, c);
        });
    }

    // ── szyja ──

    private static void necks() {
        add("chain", "neck", Slot.NECK, 0xFFFFC22E, (s, c) -> {
            int d = sh(c, 0.72f), l = sh(c, 1.4f);
            for (int k = -1; k <= 1; k += 2) {
                s.push().scale(k, 1, 1);
                for (int i = 0; i < 9; i++) {
                    // ogniwa po krzywej: co drugie bokiem
                    float t = i / 8f, x = 3.6f * (float) Math.cos(t * 1.42f), y = -0.2f - 4.1f * (float) Math.pow(t, 0.85f), dx = 3.6f * 1.42f * (float) Math.sin(t * 1.42f) + 0.6f;
                    Voxel v = fine(METAL);
                    if ((i & 1) == 0) v.box(-0.5f, -0.5f, 0, 0.5f, 0.75f, 0.25f, c).cut(-0.25f, -0.25f, 0, 0.25f, 0.5f, 0.25f);
                    else v.box(-0.25f, -0.5f, -0.25f, 0.25f, 0.75f, 0.5f, d).cut(-0.25f, -0.25f, 0, 0.25f, 0.5f, 0.25f);
                    put(s, x, y, -2.8f, 0, 0, -(float) Math.toDegrees(Math.atan2(dx, 4.6f)), v);
                }
                s.pop();
            }
            fine(METAL).box(-4, -0.5f, 2.5f, 4, 0, 2.75f, (x, y, z) -> (Math.floorDiv(x, 2) & 1) == 0 ? c : d).both(3.75f, -0.5f, -2.5f, 4, 0, 2.5f, c).emit(s);
            // medalion z literą N wysadzaną diamentami
            Voxel m = fine(METAL);
            m.box(-0.5f, 2, 0, 0.5f, 2.75f, 0.5f, l).cut(-0.25f, 2.25f, 0, 0.25f, 2.5f, 0.5f);
            m.box(-2.5f, -2.5f, 0, 2.5f, 2.5f, 0.5f, (x, y, z) -> Math.hypot(q(x), q(y)) < 2.15 ? sh(c, 0.82f) : 0);
            m.box(-2.5f, -2.5f, -0.25f, 2.5f, 2.5f, 0, (x, y, z) -> {
                double r = Math.hypot(q(x), q(y));
                return r < 2.15 && r > 1.65 ? Math.floorMod(x + y, 3) == 0 ? l : c : 0;
            });
            m.solid(PLAIN).key('w', 0xFFE9FFFD).front(-0.75f, 0.625f, -0.25f, N).paint(-1, -1, -0.25f, 1, 1, 0, (x, y, z) -> ((x + y) & 1) == 0 ? 0xFFB9F7F0 : 0);
            put(s, 0, -6.6f, -3, 0, 0, 0, m);
        });
        add("scarf", "neck", Slot.NECK, 0xFFC4303F, (s, c) -> {
            int w = 0xFFF3EADC, d = sh(c, 0.72f);
            Voxel.Paint p = (x, y, z) -> {
                int a = Math.floorMod(along(x, z) + 40, 8);
                return a == 0 || a == 2 ? w : a == 1 ? d : c;
            };
            // dwa zwoje, górny lekko przekrzywiony
            put(s, 0, -1.6f, -0.2f, 3, 0, -2, px(KNIT).layer(5, 0, 1.5f, 2, p));
            put(s, 0, -0.4f, -0.2f, -4, 0, 5, px(KNIT).layer(5.5f, 0, 1.5f, 2, (x, y, z) -> Math.max(mid(x), mid(z)) < 9 ? 0 : p.at(x + 3, y, z)));
            Voxel.Paint t = (x, y, z) -> {
                int a = Math.floorMod(y, 7);
                return a == 0 || a == 2 ? w : a == 1 ? d : c;
            };
            for (int k = 0; k < 2; k++) {
                float L = k == 0 ? 8 : 6;
                Voxel v = px(KNIT);
                v.box(-1.5f, -L, 0, 1.5f, 0, 0.5f, t).box(-1.5f, -L - 1, 0, 1.5f, -L, 0.5f, (x, y, z) -> (x & 1) == 0 ? w : 0);
                put(s, k == 0 ? 2.6f : 1.2f, -1, k == 0 ? -5.2f : -4.6f, -17, 0, k == 0 ? 7 : -8, v);
            }
            put(s, 1.9f, -0.9f, -5.2f, -8, 0, 12, px(KNIT).box(-1.5f, -1.5f, -0.5f, 1.5f, 1, 0.5f, sh(c, 1.1f)).corners(-1.5f, -1.5f, -0.5f, 1.5f, 1, 0.5f, 0));
        });
        add("bowtie", "neck", Slot.NECK, 0xFFD01F3C, (s, c) -> {
            int d = sh(c, 0.7f);
            for (int k = -1; k <= 1; k += 2) {
                Voxel v = fine(CLOTH);
                v.box(0, -2, -0.5f, 3.5f, 2, 0.5f, (x, y, z) -> {
                    float X = q(x), Y = q(y), h = 0.62f + X * 0.36f - (X > 3.1f ? 0.25f : 0);
                    if (Math.abs(Y) > h) return 0;
                    // zakładki przy węźle, lamówka i groszki
                    if (X < 1.5f && Math.abs(Math.abs(Y) - 0.4f - X * 0.1f) < 0.13f) return d;
                    if (Math.abs(Y) > h - 0.26f || X > 3.2f) return d;
                    int a = Math.floorDiv(x, 2), b = Math.floorDiv(y + 1, 2);
                    return X > 1.4f && Math.floorMod(a + b, 2) == 0 && Math.floorMod(x, 2) == 0 && Math.floorMod(y + 1, 2) == 0 ? WHITE : c;
                });
                s.push().scale(k, 1, 1);
                put(s, 0.4f, -1.7f, -2.9f, 0, 14, 3, v);
                s.pop();
            }
            put(s, 0, -1.7f, -3.2f, 0, 0, 0, fine(CLOTH).box(-0.75f, -0.75f, -0.5f, 0.75f, 0.75f, 0.5f, (x, y, z) -> x == 0 ? d : sh(c, 1.08f)));
        });
    }

    // ── ręce ──

    /** Płomień: kropla ze szpicem, od czerwieni po jasny środek. */
    private static void flame(Shape3D s, float x, float y, float z, float R, float h, float leanX, float leanZ, int lo, int mid, int hi) {
        s.part(Mat.GLOW, Anim.FLICKER, x, y, z, 7 + hash(Math.round(x * 9), Math.round(z * 9)) * 5);
        s.push().move(x, y, z);
        s.loft(10, 2, r(0, R * 0.45f, 2).c(hi), r(h * 0.22f, R, 2).at(leanX * 0.1f, leanZ * 0.1f).c(hi), r(h * 0.55f, R * 0.62f, 2).at(leanX * 0.5f, leanZ * 0.5f).c(mid),
                r(h * 0.82f, R * 0.24f, 2).at(leanX * 0.5f, leanZ * 0.5f).c(lo), r(h, 0, 2).at(leanX, leanZ).c(lo));
        s.pop();
    }

    private static void hands() {
        add("watch", "hands", Slot.HANDS, 0xFFFFC531, (s, c) -> {
            int d = sh(c, 0.68f), l = sh(c, 1.45f);
            Voxel v = fine(METAL);
            // bransoleta z ogniw
            v.ring(-2.5f, 2.75f, -2.5f, 2.5f, 4.75f, 2.5f, (x, y, z) -> {
                int a = Math.floorMod(along(x, z), 4), r = y - 11;
                return a == 0 ? d : r >= 2 && r < 6 ? l : c;
            });
            v.box(2.5f, 1.5f, -2.5f, 3, 6, 2.5f, (x, y, z) -> Math.hypot(q(y) - 3.75f, q(z)) < 2.25 ? c : 0).box(2.5f, 3.5f, 2.25f, 3, 4, 2.75f, l);
            v.box(3, 1.5f, -2.5f, 3.25f, 6, 2.5f, (x, y, z) -> {
                double r = Math.hypot(q(y) - 3.75f, q(z));
                return r < 2.25 && r > 1.62 ? c : 0;
            });
            v.solid(PLAIN).box(3, 1.5f, -2.5f, 3.25f, 6, 2.5f, (x, y, z) -> {
                float Y = q(y) - 3.75f, Z = q(z);
                double r = Math.hypot(Y, Z), a = Math.atan2(Z, Y);
                if (r >= 2.25) return 0;
                // diamenty na kopercie, tarcza, kreski godzin i wskazówki
                if (r > 1.62) return r > 1.8 && r < 2.15 && Math.floorMod(Math.round(a / Math.PI * 9), 2) == 0 ? 0xFFEFFFFF : 0;
                if (Math.abs(Z) < 0.13f && Y > -0.2f && Y < 1.3f || Math.abs(Z - Y * -0.9f) < 0.17f && Z > 0 && Z < 0.95f) return WHITE;
                if (Math.abs(Y) < 0.13f && Z < 0 && Z > -1.2f) return GEM_RED;
                if (r > 1.25 && (Math.abs(Y) < 0.13f || Math.abs(Z) < 0.13f)) return l;
                return mix(0xFF101A3A, 0xFF2D4A94, (float) (0.5 + Y / 3.2));
            }).emit(s);
        });
        add("beads", "hands", Slot.HANDS, 0xFF1FC7B6, (s, c) -> {
            int[][] p = {{0xFF9A6636, 0xFF7A4C26, 0xFFB98350}, {INK, 0xFF33333F, c}, {c, WHITE, c, GOLD}};
            for (int k = 0; k < 3; k++) {
                float y = 4.6f - k * 1.35f;
                for (int i = 0; i < 16; i++) {
                    float[] o = around(i, 16, 2.65f);
                    int m = p[k][i % p[k].length];
                    put(s, o[0], y + (i % 2 == 0 ? 0.06f : -0.06f), o[1], 0, o[2], 0, px(k == 0 ? LEATHER : PLAIN).box(-0.5f, -0.5f, -0.5f, 0.5f, 0.5f, 0.5f, m));
                }
            }
            put(s, 3, 1.3f, 0, 0, -90, 0, fine(METAL).box(-0.25f, -0.25f, 0, 0.25f, 0.5f, 0.25f, GOLD).box(-1.25f, -2.5f, -0.25f, 1.25f, 0, 0.25f, (x, y, z) -> star(q(x), q(y) + 1.2f, 1.25f, 0.6f) ? GOLD : 0));
        });
        add("spikes", "hands", Slot.HANDS, 0xFF2C2A36, (s, c) -> {
            Voxel v = fine(LEATHER);
            v.ring(-2.5f, 1.5f, -2.5f, 2.5f, 5.25f, 2.5f, (x, y, z) -> y == 6 || y == 20 ? sh(c, 0.7f) : (y == 7 || y == 19) && (along(x, z) & 1) == 0 ? 0xFF8A8798 : c).emit(s);
            for (int r = 0; r < 2; r++) {
                for (int i = 0; i < 12; i++) {
                    int side = i / 3;
                    float a = (i % 3 - 1) * 1.55f;
                    s.push().rot(0, side * 90, 0);
                    put(s, a, r == 0 ? 2.65f : 4.15f, -2.5f, 0, 0, 0, fine(METAL).box(-0.5f, -0.5f, -0.25f, 0.5f, 0.5f, 0, STEEL).box(-0.25f, -0.25f, -0.75f, 0.25f, 0.25f, -0.25f, SILVER).box(-0.125f, 0, -1.25f, 0.125f, 0.25f, -0.75f, WHITE));
                    s.pop();
                }
            }
            put(s, 2.5f, 3.4f, 0, 0, 0, 0, fine(METAL).box(0, -1.25f, -0.25f, 0.25f, 1.25f, 0.25f, GOLD));
        });
        add("boxing", "hands", Slot.HANDS, 0xFFD81F33, (s, c) -> {
            int d = sh(c, 0.74f);
            Voxel v = px(LEATHER);
            v.box(-3, -1.5f, -3.5f, 3, 3, 3.5f, c).corners(-3, -1.5f, -3.5f, 3, 3, 3.5f, 2).box(-3.5f, -0.5f, -2.5f, 3.5f, 2.5f, 2.5f, c).box(-2.5f, -0.5f, -4, 2.5f, 2, 4, c).cut(-3, -1.5f, -3.5f, 3, -1, -2.5f).cut(-3, -1.5f, 2.5f, 3, -1, 3.5f);
            // szew i odblask
            v.paint(-3.5f, -1.5f, -4, 3.5f, 3, 4, (x, y, z) -> z == 0 && x > 0 && y < 2 ? d : 0).key('w', mix(c, WHITE, 0.55f)).front(-2, 1.5f, -4, "www", "w");
            v.solid(CLOTH).layer(3, 3, 6, 1, (x, y, z) -> y == 6 || y == 11 ? 0xFFD9D9E0 : y == 8 || y == 9 ? c : WHITE).cut(-2.5f, 3, -2.5f, 2.5f, 6, 2.5f).emit(s);
            put(s, -3.2f, 0.6f, -2.2f, 16, 0, -10, px(LEATHER).box(-0.5f, -1, -1, 1, 2.5f, 1, sh(c, 0.92f)).corners(-0.5f, -1, -1, 1, 2.5f, 1, 0));
            put(s, 3.6f, 1, 0, 0, -90, 0, fine(METAL).box(-1.75f, -1.75f, 0, 1.75f, 1.75f, 0.25f, (x, y, z) -> star(q(x), q(y), 1.7f, 0.78f) ? GOLD : 0));
            // sznurowanie
            for (int k = 0; k < 3; k++) put(s, -3.1f, 3.6f + k * 0.8f, 0, 0, 90, k % 2 == 0 ? 14 : -14, fine(CLOTH).box(-1, 0, -0.25f, 1, 0.25f, 0, 0xFF4A4A58));
        });
        add("runes", "hands", Slot.HANDS, 0xFF9B6BFF, (s, c) -> {
            int hi = mix(c, WHITE, 0.6f);
            String[][] g = {{"w...w", "ww.ww", "w.w.w", "w...w", "w...w"}, {"..w..", ".www.", "w.w.w", "..w..", "..w.."}, {"www..", "w..w.", "www..", "w.w..", "w..w."}, {"w....", "www..", "w..w.", "www..", "w...."}, {"..w..", ".w.w.", "w...w", ".w.w.", "w...w"}, {"w..w.", "w.ww.", "ww.w.", "w..w.", "w..w."}};
            // dwa pierścienie krążą w przeciwne strony, między nimi znaki
            for (int k = 0; k < 2; k++) {
                Voxel v = fine(PLAIN).glow();
                float R = k == 0 ? 3.5f : 3.75f;
                v.layer(R, 0, 0.5f, 5, (x, y, z) -> {
                    int m = Math.max(mid(x), mid(z)), e = Math.round(R * 4) - 1;
                    return m == e || mid(x) + mid(z) >= 2 * e - 6 ? c : m == e - 1 && Math.floorMod(along(x, z), 5) == 0 ? hi : 0;
                });
                s.push().move(0, k == 0 ? 1 : 5, 0).rot(k == 0 ? 5 : -5, 0, k == 0 ? 4 : -4);
                v.emit(s, Anim.SPIN, 0, 0, 0, k == 0 ? 0.9f : -0.7f);
                s.pop();
            }
            for (int i = 0; i < 8; i++) {
                float[] o = around(i, 8, 3.3f);
                s.push().move(o[0], 2.2f, o[1]).rot(0, o[2], 0);
                Voxel v = new Voxel(0.35f, PLAIN).glow().key('w', hi).front(-0.875f, 1.75f, 0, g[i % g.length]);
                float a = (float) Math.toRadians(o[2]);
                // oś obrotu w środku ręki, w układzie tej części
                v.emit(s, Anim.SPIN, -(o[0] * (float) Math.cos(a) - o[1] * (float) Math.sin(a)), 0, -(o[0] * (float) Math.sin(a) + o[1] * (float) Math.cos(a)), 0.5f);
                s.pop();
            }
            s.push().move(4, 8, 0);
            fine(PLAIN).glow().box(-0.5f, -0.75f, -0.5f, 0.5f, 0.75f, 0.5f, c).box(-0.25f, -1.25f, -0.25f, 0.25f, 1.25f, 0.25f, hi).emit(s, Anim.BOB, 0, 0, 0, 2.4f);
            s.pop();
        });
        add("gauntlet", "hands", Slot.HANDS, 0xFFA9B1C2, (s, c) -> {
            int d = sh(c, 0.7f);
            Voxel v = px(METAL);
            v.box(-2.5f, -0.5f, -2.5f, 2.5f, 1.5f, 2.5f, (x, y, z) -> (x == -5 || x == 4) && Math.floorMod(z, 3) == 1 ? d : c);
            // zachodzące na siebie blachy
            for (int k = 0; k < 3; k++) v.layer(3, 1.5f + k * 1.5f, 2.5f + k * 1.5f, 1, c).layer(2.5f, 2.5f + k * 1.5f, 3 + k * 1.5f, 0, d);
            v.cut(-2, 1, -2, 2, 9, 2).emit(s);
            // rozchylony mankiet ze złotą lamówką
            for (int i = 0; i < 4; i++) {
                s.push().rot(0, i * 90, 0);
                put(s, 0, 5.5f, -2.6f, -13, 0, 0, px(METAL).box(-3, 0, -0.5f, 3, 2.5f, 0, c).box(-3, 2.5f, -0.5f, 3, 3, 0, GOLD).box(-0.5f, 3, -0.5f, 0.5f, 3.5f, 0, GOLD).box(-3, 0, -0.5f, 3, 0.5f, 0, GOLD));
                s.pop();
            }
            for (int k = 0; k < 4; k++) put(s, 2.6f, 1.6f, -1.8f + k * 1.2f, 0, 0, -62, fine(METAL).box(-0.375f, 0, -0.375f, 0.375f, 0.5f, 0.375f, GOLD).box(-0.25f, 0.5f, -0.25f, 0.25f, 1.25f, 0.25f, SILVER));
            put(s, 3.2f, 6.9f, 0, 0, -90, 0, fine(METAL).box(-1.25f, -1.25f, -0.25f, 1.25f, 1.25f, 0, (x, y, z) -> mid(x) + mid(y) < 7 ? GOLD : 0).solid(PLAIN).box(-1, -1, -0.5f, 1, 1, -0.25f, (x, y, z) -> mid(x) + mid(y) > 4 ? 0 : x < 0 && y > 0 ? 0xFFFF8A98 : x > 1 || y < -2 ? 0xFFA01230 : GEM_RED));
        });
        add("flamehands", "hands", Slot.HANDS, 0xFF2F8BFF, (s, c) -> {
            int hi = mix(c, WHITE, 0.62f), mid = mix(c, 0xFF5FD9FF, 0.4f);
            double tau = (float) (Math.PI * 2);
            s.mat(Mat.GLASS).tile(PLAIN).loft(20, 2, r(-0.6f, 0, 3).c(c & 0x90FFFFFF), r(-0.5f, 2.3f, 5).c(c & 0x90FFFFFF), r(1.2f, 2.65f, 6).c(c & 0x80FFFFFF), r(3.2f, 2.55f, 7).c(c & 0x40FFFFFF), r(4.6f, 2.45f, 8).c(c & 0x05FFFFFF));
            for (int k = 0; k < 2; k++) {
                for (int i = 0; i < 9; i++) {
                    double a = tau * (i + k * 0.5f) / 9;
                    float[] q = superPoint(2.45f, 2.45f, 5, a);
                    float h = (k == 0 ? 3.6f : 2.6f) + 1.7f * hash(i, 11 + k);
                    flame(s, q[0], -0.6f + k * 1.9f, q[2], k == 0 ? 0.92f : 0.68f, h, q[0] * 0.22f, q[2] * 0.22f, sh(c, 0.8f), mid, hi);
                }
            }
            for (int i = 0; i < 6; i++) s.part(Mat.GLOW, Anim.FLICKER, 0, 4, 0, 5).col(mid).ball((hash(i, 1) - 0.5f) * 6, 5.4f + hash(i, 2) * 3, (hash(i, 3) - 0.5f) * 6, 0.2f, 0.26f, 0.2f, 7, 5);
        });
    }

    // ── buty ──

    /** But na drobnej siatce: podeszwa do 1 px, zaokrąglony schodkiem nosek, skos podbicia i cholewka do {@code top}; w środku pusty. */
    private static Voxel boot(int tile, float top, float toe, Tone t) {
        return fine(tile).at(0, -0.1f, 0).box(-2.5f, 0, -4.5f, 2.5f, top, 2.75f, (x, y, z) -> {
            float X = q(x), Y = q(y), Z = q(z), a = Math.abs(X), w = Z < -4.2f ? 1.5f : Z < -3.9f ? 2 : Z < -3.4f ? 2.25f : Z > 2.5f ? 1.9f : 2.5f;
            float h = Z > -2.5f ? top : Z < -3.5f ? toe - (Z < -4.2f ? 0.5f : 0) : toe + (Z + 3.5f) * 0.9f;
            if (a > w || Y > h || Y > 1 && a < 2 && Math.abs(Z) < 2) return 0;
            return t.at(X, Y, Z);
        });
    }

    /** Sznurówki na podbiciu: poziome i na krzyż, z oczkami. */
    private static void laces(Voxel v, float y0, float y1, int c, int eye) {
        for (float y = y0; y < y1; y += 0.75f) {
            v.box(-1, y, -2.75f, 1, y + 0.25f, -2.5f, c).box(-0.5f, y + 0.25f, -2.75f, 0.5f, y + 0.5f, -2.5f, c).both(1, y, -2.75f, 1.25f, y + 0.25f, -2.5f, eye);
        }
    }

    private static void feet() {
        add("sneakers", "feet", Slot.FEET, 0xFF2F6BFF, (s, c) -> {
            int g = 0xFFD5D8E2, d = sh(c, 0.75f);
            Voxel v = boot(CLOTH, 4.25f, 2.25f, (x, y, z) -> {
                float a = Math.abs(x);
                if (y < 0.25f) return Math.floorMod((int) Math.floor(z * 4), 3) == 0 ? sh(c, 0.6f) : c;
                if (y < 1) return y > 0.5f && y < 0.75f && z > -3 ? c : WHITE;
                if (z < -3.4f && y < 1.75f) return c;
                if (z > 1.75f || y > 3.75f) return y > 3.75f ? d : c;
                // trzy skośne pasy z boku
                float k = z + y * 0.55f;
                if (a > 2.2f && y > 1.25f && y < 3.5f && k > -1.5f && k < 2.1f) return Math.floorMod((int) Math.floor((k + 1.5f) * 4), 5) < 3 ? c : WHITE;
                return a > 2.2f && z < -1.9f ? g : WHITE;
            });
            v.box(-1, 3.5f, -2.75f, 1, 5, -2.25f, c).box(-0.5f, 4.25f, -3, 0.5f, 4.75f, -2.75f, WHITE);
            laces(v, 2.25f, 4, WHITE, d);
            v.box(-0.5f, 3.5f, 2.75f, 0.5f, 4.75f, 3, d).emit(s);
            for (int k = -1; k <= 1; k += 2) put(s, 0, 3.6f, -2.9f, 0, 0, k * -62, fine(CLOTH).box(-0.25f, 0, -0.25f, 0.25f, 1.25f, 0, WHITE).cut(0, 0.25f, -0.25f, 0.25f, 0.75f, 0));
        });
        add("hightops", "feet", Slot.FEET, 0xFFD42A36, (s, c) -> {
            int bl = 0xFF2456C8, g = 0xFFDEDEE4;
            Voxel v = boot(CLOTH, 6.5f, 2.25f, (x, y, z) -> {
                if (y < 1) return y < 0.25f ? 0xFF8A5A3A : y > 0.5f && y < 0.75f ? c : WHITE;
                if (z < -3.3f) return y < 1.25f ? g : WHITE;
                if (z > 2.2f && Math.abs(x) < 0.6f) return WHITE;
                // przeszycia
                if (Math.abs(x) > 2.2f && (Math.abs(z + 1.6f - (y - 1) * 0.12f) < 0.13f || Math.abs(y - 6.1f) < 0.13f) && ((int) Math.floor(y * 4) + (int) Math.floor(z * 4) & 1) == 0) return WHITE;
                return c;
            });
            v.box(-1, 6, -2.75f, 1, 7.25f, -2.25f, sh(c, 1.12f));
            laces(v, 2.5f, 6.25f, WHITE, SILVER);
            v.emit(s);
            put(s, 2.5f, 4.1f, 0.3f, 0, -90, 0, fine(CLOTH).box(-1.5f, -1.5f, -0.25f, 1.5f, 1.5f, 0, (x, y, z) -> {
                float X = q(x), Y = q(y);
                double r = Math.hypot(X, Y);
                return r > 1.5 ? 0 : star(X, Y, 1.12f, 0.52f) ? bl : r > 1.24 ? bl : WHITE;
            }));
            for (int k = -1; k <= 1; k += 2) put(s, 0, 6, -2.9f, 0, 0, k * -58, fine(CLOTH).box(-0.25f, 0, -0.25f, 0.25f, 1.5f, 0, WHITE).cut(0, 0.25f, -0.25f, 0.25f, 1, 0));
        });
        add("cowboyboots", "feet", Slot.FEET, 0xFF8A4F28, (s, c) -> {
            int l = mix(c, 0xFFFFE2A8, 0.55f), k0 = 0xFF2A1812, d = sh(c, 0.8f);
            Voxel v = boot(LEATHER, 8.5f, 2, (x, y, z) -> {
                float a = Math.abs(x);
                if (y > 7.4f + Math.abs(z) * 0.45f && a > 2 || y > 7.4f + a * 0.3f && a < 2 && z < 0) return 0;
                if (y < 1) return y < 0.5f && z > -1.2f && z < 0.75f ? 0 : y > 0.75f ? sh(k0, 1.2f) : k0;
                if (y > 7 + Math.abs(z) * 0.45f && a > 2) return l;
                // haft: przenikające się fale
                if (a > 2.2f && y > 2.9f) {
                    float t = (y - 2.9f) * 1.35f;
                    if (Math.abs(Math.abs(z) - Math.abs((float) Math.sin(t)) * 1.5f) < 0.15f) return l;
                }
                if (z < -2.2f && y > 2.9f && Math.abs(a - Math.abs((float) Math.sin((y - 2.9f) * 1.35f)) * 1.4f) < 0.15f) return l;
                if (z < -3.3f && Math.abs(z + 3.6f - a * 0.3f) < 0.13f) return l;
                return y < 1.5f ? d : c;
            });
            v.box(-1, 1, -5, 1, 1.75f, -4.5f, c).box(-1, 0.5f, -5, 1, 1, -4.5f, k0).emit(s);
            for (int k = -1; k <= 1; k += 2) put(s, k * 2.6f, 7.5f, 0, 0, 90, 0, fine(LEATHER).box(-0.5f, -0.75f, -0.25f, 0.5f, 1, 0.25f, d));
            // ostroga z kółkiem
            fine(METAL).at(0, -0.1f, 0).ring(-2.75f, 1.5f, -2, 2.75f, 2, 3, (x, y, z) -> z < -4 ? 0 : SILVER).box(-0.25f, 1.5f, 3, 0.25f, 2, 4, SILVER).emit(s);
            put(s, 0, 1.7f, 4.4f, 0, 90, 0, fine(METAL).box(-1.25f, -1.25f, -0.125f, 1.25f, 1.25f, 0.125f, (x, y, z) -> star(q(x), q(y), 1.25f, 0.55f) ? GOLD : 0));
        });
        add("hermes", "feet", Slot.FEET, 0xFFFFC43A, (s, c) -> {
            int d = sh(c, 0.7f);
            Voxel v = fine(METAL).at(0, -0.1f, 0);
            v.box(-2.5f, 0, -3.75f, 2.5f, 1, 2.5f, (x, y, z) -> q(z) < -3.4f && Math.abs(q(x)) > 1.9f ? 0 : y < 2 ? 0xFF7A4A26 : c);
            // rzemienie na krzyż wokół łydki
            v.ring(-2.5f, 1, -2.5f, 2.5f, 6.5f, 2.5f, (x, y, z) -> {
                int a = along(x, z), t = Math.floorMod(a + y, 10), u = Math.floorMod(a - y, 10);
                return y >= 24 || y < 5 ? c : t < 2 || u < 2 ? t < 2 && u < 2 ? sh(c, 1.4f) : c : 0;
            });
            v.ring(-2.5f, 1, -3.5f, 2.5f, 2, -2.25f, c).box(-0.25f, 1, -3.75f, 0.25f, 2.5f, -3.5f, d).layer(2.75f, 6, 6.75f, 1, (x, y, z) -> Math.max(mid(x), mid(z)) < 9 ? 0 : y == 25 ? 0xFFFFF0B0 : c);
            v.solid(PLAIN).box(-0.5f, 5.5f, -3, 0.5f, 6.75f, -2.5f, (x, y, z) -> y > 24 && x < 0 ? 0xFFC9FFF9 : DIAMOND).emit(s);
            // skrzydło: warstwy piór od najkrótszych
            for (int i = 0; i < 6; i++) {
                float L = i < 5 ? 3 + i * 0.9f : 5.5f;
                Voxel f = fine(FUR);
                f.box(-0.75f, 0, 0, 0.75f, L, 0.25f, (x, y, z) -> q(y) > L - 0.3f && mid(x) > 0 || q(y) > L - 0.6f && mid(x) > 1 ? 0 : q(y) > L - 1.1f ? 0xFFCFDDF8 : mid(x) == 2 ? 0xFFE4E9F5 : WHITE);
                s.push().move(2.95f + i * 0.09f, 4.6f, 1.2f).rot(0, -90, 0).rot(0, 0, 0);
                s.rot(0, 0, -(82 - i * 15));
                f.emit(s, Anim.FLAP, 0, 0, 0, 5);
                s.pop();
            }
            put(s, 2.7f, 4.6f, 1.1f, 0, 0, 0, fine(METAL).box(0, -0.75f, -0.75f, 0.75f, 0.75f, 0.75f, (x, y, z) -> mid(y) + mid(z) > 3 ? 0 : c));
        });
        add("rockets", "feet", Slot.FEET, 0xFFE4E7EE, (s, c) -> {
            int r = 0xFFE02D3C, d = 0xFF343848;
            Voxel v = boot(METAL, 5.5f, 2.25f, (x, y, z) -> {
                float a = Math.abs(x);
                if (y < 1) return y < 0.5f ? d : y > 0.75f ? 0xFFFFC62E : d;
                if (z < -3.3f) return r;
                if (y > 5) return r;
                // panele i nity
                if (a > 2.2f && (Math.abs(z + 1.4f) < 0.13f || Math.abs(y - 3.1f) < 0.13f)) return sh(c, 0.66f);
                if (a > 2.2f && Math.abs(y - 4.6f) < 0.13f && Math.floorMod((int) Math.floor(z * 4), 4) == 1) return sh(c, 0.5f);
                return c;
            });
            v.solid(PLAIN).box(-1.25f, 3, -2.75f, 1.25f, 4.25f, -2.5f, (x, y, z) -> mid(x) == 4 || y == 12 || y == 16 ? d : (x + y & 3) == 0 ? 0xFFC8FFF8 : 0xFF38C6D8).emit(s);
            // silnik przy kostce
            s.push().move(3.6f, 0, 1);
            Voxel e = fine(METAL);
            e.layer(1, 2.25f, 6, 2, (x, y, z) -> y == 12 || y == 21 ? r : c).layer(0.75f, 6, 6.75f, 1, r).layer(0.5f, 6.75f, 7.5f, 1, r).layer(0.25f, 7.5f, 8, 0, sh(r, 1.3f)).layer(0.75f, 1.5f, 2.25f, 1, d).layer(1, 1.25f, 1.5f, 2, 0xFF565C72);
            e.solid(PLAIN).box(0.75f, 4, -0.5f, 1.25f, 5, 0.5f, (x, y, z) -> z < 0 && y > 17 ? 0xFFD8FFFB : 0xFF38C6D8).emit(s);
            for (int i = 0; i < 3; i++) put(s, 0, 2, 0, 0, i * 90 + 180, 0, fine(METAL).box(1, 0, -0.125f, 1.75f, 1.5f, 0.125f, r).box(1.5f, -0.75f, -0.125f, 2, 0.75f, 0.125f, r));
            Voxel f = fine(PLAIN).glow();
            f.layer(0.75f, 0.75f, 1.25f, 1, 0xFFFFFBE0).layer(0.75f, 0.25f, 0.75f, 2, 0xFFFFD84A).layer(0.5f, -0.5f, 0.25f, 1, 0xFFFF9A2A).layer(0.25f, -1.25f, -0.5f, 0, 0xFFFF5A1E);
            f.emit(s, Anim.FLICKER, 0, 1.3f, 0, 14);
            s.pop();
        });
        add("bunny", "feet", Slot.FEET, 0xFFF9C4D6, (s, c) -> {
            int p = 0xFFFF86AC, d = sh(c, 0.88f);
            Voxel v = boot(FUR, 4, 3, (x, y, z) -> y < 0.5f ? sh(c, 0.7f) : y > 3.5f && z > -2.5f ? WHITE : z < -3.2f && Math.abs(x) < 1.1f && y < 1.75f ? WHITE : hash((int) (x * 4) * 3 + (int) (y * 4), (int) (z * 4)) < 0.12f ? d : c);
            v.solid(PLAIN).key('k', INK).key('w', WHITE).key('p', p).key('b', 0xFFFFA9C4);
            v.front(-1.5f, 2.5f, -4.75f, ".kk......kk.", "kwwk....kwwk", "kwkk....kwkk", "kkkk.pp.kkkk", ".kk..pp..kk.", "bb...ww...bb", "bb...ww...bb").emit(s);
            for (int k = -1; k <= 1; k += 2) {
                s.push().move(k * 1.1f, 2.6f, -3).rot(14, 0, k * -10);
                In ear = (x, y) -> Math.abs(x) < (y > 3.2f ? 0.5f : 0.75f) && y < 3.6f;
                fine(FUR).box(-0.75f, 0, -0.25f, 0.75f, 3.5f, 0.25f, (x, y, z) -> !ear.at(q(x), q(y)) ? 0 : z < 0 && mid(x) < 1 && y > 2 && y < 12 ? p : c).emit(s);
                // jedno ucho klapnięte
                if (k == 1) {
                    s.move(0, 3.4f, 0).rot(-105, 0, 0);
                    fine(FUR).box(-0.5f, 0, -0.25f, 0.5f, 1.5f, 0.25f, c).emit(s);
                } else fine(FUR).box(-0.5f, 3.5f, -0.25f, 0.5f, 4.5f, 0.25f, (x, y, z) -> y == 17 && mid(x) == 1 ? 0 : c).emit(s);
                s.pop();
            }
            px(FUR).ball(0, 2.3f, 3.3f, 1.2f, (x, y, z) -> WHITE).emit(s);
        });
        add("neonshoes", "feet", Slot.FEET, 0xFF19F0C8, (s, c) -> {
            int k = 0xFF22232E, e = 0xFF343648, hi = mix(c, WHITE, 0.6f);
            In bolt = (z, y) -> {
                // błyskawica
                float t = y - 2.4f;
                return t > 0 ? t < 1.4f && z > -0.5f + t * 0.45f && z < 0.4f + t * 0.45f : t > -1.3f && z > -0.1f + t * 0.45f - 0.1f && z < 0.75f + t * 0.45f - (t < -0.6f ? 0.45f : 0);
            };
            Voxel v = boot(CLOTH, 4.75f, 2.25f, (x, y, z) -> {
                if (y < 1) return y > 0.5f && y < 0.75f ? 0 : 0xFF15161E;
                return y > 4.4f || Math.abs(x) > 2.2f && (bolt.at(z, y) || z > 1.6f && y > 2 && y < 3.5f && Math.floorMod((int) (y * 4), 2) == 0) || z < -3.4f && y > 1.45f && y < 1.75f ? 0 : z < -3.2f ? e : k;
            });
            v.box(-1, 4, -2.75f, 1, 5.25f, -2.25f, e).emit(s);
            Voxel g = fine(PLAIN).glow().at(0, -0.1f, 0);
            g.box(-2.5f, 0, -4.5f, 2.5f, 5, 2.75f, (x, y, z) -> {
                float X = q(x), Y = q(y), Z = q(z), a = Math.abs(X), w = Z < -4.2f ? 1.5f : Z < -3.9f ? 2 : Z < -3.4f ? 2.25f : Z > 2.5f ? 1.9f : 2.5f;
                if (a > w) return 0;
                if (Y > 0.5f && Y < 0.75f) return c;
                if (Y > 4.4f && Y < 4.75f && Z > -2.5f && (a > 2 || Math.abs(Z) > 2)) return c;
                if (a > 2.2f && Y > 1 && Y < 4.4f && Z > -2.5f && bolt.at(Z, Y)) return hi;
                if (a > 2.2f && Z > 1.6f && Y > 2 && Y < 3.5f && Math.floorMod((int) (Y * 4), 2) == 0) return c;
                return Z < -3.4f && Y > 1.45f && Y < 1.75f ? c : 0;
            });
            laces(g, 2.25f, 4, hi, c);
            g.emit(s);
        });
    }
}
