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

    /** Model (z pamięci). {@code detail} (1 – panel, 0.5 – świat z bliska, 0.3 – z daleka) dotyczy tylko gładkiego płomienia; klocki są lekkie zawsze. */
    public static Shape3D shape(Piece p, int variant, float detail) {
        float d = p.id.equals("flamehands") ? detail : 1;
        return CACHE.computeIfAbsent(p.id + "|" + variant + "|" + d, k -> {
            Shape3D s = new Shape3D(d);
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
            case CLOTH -> 0.91f + 0.03f * step;
            case KNIT -> (a & 1) == 0 ? 0.96f + 0.02f * (step & 1) : 0.82f + 0.03f * (step & 1);
            case LEATHER -> 0.82f + 0.06f * step;
            case FUR -> 0.86f + 0.10f * hash(a, b / 2 + 91) + 0.04f * (step & 1);
            case STRAW -> ((a / 2 + b) & 1) == 0 ? 0.98f - 0.04f * (step & 1) : 0.83f + 0.03f * (step & 1);
            case METAL -> {
                // ukośny połysk jak na bloku złota
                int d = Math.floorMod(a + b, 8);
                yield d < 2 ? 1 : d == 2 ? 0.95f : 0.89f + 0.03f * (step & 1);
            }
            case ICE -> Math.floorMod(a + b * 2, 11) == 0 ? 1 : 0.87f + 0.04f * step;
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

    // ── czapki ──

    private static void hats() {
        add("cap", "hats", Slot.HEAD, 0xFF6A4BF2, (s, c) -> {
            Voxel v = new Voxel(1, CLOTH);
            int d = sh(c, 0.72f);
            v.box(-5, 6, -5, 5, 10, 5, c).box(-4, 10, -4, 4, 11, 4, c).box(-1, 11, -1, 1, 12, 1, d);
            v.box(-4, 6, -8, 4, 7, -5, d).corners(-4, 6, -8, 4, 7, 5, 1);
            // szwy, otwór z tyłu i naszywka
            v.paint(-5, 6, -5, 5, 10, 5, (x, y, z) -> mid(z) == 0 && (x == -5 || x == 4) ? d : 0);
            v.cut(-2, 6, 4, 2, 8, 5).box(-2, 6, 4, 2, 7, 5, d);
            v.key('w', WHITE).key('d', d).front(-3, 10, -5, "wwwwww", "wwddww", "wwddww");
            v.emit(s);
        });
        add("beanie", "hats", Slot.HEAD, 0xFFE24B5B, (s, c) -> {
            Voxel v = new Voxel(1, KNIT);
            v.box(-5, 7, -5, 5, 10, 5, c).box(-4, 10, -4, 4, 11, 4, c).box(-5, 5, -5, 5, 7, 5, sh(c, 0.78f));
            // wzór w ząbki
            v.paint(-5, 8, -5, 5, 10, 5, (x, y, z) -> ((x + z + y) & 1) == 0 ? WHITE : 0);
            v.solid(FUR).box(-2, 11, -2, 2, 14, 2, WHITE).corners(-2, 11, -2, 2, 12, 2, 1).corners(-2, 13, -2, 2, 14, 2, 1);
            v.emit(s);
        });
        add("bucket", "hats", Slot.HEAD, 0xFF5E7F4C, (s, c) -> {
            Voxel v = new Voxel(1, CLOTH);
            v.box(-5, 7, -5, 5, 10, 5, c).box(-4, 10, -4, 4, 11, 4, sh(c, 1.08f));
            v.box(-6, 6, -6, 6, 7, 6, sh(c, 0.9f)).ring(-7, 5, -7, 7, 6, 7, c).corners(-7, 5, -7, 7, 6, 7, 1);
            v.paint(-7, 5, -7, 7, 6, 7, (x, y, z) -> ((x + z) & 1) == 0 ? sh(c, 1.22f) : 0);
            v.paint(-5, 7, -5, 5, 8, 5, (x, y, z) -> sh(c, 0.68f));
            v.key('k', INK).side(4, 10, -2, "k..k").front(-2, 10, -5, "k..k");
            v.emit(s);
        });
        add("cowboy", "hats", Slot.HEAD, 0xFF9B6237, (s, c) -> {
            Voxel v = new Voxel(1, LEATHER);
            v.box(-8, 7, -7, 8, 8, 7, c).corners(-8, 7, -7, 8, 8, 7, 3);
            v.both(7, 7, -5, 8, 9, 5, c).both(8, 8, -4, 9, 10, 4, sh(c, 1.1f)).both(9, 9, -3, 10, 11, 3, sh(c, 1.18f));
            v.box(-5, 8, -5, 5, 12, 5, c).box(-4, 12, -5, 4, 13, 4, sh(c, 1.08f)).cut(-1, 12, -4, 1, 13, 4).corners(-5, 11, -5, 5, 13, 5, 1);
            v.box(-5, 8, -5, 5, 9, 5, 0xFF33201A).solid(METAL).key('g', GOLD).front(-1, 10, -5, "gg", "gg").key('w', SILVER).front(-4, 9, -5, "w").front(3, 9, -5, "w").side(4, 9, -3, "w.w.w.w");
            v.emit(s);
        });
        add("tophat", "hats", Slot.HEAD, 0xFF26262F, (s, c) -> {
            Voxel v = new Voxel(1, CLOTH);
            v.box(-7, 7, -7, 7, 8, 7, c).corners(-7, 7, -7, 7, 8, 7, 1).box(-5, 8, -5, 5, 16, 5, c);
            v.paint(-5, 15, -5, 5, 16, 5, (x, y, z) -> sh(c, 1.14f));
            v.box(-5, 8, -5, 5, 11, 5, 0xFFC02139).solid(METAL).key('g', GOLD).front(-2, 11, -5, "gggg", "g..g", "gggg");
            v.emit(s);
        });
        add("wizard", "hats", Slot.HEAD, 0xFF3F45C8, (s, c) -> {
            Voxel v = new Voxel(1, CLOTH);
            v.box(-8, 7, -8, 8, 8, 8, sh(c, 0.85f)).corners(-8, 7, -8, 8, 8, 8, 2);
            v.box(-5, 8, -5, 5, 11, 5, c).box(-4, 11, -4, 4, 14, 4, c).box(-3, 14, -2, 3, 17, 4, c).box(-2, 17, 0, 2, 19, 5, c).box(-1, 18, 4, 1, 20, 7, c);
            v.box(-5, 8, -5, 5, 9, 5, 0xFF4A2A16).solid(METAL).key('g', GOLD).front(-2, 10, -5, "gggg", "g..g", "gggg");
            v.glow().key('y', 0xFFFFDF5A).key('o', 0xFFFFB92E).front(-3, 14, -4, "..y...", ".yyy..", "..y..y").front(-1, 17, -2, "y..", "..y");
            v.side(3, 14, -2, "y..y.", "...yy", ".y.y.").side(-4, 14, -3, ".y...", "yyy.y", ".y...").side(4, 11, -3, "..y....y").side(-5, 11, -2, "y....y").side(2, 17, -1, "..y", "y..").side(1, 19, 2, "y");
            v.box(-1, 20, 6, 1, 22, 8, 0xFFFFDF5A).box(-3, 12, 3, -2, 13, 4, 0xFFFFDF5A).box(1, 11, 3, 2, 12, 4, 0xFFFFDF5A);
            v.emit(s);
        });
        add("santa", "hats", Slot.HEAD, 0xFFD3202F, (s, c) -> {
            Voxel v = new Voxel(1, CLOTH);
            v.box(-5, 8, -5, 5, 10, 5, c).box(-4, 10, -4, 5, 12, 4, c).box(-2, 12, -3, 6, 14, 3, c).box(1, 14, -2, 8, 16, 2, sh(c, 1.06f)).box(6, 11, -2, 9, 15, 2, sh(c, 0.9f));
            v.solid(FUR).box(-6, 6, -6, 6, 8, 6, WHITE).corners(-6, 6, -6, 6, 8, 6, 1);
            v.box(6, 7, -2, 10, 11, 2, WHITE).corners(6, 7, -2, 10, 8, 2, 1).corners(6, 10, -2, 10, 11, 2, 1);
            v.emit(s);
        });
        add("party", "hats", Slot.HEAD, 0xFFFF4FA0, (s, c) -> {
            Voxel v = new Voxel(1, CLOTH);
            int[] p = {c, 0xFFFFD93D, 0xFF35C8F0};
            Voxel.Paint q = (x, y, z) -> p[Math.floorMod(x + y + z, 6) / 2];
            v.box(-4, 8, -4, 4, 10, 4, q).box(-3, 10, -3, 3, 13, 3, q).box(-2, 13, -2, 2, 16, 2, q).box(-1, 16, -1, 1, 18, 1, q);
            v.solid(FUR).ring(-4, 8, -4, 4, 9, 4, (x, y, z) -> ((x + z) & 1) == 0 ? WHITE : 0);
            v.box(-2, 18, -2, 2, 20, 2, (x, y, z) -> RAINBOW[Math.floorMod(x * 5 + y * 3 + z, 6)]).corners(-2, 18, -2, 2, 20, 2, 1).box(-1, 20, -1, 1, 21, 1, 0xFFFFD93D);
            v.emit(s);
        });
        add("chef", "hats", Slot.HEAD, 0xFFF7F7F9, (s, c) -> {
            Voxel v = new Voxel(1, CLOTH);
            v.box(-5, 6, -5, 5, 10, 5, sh(c, 0.86f)).box(-6, 10, -6, 6, 11, 6, c).box(-7, 11, -7, 7, 14, 7, c).corners(-7, 11, -7, 7, 14, 7, 2).box(-6, 14, -6, 6, 15, 6, c).corners(-6, 14, -6, 6, 15, 6, 2);
            // zakładki
            v.paint(-7, 10, -7, 7, 13, 7, (x, y, z) -> Math.floorMod(z == -7 || z == 6 ? mid(x) : mid(z), 3) == 2 ? sh(c, 0.82f) : 0);
            v.emit(s);
        });
        add("pirate", "hats", Slot.HEAD, 0xFF2B2833, (s, c) -> {
            Voxel v = new Voxel(1, LEATHER);
            v.box(-8, 7, -6, 8, 8, 6, c).corners(-8, 7, -6, 8, 8, 6, 2).box(-5, 8, -5, 5, 11, 5, sh(c, 0.85f));
            int g = 0xFFE9B436;
            v.key('k', c).key('g', g).key('w', WHITE).key('i', INK);
            String[] flap = {"....gggg", "..ggkkkk", "ggkkkkkk", "kkkkkkkk", "kkkkkkkk"};
            v.mirror(13, -6, flap).mirror(13, 5, flap);
            v.front(-3, 13, -7, ".wwww.", "wiwwiw", "wwwwww", ".wiiw.").front(-4, 9, -7, "w......w", ".wwwwww.");
            v.both(7, 8, -4, 8, 9, 4, g);
            v.emit(s);
        });
        add("sombrero", "hats", Slot.HEAD, 0xFFE0A94E, (s, c) -> {
            Voxel v = new Voxel(1, STRAW);
            int r = 0xFFD62F3A, gr = 0xFF2F9E5B;
            v.box(-10, 7, -10, 10, 8, 10, (x, y, z) -> {
                int d = Math.max(mid(x), mid(z)), a = mid(x) + mid(z);
                return d == 7 ? ((a & 1) == 0 ? r : gr) : d == 9 ? r : c;
            }).corners(-10, 7, -10, 10, 8, 10, 3);
            v.ring(-11, 8, -11, 11, 9, 11, r).cut(-11, 8, -11, -7, 9, -7).cut(7, 8, -11, 11, 9, -7).cut(-11, 8, 7, -7, 9, 11).cut(7, 8, 7, 11, 9, 11);
            v.paint(-11, 8, -11, 11, 9, 11, (x, y, z) -> Math.floorMod(x + z, 3) == 0 ? WHITE : 0);
            v.box(-10, 8, -10, 10, 9, 10, (x, y, z) -> mid(x) + mid(z) == 16 && Math.max(mid(x), mid(z)) < 10 ? r : 0);
            v.box(-5, 8, -5, 5, 11, 5, c).box(-4, 11, -4, 4, 14, 4, c).box(-3, 14, -3, 3, 15, 3, c);
            v.ring(-5, 8, -5, 5, 9, 5, r).ring(-5, 9, -5, 5, 10, 5, (x, y, z) -> ((x + z) & 1) == 0 ? gr : WHITE);
            v.emit(s);
        });
        add("viking", "hats", Slot.HEAD, 0xFFB4BBC9, (s, c) -> {
            Voxel v = new Voxel(1, METAL);
            v.box(-5, 6, -5, 5, 10, 5, c).box(-4, 10, -4, 4, 11, 4, c);
            v.box(-1, 7, -5, 1, 10, 5, GOLD).box(-1, 10, -4, 1, 12, 4, GOLD).box(-4, 10, -1, 4, 11, 1, GOLD).box(-5, 7, -1, 5, 10, 1, GOLD);
            v.ring(-5, 6, -5, 5, 7, 5, (x, y, z) -> ((x + z) & 1) == 0 ? 0xFFFFE08A : 0xFFB9801C).box(-1, 3, -5, 1, 6, -4, GOLD);
            int b = 0xFFEFE3C6;
            v.solid(LEATHER).both(5, 7, -2, 6, 10, 2, 0xFF7A4B27);
            v.both(6, 8, -1, 9, 10, 1, sh(b, 0.80f)).both(8, 10, -1, 10, 12, 1, sh(b, 0.92f)).both(9, 12, -1, 10, 14, 1, b).both(9, 14, 0, 10, 15, 1, WHITE);
            v.emit(s);
        });
        add("propeller", "hats", Slot.HEAD, 0xFFE63946, (s, c) -> {
            Voxel v = new Voxel(1, CLOTH);
            int[] q = {c, 0xFFFFD02E, 0xFF2D7DF6, 0xFF38B45C};
            Voxel.Paint p = (x, y, z) -> q[(x < 0 ? 0 : 1) + (z < 0 ? 0 : 2)];
            v.box(-5, 6, -5, 5, 9, 5, p).box(-4, 9, -4, 4, 10, 4, p).box(-3, 6, -8, 3, 7, -5, 0xFF2D7DF6);
            v.emit(s);
            Voxel t = new Voxel(0.5f, METAL);
            t.box(-0.5f, 10, -0.5f, 0.5f, 12, 0.5f, STEEL).emit(s);
            Voxel w = new Voxel(0.5f, CLOTH);
            w.box(0, 12, -1, 5, 12.5f, 1, 0xFFFFD02E).box(-5, 12, -1, 0, 12.5f, 1, c).box(-1, 12, -1, 1, 13, 1, 0xFF2D7DF6);
            w.emit(s, Anim.SPIN, 0, 12, 0, 6);
        });
        add("grad", "hats", Slot.HEAD, 0xFF34374C, (s, c) -> {
            Voxel v = new Voxel(1, CLOTH);
            v.box(-5, 6, -5, 5, 9, 5, sh(c, 0.85f)).box(-7, 9, -7, 7, 10, 7, c);
            v.emit(s);
            Voxel t = new Voxel(0.5f, METAL);
            t.box(-0.5f, 10, -0.5f, 0.5f, 10.5f, 0.5f, GOLD).box(0, 10, -0.5f, 7, 10.5f, 0, GOLD).box(7, 6, -0.5f, 7.5f, 10.5f, 0, GOLD).box(6.5f, 6, -1, 8, 6.5f, 0.5f, sh(GOLD, 0.75f));
            t.box(6.5f, 3, -1, 8, 6, 0.5f, (x, y, z) -> ((x + z) & 1) == 0 ? GOLD : sh(GOLD, 0.8f)).emit(s);
        });
        add("headphones", "hats", Slot.HEAD, 0xFF2A2A34, (s, c) -> {
            Voxel v = new Voxel(1, CLOTH);
            v.box(-5, 9, -1, 5, 10, 1, c).both(5, 6, -1, 6, 9, 1, c).box(-3, 10, -1, 3, 11, 1, sh(c, 1.15f));
            v.both(4, 1, -3, 5, 6, 3, INK).both(5, 1, -2, 7, 6, 2, c).both(5, 2, -3, 7, 5, 3, c);
            v.emit(s);
            // świecący pierścień i mikrofon
            Voxel g = new Voxel(0.5f, PLAIN).glow();
            for (int k = -1; k <= 1; k += 2) {
                float x = k < 0 ? -7.5f : 7;
                g.box(x, 1.5f, -2, x + 0.5f, 5.5f, 2, (a, y, z) -> {
                    int dy = mid(y - 7), dz = mid(z), m = Math.max(dy, dz);
                    return m == 3 && dy + dz < 6 ? RAINBOW[Math.floorMod((int) Math.round(Math.atan2(y - 6.5, z + 0.5) / Math.PI * 3), 6)] : 0;
                });
            }
            g.emit(s);
            Voxel m = new Voxel(0.5f, CLOTH);
            m.box(-6, 1, -5.5f, -5.5f, 1.5f, -2, INK).box(-6, 1, -6, -3, 1.5f, -5.5f, INK).box(-3, 0.5f, -6.5f, -1.5f, 2, -5, sh(c, 0.8f)).emit(s);
        });
        add("straw", "hats", Slot.HEAD, 0xFFEBC468, (s, c) -> {
            Voxel v = new Voxel(1, STRAW);
            v.box(-8, 7, -8, 8, 8, 8, (x, y, z) -> Math.max(mid(x), mid(z)) == 7 && hash(x, z) < 0.22f ? 0 : c).corners(-8, 7, -8, 8, 8, 8, 3);
            v.box(-5, 8, -5, 5, 11, 5, c).box(-4, 11, -4, 4, 12, 4, sh(c, 1.08f)).solid(CLOTH).ring(-5, 8, -5, 5, 10, 5, 0xFFD0263A);
            v.emit(s);
        });
    }

    // ── korony i aureole ──

    private static void crowns() {
        add("crown", "crowns", Slot.HEAD, 0xFFFFC22E, (s, c) -> {
            Voxel v = new Voxel(1, METAL);
            int[] h = {3, 1, 0, 1, 3};
            v.ring(-5, 7, -5, 5, 13, 5, (x, y, z) -> {
                int a = z == -5 || z == 4 ? mid(x) : mid(z), top = 10 + h[a];
                return y >= top ? 0 : y == 7 ? sh(c, 0.78f) : y == top - 1 ? sh(c, 1.35f) : c;
            });
            v.solid(PLAIN).ring(-5, 8, -5, 5, 9, 5, (x, y, z) -> {
                int a = z == -5 || z == 4 ? mid(x) : mid(z);
                return a == 0 ? GEM_RED : a == 2 ? DIAMOND : 0;
            });
            v.emit(s);
        });
        add("royal", "crowns", Slot.HEAD, 0xFFB3152F, (s, c) -> {
            Voxel v = new Voxel(1, CLOTH);
            v.box(-4, 8, -4, 4, 12, 4, c).box(-3, 12, -3, 3, 13, 3, sh(c, 1.1f));
            v.solid(FUR).box(-6, 6, -6, 6, 8, 6, (x, y, z) -> y == 7 && Math.floorMod(x + z * 3, 4) == 0 ? INK : WHITE).corners(-6, 6, -6, 6, 8, 6, 1);
            v.solid(METAL).ring(-5, 8, -5, 5, 10, 5, GOLD);
            for (int k = 0; k < 2; k++) {
                float a = k == 0 ? 1 : 5, b = k == 0 ? 5 : 1, a2 = k == 0 ? 1 : 4, b2 = k == 0 ? 4 : 1;
                v.box(-a, 10, -b, a, 13, b, (x, y, z) -> mid(x) == 4 || mid(z) == 4 ? GOLD : 0).box(-a2, 13, -b2, a2, 14, b2, GOLD);
            }
            v.solid(PLAIN).ring(-5, 8, -5, 5, 9, 5, (x, y, z) -> {
                int a = z == -5 || z == 4 ? mid(x) : mid(z);
                return a == 0 ? DIAMOND : a == 2 ? EMERALD : 0;
            });
            v.solid(METAL).box(-1, 14, -1, 1, 16, 1, sh(GOLD, 1.2f));
            v.emit(s);
            new Voxel(0.5f, METAL).box(-0.5f, 16, -0.5f, 0.5f, 19, 0.5f, GOLD).box(-1.5f, 17, -0.5f, 1.5f, 18, 0.5f, GOLD).emit(s);
        });
        add("icecrown", "crowns", Slot.HEAD, 0xFF7FD8FF, (s, c) -> {
            Voxel v = new Voxel(1, ICE);
            int[] h = {6, 2, 4, 1, 5};
            v.ring(-5, 7, -5, 5, 15, 5, (x, y, z) -> {
                int a = z == -5 || z == 4 ? mid(x) : mid(z), top = 8 + h[a] - (z == 4 ? 1 : 0);
                return y > top ? 0 : mix(sh(c, 0.80f), WHITE, Math.max(0, (y - 7) / 7f));
            });
            // odłamki na zewnątrz
            v.box(-2, 7, -6, -1, 11, -5, sh(c, 1.3f)).box(2, 7, -6, 3, 10, -5, c).both(5, 7, -3, 6, 10, -2, sh(c, 1.2f)).both(5, 7, 1, 6, 11, 2, c).box(0, 7, 5, 2, 10, 6, c);
            v.glow().key('w', 0xFFE8FBFF).front(-1, 9, -6, "ww", "ww");
            v.emit(s);
        });
        add("firecrown", "crowns", Slot.HEAD, 0xFFFF5A1F, (s, c) -> {
            Voxel v = new Voxel(1, LEATHER);
            v.ring(-5, 7, -5, 5, 9, 5, 0xFF2A2330).glow().ring(-5, 7, -5, 5, 9, 5, (x, y, z) -> hash(x * 3 + y, z * 7 + y) < 0.26f ? sh(c, 1.15f) : 0);
            v.emit(s);
            // cztery ściany ognia, każda faluje osobno
            for (int k = 0; k < 4; k++) {
                int side = k;
                Voxel f = new Voxel(1, PLAIN).glow();
                f.ring(-5, 9, -5, 5, 15, 5, (x, y, z) -> {
                    int w = z == -5 ? 0 : z == 4 ? 1 : x == -5 ? 2 : 3;
                    if (w != side) return 0;
                    int a = w < 2 ? x : z;
                    float h = 1.6f + ((a & 1) == 0 ? 2.4f : 0.6f) + 1.9f * hash(a, w + 5), t = (y - 9) / h;
                    return t >= 1 ? 0 : t < 0.22f ? mix(c, 0xFFFFF3B0, 0.85f) : t < 0.5f ? mix(c, 0xFFFFD84A, 0.7f) : t < 0.78f ? mix(c, 0xFFFFA02E, 0.35f) : c;
                });
                f.emit(s, Anim.FLICKER, k < 2 ? 0 : k == 2 ? -4.5f : 4.5f, 9, k == 0 ? -4.5f : k == 1 ? 4.5f : 0, 7 + k);
            }
        });
        add("flowers", "crowns", Slot.HEAD, 0xFFFF7FB4, (s, c) -> {
            Voxel v = new Voxel(1, LEATHER);
            v.ring(-5, 7, -5, 5, 9, 5, (x, y, z) -> hash(x * 5 + y, z * 3) < 0.18f && y == 8 ? 0 : hash(x, z + y) < 0.5f ? 0xFF3F8A35 : 0xFF57A845);
            int[] p = {c, 0xFFFFD93D, 0xFFE8323C, 0xFF6C8CFF, WHITE};
            v.solid(CLOTH);
            for (int k = 0; k < 5; k++) {
                int m = p[k], y = k == 0 || k == 3 ? 10 : 9;
                v.key('p', m).key('q', sh(m, 0.82f)).key('y', k == 1 ? 0xFFB86A1C : 0xFFFFD02E);
                String[] f = {".p.", "pyq", ".q."};
                switch (k) {
                    case 0 -> v.front(-1, y, -6, f).front(-2, y, 5, f);
                    case 1 -> v.front(-5, y + 1, -6, f).side(5, y, 1, f).side(-6, y + 1, -4, f);
                    case 2 -> v.front(3, y + 1, -6, f).side(-6, y, 2, f);
                    case 3 -> v.side(5, y, -4, f).front(2, y - 1, 5, f);
                    default -> v.side(-6, y, -1, f).front(-5, y, 5, f).front(1, y - 1, -6, "p", "p");
                }
            }
            v.emit(s);
        });
        add("halo", "crowns", Slot.HEAD, 0xFFFFE07A, (s, c) -> {
            Voxel v = new Voxel(1, PLAIN).glow();
            v.box(-5, 12, -5, 5, 13, 5, (x, y, z) -> Math.max(mid(x), mid(z)) >= 3 ? Math.floorMod(x + z, 5) == 0 ? sh(c, 1.7f) : c : 0).corners(-5, 12, -5, 5, 13, 5, 1);
            v.emit(s, Anim.BOB, 0, 0, 0, 2);
        });
        add("horns", "crowns", Slot.HEAD, 0xFFB4122B, (s, c) -> {
            Voxel v = new Voxel(1, LEATHER);
            v.both(2, 8, -3, 6, 9, 1, INK).both(3, 9, -2, 6, 10, 0, sh(c, 0.7f)).both(4, 10, -2, 7, 12, 0, sh(c, 0.82f)).both(5, 12, -2, 8, 13, 0, sh(c, 0.92f)).both(6, 13, -2, 8, 15, 0, c).both(6, 15, -2, 7, 17, -1, sh(c, 1.3f));
            v.emit(s);
        });
        add("catears", "crowns", Slot.HEAD, 0xFF2A2A33, (s, c) -> {
            Voxel v = new Voxel(1, FUR);
            v.box(-5, 8, 0, 5, 9, 1, sh(c, 0.75f)).both(4, 5, 0, 5, 8, 1, sh(c, 0.75f));
            v.key('k', c).key('p', 0xFFFF9DBB).mirror(13, 0, ".kk..", ".kk..", "kkkk.", "kkkk.", "kkkk.").mirror(13, -1, ".....", ".kk..", "kppk.", "kppk.", "kppk.");
            v.emit(s);
        });
    }

    // ── okulary ──

    /** Zauszniki wzdłuż głowy. */
    private static Voxel arms(Voxel v, float y, int c) {
        return v.both(4.5f, y, -4.5f, 5, y + 0.5f, 1, c).both(4.5f, y - 1, 0.5f, 5, y, 1, c);
    }

    private static void faces() {
        add("shades", "face", Slot.FACE, 0xFF2B2B36, (s, c) -> {
            Voxel v = new Voxel(0.5f, CLOTH);
            int l = 0xFF0D0E16;
            v.key('k', c).key('d', l).key('w', 0xFFB9C6E8).key('b', 0xFF3A4568);
            v.mirror(5, -5, "kkkkkkkkkk", "kkddddddkk", ".kddddddk.", ".kddddddk.", "..kkkkkk..");
            v.front(-3.5f, 4.5f, -5, "wb", "b").front(1.5f, 4.5f, -5, "wb", "b");
            arms(v, 4.5f, c).emit(s);
        });
        add("aviators", "face", Slot.FACE, 0xFFE8B23C, (s, c) -> {
            Voxel v = new Voxel(0.5f, PLAIN);
            v.key('g', c).key('h', sh(c, 1.35f)).key('a', 0xFF4A2F16).key('b', 0xFF7A4E20).key('w', 0xFFFFE3A8);
            v.mirror(5, -5, "hhhhhhhhhh", "gaaaaaaagg", "gaaaaaaag.", ".gabbbbag.", ".gbbbbbg..", "..ggggg...");
            v.front(-4, 4.5f, -5, ".w", "w").front(1.5f, 4.5f, -5, ".w", "w");
            arms(v, 4.5f, c).emit(s);
        });
        add("hearts", "face", Slot.FACE, 0xFFFF3E86, (s, c) -> {
            Voxel v = new Voxel(0.5f, PLAIN);
            v.key('h', c).key('d', mix(c, INK, 0.45f)).key('w', WHITE);
            v.mirror(5.5f, -5, "..hh.hh...", ".hddhddhhh", "hdddddddh.", "hdddddddh.", ".hdddddh..", "..hdddh...", "...hdh....", "....h.....");
            v.front(-4, 4.5f, -5, "ww", "w").front(1.5f, 4.5f, -5, "ww", "w");
            arms(v, 4, c).emit(s);
        });
        add("pixel", "face", Slot.FACE, 0xFF0E0E12, (s, c) -> {
            Voxel v = new Voxel(1, PLAIN);
            v.key('k', c).key('w', WHITE).front(-5, 5, -5, "kkkkkkkkkk", ".kwwk.kwwk", "..kkk..kkk").both(4, 4, -4, 5, 5, 1, c);
            v.emit(s);
        });
        add("glasses3d", "face", Slot.FACE, 0xFFF4F4F6, (s, c) -> {
            Voxel v = new Voxel(0.5f, CLOTH);
            v.key('w', c).key('r', 0xFFE3202F).key('b', 0xFF19B9E6).key('R', 0xFFFF7680).key('B', 0xFF8CE8FF);
            v.front(-5, 5.5f, -5, "wwwwwwwwwwwwwwwwwwww", "wwRrrrrrwwwwBbbbbbww", "wwrrrrrrwwwwbbbbbbww", "wwrrrrrrwwwwbbbbbbww", "wwrrrrrrw..wbbbbbbww", "wwwwwwww....wwwwwwww");
            v.both(4.5f, 4, -4.5f, 5, 5.5f, 1, sh(c, 0.92f)).emit(s);
        });
        add("ski", "face", Slot.FACE, 0xFFFF7A2B, (s, c) -> {
            Voxel v = new Voxel(0.5f, CLOTH);
            v.ring(-5, 3, -5, 5, 5, 5, (x, y, z) -> y == 7 || y == 8 ? 0xFF3A3A46 : INK);
            String[] f = {".fffffffff", "ffffffffff", "ffffffffff", "ffffffffff", "ffffffffff", "ffffffffff", ".fffffff.."};
            v.key('f', c).mirror(6, -5, f).mirror(6, -5.5f, f);
            v.solid(PLAIN).box(-4, 3, -6, 4, 5.5f, -5.5f, (x, y, z) -> (mid(x) == 0 || mid(x) == 7) && y == 6 ? 0 : (x + y == 6 || x + y == 7 || x + y == 0) ? 0xFFE6F2FF : mix(0xFF2EA8FF, 0xFFD93BD0, Math.min(1, Math.max(0, (Math.floorDiv(x + 8, 2) * 0.11f + (10 - y) * 0.06f)))));
            v.emit(s);
        });
        add("monocle", "face", Slot.FACE, 0xFFF0B93A, (s, c) -> {
            Voxel v = new Voxel(0.5f, PLAIN);
            v.key('g', c).key('h', sh(c, 1.4f)).key('m', 0xFF3B2416).key('n', 0xFF553620);
            v.front(0.5f, 5.5f, -5, ".hhhh.", "h....g", "h....g", "h....g", "h....g", ".gggg.");
            v.front(3.5f, 3, -5, "g.", ".g", "h.", ".g", "g.", ".h", ".g", ".g");
            v.mirror(2, -5, "......nnn.", "n...nmmmmm", "mnnmmmmm..", ".mmmm.....");
            v.glass().box(1, 3, -5, 3, 5, -4.5f, 0x70CFEFFF).emit(s);
        });
        add("cyber", "face", Slot.FACE, 0xFF20E3FF, (s, c) -> {
            Voxel v = new Voxel(0.5f, METAL);
            int d = 0xFF2B2E3B;
            v.box(-5, 2.5f, -5, 5, 5.5f, -4.5f, d).both(4.5f, 2.5f, -4.5f, 5, 5.5f, -1, d).both(5, 2.5f, -3, 6, 5.5f, 0, 0xFF3C4152).ring(-5, 3.5f, -5, 5, 4.5f, 5, (x, y, z) -> z > -2 ? INK : 0);
            v.glow().box(-4.5f, 3, -5.5f, 4.5f, 5, -5, (x, y, z) -> y == 6 && mid(x) < 2 ? 0 : y == 9 && x > -8 && x < -2 ? sh(c, 1.75f) : y == 8 && x == 4 ? sh(c, 1.75f) : c);
            v.both(6, 3.5f, -2, 6.5f, 4.5f, -1, c).emit(s);
        });
        add("stars", "face", Slot.FACE, 0xFFFFC928, (s, c) -> {
            Voxel v = new Voxel(0.5f, PLAIN);
            v.key('y', c).key('d', 0xFF3A2358).key('w', WHITE).key('e', 0xFF5B3A86);
            v.mirror(6, -5, "....y.....", "...yey....", "...yey....", "yyyyeyyyyy", "yeeedddyy.", ".yedddy...", ".yddddy...", ".ydyydy...", ".yy..yy...");
            v.front(-3, 4.5f, -5, "w").front(3, 4.5f, -5, "w");
            arms(v, 4, c).emit(s);
        });
    }

    // ── szyja ──

    private static void necks() {
        add("chain", "neck", Slot.NECK, 0xFFFFC22E, (s, c) -> {
            Voxel v = new Voxel(0.5f, PLAIN);
            int hi = sh(c, 1.45f), lo = sh(c, 0.62f);
            // ogniwa: na przemian jasne i ciemne
            for (int k = 0; k < 9; k++) {
                float x = 3.5f - (k < 2 ? 0 : (k - 1) * 0.5f), y = -0.5f - k * 0.5f;
                int m = (k & 1) == 0 ? c : lo;
                v.both(Math.max(0, x), y, -3, Math.max(0, x) + 1, y + 0.5f, -2.5f, m);
                if ((k & 1) == 0) v.both(Math.max(0, x), y, -3.5f, Math.max(0, x) + 0.5f, y + 0.5f, -3, hi);
            }
            v.box(-4, -0.5f, 2.5f, 4, 0, 3, (x, y, z) -> (x & 1) == 0 ? c : lo).both(3.5f, -0.5f, -2.5f, 4.5f, 0, 2.5f, c);
            v.key('g', c).key('h', hi).key('l', lo).key('d', DIAMOND).key('w', WHITE).key('e', 0xFF2BB8AE);
            v.front(-2, -4.5f, -3, "..llll..", ".llllll.", "llllllll", "llllllll", "llllllll", "llllllll", ".llllll.", "..llll..");
            v.front(-2, -4.5f, -3.5f, "..hhhh..", ".hggggg.", "hggwdggl", "hgwddegl", "hgdddegl", "gggdeggl", ".gggggl.", "..llll..");
            v.emit(s);
        });
        add("scarf", "neck", Slot.NECK, 0xFFC4303F, (s, c) -> {
            Voxel v = new Voxel(1, KNIT);
            int w = 0xFFF0E8DC, d = sh(c, 0.8f);
            v.box(-5, -2, -4, 5, 0, 4, c).ring(-5, 0, -5, 5, 1, 5, c).box(-5, -1, -5, 5, 0, 5, c);
            v.paint(-5, -2, -5, 5, 1, 5, (x, y, z) -> Math.floorMod(x + z, 5) == 0 ? w : 0);
            Voxel.Paint tail = (x, y, z) -> Math.floorMod(y, 4) == 0 ? w : c;
            v.box(1, -9, -4, 4, -2, -3, tail).box(-1, -7, -3, 2, -2, -2, (x, y, z) -> Math.floorMod(y, 4) == 1 ? w : d).box(0, -3, -6, 4, 0, -4, sh(c, 1.1f));
            v.box(1, -10, -4, 4, -9, -3, (x, y, z) -> (x & 1) == 1 ? w : 0).box(-1, -8, -3, 2, -7, -2, (x, y, z) -> (x & 1) == 0 ? 0 : w);
            v.emit(s);
        });
        add("bowtie", "neck", Slot.NECK, 0xFFD01F3C, (s, c) -> {
            Voxel v = new Voxel(0.5f, CLOTH);
            v.key('r', c).key('d', sh(c, 0.68f)).key('w', WHITE).key('k', sh(c, 0.5f)).key('h', sh(c, 1.2f));
            String[] a = {"rrr.....", "hrwrr...", "rrrrrrd.", "rwrrrdd.", "rrrrrrd.", "rrrwr...", "rrr....."};
            v.mirror(-0.5f, -3, a).mirror(-0.5f, -3.5f, a);
            v.box(-1, -3, -4, 1, -1.5f, -2.5f, (x, y, z) -> y == -4 ? sh(c, 1.1f) : sh(c, 0.8f)).emit(s);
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
            Voxel v = new Voxel(0.5f, METAL);
            v.ring(-2.5f, 2.5f, -2.5f, 2.5f, 4.5f, 2.5f, (x, y, z) -> ((x + z) & 1) == 0 ? c : sh(c, 0.72f));
            v.solid(PLAIN).key('g', c).key('h', sh(c, 1.5f)).key('l', sh(c, 0.6f)).key('d', 0xFF182038).key('w', WHITE).key('r', GEM_RED).key('t', 0xFF8FA0C8);
            String[] base = {"..llllll..", ".llllllll.", "llllllllll", "llllllllll", "llllllllll", "llllllllll", "llllllllll", "llllllllll", ".llllllll.", "..llllll.."};
            v.side(2.5f, 6, -2.5f, base);
            v.side(3, 6, -2.5f, "..hwhwhw..", ".hdddtddh.", "wddddwdddw", "hddddwdddh", "wtdddwddtw", "hdddwwrrrh", "wddwdddddw", "hddddddddh", ".wdddtddw.", "..hwhwhw..");
            v.box(2.5f, 3, 2.5f, 3, 4, 3, c).emit(s);
        });
        add("beads", "hands", Slot.HANDS, 0xFF1FC7B6, (s, c) -> {
            Voxel v = new Voxel(0.5f, CLOTH);
            int[][] p = {{0xFF8A5A30, 0xFFA97342, 0xFF6E4522}, {INK, INK, c}, {c, WHITE, GOLD}};
            for (int k = 0; k < 3; k++) {
                int[] q = p[k];
                float y = 4 - k * 1.5f, g = k == 1 ? 3 : 2.5f;
                // koraliki po 1 px, między nimi przerwa
                v.ring(-g, y, -g, g, y + 1, g, (x, yy, z) -> {
                    int a = x + z + 40;
                    return Math.floorMod(a, 3) == 2 ? yy == Math.round(y / 0.5f) ? sh(q[0], 0.6f) : 0 : q[Math.floorMod(Math.floorDiv(a, 3), 3)];
                });
                if (g == 3) v.corners(-g, y, -g, g, y + 1, g, 1);
            }
            v.solid(METAL).key('g', GOLD).side(2.5f, 1, -0.5f, "g.", "gg", "gg").emit(s);
        });
        add("spikes", "hands", Slot.HANDS, 0xFF26242E, (s, c) -> {
            Voxel v = new Voxel(0.5f, LEATHER);
            v.ring(-2.5f, 1.5f, -2.5f, 2.5f, 5, 2.5f, (x, y, z) -> y == 3 || y == 9 ? sh(c, 0.6f) : c);
            v.solid(METAL);
            for (int r = 0; r < 2; r++) {
                for (int k = -1; k <= 1; k++) {
                    float a = k * 1.5f - 0.5f, y = r == 0 ? 2 : 3.5f;
                    v.box(a, y, -3, a + 1, y + 1, 3, (x, yy, z) -> z == -6 || z == 5 ? STEEL : 0).box(-3, y, a, 3, y + 1, a + 1, (x, yy, z) -> x == -6 || x == 5 ? STEEL : 0);
                    v.box(a, y + 0.5f, -4, a + 0.5f, y + 1, 4, (x, yy, z) -> z < -6 || z > 5 ? WHITE : 0).box(-4, y + 0.5f, a, 4, y + 1, a + 0.5f, (x, yy, z) -> x < -6 || x > 5 ? WHITE : 0);
                }
            }
            v.emit(s);
        });
        add("boxing", "hands", Slot.HANDS, 0xFFD81F33, (s, c) -> {
            Voxel v = new Voxel(1, LEATHER);
            v.box(-3, -1, -4, 3, 3, 3, c).corners(-3, -1, -4, 3, 0, 3, 1).box(-3, 0, 3, 3, 3, 4, c).box(-4, 0, -3, -3, 3, 0, sh(c, 0.85f));
            v.paint(-3, 2, -4, 3, 3, 4, (x, y, z) -> sh(c, 1.12f));
            v.solid(CLOTH).ring(-3, 3, -3, 3, 6, 3, (x, y, z) -> y == 4 ? c : WHITE);
            v.solid(METAL).key('g', GOLD).side(2, 3, -2, ".g..", "gggg", ".gg.");
            v.emit(s);
        });
        add("runes", "hands", Slot.HANDS, 0xFF9B6BFF, (s, c) -> {
            Voxel v = new Voxel(0.5f, PLAIN).glow();
            int hi = sh(c, 1.25f);
            v.ring(-3.5f, 1, -3.5f, 3.5f, 1.5f, 3.5f, c).ring(-3.5f, 4.5f, -3.5f, 3.5f, 5, 3.5f, c);
            v.key('w', hi);
            String[][] g = {{"w.w", ".w.", ".ww", "w.."}, {"www", "..w", ".w.", ".ww"}, {".w.", "www", "w.w", ".w."}, {"ww.", ".w.", "w.w", ".w."}};
            for (int k = 0; k < 2; k++) {
                float a = k == 0 ? -2.5f : 1;
                v.front(a, 4, -3.5f, g[k]).front(a, 4, 3, g[k + 1]).side(3, 4, a, g[k + 2]).side(-3.5f, 4, a, g[(k + 3) % 4]);
            }
            v.emit(s, Anim.SPIN, 0, 0, 0, 0.8f);
            new Voxel(0.5f, PLAIN).glow().box(3.5f, 7, -0.5f, 4.5f, 8.5f, 0.5f, c).box(3.5f, 7.5f, -0.5f, 4.5f, 8, 0.5f, hi).emit(s, Anim.BOB, 0, 0, 0, 2.4f);
        });
        add("gauntlet", "hands", Slot.HANDS, 0xFFA9B1C2, (s, c) -> {
            Voxel v = new Voxel(0.5f, METAL);
            int d = sh(c, 0.62f);
            v.box(-2.5f, -0.5f, -2.5f, 2.5f, 7, 2.5f, c).ring(-3, 5, -3, 3, 8, 3, c).cut(-2.5f, 5, -2.5f, 2.5f, 9, 2.5f);
            v.ring(-3, 7.5f, -3, 3, 8, 3, GOLD).ring(-3, 5, -3, 3, 5.5f, 3, GOLD);
            // palce i zagięcia blach
            v.paint(-2.5f, -0.5f, -2.5f, 2.5f, 2, 2.5f, (x, y, z) -> (x == -5 || x == 4) && Math.floorMod(z, 3) == 2 || y == 1 ? d : 0);
            v.paint(-2.5f, 3, -2.5f, 2.5f, 3.5f, 2.5f, (x, y, z) -> d);
            v.box(2.5f, 2, -2.5f, 3, 3, 2.5f, (x, y, z) -> Math.floorMod(z, 3) == 2 ? 0 : sh(c, 1.2f));
            v.solid(PLAIN).key('g', GOLD).key('r', GEM_RED).key('w', 0xFFFFA9B4).key('l', 0xFF9C1230).side(3, 7.5f, -1.5f, ".gggg.", "gwrrrg", "grrrlg", "grrllg", ".gggg.");
            v.emit(s);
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

    /** Kanciasty but: podeszwa, nosek i cholewka do wysokości {@code top}, w środku pusty. */
    private static Voxel shoe(int tile, float top, float toe, int c, int sole) {
        Voxel v = new Voxel(0.5f, tile).at(0, -0.1f, 0);
        v.box(-2.5f, 1, -4, 2.5f, toe, -2, c).box(-2.5f, 1, -2.5f, 2.5f, top, 2.5f, c).corners(-2.5f, 1, -4, 2.5f, toe, 2.5f, 1);
        v.box(-2.5f, 1, 2, 2.5f, top, 2.5f, c);
        return v.box(-2.5f, 0, -4, 2.5f, 1, 2.5f, sole).cut(-2.5f, 0, -4, -2, 1, -3.5f).cut(2, 0, -4, 2.5f, 1, -3.5f).cut(-2, 1.5f, -2, 2, 20, 2);
    }

    private static void feet() {
        add("sneakers", "feet", Slot.FEET, 0xFF2F6BFF, (s, c) -> {
            Voxel v = shoe(CLOTH, 4, 2.5f, WHITE, 0xFFE4E6EE);
            // nosek, pięta, kołnierz i trzy paski
            v.paint(-2.5f, 1, -4, 2.5f, 2, -3, (x, y, z) -> c).paint(-2.5f, 1, 2, 2.5f, 4, 2.5f, (x, y, z) -> c).paint(-2.5f, 3.5f, -2.5f, 2.5f, 4, 2.5f, (x, y, z) -> c);
            v.paint(-2.5f, 1, -2, 2.5f, 3.5f, 2, (x, y, z) -> (x == -5 || x == 4) && Math.floorMod(z, 3) == 0 ? c : 0);
            v.box(-1, 2.5f, -3, 1, 4.5f, -2.5f, sh(c, 1.15f)).box(-1, 2.5f, -3.5f, 1, 3, -2.5f, WHITE).key('w', WHITE).front(-1, 4, -3.5f, "w..w", ".ww.");
            v.emit(s);
        });
        add("hightops", "feet", Slot.FEET, 0xFFD42A36, (s, c) -> {
            Voxel v = shoe(CLOTH, 6, 2.5f, c, WHITE);
            v.paint(-2.5f, 0.5f, -4, 2.5f, 1, 2.5f, (x, y, z) -> x == -5 || x == 4 || z == 4 ? c : 0).paint(-2.5f, 1, -4, 2.5f, 2.5f, -3, (x, y, z) -> WHITE);
            v.key('w', WHITE).front(-1, 6, -3, "w..w", ".ww.", "w..w", ".ww.", "w..w", ".ww.").box(-1, 2.5f, -3.5f, 1, 3, -3, WHITE);
            v.key('b', 0xFF2456C8).side(2.5f, 5.5f, -1.5f, ".bbb.", "bbwbb", "bwwwb", "bwbwb", ".bbb.");
            v.emit(s);
        });
        add("cowboyboots", "feet", Slot.FEET, 0xFF8A4F28, (s, c) -> {
            Voxel v = shoe(LEATHER, 7.5f, 2.5f, c, 0xFF33201A);
            int l = sh(c, 1.35f);
            v.cut(-2.5f, 0, -1, 2.5f, 0.5f, 1).box(-1.5f, 0.5f, -4.5f, 1.5f, 2, -4, c);
            v.cut(-2.5f, 7, -1, 2.5f, 7.5f, 1).cut(-2.5f, 6.5f, -0.5f, 2.5f, 7, 0.5f);
            v.key('l', l).side(2, 6.5f, -1.5f, "l....l", ".l..l.", "..ll..", ".l..l.", "l....l", ".l..l.", "..ll..");
            v.paint(-2.5f, 5.5f, 2, 2.5f, 7.5f, 2.5f, (x, y, z) -> y == 13 ? l : 0);
            v.solid(METAL).ring(-3, 1.5f, -2.5f, 3, 2, 3, (x, y, z) -> z > -1 ? GOLD : 0).box(-0.5f, 1.5f, 3, 0.5f, 2, 4, GOLD);
            v.key('g', GOLD).side(0, 3, 4, ".g.", "ggg", ".g.").side(-0.5f, 3, 4, ".g.", "ggg", ".g.");
            v.emit(s);
        });
        add("hermes", "feet", Slot.FEET, 0xFFFFC43A, (s, c) -> {
            Voxel v = new Voxel(0.5f, METAL).at(0, -0.1f, 0);
            v.box(-2.5f, 0, -3, 2.5f, 0.5f, 2.5f, sh(c, 0.7f)).box(-2.5f, 0.5f, -3, 2.5f, 1, 2.5f, c);
            v.ring(-2.5f, 1, -3, 2.5f, 2, -1.5f, (x, y, z) -> c).ring(-2.5f, 2.5f, -2.5f, 2.5f, 3, 2.5f, c).ring(-2.5f, 4, -2.5f, 2.5f, 4.5f, 2.5f, c).ring(-2.5f, 5.5f, -2.5f, 2.5f, 6, 2.5f, sh(c, 1.2f));
            v.box(-0.5f, 1, -3, 0.5f, 6, -2.5f, c).box(-0.5f, 1, 2, 0.5f, 6, 2.5f, c).solid(PLAIN).box(-0.5f, 3.5f, -3.5f, 0.5f, 4.5f, -3, DIAMOND);
            v.emit(s);
            Voxel w = new Voxel(0.5f, CLOTH).at(0, -0.1f, 0);
            w.key('w', WHITE).key('l', 0xFFC9D2E4).key('g', c);
            String[] f = {"..........ww", "........wwwl", "......wwwwl.", "....wwwwwlww", "..wwwwwwwwwl", ".wwwwlwwwwl.", "gwwwlwwwwl..", "ggwwwwwwl...", "ggwwwwl....."};
            w.side(2.5f, 8, 0, f).side(3, 7.5f, 0, "", "", "", "....ww", "..wwww", "gwwww", "gggww").emit(s, Anim.FLAP, 2.5f, 4, 0, 5);
        });
        add("rockets", "feet", Slot.FEET, 0xFFE4E7EE, (s, c) -> {
            int r = 0xFFE02D3C;
            Voxel v = shoe(METAL, 5, 2.5f, c, 0xFF3A3D4A);
            v.paint(-2.5f, 1, -4, 2.5f, 2.5f, -3, (x, y, z) -> r).paint(-2.5f, 4.5f, -2.5f, 2.5f, 5, 2.5f, (x, y, z) -> r);
            v.box(-1.5f, 3, -3, 1.5f, 3.5f, -2.5f, INK);
            // rakieta przy kostce
            v.box(2.5f, 2, 0, 4.5f, 6, 2, c).box(2.5f, 5, 0, 4.5f, 5.5f, 2, r).box(2.5f, 6, 0, 4.5f, 6.5f, 2, r).box(3, 6.5f, 0.5f, 4, 7.5f, 1.5f, r).box(3, 1.5f, 0.5f, 4, 2, 1.5f, INK);
            v.box(4.5f, 1.5f, 0.5f, 5, 3.5f, 1.5f, r).box(3, 1.5f, -0.5f, 4, 3.5f, 0, r).box(3, 1.5f, 2, 4, 3.5f, 2.5f, r).solid(PLAIN).box(4.5f, 4, 0.5f, 5, 5, 1.5f, DIAMOND);
            v.emit(s);
            Voxel f = new Voxel(0.5f, PLAIN).at(0, -0.1f, 0).glow();
            f.box(3, 1, 0.5f, 4, 1.5f, 1.5f, 0xFFFFF0A8).box(3, 0.5f, 0.5f, 4, 1, 1.5f, 0xFFFFB52E).box(3, -0.5f, 0.5f, 3.5f, 0.5f, 1, 0xFFFF6A1E).box(3.5f, 0, 1, 4, 0.5f, 1.5f, 0xFFFF6A1E);
            f.emit(s, Anim.FLICKER, 3.5f, 1.4f, 1, 14);
        });
        add("bunny", "feet", Slot.FEET, 0xFFF9C4D6, (s, c) -> {
            Voxel v = shoe(FUR, 3.5f, 3, c, sh(c, 0.82f));
            int p = 0xFFFF86AC;
            v.key('k', INK).key('p', p).key('w', WHITE).front(-1.5f, 2.5f, -4.5f, "kw..wk", "kk..kk").front(-0.5f, 1.5f, -4.5f, "pp").box(-2, 1, -4.5f, -1.5f, 1.5f, -4, p).box(1.5f, 1, -4.5f, 2, 1.5f, -4, p);
            v.both(0.5f, 3, -3.5f, 2, 7, -2.5f, c).both(1, 3.5f, -3.5f, 1.5f, 6.5f, -3, p);
            v.box(-1, 1, 2.5f, 1, 3, 3.5f, WHITE);
            v.emit(s);
        });
        add("neonshoes", "feet", Slot.FEET, 0xFF19F0C8, (s, c) -> {
            Voxel v = shoe(CLOTH, 4.5f, 2.5f, 0xFF22232E, 0xFF15161E);
            v.glow().ring(-2.5f, 0.5f, -3.5f, 2.5f, 1, 2.5f, c).box(-2, 0.5f, -4, 2, 1, -3.5f, c).ring(-2.5f, 4, -2.5f, 2.5f, 4.5f, 2.5f, c);
            v.key('n', c).key('w', sh(c, 1.6f)).side(2, 4, -1.5f, "...nn", "..nn.", ".nnnn", "..nn.", ".nn..", ".n...").front(-1, 4, -2.5f, "n..n", ".nn.", "n..n").front(-1, 2.5f, -4, "nnnn");
            v.emit(s);
        });
    }
}
