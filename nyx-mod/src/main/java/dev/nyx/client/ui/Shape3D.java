package dev.nyx.client.ui;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;

/**
 * Model 3D kosmetyku: ściany z klocków ({@link Voxel}) i gładkie bryły z pierścieni (płomień). Jednostka = piksel modelu gracza, oś Y w górę, przód postaci = −Z.
 * Bez zależności od gry – ten sam model rysuje świat i podgląd w panelu.
 */
public final class Shape3D {
    /** Materiał części: matowy, satynowy, metal, klejnot, szkło (przezroczyste) i świecący. */
    public enum Mat {CLOTH, SATIN, METAL, GEM, GLASS, GLOW}

    /** Ruch części: brak, obrót wokół Y, unoszenie, migotanie (skala Y), machanie wokół osi Y w punkcie zaczepienia. */
    public enum Anim {NONE, SPIN, BOB, FLICKER, FLAP}

    /** x, y, z, u, v, nx, ny, nz, kolor (ARGB jako bity floata). */
    public static final int STRIDE = 9;
    /** Ile pikseli faktury ma bok kafelka atlasu. */
    static final int CELLS = 32;

    public static final class Part {
        public final Mat mat;
        public final Anim anim;
        public final float px, py, pz, speed;
        public float[] d = new float[STRIDE * 4 * 128];
        public int verts;

        Part(Mat mat, Anim anim, float px, float py, float pz, float speed) {
            this.mat = mat;
            this.anim = anim;
            this.px = px;
            this.py = py;
            this.pz = pz;
            this.speed = speed;
        }

        /** Macierz ruchu części w chwili {@code t} (sekundy). */
        public void animate(Matrix4f m, float t) {
            switch (anim) {
                case SPIN -> m.translate(px, py, pz).rotateY(t * speed).translate(-px, -py, -pz);
                case BOB -> m.translate(0, (float) Math.sin(t * speed) * 0.35f, 0);
                case FLICKER -> {
                    float k = 1 + 0.10f * (float) Math.sin(t * speed + px * 2.1f + pz * 1.7f) + 0.06f * (float) Math.sin(t * speed * 2.3f + px + pz * 3);
                    m.translate(px, py, pz).rotateZ(0.05f * (float) Math.sin(t * speed * 0.7f + pz)).scale(1, k, 1).translate(-px, -py, -pz);
                }
                case FLAP -> m.translate(px, py, pz).rotateY((float) Math.sin(t * speed) * 0.28f * Math.signum(px)).translate(-px, -py, -pz);
                default -> {
                }
            }
        }
    }

    public final List<Part> parts = new ArrayList<>();
    private Part cur;
    private final Deque<Matrix4f> stack = new ArrayDeque<>();
    private Matrix4f at = new Matrix4f();
    private int tile, col = -1;
    /** Przeróbka punktów następnej bryły (x, y, z; kąt) oraz jej kolor w (u, v); obie działają jeden raz. */
    private Mod mod;
    private Paint paint;
    private boolean flat;
    /** Dokładność siatki: 1 = podgląd w panelu, mniej = świat (tańsze rysowanie). */
    private final float detail;

    public Shape3D(float detail) {
        this.detail = detail;
    }

    /** Z daleka klocki bez cieniowania: mniej ścian. */
    boolean shaded() {
        return detail >= 0.4f;
    }

    /** Model do gry (nie podgląd w panelu): cieniowanie w grubszych krokach. */
    boolean world() {
        return detail < 1;
    }

    /** Usuń ściany w całości schowane w ciele: |x|, |z| ≤ {@code h}, y w przedziale. Założonej rzeczy nigdy tam nie widać. */
    void trim(float h, float y0, float y1) {
        int n = STRIDE * 4;
        for (Part p : parts) {
            if (p.anim != Anim.NONE) continue;
            int to = 0;
            for (int q = 0; q < p.verts / 4; q++) {
                boolean in = true;
                for (int i = 0; i < 4 && in; i++) {
                    int o = q * n + i * STRIDE;
                    in = Math.abs(p.d[o]) <= h && Math.abs(p.d[o + 2]) <= h && p.d[o + 1] >= y0 && p.d[o + 1] <= y1;
                }
                if (!in) System.arraycopy(p.d, q * n, p.d, to++ * n, n);
            }
            p.verts = to * 4;
        }
    }

    private int seg(int n) {
        return detail >= 1 || n < 10 ? n : n >= 16 && n % 8 == 0 ? Math.max(16, Math.round(n * detail / 8) * 8) : Math.max(6, Math.round(n * detail));
    }

    public interface Mod {
        void at(float[] p, float angle);
    }

    public interface Paint {
        int at(float u, float v);
    }

    // ── stan ──

    Shape3D mat(Mat m) {
        return part(m, Anim.NONE, 0, 0, 0, 0);
    }

    Shape3D part(Mat m, Anim an, float px, float py, float pz, float speed) {
        Vector3f p = at.transformPosition(new Vector3f(px, py, pz));
        for (Part q : parts) {
            if (q.mat == m && q.anim == an && q.speed == speed && (an == Anim.NONE || an == Anim.BOB || q.px == p.x && q.py == p.y && q.pz == p.z)) {
                cur = q;
                return this;
            }
        }
        parts.add(cur = new Part(m, an, p.x, p.y, p.z, speed));
        return this;
    }

    Shape3D col(int c) {
        col = c;
        return this;
    }

    Shape3D tile(int t) {
        tile = t;
        return this;
    }

    Shape3D mod(Mod m) {
        mod = m;
        return this;
    }

    Shape3D paint(Paint p) {
        paint = p;
        return this;
    }

    /** Następna bryła ma ostre fasety zamiast gładkiego cieniowania. */
    Shape3D flat() {
        flat = true;
        return this;
    }

    Shape3D push() {
        stack.push(new Matrix4f(at));
        return this;
    }

    Shape3D pop() {
        at = stack.pop();
        return this;
    }

    Shape3D move(float x, float y, float z) {
        at.translate(x, y, z);
        return this;
    }

    Shape3D rot(float dx, float dy, float dz) {
        at.rotateY((float) Math.toRadians(dy)).rotateX((float) Math.toRadians(dx)).rotateZ((float) Math.toRadians(dz));
        return this;
    }

    Shape3D scale(float x, float y, float z) {
        at.scale(x, y, z);
        return this;
    }

    /** To samo po obu stronach (odbicie w osi X). */
    Shape3D both(Runnable r) {
        r.run();
        push().scale(-1, 1, 1);
        r.run();
        return pop();
    }

    int quads() {
        int n = 0;
        for (Part p : parts) n += p.verts / 4;
        return n;
    }

    // ── powierzchnia z siatki punktów ──

    private void vert(float[] p, float[] n, float u, float v, int c) {
        Part q = cur;
        if ((q.verts + 1) * STRIDE > q.d.length) q.d = Arrays.copyOf(q.d, q.d.length * 2);
        int o = q.verts++ * STRIDE;
        q.d[o] = p[0];
        q.d[o + 1] = p[1];
        q.d[o + 2] = p[2];
        // kafelek atlasu 4×4 z marginesem na filtrowanie
        q.d[o + 3] = (tile % 4 + 0.03f + 0.94f * Math.max(0, Math.min(1, u))) / 4f;
        q.d[o + 4] = (tile / 4 + 0.03f + 0.94f * Math.max(0, Math.min(1, v))) / 4f;
        q.d[o + 5] = n[0];
        q.d[o + 6] = n[1];
        q.d[o + 7] = n[2];
        q.d[o + 8] = Float.intBitsToFloat(c);
    }

    /** Czworokąt z klocków: róg faktury i jego przeciwległy róg w pikselach kafelka ({@link #CELLS} na bok, bez marginesu). */
    void quad(float[][] p, float[] n, int tl, int u0, int v0, int u1, int v1, int c) {
        Vector3f t = at.transformDirection(new Vector3f(n[0], n[1], n[2])).normalize();
        float[] nn = {t.x, t.y, t.z};
        for (int k = 0; k < 4; k++) {
            at.transformPosition(p[k][0], p[k][1], p[k][2], t);
            vert(new float[]{t.x, t.y, t.z}, nn, 0, 0, c);
            int o = (cur.verts - 1) * STRIDE;
            // odrobina do środka, żeby nie złapać sąsiedniego piksela
            cur.d[o + 3] = (tl % 4 + (k == 1 || k == 2 ? u1 - 0.02f : u0 + 0.02f) / CELLS) / 4f;
            cur.d[o + 4] = (tl / 4 + (k >= 2 ? v1 - 0.02f : v0 + 0.02f) / CELLS) / 4f;
        }
    }

    private static float[] cross(float[] a, float[] b, float[] c, float[] d) {
        float ux = c[0] - a[0], uy = c[1] - a[1], uz = c[2] - a[2], vx = d[0] - b[0], vy = d[1] - b[1], vz = d[2] - b[2];
        return new float[]{uy * vz - uz * vy, uz * vx - ux * vz, ux * vy - uy * vx};
    }

    private static float[] norm(float[] n) {
        float l = (float) Math.sqrt(n[0] * n[0] + n[1] * n[1] + n[2] * n[2]);
        return l < 1e-9f ? new float[]{0, 1, 0} : new float[]{n[0] / l, n[1] / l, n[2] / l};
    }

    /**
     * Siatka punktów [wiersz][kolumna] → czworokąty. {@code wrap}: ostatnia kolumna łączy się z pierwszą.
     * {@code out}: null = na zewnątrz bryły, inaczej normalne mają patrzeć w tę stronę.
     */
    private void surface(float[][][] g, int[][] c, boolean wrap, float[] out) {
        int rows = g.length, cols = g[0].length;
        float[][][] p = new float[rows][cols][];
        Vector3f t = new Vector3f();
        float cx = 0, cy = 0, cz = 0;
        for (int i = 0; i < rows; i++) {
            for (int j = 0; j < cols; j++) {
                at.transformPosition(g[i][j][0], g[i][j][1], g[i][j][2], t);
                p[i][j] = new float[]{t.x, t.y, t.z};
                cx += t.x;
                cy += t.y;
                cz += t.z;
            }
        }
        cx /= rows * cols;
        cy /= rows * cols;
        cz /= rows * cols;
        int qc = wrap ? cols : cols - 1;
        float[][][] fn = new float[rows - 1][qc][];
        float vol = 0;
        for (int i = 0; i < rows - 1; i++) {
            for (int j = 0; j < qc; j++) {
                int k = (j + 1) % cols;
                float[] n = fn[i][j] = cross(p[i][j], p[i][k], p[i + 1][k], p[i + 1][j]);
                float mx = (p[i][j][0] + p[i + 1][k][0]) / 2 - cx, my = (p[i][j][1] + p[i + 1][k][1]) / 2 - cy, mz = (p[i][j][2] + p[i + 1][k][2]) / 2 - cz;
                vol += out == null ? n[0] * mx + n[1] * my + n[2] * mz : 0;
            }
        }
        if (out != null) {
            at.transformDirection(out[0], out[1], out[2], t);
            for (float[][] r : fn) for (float[] n : r) vol += n[0] * t.x + n[1] * t.y + n[2] * t.z;
        }
        if (vol < 0) for (float[][] r : fn) for (float[] n : r) for (int k = 0; k < 3; k++) n[k] = -n[k];
        float[][][] vn = new float[rows][cols][3];
        for (int i = 0; i < rows - 1; i++) {
            for (int j = 0; j < qc; j++) {
                int k = (j + 1) % cols;
                for (int x = 0; x < 3; x++) {
                    vn[i][j][x] += fn[i][j][x];
                    vn[i][k][x] += fn[i][j][x];
                    vn[i + 1][j][x] += fn[i][j][x];
                    vn[i + 1][k][x] += fn[i][j][x];
                }
            }
        }
        for (int i = 0; i < rows; i++) {
            // biegun: cały wiersz w jednym punkcie dostaje wspólną normalną
            float w = 0;
            for (int j = 1; j < cols; j++) w = Math.max(w, Math.abs(p[i][j][0] - p[i][0][0]) + Math.abs(p[i][j][1] - p[i][0][1]) + Math.abs(p[i][j][2] - p[i][0][2]));
            if (w < 1e-3f) {
                float[] s = new float[3];
                for (float[] n : vn[i]) for (int x = 0; x < 3; x++) s[x] += n[x];
                for (int j = 0; j < cols; j++) vn[i][j] = s.clone();
            }
            for (int j = 0; j < cols; j++) vn[i][j] = norm(vn[i][j]);
        }
        for (int i = 0; i < rows - 1; i++) {
            float v0 = i / (rows - 1f), v1 = (i + 1) / (rows - 1f);
            for (int j = 0; j < qc; j++) {
                int k = (j + 1) % cols;
                float u0 = j / (float) qc, u1 = (j + 1) / (float) qc;
                float[] f = flat ? norm(fn[i][j]) : null;
                vert(p[i][j], flat ? f : vn[i][j], u0, 1 - v0, c[i][j]);
                vert(p[i][k], flat ? f : vn[i][k], u1, 1 - v0, c[i][k]);
                vert(p[i + 1][k], flat ? f : vn[i + 1][k], u1, 1 - v1, c[i + 1][k]);
                vert(p[i + 1][j], flat ? f : vn[i + 1][j], u0, 1 - v1, c[i + 1][j]);
            }
        }
    }

    // ── bryły z pierścieni ──

    /** Pierścień: wysokość, promienie, kształt (2 = koło, 7 = zaokrąglony kwadrat), środek, pochylenie i kolor. */
    public static final class Ring {
        final float y, rx, rz, p;
        float cx, cz, ax, az;
        Integer c;

        Ring(float y, float rx, float rz, float p) {
            this.y = y;
            this.rx = rx;
            this.rz = rz;
            this.p = p;
        }

        Ring at(float x, float z) {
            cx = x;
            cz = z;
            return this;
        }

        /** Pochylenie pierścienia w stopniach wokół osi X i Z. */
        Ring tilt(float x, float z) {
            ax = x;
            az = z;
            return this;
        }

        Ring c(int color) {
            c = color;
            return this;
        }

        float[] v() {
            return new float[]{y, rx, rz, p, cx, cz, ax, az};
        }
    }

    static Ring r(float y, float rad, float p) {
        return new Ring(y, rad, rad, p);
    }

    static Ring r(float y, float rx, float rz, float p) {
        return new Ring(y, rx, rz, p);
    }

    static float[] superPoint(float rx, float rz, float p, double th) {
        double c = Math.cos(th), s = Math.sin(th), k = 1 / Math.pow(Math.pow(Math.abs(c), p) + Math.pow(Math.abs(s), p), 1 / p);
        return new float[]{(float) (rx * k * c), 0, (float) (rz * k * s)};
    }

    Shape3D loft(int seg, Ring... rs) {
        return loft(seg, 3, rs);
    }

    /** Bryła przez kolejne pierścienie, wygładzona krzywą; powtórzony pierścień daje ostrą krawędź. {@code sub} = podział między pierścieniami. */
    Shape3D loft(int seg, int sub, Ring... rs) {
        seg = seg(seg);
        if (detail < 1) sub = Math.max(1, Math.round(sub * detail));
        int from = 0;
        List<float[]> all = new ArrayList<>();
        List<Integer> cols = new ArrayList<>(), breaks = new ArrayList<>();
        for (int i = 1; i <= rs.length; i++) {
            if (i < rs.length && !Arrays.equals(rs[i].v(), rs[i - 1].v())) continue;
            for (int k = from; k < i - 1; k++) {
                float[] a = rs[Math.max(from, k - 1)].v(), b = rs[k].v(), c = rs[k + 1].v(), d = rs[Math.min(i - 1, k + 2)].v();
                int cb = rs[k].c == null ? col : rs[k].c, cc = rs[k + 1].c == null ? col : rs[k + 1].c;
                for (int s = 0; s < sub; s++) {
                    float t = s / (float) sub;
                    float[] o = new float[8];
                    for (int x = 0; x < 8; x++) {
                        o[x] = sub == 1 ? b[x] : 0.5f * (2 * b[x] + (c[x] - a[x]) * t + (2 * a[x] - 5 * b[x] + 4 * c[x] - d[x]) * t * t + (3 * b[x] - a[x] - 3 * c[x] + d[x]) * t * t * t);
                    }
                    o[1] = Math.max(0, o[1]);
                    o[2] = Math.max(0, o[2]);
                    o[3] = Math.max(1.2f, o[3]);
                    all.add(o);
                    cols.add(mix(cb, cc, t));
                }
            }
            all.add(rs[i - 1].v());
            cols.add(rs[i - 1].c == null ? col : rs[i - 1].c);
            breaks.add(all.size());
            from = i;
        }
        int start = 0, total = all.size();
        Mod md = mod;
        Paint pt = paint;
        mod = null;
        paint = null;
        for (int end : breaks) {
            if (end - start >= 2) {
                float[][][] g = new float[end - start][seg][];
                int[][] c = new int[end - start][seg];
                for (int i = start; i < end; i++) {
                    float[] o = all.get(i);
                    Matrix4f m = o[6] == 0 && o[7] == 0 ? null : new Matrix4f().rotateX((float) Math.toRadians(o[6])).rotateZ((float) Math.toRadians(o[7]));
                    for (int j = 0; j < seg; j++) {
                        double th = 2 * Math.PI * j / seg;
                        float[] q = superPoint(o[1], o[2], o[3], th);
                        if (m != null) {
                            Vector3f t = m.transformPosition(new Vector3f(q[0], q[1], q[2]));
                            q = new float[]{t.x, t.y, t.z};
                        }
                        q[0] += o[4];
                        q[1] += o[0];
                        q[2] += o[5];
                        if (md != null) md.at(q, (float) th);
                        g[i - start][j] = q;
                        c[i - start][j] = pt == null ? cols.get(i) : pt.at(j / (float) seg, i / (total - 1f));
                    }
                }
                surface(g, c, true, null);
            }
            start = end;
        }
        flat = false;
        return this;
    }

    Shape3D ball(float x, float y, float z, float rx, float ry, float rz, int seg, int rows) {
        if (detail < 1) {
            seg = Math.max(6, Math.round(seg * detail));
            rows = Math.max(4, Math.round(rows * detail));
        }
        Mod md = mod;
        Paint pt = paint;
        mod = null;
        paint = null;
        float[][][] g = new float[rows + 1][seg][];
        int[][] c = new int[rows + 1][seg];
        for (int i = 0; i <= rows; i++) {
            double a = Math.PI * i / rows - Math.PI / 2;
            for (int j = 0; j < seg; j++) {
                double th = 2 * Math.PI * j / seg;
                float[] q = {(float) (Math.cos(a) * Math.cos(th)), (float) Math.sin(a), (float) (Math.cos(a) * Math.sin(th))};
                if (i == 0 || i == rows) q[0] = q[2] = 0;
                if (md != null) md.at(q, (float) th);
                g[i][j] = new float[]{x + q[0] * rx, y + q[1] * ry, z + q[2] * rz};
                c[i][j] = pt == null ? col : pt.at(j / (float) seg, i / (float) rows);
            }
        }
        surface(g, c, true, null);
        flat = false;
        return this;
    }

    // ── kolory ──

    static int mix(int a, int b, float t) {
        int o = 0;
        for (int s = 0; s < 32; s += 8) {
            int x = (a >>> s) & 255, y = (b >>> s) & 255;
            o |= Math.round(x + (y - x) * t) << s;
        }
        return o;
    }

    /** Jaśniej (k &gt; 1) lub ciemniej; alfa bez zmian. */
    static int sh(int c, float k) {
        int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
        if (k > 1) return mix(c, c | 0xFFFFFF, Math.min(1, k - 1));
        return c & 0xFF000000 | Math.round(r * k) << 16 | Math.round(g * k) << 8 | Math.round(b * k);
    }
}
