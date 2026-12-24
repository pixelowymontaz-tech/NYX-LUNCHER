package dev.nyx.client.ui;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Arrays;
import java.util.List;

/**
 * Programowy renderer podglądów 3D: światło na każdy piksel, odbicia na metalu, przezroczyste szkło, poświata i wygładzone krawędzie.
 * Działa w wątku w tle – panel dostaje gotowy obraz ARGB.
 */
public final class Render3D {
    /** Element sceny: część modelu, tekstura (kwadrat, potęga niepotrzebna) i macierz do przestrzeni kamery (X w prawo, Y w górę, Z do widza). */
    public record Item(Shape3D.Part part, int[] tex, int texW, int texH, Matrix4f m) {
    }

    private static final int SS = 2;
    public final int W, H;
    private final int w, h;
    private final float[] zb, col, glow;
    private final float[] cov;
    /** Skala w pikselach na jednostkę, środek obrazu i odległość kamery (perspektywa). */
    public float scale = 10, cx, cy, dist = 90;

    public Render3D(int width, int height) {
        W = width;
        H = height;
        w = W * SS;
        h = H * SS;
        zb = new float[w * h];
        col = new float[w * h * 3];
        glow = new float[w * h * 3];
        cov = new float[w * h];
        cx = W / 2f;
        cy = H / 2f;
    }

    public void render(List<Item> items, int[] out) {
        Arrays.fill(zb, -1e9f);
        Arrays.fill(col, 0);
        Arrays.fill(glow, 0);
        Arrays.fill(cov, 0);
        for (int pass = 0; pass < 2; pass++) {
            for (Item it : items) {
                boolean glass = it.part.mat == Shape3D.Mat.GLASS;
                if (glass == (pass == 1)) draw(it, glass);
            }
        }
        resolve(out);
    }

    private final float[] sx = new float[4], sy = new float[4], sz = new float[4], su = new float[4], sv = new float[4];
    private final float[][] sn = new float[4][3];
    private final int[] sc = new int[4];

    private void draw(Item it, boolean glass) {
        float[] a = it.part.d;
        Vector3f t = new Vector3f();
        Matrix3f nm = new Matrix3f(it.m).invert().transpose();
        for (int q = 0; q + 3 < it.part.verts; q += 4) {
            for (int k = 0; k < 4; k++) {
                int o = (q + k) * Shape3D.STRIDE;
                it.m.transformPosition(a[o], a[o + 1], a[o + 2], t);
                float f = dist / Math.max(1, dist - t.z);
                sx[k] = (cx + t.x * scale * f) * SS;
                sy[k] = (cy - t.y * scale * f) * SS;
                sz[k] = t.z;
                su[k] = a[o + 3];
                sv[k] = a[o + 4];
                sc[k] = Float.floatToRawIntBits(a[o + 8]);
                nm.transform(a[o + 5], a[o + 6], a[o + 7], t).normalize();
                sn[k][0] = t.x;
                sn[k][1] = t.y;
                sn[k][2] = t.z;
            }
            tri(it, glass, 0, 1, 2);
            tri(it, glass, 0, 2, 3);
        }
    }

    private void tri(Item it, boolean glass, int p, int q, int r) {
        float area = (sx[q] - sx[p]) * (sy[r] - sy[p]) - (sx[r] - sx[p]) * (sy[q] - sy[p]);
        if (Math.abs(area) < 1e-5f) return;
        int x0 = Math.max(0, (int) Math.floor(Math.min(sx[p], Math.min(sx[q], sx[r])))), x1 = Math.min(w - 1, (int) Math.ceil(Math.max(sx[p], Math.max(sx[q], sx[r]))));
        int y0 = Math.max(0, (int) Math.floor(Math.min(sy[p], Math.min(sy[q], sy[r])))), y1 = Math.min(h - 1, (int) Math.ceil(Math.max(sy[p], Math.max(sy[q], sy[r]))));
        float inv = 1 / area;
        Shape3D.Mat mat = it.part.mat;
        for (int y = y0; y <= y1; y++) {
            float fy = y + 0.5f;
            for (int x = x0; x <= x1; x++) {
                float fx = x + 0.5f;
                float a = ((sx[q] - fx) * (sy[r] - fy) - (sx[r] - fx) * (sy[q] - fy)) * inv, b = ((sx[r] - fx) * (sy[p] - fy) - (sx[p] - fx) * (sy[r] - fy)) * inv, c = 1 - a - b;
                if (a < 0 || b < 0 || c < 0) continue;
                int i = y * w + x;
                float z = a * sz[p] + b * sz[q] + c * sz[r];
                if (z <= zb[i]) continue;
                float u = a * su[p] + b * su[q] + c * su[r], v = a * sv[p] + b * sv[q] + c * sv[r];
                int tx = it.tex[Math.min(it.texH - 1, Math.max(0, (int) (v * it.texH))) * it.texW + Math.min(it.texW - 1, Math.max(0, (int) (u * it.texW)))];
                if ((tx >>> 24) < 100) continue;
                float cr = (a * (sc[p] >> 16 & 255) + b * (sc[q] >> 16 & 255) + c * (sc[r] >> 16 & 255)) / 255f * ((tx >> 16 & 255) / 255f);
                float cg = (a * (sc[p] >> 8 & 255) + b * (sc[q] >> 8 & 255) + c * (sc[r] >> 8 & 255)) / 255f * ((tx >> 8 & 255) / 255f);
                float cb = (a * (sc[p] & 255) + b * (sc[q] & 255) + c * (sc[r] & 255)) / 255f * ((tx & 255) / 255f);
                float nx = a * sn[p][0] + b * sn[q][0] + c * sn[r][0], ny = a * sn[p][1] + b * sn[q][1] + c * sn[r][1], nz = a * sn[p][2] + b * sn[q][2] + c * sn[r][2];
                float l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                if (l > 0) {
                    nx /= l;
                    ny /= l;
                    nz /= l;
                }
                if (nz < 0) {
                    nx = -nx;
                    ny = -ny;
                    nz = -nz;
                }
                if (mat == Shape3D.Mat.GLOW) {
                    float e = 0.80f + 0.24f * nz;
                    put(i, cr * e, cg * e, cb * e);
                    glow[i * 3] = cr;
                    glow[i * 3 + 1] = cg;
                    glow[i * 3 + 2] = cb;
                    zb[i] = z;
                    continue;
                }
                // światło główne z lewej góry, chłodne wypełnienie z prawej, niebo i krawędź
                float key = Math.max(0, nx * -0.42f + ny * 0.62f + nz * 0.66f), fill = Math.max(0, nx * 0.75f + ny * 0.05f + nz * 0.45f), sky = 0.5f + 0.5f * ny, rim = (1 - nz) * (1 - nz) * (1 - nz);
                float d = 0.30f + 0.18f * sky + 0.74f * key + 0.16f * fill;
                float hx = -0.42f * 0.55f, hy = 0.62f * 0.55f, hz = 0.915f, nh = Math.max(0, nx * hx + ny * hy + nz * hz);
                float R, G, B;
                if (mat == Shape3D.Mat.METAL || mat == Shape3D.Mat.GEM) {
                    // odbicie prostego studia: jasny sufit, ciemny horyzont, ciepła podłoga
                    float rx = 2 * nz * nx, ry = 2 * nz * ny, env = ry > 0 ? 0.52f + 0.72f * smooth(0.05f, 0.75f, ry) : 0.50f + 0.24f * smooth(0, 0.8f, -ry);
                    env += 0.7f * smooth(0.80f, 0.97f, (float) (rx * -0.55 + ry * 0.55 + (2 * nz * nz - 1) * 0.62));
                    float s = pow(nh, 60) * 0.9f, k = mat == Shape3D.Mat.GEM ? 0.55f : 0.38f;
                    float e = d * k + env * (1 - k) * 1.15f + (mat == Shape3D.Mat.GEM ? 0.16f : 0);
                    R = cr * e + s + rim * 0.12f;
                    G = cg * e + s + rim * 0.12f;
                    B = cb * e + s + rim * 0.14f;
                } else {
                    float s = mat == Shape3D.Mat.SATIN ? pow(nh, 34) * 0.42f + pow(nh, 8) * 0.06f : glass ? pow(nh, 50) * 0.8f : pow(nh, 10) * 0.03f;
                    R = cr * d + s + rim * 0.10f * (0.4f + cr);
                    G = cg * d + s + rim * 0.10f * (0.4f + cg);
                    B = cb * d * 1.02f + s + rim * 0.13f * (0.4f + cb);
                }
                if (glass) {
                    float al = (a * (sc[p] >>> 24) + b * (sc[q] >>> 24) + c * (sc[r] >>> 24)) / 255f;
                    al = Math.min(1, al + rim * 0.3f + pow(nh, 50) * 0.6f);
                    for (int k = 0; k < 3; k++) {
                        float src = k == 0 ? R : k == 1 ? G : B;
                        col[i * 3 + k] = col[i * 3 + k] * (1 - al) + src * al;
                        glow[i * 3 + k] *= 1 - al;
                    }
                    cov[i] = cov[i] + (1 - cov[i]) * al;
                } else {
                    put(i, R, G, B);
                    glow[i * 3] = glow[i * 3 + 1] = glow[i * 3 + 2] = 0;
                    zb[i] = z;
                }
            }
        }
    }

    private void put(int i, float r, float g, float b) {
        col[i * 3] = r;
        col[i * 3 + 1] = g;
        col[i * 3 + 2] = b;
        cov[i] = 1;
    }

    private static float smooth(float a, float b, float x) {
        float t = Math.max(0, Math.min(1, (x - a) / (b - a)));
        return t * t * (3 - 2 * t);
    }

    private static float pow(float x, int n) {
        float r = 1;
        while (n > 0) {
            if ((n & 1) == 1) r *= x;
            x *= x;
            n >>= 1;
        }
        return r;
    }

    /** Zmniejszenie do rozmiaru wyjściowego (wygładzenie) i poświata świecących części. */
    private void resolve(int[] out) {
        int gw = W / 2, gh = H / 2;
        float[] g = new float[gw * gh * 3];
        boolean any = false;
        int f = SS * 2;
        for (int y = 0; y < gh; y++) {
            for (int x = 0; x < gw; x++) {
                for (int k = 0; k < 3; k++) {
                    float s = 0;
                    for (int yy = 0; yy < f; yy++) for (int xx = 0; xx < f; xx++) s += glow[((y * f + yy) * w + x * f + xx) * 3 + k];
                    g[(y * gw + x) * 3 + k] = s / (f * f);
                    any |= s > 0;
                }
            }
        }
        int rad = Math.max(2, W / 38);
        if (any) for (int i = 0; i < 3; i++) g = blur(blur(g, gw, gh, rad, 1), gw, gh, rad, gw);
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                float r = 0, gg = 0, b = 0, a = 0;
                for (int yy = 0; yy < SS; yy++) {
                    for (int xx = 0; xx < SS; xx++) {
                        int i = (y * SS + yy) * w + x * SS + xx;
                        // składowe w col są już przemnożone przez krycie (szkło nad pustym tłem)
                        r += Math.min(1, col[i * 3]);
                        gg += Math.min(1, col[i * 3 + 1]);
                        b += Math.min(1, col[i * 3 + 2]);
                        a += cov[i];
                    }
                }
                float n = SS * SS;
                r /= n;
                gg /= n;
                b /= n;
                a /= n;
                if (any) {
                    float k = 0.95f * edge(x, W) * edge(y, H), gr = lin(g, gw, gh, x, y, 0) * k, gG = lin(g, gw, gh, x, y, 1) * k, gb = lin(g, gw, gh, x, y, 2) * k;
                    r += gr;
                    gg += gG;
                    b += gb;
                    a = Math.min(1, Math.max(a, a + (1 - a) * Math.min(1, Math.max(gr, Math.max(gG, gb)))));
                }
                if (a < 0.004f) {
                    out[y * W + x] = 0;
                    continue;
                }
                out[y * W + x] = Math.round(a * 255) << 24 | byt(r / a) << 16 | byt(gg / a) << 8 | byt(b / a);
            }
        }
        bleed(out);
    }

    /** Poświata gaśnie przy brzegu obrazu, żeby nie było widać krawędzi. */
    private static float edge(int x, int n) {
        return smooth(0, 0.10f, Math.min(x + 0.5f, n - x - 0.5f) / n);
    }

    private static float lin(float[] g, int w, int h, int x, int y, int c) {
        float fx = Math.max(0, Math.min(w - 1.001f, (x + 0.5f) / 2 - 0.5f)), fy = Math.max(0, Math.min(h - 1.001f, (y + 0.5f) / 2 - 0.5f));
        int x0 = (int) fx, y0 = (int) fy, x1 = Math.min(w - 1, x0 + 1), y1 = Math.min(h - 1, y0 + 1);
        fx -= x0;
        fy -= y0;
        float a = g[(y0 * w + x0) * 3 + c] * (1 - fx) + g[(y0 * w + x1) * 3 + c] * fx, b = g[(y1 * w + x0) * 3 + c] * (1 - fx) + g[(y1 * w + x1) * 3 + c] * fx;
        return a + (b - a) * fy;
    }

    /** Puste piksele dostają kolor sąsiada (bez krycia), żeby wygładzanie tekstury nie robiło ciemnej obwódki. */
    private void bleed(int[] o) {
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                int i = y * W + x;
                if (o[i] != 0) continue;
                int c = x > 0 && (o[i - 1] >>> 24) != 0 ? o[i - 1] : x < W - 1 && (o[i + 1] >>> 24) != 0 ? o[i + 1] : y > 0 && (o[i - W] >>> 24) != 0 ? o[i - W] : y < H - 1 ? o[i + W] : 0;
                if ((c >>> 24) != 0) o[i] = c & 0xFFFFFF;
            }
        }
    }

    private static int byt(float v) {
        return Math.max(0, Math.min(255, Math.round(v * 255)));
    }

    private static float[] blur(float[] s, int w, int h, int rad, int step) {
        float[] o = new float[s.length];
        int lines = step == 1 ? h : w, n = step == 1 ? w : h, ls = step == 1 ? w : 1;
        float k = 1f / (rad * 2 + 1);
        for (int l = 0; l < lines; l++) {
            for (int c = 0; c < 3; c++) {
                float sum = 0;
                for (int i = 0; i <= Math.min(rad, n - 1); i++) sum += s[(l * ls + i * step) * 3 + c];
                for (int i = 0; i < n; i++) {
                    o[(l * ls + i * step) * 3 + c] = sum * k;
                    if (i + rad + 1 < n) sum += s[(l * ls + (i + rad + 1) * step) * 3 + c];
                    if (i - rad >= 0) sum -= s[(l * ls + (i - rad) * step) * 3 + c];
                }
            }
        }
        return o;
    }
}
