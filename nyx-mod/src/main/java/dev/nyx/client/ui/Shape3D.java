package dev.nyx.client.ui;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;

/**
 * Budowniczy modeli 3D kosmetyków: bryły obrotowe o zaokrąglonym przekroju, rury po krzywej, cienkie płaty, wytłoczenia i kryształy,
 * z gładkimi normalnymi. Jednostka = piksel modelu gracza, oś Y w górę, przód postaci = −Z.
 * Bez zależności od gry – ten sam model rysuje świat i podgląd w panelu.
 */
public final class Shape3D {
    /** Materiał części: matowy, satynowy, metal, klejnot, szkło (przezroczyste) i świecący. */
    public enum Mat {CLOTH, SATIN, METAL, GEM, GLASS, GLOW}

    /** Ruch części: brak, obrót wokół Y, unoszenie, migotanie (skala Y), machanie wokół osi Y w punkcie zaczepienia. */
    public enum Anim {NONE, SPIN, BOB, FLICKER, FLAP}

    /** x, y, z, u, v, nx, ny, nz, kolor (ARGB jako bity floata). */
    public static final int STRIDE = 9;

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

    private int seg(int n) {
        return detail >= 1 || n < 10 ? n : n >= 16 && n % 8 == 0 ? Math.max(16, Math.round(n * detail / 8) * 8) : Math.max(6, Math.round(n * detail));
    }

    public interface Mod {
        void at(float[] p, float angle);
    }

    public interface Paint {
        int at(float u, float v);
    }

    public interface Sheet {
        /** Punkt płata dla s, t ∈ [0, 1]. */
        float[] at(float s, float t);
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

    /** Płaskie denko (koło lub zaokrąglony kwadrat) patrzące w górę albo w dół. */
    Shape3D disc(int seg, Ring ring, boolean up) {
        seg = seg(seg);
        float[][][] g = new float[2][seg][];
        int[][] c = new int[2][seg];
        for (int j = 0; j < seg; j++) {
            double th = 2 * Math.PI * j / seg;
            float[] q = superPoint(ring.rx, ring.rz, ring.p, th);
            g[0][j] = new float[]{q[0] + ring.cx, ring.y, q[2] + ring.cz};
            g[1][j] = new float[]{ring.cx, ring.y, ring.cz};
            if (mod != null) for (int i = 0; i < 2; i++) mod.at(g[i][j], (float) th);
            c[0][j] = c[1][j] = ring.c == null ? col : ring.c;
        }
        mod = null;
        surface(g, c, true, new float[]{0, up ? 1 : -1, 0});
        return this;
    }

    /** Rondo z grubością między dwoma obrysami. */
    Shape3D brim(int seg, float y, float thick, float in, float pIn, float outX, float outZ, float pOut, int top, int under) {
        float mx = (in + outX) / 2, mz = (in + outZ) / 2, pm = (pIn + pOut) / 2, h = thick / 2;
        return loft(seg, 3, r(y + h, in, in, pIn).c(top), r(y + h, mx, mz, pm).c(top), r(y + h * 0.9f, outX - h * 0.4f, outZ - h * 0.4f, pOut).c(top),
                r(y, outX, outZ, pOut).c(top), r(y - h * 0.9f, outX - h * 0.4f, outZ - h * 0.4f, pOut).c(under), r(y - h, mx, mz, pm).c(under), r(y - h, in, in, pIn).c(under));
    }

    Shape3D ball(float x, float y, float z, float rad) {
        return ball(x, y, z, rad, rad, rad, 12, 8);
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

    /** Prostopadłościan z zaokrąglonymi krawędziami. */
    Shape3D box(float x, float y, float z, float hx, float hy, float hz, float bevel) {
        float b = Math.min(bevel, Math.min(hx, Math.min(hy, hz)) * 0.98f);
        push().move(x, y, z);
        int seg = 16;
        if (detail < 1) {
            // świat: zwykłe pudełko, 6 ścian
            paint = null;
            float[][][] g = new float[2][4][];
            int[][] c = new int[2][4];
            for (int i = 0; i < 2; i++) {
                for (int j = 0; j < 4; j++) {
                    g[i][j] = v(j == 0 || j == 3 ? hx : -hx, i == 0 ? -hy : hy, j < 2 ? hz : -hz);
                    c[i][j] = col;
                }
            }
            flat = true;
            surface(g, c, true, null);
            for (int i = 0; i < 2; i++) surface(new float[][][]{{g[i][0], g[i][1]}, {g[i][3], g[i][2]}}, c, false, v(0, i == 0 ? -1 : 1, 0));
            flat = false;
            return pop();
        }
        paint = null;
        loft(seg, 1, r(-hy, hx - b, hz - b, 14), r(-hy + b * 0.3f, hx - b * 0.3f, hz - b * 0.3f, 14), r(-hy + b, hx, hz, 14), r(-hy + b, hx, hz, 14), r(hy - b, hx, hz, 14), r(hy - b, hx, hz, 14),
                r(hy - b * 0.3f, hx - b * 0.3f, hz - b * 0.3f, 14), r(hy, hx - b, hz - b, 14));
        disc(seg, r(hy, hx - b, hz - b, 14), true);
        disc(seg, r(-hy, hx - b, hz - b, 14), false);
        return pop();
    }

    // ── rury i płaty ──

    /** Rura po krzywej z punktów {x, y, z}; promień zmienia się od {@code r0} do {@code r1} (0 = szpic). */
    Shape3D pipe(int sides, boolean closed, float r0, float r1, float[]... pts) {
        int n = pts.length;
        float[] rad = new float[n];
        for (int i = 0; i < n; i++) rad[i] = r0 + (r1 - r0) * i / Math.max(1, n - 1f);
        return pipe(sides, closed, rad, pts);
    }

    Shape3D pipe(int sides, boolean closed, float[] rad, float[]... pts) {
        if (detail < 1) {
            sides = Math.max(4, Math.round(sides * detail));
            if (pts.length >= 12) {
                int m = closed ? pts.length / 2 : (pts.length + 2) / 2;
                float[][] np = new float[m][];
                float[] nr = new float[m];
                for (int i = 0; i < m; i++) {
                    int k = Math.min(pts.length - 1, i * 2);
                    np[i] = pts[k];
                    nr[i] = rad[k];
                }
                pts = np;
                rad = nr;
            }
        }
        int n = pts.length, rows = closed ? n + 1 : n;
        float[][][] g = new float[rows][sides][];
        int[][] c = new int[rows][sides];
        Paint pt = paint;
        paint = null;
        Vector3f side = null, first = null;
        float twist = 0;
        for (int pass = closed ? 0 : 1; pass < 2; pass++) {
            side = null;
            for (int i = 0; i < rows; i++) {
                int k = i % n;
                float[] a = pts[closed ? (k - 1 + n) % n : Math.max(0, k - 1)], b = pts[closed ? (k + 1) % n : Math.min(n - 1, k + 1)];
                Vector3f dir = new Vector3f(b[0] - a[0], b[1] - a[1], b[2] - a[2]);
                if (dir.lengthSquared() < 1e-12f) dir.set(0, 1, 0);
                dir.normalize();
                if (side == null) {
                    side = Math.abs(dir.y) > 0.9f ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0);
                    side.sub(new Vector3f(dir).mul(side.dot(dir))).normalize();
                    first = new Vector3f(side);
                } else side.sub(new Vector3f(dir).mul(side.dot(dir))).normalize();
                Vector3f up = new Vector3f(dir).cross(side);
                if (pass == 0) {
                    if (i == rows - 1) twist = (float) Math.atan2(first.dot(up), first.dot(side));
                    continue;
                }
                for (int j = 0; j < sides; j++) {
                    double th = 2 * Math.PI * j / sides + twist * i / (rows - 1f);
                    float co = (float) Math.cos(th) * rad[k], si = (float) Math.sin(th) * rad[k];
                    g[i][j] = new float[]{pts[k][0] + side.x * co + up.x * si, pts[k][1] + side.y * co + up.y * si, pts[k][2] + side.z * co + up.z * si};
                    c[i][j] = pt == null ? col : pt.at(j / (float) sides, i / (rows - 1f));
                }
            }
        }
        surface(g, c, true, null);
        if (!closed) {
            for (int e = 0; e < 2; e++) {
                int i = e * (n - 1), o = e == 0 ? 1 : n - 2;
                if (rad[i] < 0.02f) continue;
                float[][][] cap = {g[i], new float[sides][]};
                int[][] cc = {c[i], c[i]};
                Arrays.fill(cap[1], pts[i]);
                surface(cap, cc, true, new float[]{pts[i][0] - pts[o][0], pts[i][1] - pts[o][1], pts[i][2] - pts[o][2]});
            }
        }
        flat = false;
        return this;
    }

    /** Punkty łuku (stopnie) w płaszczyźnie XY o środku (cx, cy, cz). */
    static float[][] arc(int n, float cx, float cy, float cz, float rx, float ry, float a0, float a1) {
        float[][] o = new float[n][];
        for (int i = 0; i < n; i++) {
            double a = Math.toRadians(a0 + (a1 - a0) * i / (n - 1f));
            o[i] = new float[]{cx + rx * (float) Math.cos(a), cy + ry * (float) Math.sin(a), cz};
        }
        return o;
    }

    /** Zamknięty obrys poziomy (zaokrąglony kwadrat lub koło) na wysokości y. */
    static float[][] loop(int n, float y, float rx, float rz, float p) {
        float[][] o = new float[n][];
        for (int i = 0; i < n; i++) {
            o[i] = superPoint(rx, rz, p, 2 * Math.PI * i / n);
            o[i][1] = y;
        }
        return o;
    }

    /** Krzywa Béziera przez punkty sterujące. */
    static float[][] curve(int n, float[]... k) {
        float[][] o = new float[n][];
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f);
            float[][] w = new float[k.length][];
            for (int a = 0; a < k.length; a++) w[a] = k[a].clone();
            for (int m = k.length - 1; m > 0; m--) for (int a = 0; a < m; a++) for (int x = 0; x < 3; x++) w[a][x] += (w[a + 1][x] - w[a][x]) * t;
            o[i] = w[0];
        }
        return o;
    }

    static float[] v(float x, float y, float z) {
        return new float[]{x, y, z};
    }

    /** Cienki płat z grubością (daszek, płatek, pióro, liść); kolor wierzchu, spodu albo {@link #paint}. */
    Shape3D sheet(int ns, int nt, float thick, int top, int under, Sheet f) {
        if (detail < 1) {
            if (ns > 3) ns = Math.max(3, Math.round(ns * detail));
            if (nt > 3) nt = Math.max(3, Math.round(nt * detail));
        }
        lastFrom = cur.verts;
        float[][][] q = new float[ns + 1][nt + 1][], a = new float[ns + 1][nt + 1][], b = new float[ns + 1][nt + 1][];
        int[][] ct = new int[ns + 1][nt + 1], cb = new int[ns + 1][nt + 1];
        for (int i = 0; i <= ns; i++) for (int j = 0; j <= nt; j++) q[i][j] = f.at(i / (float) ns, j / (float) nt);
        float[] sum = new float[3];
        for (int i = 0; i <= ns; i++) {
            for (int j = 0; j <= nt; j++) {
                float[] n = cross(q[Math.max(0, i - 1)][j], q[i][Math.min(nt, j + 1)], q[Math.min(ns, i + 1)][j], q[i][Math.max(0, j - 1)]);
                if (n[0] * n[0] + n[1] * n[1] + n[2] * n[2] < 1e-10f) {
                    // zbiegające się rogi: normalna ze środka płata
                    int im = Math.max(1, Math.min(ns - 1, i)), jm = Math.max(1, Math.min(nt - 1, j));
                    n = cross(q[im - 1][jm], q[im][Math.min(nt, jm + 1)], q[Math.min(ns, im + 1)][jm], q[im][jm - 1]);
                }
                n = norm(n);
                for (int x = 0; x < 3; x++) sum[x] += n[x];
                float h = thick / 2;
                a[i][j] = v(q[i][j][0] + n[0] * h, q[i][j][1] + n[1] * h, q[i][j][2] + n[2] * h);
                b[i][j] = v(q[i][j][0] - n[0] * h, q[i][j][1] - n[1] * h, q[i][j][2] - n[2] * h);
                ct[i][j] = paint == null ? top : paint.at(i / (float) ns, j / (float) nt);
                cb[i][j] = paint == null ? under : ct[i][j];
            }
        }
        paint = null;
        if (thick <= 0) {
            // płatek bez grubości (rysowany z obu stron)
            surface(q, ct, false, sum);
            flat = false;
            return this;
        }
        surface(a, ct, false, sum);
        surface(b, cb, false, v(-sum[0], -sum[1], -sum[2]));
        // krawędź dookoła
        int m = 2 * (ns + nt);
        float[][][] e = new float[2][m][];
        int[][] ec = new int[2][m];
        for (int k = 0; k < m; k++) {
            int i = k < ns ? k : k < ns + nt ? ns : k < 2 * ns + nt ? 2 * ns + nt - k : 0, j = k < ns ? 0 : k < ns + nt ? k - ns : k < 2 * ns + nt ? nt : m - k;
            e[0][k] = a[i][j];
            e[1][k] = b[i][j];
            ec[0][k] = ct[i][j];
            ec[1][k] = cb[i][j];
        }
        surface(e, ec, true, null);
        flat = false;
        return this;
    }

    private int lastFrom;

    /** Ostatni płat: przejście koloru wzdłuż t. */
    Shape3D gradientLast(int from, int to) {
        for (int i = lastFrom; i < cur.verts; i++) {
            int o = i * STRIDE;
            float v = ((cur.d[o + 3] * 4) % 1 - 0.03f) / 0.94f;
            cur.d[o + 8] = Float.intBitsToFloat(mix(from, to, v));
        }
        return this;
    }

    // ── wytłoczenia ──

    /** Płaski kształt z grubością w płaszczyźnie XY, przodem do −Z; {@code bevel} ścina krawędź. Obrys musi być „gwiaździsty” względem środka. */
    Shape3D extrude(float[][] o, float z, float depth, float bevel, int face, int side) {
        int n = o.length;
        float cx = 0, cy = 0;
        for (float[] p : o) {
            cx += p[0] / n;
            cy += p[1] / n;
        }
        float h = depth / 2;
        float[][] zs = {{-h, 1 - bevel}, {-h + bevel * 0.6f, 1}, {h - bevel * 0.6f, 1}, {h, 1 - bevel}};
        float[][][] g = new float[4][n][];
        for (int i = 0; i < 4; i++) {
            for (int j = 0; j < n; j++) g[i][j] = v(cx + (o[j][0] - cx) * zs[i][1], cy + (o[j][1] - cy) * zs[i][1], z + zs[i][0]);
        }
        int[] fc = new int[n], sc = new int[n];
        Arrays.fill(fc, face);
        Arrays.fill(sc, side);
        for (int i = 0; i < 3; i++) {
            flat = true;
            surface(new float[][][]{g[i], g[i + 1]}, new int[][]{i == 0 ? fc : sc, i == 2 ? fc : sc}, true, null);
        }
        for (int e = 0; e < 2; e++) {
            float[][] mid = new float[n][];
            Arrays.fill(mid, v(cx, cy, z + (e == 0 ? -h : h)));
            surface(new float[][][]{g[e == 0 ? 0 : 3], mid}, new int[][]{fc, fc}, true, v(0, 0, e == 0 ? -1 : 1));
        }
        flat = false;
        return this;
    }

    static float[][] star(int points, float outer, float inner) {
        float[][] o = new float[points * 2][];
        for (int i = 0; i < o.length; i++) {
            double a = Math.PI / 2 + Math.PI * i / points;
            float r = i % 2 == 0 ? outer : inner;
            o[i] = new float[]{r * (float) Math.cos(a), r * (float) Math.sin(a)};
        }
        return o;
    }

    static float[][] heart(int n, float s) {
        float[][] o = new float[n][];
        for (int i = 0; i < n; i++) {
            double t = 2 * Math.PI * i / n;
            o[i] = new float[]{s * (float) (Math.pow(Math.sin(t), 3)), s * (float) ((13 * Math.cos(t) - 5 * Math.cos(2 * t) - 2 * Math.cos(3 * t) - Math.cos(4 * t)) / 16)};
        }
        return o;
    }

    static float[][] round(int n, float rx, float ry, float p) {
        float[][] o = new float[n][];
        for (int i = 0; i < n; i++) {
            float[] q = superPoint(rx, ry, p, 2 * Math.PI * i / n);
            o[i] = new float[]{q[0], q[2]};
        }
        return o;
    }

    /** Oszlifowany kamień: korona u góry, ostry spód; wysokość wzdłuż Y. */
    Shape3D gem(float x, float y, float z, float rad, float h) {
        push().move(x, y, z);
        int n = detail < 1 ? 5 : 8;
        flat().loft(n, 1, r(-h, 0, 2), r(0, rad, 2), r(h * 0.42f, rad * 0.62f, 2));
        disc(n, r(h * 0.42f, rad * 0.62f, 2), true);
        return pop();
    }

    /** Wydłużony kryształ ze szpicem. */
    Shape3D shard(float x, float y, float z, float rad, float h, float tiltX, float tiltZ, int base, int tip) {
        push().move(x, y, z).rot(tiltX, 0, tiltZ);
        flat().loft(6, 1, r(-0.4f, rad * 0.75f, 2).c(base), r(h * 0.62f, rad, 2).c(mix(base, tip, 0.5f)), r(h, 0, 2).c(tip));
        return pop();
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

    static int hsv(float h, float s, float v) {
        h = (h - (float) Math.floor(h)) * 6;
        int o = 0xFF000000;
        for (int k = 0; k < 3; k++) {
            float d = Math.abs((h + (k == 0 ? 0 : k == 1 ? 4 : 2)) % 6 - 3) - 1;
            o |= Math.round(v * (1 - s + s * Math.max(0, Math.min(1, d))) * 255) << (16 - 8 * k);
        }
        return o;
    }
}
