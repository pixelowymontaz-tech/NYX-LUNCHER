package dev.nyx.client.ui;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Scena podglądu: postać ze skórką i założonymi kosmetykami albo sam przedmiot, ustawione pod {@link Render3D}.
 * Bez zależności od gry – liczy się w wątku w tle.
 */
public final class GearScene {
    /** Założona rzecz i wariant koloru. */
    public record Worn(Gear.Piece piece, int variant) {
    }

    public static final int ATLAS = 512;
    private static int[] atlas;
    private static final Map<Boolean, Shape3D.Part[]> BODY = new HashMap<>();

    private GearScene() {
    }

    public static synchronized int[] atlas() {
        if (atlas == null) atlas = Gear.atlas(ATLAS);
        return atlas;
    }

    // ── postać ──

    private static void face(Shape3D.Part p, float[][] q, float nx, float ny, float nz, float u0, float v0, float u1, float v1) {
        float[][] uv = {{u0, v0}, {u1, v0}, {u1, v1}, {u0, v1}};
        for (int i = 0; i < 4; i++) {
            if ((p.verts + 1) * Shape3D.STRIDE > p.d.length) p.d = java.util.Arrays.copyOf(p.d, p.d.length * 2);
            int o = p.verts++ * Shape3D.STRIDE;
            float[] d = {q[i][0], q[i][1], q[i][2], uv[i][0] / 64f, uv[i][1] / 64f, nx, ny, nz, Float.intBitsToFloat(-1)};
            System.arraycopy(d, 0, p.d, o, d.length);
        }
    }

    /** Pudełko ze skórki 64×64: środek w X i Z, dół na y0; {@code g} – napompowanie (druga warstwa). */
    private static void box(Shape3D.Part p, int u, int v, float w, float h, float d, float g) {
        float x0 = -w / 2 - g, x1 = w / 2 + g, y0 = -g, y1 = h + g, z0 = -d / 2 - g, z1 = d / 2 + g;
        float e = 0.02f, a = u + e, b = v + d + e, c = v + d + h - e;
        face(p, new float[][]{{x0, y1, z0}, {x1, y1, z0}, {x1, y0, z0}, {x0, y0, z0}}, 0, 0, -1, u + d + e, b, u + d + w - e, c);
        face(p, new float[][]{{x1, y1, z1}, {x0, y1, z1}, {x0, y0, z1}, {x1, y0, z1}}, 0, 0, 1, u + 2 * d + w + e, b, u + 2 * d + 2 * w - e, c);
        face(p, new float[][]{{x0, y1, z1}, {x0, y1, z0}, {x0, y0, z0}, {x0, y0, z1}}, -1, 0, 0, a, b, u + d - e, c);
        face(p, new float[][]{{x1, y1, z0}, {x1, y1, z1}, {x1, y0, z1}, {x1, y0, z0}}, 1, 0, 0, u + d + w + e, b, u + 2 * d + w - e, c);
        face(p, new float[][]{{x0, y1, z1}, {x1, y1, z1}, {x1, y1, z0}, {x0, y1, z0}}, 0, 1, 0, u + d + e, v + e, u + d + w - e, v + d - e);
        face(p, new float[][]{{x0, y0, z1}, {x1, y0, z1}, {x1, y0, z0}, {x0, y0, z0}}, 0, -1, 0, u + d + w + e, v + e, u + d + 2 * w - e, v + d - e);
    }

    /** Głowa, tułów, prawa i lewa ręka, prawa i lewa noga. */
    private static synchronized Shape3D.Part[] body(boolean slim) {
        return BODY.computeIfAbsent(slim, k -> {
            int[][] t = {{0, 0, 32, 0}, {16, 16, 16, 32}, {40, 16, 40, 32}, {32, 48, 48, 48}, {0, 16, 0, 32}, {16, 48, 0, 48}};
            float a = slim ? 3 : 4;
            float[][] s = {{8, 8, 8, 0.5f}, {8, 12, 4, 0.25f}, {a, 12, 4, 0.25f}, {a, 12, 4, 0.25f}, {4, 12, 4, 0.25f}, {4, 12, 4, 0.25f}};
            Shape3D.Part[] o = new Shape3D.Part[6];
            for (int i = 0; i < 6; i++) {
                o[i] = new Shape3D.Part(Shape3D.Mat.CLOTH, Shape3D.Anim.NONE, 0, 0, 0, 0);
                box(o[i], t[i][0], t[i][1], s[i][0], s[i][1], s[i][2], 0);
                box(o[i], t[i][2], t[i][3], s[i][0], s[i][1], s[i][2], s[i][3]);
            }
            return o;
        });
    }

    /** Macierze części ciała: jak w {@link #body}; ręce i nogi lekko pracują. */
    private static Matrix4f[] pose(Matrix4f view, boolean slim, float t) {
        float br = (float) Math.sin(t * 1.6f), ax = slim ? 5.5f : 6;
        Matrix4f[] m = new Matrix4f[6];
        m[0] = new Matrix4f(view).translate(0, 24, 0).rotateX(0.03f * br);
        m[1] = new Matrix4f(view).translate(0, 12, 0);
        for (int i = 0; i < 2; i++) {
            float k = i == 0 ? -1 : 1;
            m[2 + i] = new Matrix4f(view).translate(k * 5, 22, 0).rotateX(k * (0.10f + 0.03f * br)).rotateZ(k * (0.085f + 0.02f * br)).translate(k * (ax - 5), -10, 0);
            m[4 + i] = new Matrix4f(view).translate(k * 2, 12, 0).rotateX(-k * 0.09f).rotateZ(k * 0.02f).translate(0, -12, 0);
        }
        return m;
    }

    // ── sceny ──

    /** Kamera: obrót postaci w pionie i pochylenie; środek kadru w punkcie (0, cy, 0). */
    public static Matrix4f view(float yaw, float pitch, float cy) {
        return new Matrix4f().rotateX(pitch).rotateY(yaw).scale(1, 1, -1).translate(0, -cy, 0);
    }

    private static void add(List<Render3D.Item> out, Gear.Piece p, int variant, Matrix4f m, float t) {
        int[] tex = atlas();
        for (Shape3D.Part q : Gear.shape(p, variant, 1).parts) {
            Matrix4f mm = new Matrix4f(m);
            q.animate(mm, t);
            out.add(new Render3D.Item(q, tex, ATLAS, ATLAS, mm));
        }
    }

    public static List<Render3D.Item> character(int[] skin, int sw, int sh, boolean slim, List<Worn> worn, Matrix4f view, float t) {
        List<Render3D.Item> out = new ArrayList<>();
        Shape3D.Part[] b = body(slim);
        Matrix4f[] m = pose(view, slim, t);
        for (int i = 0; i < 6; i++) out.add(new Render3D.Item(b[i], skin, sw, sh, m[i]));
        for (Worn w : worn) {
            switch (w.piece.slot()) {
                case HEAD, FACE -> add(out, w.piece, w.variant, m[0], t);
                case NECK -> add(out, w.piece, w.variant, new Matrix4f(view).translate(0, 24, 0), t);
                case HANDS -> {
                    float k = slim ? 0.86f : 1;
                    if (!w.piece.single()) add(out, w.piece, w.variant, new Matrix4f(m[2]).scale(-k, 1, 1), t);
                    add(out, w.piece, w.variant, new Matrix4f(m[3]).scale(k, 1, 1), t);
                }
                case FEET -> {
                    add(out, w.piece, w.variant, new Matrix4f(m[4]).scale(-1, 1.004f, 1.008f), t);
                    add(out, w.piece, w.variant, m[5], t);
                }
            }
        }
        return out;
    }

    /** Sam przedmiot, wypełniający kadr; {@code yaw} obraca, {@code fill} – jaka część kadru. */
    public static List<Render3D.Item> item(Gear.Piece p, int variant, float yaw, float t, Render3D r, float fill) {
        Matrix4f v = new Matrix4f().rotateX(p.slot() == Gear.Slot.FEET ? 0.42f : p.slot() == Gear.Slot.HEAD ? 0.20f : 0.26f).rotateY(yaw + base(p)).scale(1, 1, -1);
        float[] b = bounds(p, variant);
        Matrix4f m = new Matrix4f(v).translate(-b[0], -b[1], -b[2]);
        List<Render3D.Item> out = new ArrayList<>();
        add(out, p, variant, m, t);
        r.scale = Math.min(r.W, r.H) * fill / b[3];
        r.dist = b[3] * 3.2f;
        r.cx = r.W / 2f;
        r.cy = r.H / 2f;
        return out;
    }

    private static float base(Gear.Piece p) {
        return switch (p.slot()) {
            case HANDS -> p.single() ? -1.05f : -0.75f;
            case FEET -> -0.9f;
            case FACE -> 0.42f;
            case NECK -> 0.3f;
            default -> 0.5f;
        };
    }

    private static final Map<String, float[]> BOUNDS = new java.util.concurrent.ConcurrentHashMap<>();

    /** Środek i średnica modelu (po obrocie wokół Y zawsze mieści się w kadrze). */
    private static float[] bounds(Gear.Piece p, int variant) {
        return BOUNDS.computeIfAbsent(p.id(), k -> {
            float[] lo = {1e9f, 1e9f, 1e9f}, hi = {-1e9f, -1e9f, -1e9f};
            for (Shape3D.Part q : Gear.shape(p, variant, 1).parts) {
                for (int i = 0; i < q.verts; i++) {
                    for (int a = 0; a < 3; a++) {
                        float x = q.d[i * Shape3D.STRIDE + a];
                        lo[a] = Math.min(lo[a], x);
                        hi[a] = Math.max(hi[a], x);
                    }
                }
            }
            float cx = (lo[0] + hi[0]) / 2, cy = (lo[1] + hi[1]) / 2, cz = (lo[2] + hi[2]) / 2, rr = 0;
            for (Shape3D.Part q : Gear.shape(p, variant, 1).parts) {
                for (int i = 0; i < q.verts; i++) {
                    float x = q.d[i * Shape3D.STRIDE] - cx, z = q.d[i * Shape3D.STRIDE + 2] - cz;
                    rr = Math.max(rr, x * x + z * z);
                }
            }
            float w = 2 * (float) Math.sqrt(rr);
            return new float[]{cx, cy, cz, Math.max(w, (hi[1] - lo[1]) * 1.02f + w * 0.24f)};
        });
    }
}
