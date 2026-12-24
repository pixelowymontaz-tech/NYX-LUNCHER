package dev.nyx.client.ui;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Model z klocków jak skórka Minecrafta: komórki na siatce (zwykle 1 albo pół piksela postaci), ostre krawędzie i pikselowa faktura.
 * Współrzędne podaje się w pikselach postaci, rogami (od–do). Sąsiednie ściany w tym samym kolorze łączą się w jeden prostokąt,
 * więc model jest bardzo lekki. Kolory dostają malowane cieniowanie: jaśniejsze krawędzie u góry, cień we wnękach i przy ziemi.
 */
final class Voxel {
    interface Paint {
        /** Nowy kolor komórki (x, y, z w komórkach) albo 0 = bez zmian. */
        int at(int x, int y, int z);
    }

    private static final int SPAN = 512, HALF = SPAN / 2;
    private static final Shape3D.Mat[] MATS = {Shape3D.Mat.CLOTH, Shape3D.Mat.GLOW, Shape3D.Mat.GLASS};

    private final float cell;
    private float ox, oy, oz;
    /** Pozycja → kolor (32 bity), materiał (2 bity) i faktura (4 bity). */
    private final Map<Integer, Long> cells = new HashMap<>();
    private int mat, tile;
    private final long[] keys = new long[128];

    Voxel(float cell, int tile) {
        this.cell = cell;
        this.tile = tile;
    }

    /** Przesunięcie całej siatki. */
    Voxel at(float x, float y, float z) {
        ox = x;
        oy = y;
        oz = z;
        return this;
    }

    Voxel solid(int tile) {
        mat = 0;
        this.tile = tile;
        return this;
    }

    Voxel glow() {
        mat = 1;
        tile = 0;
        return this;
    }

    Voxel glass() {
        mat = 2;
        tile = 0;
        return this;
    }

    private int i(float v) {
        return Math.round(v / cell);
    }

    private static int key(int x, int y, int z) {
        return ((x + HALF) * SPAN + y + HALF) * SPAN + z + HALF;
    }

    private long value(int c) {
        return (c & 0xFFFFFFFFL) | (long) mat << 32 | (long) tile << 34;
    }

    private void set(int x, int y, int z, long v) {
        cells.put(key(x, y, z), v);
    }

    /** Pełne pudełko od rogu do rogu. */
    Voxel box(float x0, float y0, float z0, float x1, float y1, float z1, int c) {
        return box(x0, y0, z0, x1, y1, z1, (x, y, z) -> c);
    }

    Voxel box(float x0, float y0, float z0, float x1, float y1, float z1, Paint p) {
        for (int x = i(x0); x < i(x1); x++) for (int y = i(y0); y < i(y1); y++) for (int z = i(z0); z < i(z1); z++) {
            int c = p.at(x, y, z);
            if (c != 0) set(x, y, z, value(c));
        }
        return this;
    }

    /** To samo pudełko po obu stronach osi X. */
    Voxel both(float x0, float y0, float z0, float x1, float y1, float z1, int c) {
        return box(x0, y0, z0, x1, y1, z1, c).box(-x1, y0, z0, -x0, y1, z1, c);
    }

    /** Same cztery ściany grubości jednej komórki (obręcz). */
    Voxel ring(float x0, float y0, float z0, float x1, float y1, float z1, Paint p) {
        int a = i(x0), b = i(x1) - 1, d = i(z0), e = i(z1) - 1;
        return box(x0, y0, z0, x1, y1, z1, (x, y, z) -> x == a || x == b || z == d || z == e ? p.at(x, y, z) : 0);
    }

    Voxel ring(float x0, float y0, float z0, float x1, float y1, float z1, int c) {
        return ring(x0, y0, z0, x1, y1, z1, (x, y, z) -> c);
    }

    Voxel cut(float x0, float y0, float z0, float x1, float y1, float z1) {
        for (int x = i(x0); x < i(x1); x++) for (int y = i(y0); y < i(y1); y++) for (int z = i(z0); z < i(z1); z++) cells.remove(key(x, y, z));
        return this;
    }

    /** Ścięte pionowe narożniki pudełka: {@code n} komórek schodkiem. */
    Voxel corners(float x0, float y0, float z0, float x1, float y1, float z1, int n) {
        int a = i(x0), b = i(x1) - 1, d = i(z0), e = i(z1) - 1;
        for (int y = i(y0); y < i(y1); y++) {
            for (int k = 0; k < n; k++) {
                for (int m = 0; m < n - k; m++) {
                    cells.remove(key(a + k, y, d + m));
                    cells.remove(key(b - k, y, d + m));
                    cells.remove(key(a + k, y, e - m));
                    cells.remove(key(b - k, y, e - m));
                }
            }
        }
        return this;
    }

    /** Warstwa kapelusza: kwadrat o połowie boku {@code h} ze ściętymi rogami. */
    Voxel layer(float h, float y0, float y1, int n, int c) {
        return layer(h, y0, y1, n, (x, y, z) -> c);
    }

    Voxel layer(float h, float y0, float y1, int n, Paint p) {
        int a = i(h);
        return box(-h, y0, -h, h, y1, h, (x, y, z) -> (a - 1 - (x < 0 ? -1 - x : x)) + (a - 1 - (z < 0 ? -1 - z : z)) < n ? 0 : p.at(x, y, z));
    }

    /** Kula z klocków. */
    Voxel ball(float cx, float cy, float cz, float r, Paint p) {
        return box(cx - r - cell, cy - r - cell, cz - r - cell, cx + r + cell, cy + r + cell, cz + r + cell, (x, y, z) -> {
            float dx = (x + 0.5f) * cell - cx, dy = (y + 0.5f) * cell - cy, dz = (z + 0.5f) * cell - cz;
            return dx * dx + dy * dy + dz * dz <= r * r ? p.at(x, y, z) : 0;
        });
    }

    /** Przemaluj istniejące komórki w pudełku (faktura i materiał zostają). */
    Voxel paint(float x0, float y0, float z0, float x1, float y1, float z1, Paint p) {
        for (int x = i(x0); x < i(x1); x++) for (int y = i(y0); y < i(y1); y++) for (int z = i(z0); z < i(z1); z++) {
            Long v = cells.get(key(x, y, z));
            int c = v == null ? 0 : p.at(x, y, z);
            if (c != 0) set(x, y, z, v & ~0xFFFFFFFFL | c & 0xFFFFFFFFL);
        }
        return this;
    }

    // ── rysunki z pikseli ──

    /** Znak w rysunku = ten kolor w bieżącym materiale i fakturze. */
    Voxel key(char k, int c) {
        keys[k] = value(c);
        return this;
    }

    /** Rysunek patrzący w przód (−Z): wiersze od góry, kolumny od −X do +X; kropka = nic. */
    Voxel front(float x0, float yTop, float z, String... rows) {
        for (int r = 0; r < rows.length; r++) {
            for (int k = 0; k < rows[r].length(); k++) {
                if (rows[r].charAt(k) != '.') set(i(x0) + k, i(yTop) - 1 - r, i(z), keys[rows[r].charAt(k)]);
            }
        }
        return this;
    }

    /** Lewa połowa rysunku (kończy się na x = 0) i jej lustrzane odbicie. */
    Voxel mirror(float yTop, float z, String... rows) {
        for (int r = 0; r < rows.length; r++) {
            int n = rows[r].length();
            for (int k = 0; k < n; k++) {
                if (rows[r].charAt(k) == '.') continue;
                set(k - n, i(yTop) - 1 - r, i(z), keys[rows[r].charAt(k)]);
                set(n - 1 - k, i(yTop) - 1 - r, i(z), keys[rows[r].charAt(k)]);
            }
        }
        return this;
    }

    /** Rysunek na zewnętrznym boku (+X): kolumny od przodu do tyłu. */
    Voxel side(float x, float yTop, float z0, String... rows) {
        for (int r = 0; r < rows.length; r++) {
            for (int k = 0; k < rows[r].length(); k++) {
                if (rows[r].charAt(k) != '.') set(i(x), i(yTop) - 1 - r, i(z0) + k, keys[rows[r].charAt(k)]);
            }
        }
        return this;
    }

    // ── siatka ──

    void emit(Shape3D s) {
        emit(s, Shape3D.Anim.NONE, 0, 0, 0, 0);
    }

    /** Ściany widoczne z zewnątrz, złączone w jak największe prostokąty, do części modelu z danym ruchem. */
    void emit(Shape3D s, Shape3D.Anim an, float px, float py, float pz, float speed) {
        if (cells.isEmpty()) return;
        int[] lo = {SPAN, SPAN, SPAN}, hi = {-SPAN, -SPAN, -SPAN};
        for (int k : cells.keySet()) {
            int[] p = {k / SPAN / SPAN - HALF, k / SPAN % SPAN - HALF, k % SPAN - HALF};
            for (int a = 0; a < 3; a++) {
                lo[a] = Math.min(lo[a], p[a]);
                hi[a] = Math.max(hi[a], p[a] + 1);
            }
        }
        for (int m = 0; m < MATS.length; m++) {
            int mm = m;
            if (cells.values().stream().noneMatch(v -> (v >> 32 & 3) == mm)) continue;
            s.part(MATS[m], an, px, py, pz, speed);
            for (int axis = 0; axis < 3; axis++) {
                // na bokach V rośnie w dół, żeby faktura stała prosto
                int ua = axis == 0 ? 2 : 0, va = axis == 1 ? 2 : 1, nu = hi[ua] - lo[ua], nv = hi[va] - lo[va];
                long[] mask = new long[nu * nv];
                for (int dir = -1; dir <= 1; dir += 2) {
                    for (int d = lo[axis]; d < hi[axis]; d++) {
                        int[] p = new int[3];
                        p[axis] = d;
                        for (int v = 0; v < nv; v++) {
                            for (int u = 0; u < nu; u++) {
                                p[ua] = lo[ua] + u;
                                p[va] = lo[va] + v;
                                Long c = cells.get(key(p[0], p[1], p[2]));
                                mask[v * nu + u] = -1;
                                if (c == null || (c >> 32 & 3) != m) continue;
                                p[axis] = d + dir;
                                Long n = cells.get(key(p[0], p[1], p[2]));
                                p[axis] = d;
                                if (n == null || (n >> 32 & 3) == 2 && m != 2) mask[v * nu + u] = m == 0 && s.shaded() ? c & ~0xFFFFFFFFL | tint((int) (long) c, (int) (c >> 34 & 15), s.world() ? level(p, axis, dir, lo[1], hi[1]) / 2 * 2 : level(p, axis, dir, lo[1], hi[1])) & 0xFFFFFFFFL : c;
                            }
                        }
                        merge(s, mask, nu, nv, lo, axis, ua, va, d, dir);
                    }
                }
            }
        }
    }

    private boolean solid(int x, int y, int z) {
        Long v = cells.get(key(x, y, z));
        return v != null && (v >> 32 & 3) == 0;
    }

    /** Jasność ściany komórki w krokach: światło na górnych krawędziach, cień pod wystającymi częściami i nisko. */
    private int level(int[] p, int axis, int dir, int lo, int hi) {
        int l = axis == 1 && dir < 0 ? -2 : 0;
        for (int e = 0; e < 3; e++) {
            if (e == axis) continue;
            for (int k = -1; k <= 1; k += 2) {
                int[] q = p.clone();
                q[e] += k;
                boolean side = solid(q[0], q[1], q[2]);
                q[axis] += dir;
                if (solid(q[0], q[1], q[2])) l -= axis != 1 && e == 1 && k > 0 ? 2 : 1;
                else if (!side && !(axis == 1 && dir < 0)) l += axis != 1 && e == 1 ? k > 0 ? 2 : -1 : 1;
            }
        }
        if (axis != 1 && hi - lo >= 5) {
            float t = (p[1] - lo + 0.5f) / (hi - lo);
            l += t < 0.22f ? -1 : t > 0.72f ? 1 : 0;
        }
        return Math.max(-4, Math.min(4, l));
    }

    /** Odcień jak malowany ręcznie: cień wpada w chłodny, światło w ciepły; metal ma większy kontrast. */
    private static int tint(int c, int tile, int l) {
        if (l == 0) return c;
        float k = l * (tile == Gear.METAL ? 0.105f : tile == Gear.FUR ? 0.045f : 0.068f);
        int o = c & 0xFF000000;
        for (int i = 0; i < 3; i++) {
            int x = c >> (16 - 8 * i) & 255;
            float y = l < 0 ? x * (1 + k * (i == 2 ? 0.80f : 1.12f)) : x + ((i == 2 ? 225 : 255) - x) * k * 0.55f + x * k * 0.45f;
            o |= Math.max(0, Math.min(255, Math.round(y))) << (16 - 8 * i);
        }
        return o;
    }

    private void merge(Shape3D s, long[] mask, int nu, int nv, int[] lo, int axis, int ua, int va, int d, int dir) {
        int n = Shape3D.CELLS;
        for (int v = 0; v < nv; v++) {
            for (int u = 0; u < nu; u++) {
                long c = mask[v * nu + u];
                if (c == -1) continue;
                // prostokąt nie wychodzi poza kafelek faktury
                int tu = Math.floorMod(lo[ua] + u, n), tv = Math.floorMod(lo[va] + v, n), w = 1, h = 1;
                while (u + w < nu && tu + w < n && mask[v * nu + u + w] == c) w++;
                grow:
                while (v + h < nv && tv + h < n) {
                    for (int k = 0; k < w; k++) if (mask[(v + h) * nu + u + k] != c) break grow;
                    h++;
                }
                for (int y = 0; y < h; y++) Arrays.fill(mask, (v + y) * nu + u, (v + y) * nu + u + w, -1);
                float[][] q = new float[4][3];
                for (int k = 0; k < 4; k++) {
                    int[] g = new int[3];
                    g[axis] = d + (dir > 0 ? 1 : 0);
                    g[ua] = lo[ua] + u + (k == 1 || k == 2 ? w : 0);
                    g[va] = lo[va] + v + (k >= 2 ? h : 0);
                    q[k][0] = g[0] * cell + ox;
                    q[k][1] = g[1] * cell + oy;
                    q[k][2] = g[2] * cell + oz;
                }
                float[] nrm = new float[3];
                nrm[axis] = dir;
                s.quad(q, nrm, (int) (c >> 34 & 15), tu, tv, tu + w, tv + h, (int) c);
            }
        }
    }
}
