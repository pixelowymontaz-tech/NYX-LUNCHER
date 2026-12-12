package dev.nyx.client.ui;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Arrays;

/**
 * Prosty model 3D z czworokątów (pozycja, uv, normalna, kolor) – noże i skrzydła Nyx.
 * Budowany raz, rysowany bez alokacji; ten sam model rysuje podgląd w panelu (programowy rasteryzer).
 */
public final class Mesh3D {
    /** x, y, z, u, v, nx, ny, nz, kolor (ARGB jako bity floata). */
    static final int STRIDE = 9;
    float[] d = new float[STRIDE * 4 * 64];
    int verts;

    // ── budowanie ──

    private void put(float x, float y, float z, float u, float v, float nx, float ny, float nz, int col) {
        if ((verts + 1) * STRIDE > d.length) d = Arrays.copyOf(d, d.length * 2);
        int o = verts++ * STRIDE;
        d[o] = x;
        d[o + 1] = y;
        d[o + 2] = z;
        d[o + 3] = u;
        d[o + 4] = v;
        d[o + 5] = nx;
        d[o + 6] = ny;
        d[o + 7] = nz;
        d[o + 8] = Float.intBitsToFloat(col);
    }

    /** Czworokąt z punktów {x,y,z,u,v}; normalna z przekątnych (działa też dla zdegenerowanych trójkątów). */
    public void quad(float[] a, float[] b, float[] c, float[] e, int col) {
        quad(a, b, c, e, col, col, col, col);
    }

    public void quad(float[] a, float[] b, float[] c, float[] e, int ca, int cb, int cc, int ce) {
        float ux = c[0] - a[0], uy = c[1] - a[1], uz = c[2] - a[2];
        float vx = e[0] - b[0], vy = e[1] - b[1], vz = e[2] - b[2];
        float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
        float l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (l < 1e-9f) {
            nx = 0;
            ny = 0;
            nz = 1;
        } else {
            nx /= l;
            ny /= l;
            nz /= l;
        }
        put(a[0], a[1], a[2], a[3], a[4], nx, ny, nz, ca);
        put(b[0], b[1], b[2], b[3], b[4], nx, ny, nz, cb);
        put(c[0], c[1], c[2], c[3], c[4], nx, ny, nz, cc);
        put(e[0], e[1], e[2], e[3], e[4], nx, ny, nz, ce);
    }

    static float[] p(float x, float y, float z, float u, float v) {
        return new float[]{x, y, z, u, v};
    }

    /** Profil głowni: dla t∈[0,1] pozycja wzdłuż (x), grzbiet i ostrze (y), połowa grubości. */
    public interface Blade {
        float x(float t);

        float spine(float t);

        float edge(float t);

        float half(float t);
    }

    /**
     * Głownia ze szlifem: płaska część od grzbietu, potem skos do ostrza (grubość 0) – jak prawdziwy nóż.
     * kappa &gt; 0 wygina ją w dół (karambit). UV: u0..u1 wzdłuż, v 0 grzbiet → 1 ostrze.
     */
    public void blade(Blade b, int n, float bevel, float kappa, float u0, float u1, int col) {
        float[][] S1 = new float[n + 1][], S2 = new float[n + 1][], B1 = new float[n + 1][], B2 = new float[n + 1][], E = new float[n + 1][];
        for (int i = 0; i <= n; i++) {
            float t = i / (float) n, x = b.x(t), sy = b.spine(t), ey = b.edge(t), h = b.half(t);
            float by = ey + (sy - ey) * bevel;
            float u = u0 + (u1 - u0) * t;
            S1[i] = bend(x, sy, h, u, 0, kappa);
            S2[i] = bend(x, sy, -h, u, 0, kappa);
            B1[i] = bend(x, by, h, u, 1 - bevel, kappa);
            B2[i] = bend(x, by, -h, u, 1 - bevel, kappa);
            E[i] = bend(x, ey, 0, u, 1, kappa);
        }
        for (int i = 0; i < n; i++) {
            quad(S1[i], S1[i + 1], B1[i + 1], B1[i], col);
            quad(B1[i], B1[i + 1], E[i + 1], E[i], col);
            quad(S2[i], B2[i], B2[i + 1], S2[i + 1], col);
            quad(B2[i], E[i], E[i + 1], B2[i + 1], col);
            float[] a = S1[i].clone(), bb = S2[i].clone(), c = S2[i + 1].clone(), e = S1[i + 1].clone();
            for (float[] q : new float[][]{a, bb, c, e}) q[4] = 0.02f;
            quad(a, bb, c, e, col);
        }
        quad(S1[0], B1[0], B2[0], S2[0], col);
        quad(B1[0], E[0], E[0], B2[0], col);
    }

    private static float[] bend(float x, float y, float z, float u, float v, float k) {
        if (Math.abs(k) < 1e-4f) return p(x, y, z, u, v);
        float a = k * x;
        float cx = (float) Math.sin(a) / k, cy = -(1 - (float) Math.cos(a)) / k;
        return p(cx + y * (float) Math.sin(a), cy + y * (float) Math.cos(a), z, u, v);
    }

    /**
     * Rura wzdłuż linii (cx, cy) w płaszczyźnie XY: przekrój to wielokąt o połowie wysokości h (w płaszczyźnie) i głębokości d (Z).
     * sides=4 daje prostopadłościan, 8 – zaokrąglony uchwyt. closed – pierścień bez denek.
     */
    public void tube(float[] cx, float[] cy, float[] h, float[] dz, int sides, boolean closed, float u0, float u1, int col) {
        int n = cx.length;
        float[][][] ring = new float[n][sides + 1][];
        float k = 1f / (float) Math.cos(Math.PI / sides);
        for (int i = 0; i < n; i++) {
            int a = Math.max(0, i - 1), b = Math.min(n - 1, i + 1);
            if (closed) {
                a = (i - 1 + n) % n;
                b = (i + 1) % n;
            }
            float tx = cx[b] - cx[a], ty = cy[b] - cy[a], tl = (float) Math.sqrt(tx * tx + ty * ty);
            if (tl < 1e-6f) {
                tx = 1;
                ty = 0;
                tl = 1;
            }
            float nx = -ty / tl, ny = tx / tl;
            float u = u0 + (u1 - u0) * (closed ? i / (float) n : i / (float) (n - 1));
            for (int s = 0; s <= sides; s++) {
                double th = (s % sides + 0.5) * 2 * Math.PI / sides;
                float c = (float) Math.cos(th) * k, sn = (float) Math.sin(th) * k;
                ring[i][s] = p(cx[i] + nx * h[i] * c, cy[i] + ny * h[i] * c, dz[i] * sn, u, s / (float) sides);
            }
        }
        int segs = closed ? n : n - 1;
        for (int i = 0; i < segs; i++) {
            int j = (i + 1) % n;
            for (int s = 0; s < sides; s++) quad(ring[i][s], ring[j][s], ring[j][s + 1], ring[i][s + 1], col);
        }
        if (!closed) {
            for (int end = 0; end < 2; end++) {
                int i = end == 0 ? 0 : n - 1;
                float[] c = p(cx[i], cy[i], 0, ring[i][0][3], 0.5f);
                for (int s = 0; s < sides; s++) {
                    if (end == 0) quad(c, ring[i][s + 1], ring[i][s], ring[i][s], col);
                    else quad(c, ring[i][s], ring[i][s + 1], ring[i][s + 1], col);
                }
            }
        }
    }

    /** Krótki prostopadłościan wzdłuż osi X (jelec, nity, okucia). */
    public void box(float x0, float x1, float y, float h, float dz, float u0, float u1, int col) {
        tube(new float[]{x0, x1}, new float[]{y, y}, new float[]{h, h}, new float[]{dz, dz}, 4, false, u0, u1, col);
    }

    // ── rysowanie w świecie ──

    public void draw(PoseStack.Pose pose, VertexConsumer vc, int light) {
        draw(pose, vc, light, 0xFFFFFFFF);
    }

    public void draw(PoseStack.Pose pose, VertexConsumer vc, int light, int tint) {
        float[] a = d;
        for (int i = 0, o = 0; i < verts; i++, o += STRIDE) {
            int col = Float.floatToRawIntBits(a[o + 8]);
            if (tint != 0xFFFFFFFF) col = mul(col, tint);
            vc.addVertex(pose, a[o], a[o + 1], a[o + 2]).setColor(col).setUv(a[o + 3], a[o + 4]).setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(light).setNormal(pose, a[o + 5], a[o + 6], a[o + 7]);
        }
    }

    private static final Vector3f TMP = new Vector3f(), TMPN = new Vector3f();

    /** Połysk metalu: addytywny odblask liczony z normalnej i kierunku patrzenia (w przestrzeni kamery). */
    public void drawGloss(PoseStack.Pose pose, VertexConsumer vc, float strength, float lx, float ly, float lz) {
        float[] a = d;
        Matrix4f m = pose.pose();
        Matrix3f nm = pose.normal();
        float ll = (float) Math.sqrt(lx * lx + ly * ly + lz * lz);
        lx /= ll;
        ly /= ll;
        lz /= ll;
        for (int i = 0, o = 0; i < verts; i++, o += STRIDE) {
            m.transformPosition(a[o], a[o + 1], a[o + 2], TMP);
            nm.transform(a[o + 5], a[o + 6], a[o + 7], TMPN);
            float vl = TMP.length();
            float vx = -TMP.x / vl, vy = -TMP.y / vl, vz = -TMP.z / vl;
            float nl = TMPN.length();
            float nx = TMPN.x / nl, ny = TMPN.y / nl, nz = TMPN.z / nl;
            float nv = nx * vx + ny * vy + nz * vz;
            if (nv < 0) {
                nx = -nx;
                ny = -ny;
                nz = -nz;
                nv = -nv;
            }
            float hx = lx + vx, hy = ly + vy, hz = lz + vz, hl = (float) Math.sqrt(hx * hx + hy * hy + hz * hz);
            float nh = Math.max(0, (nx * hx + ny * hy + nz * hz) / hl);
            float spec = (float) Math.pow(nh, 28) * 1.4f + (float) Math.pow(1 - nv, 4) * 0.25f;
            int c = Math.min(255, Math.round(spec * strength * 255));
            vc.addVertex(pose, a[o], a[o + 1], a[o + 2]).setColor(0xFF000000 | c << 16 | c << 8 | c).setUv(0.5f, 0.5f)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, a[o + 5], a[o + 6], a[o + 7]);
        }
    }

    static int mul(int a, int b) {
        int r = ((a >> 16) & 255) * ((b >> 16) & 255) / 255, g = ((a >> 8) & 255) * ((b >> 8) & 255) / 255, bl = (a & 255) * (b & 255) / 255;
        int al = (a >>> 24) * (b >>> 24) / 255;
        return al << 24 | r << 16 | g << 8 | bl;
    }

    // ── tekstury ──

    public interface Paint {
        /** Kolor ARGB w punkcie (u, v) ∈ [0,1]². */
        int at(float u, float v);
    }

    /** Tekstura z pikselami (też do podglądu na CPU). */
    public static final class Tex {
        public final Identifier id;
        public final int w, h;
        public final int[] px;
        private final DynamicTexture dyn;

        Tex(Identifier id, int w, int h, int[] px, DynamicTexture dyn) {
            this.id = id;
            this.w = w;
            this.h = h;
            this.px = px;
            this.dyn = dyn;
        }

        public void release() {
            Minecraft.getInstance().getTextureManager().release(id);
        }

        int sample(float u, float v) {
            int x = Math.floorMod((int) (u * w), w), y = Math.floorMod((int) (v * h), h);
            return px[y * w + x];
        }
    }

    public static Tex texture(String name, int w, int h, Paint p) {
        Identifier id = Identifier.fromNamespaceAndPath("nyx", "model_" + name);
        DynamicTexture tex = new DynamicTexture(() -> "nyx model " + name, w, h, false);
        NativeImage img = tex.getPixels();
        int[] px = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int c = p.at((x + 0.5f) / w, (y + 0.5f) / h);
                px[y * w + x] = c;
                img.setPixel(x, y, c);
            }
        }
        tex.upload();
        Minecraft.getInstance().getTextureManager().register(id, tex);
        return new Tex(id, w, h, px, tex);
    }

    // ── szum i kolory do tekstur ──

    static float hash(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFFFF) / (float) 0xFFFFFF;
    }

    /** Gładki szum wartości, okresowy co `per` komórek. */
    static float noise(float x, float y, int per) {
        int xi = (int) Math.floor(x), yi = (int) Math.floor(y);
        float fx = x - xi, fy = y - yi;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        int x0 = Math.floorMod(xi, per), x1 = Math.floorMod(xi + 1, per), y0 = Math.floorMod(yi, per), y1 = Math.floorMod(yi + 1, per);
        float a = hash(x0, y0), b = hash(x1, y0), c = hash(x0, y1), e = hash(x1, y1);
        return a + (b - a) * fx + (c - a) * fy + (a - b - c + e) * fx * fy;
    }

    static float fbm(float x, float y, int per, int oct) {
        float s = 0, amp = 0.5f, f = 1;
        for (int i = 0; i < oct; i++) {
            s += noise(x * f, y * f, (int) (per * f)) * amp;
            f *= 2;
            amp *= 0.5f;
        }
        return s / (1 - (float) Math.pow(0.5, oct));
    }

    static int rgb(float r, float g, float b) {
        return 0xFF000000 | clamp(r) << 16 | clamp(g) << 8 | clamp(b);
    }

    private static int clamp(float v) {
        return Math.max(0, Math.min(255, Math.round(v * 255)));
    }

    static int lerp(int a, int b, float t) {
        return HitFx.mix(a, b, Math.max(0, Math.min(1, t))) | 0xFF000000;
    }

    static int shade(int c, float k) {
        return rgb(((c >> 16) & 255) / 255f * k, ((c >> 8) & 255) / 255f * k, (c & 255) / 255f * k);
    }

    // ── podgląd na CPU (do panelu) ──

    /** Część modelu do podglądu: model, tekstura i macierz. */
    public record Part(Mesh3D mesh, Tex tex, Matrix4f m, int tint) {
    }

    /**
     * Narysuj części do bufora ARGB (z-bufor, światło Lamberta + odblask). Macierz już zawiera rzut ortogonalny:
     * x,y w pikselach, z – głębia (większe bliżej).
     */
    public static void raster(int[] out, float[] zb, int W, int H, Iterable<Part> parts, float gloss) {
        Arrays.fill(out, 0);
        Arrays.fill(zb, -1e9f);
        float[] sx = new float[4], sy = new float[4], sz = new float[4], su = new float[4], sv = new float[4];
        int[] sc = new int[4];
        Vector3f t = new Vector3f(), nn = new Vector3f();
        for (Part part : parts) {
            Mesh3D m = part.mesh();
            Matrix3f nm = new Matrix3f(part.m()).invert().transpose();
            float[] a = m.d;
            for (int q = 0; q < m.verts; q += 4) {
                for (int k = 0; k < 4; k++) {
                    int o = (q + k) * STRIDE;
                    part.m().transformPosition(a[o], a[o + 1], a[o + 2], t);
                    sx[k] = t.x;
                    sy[k] = t.y;
                    sz[k] = t.z;
                    su[k] = a[o + 3];
                    sv[k] = a[o + 4];
                    sc[k] = Float.floatToRawIntBits(a[o + 8]);
                }
                int o = q * STRIDE;
                nm.transform(a[o + 5], a[o + 6], a[o + 7], nn).normalize();
                float nz = Math.abs(nn.z), lam = 0.45f + 0.55f * Math.max(0, (nn.z < 0 ? -1 : 1) * (nn.x * -0.35f + nn.y * -0.55f + nn.z * 0.76f));
                float spec = (float) Math.pow(Math.max(0, nz * 0.9f + 0.1f), 30) * gloss;
                tri(out, zb, W, H, sx, sy, sz, su, sv, sc, 0, 1, 2, part.tex(), part.tint(), lam, spec);
                tri(out, zb, W, H, sx, sy, sz, su, sv, sc, 0, 2, 3, part.tex(), part.tint(), lam, spec);
            }
        }
    }

    private static void tri(int[] out, float[] zb, int W, int H, float[] x, float[] y, float[] z, float[] u, float[] v, int[] c,
                            int i0, int i1, int i2, Tex tex, int tint, float lam, float spec) {
        float area = (x[i1] - x[i0]) * (y[i2] - y[i0]) - (x[i2] - x[i0]) * (y[i1] - y[i0]);
        if (Math.abs(area) < 1e-6f) return;
        int minX = Math.max(0, (int) Math.floor(Math.min(x[i0], Math.min(x[i1], x[i2]))));
        int maxX = Math.min(W - 1, (int) Math.ceil(Math.max(x[i0], Math.max(x[i1], x[i2]))));
        int minY = Math.max(0, (int) Math.floor(Math.min(y[i0], Math.min(y[i1], y[i2]))));
        int maxY = Math.min(H - 1, (int) Math.ceil(Math.max(y[i0], Math.max(y[i1], y[i2]))));
        int col = Mesh3D.mul(c[i0], tint);
        for (int py = minY; py <= maxY; py++) {
            float fy = py + 0.5f;
            for (int px = minX; px <= maxX; px++) {
                float fx = px + 0.5f;
                float w0 = ((x[i1] - fx) * (y[i2] - fy) - (x[i2] - fx) * (y[i1] - fy)) / area;
                float w1 = ((x[i2] - fx) * (y[i0] - fy) - (x[i0] - fx) * (y[i2] - fy)) / area;
                float w2 = 1 - w0 - w1;
                if (w0 < 0 || w1 < 0 || w2 < 0) continue;
                float zz = w0 * z[i0] + w1 * z[i1] + w2 * z[i2];
                int idx = py * W + px;
                if (zz <= zb[idx]) continue;
                int texel = tex.sample(w0 * u[i0] + w1 * u[i1] + w2 * u[i2], w0 * v[i0] + w1 * v[i1] + w2 * v[i2]);
                if ((texel >>> 24) < 128) continue;
                zb[idx] = zz;
                int cc = mul(texel, col);
                float r = ((cc >> 16) & 255) / 255f * lam + spec, gg = ((cc >> 8) & 255) / 255f * lam + spec, b = (cc & 255) / 255f * lam + spec;
                out[idx] = rgb(r, gg, b);
            }
        }
    }

    /** Podgląd: bufor + tekstura GUI odświeżana najwyżej 30 razy na sekundę. */
    public static final class Preview {
        final int W, H;
        final int[] px;
        final float[] zb;
        final DynamicTexture tex;
        public final Identifier id;
        long last;

        public Preview(String name, int w, int h) {
            W = w;
            H = h;
            px = new int[w * h];
            zb = new float[w * h];
            id = Identifier.fromNamespaceAndPath("nyx", "preview_" + name);
            tex = new DynamicTexture(() -> "nyx preview " + name, w, h, false);
            Minecraft.getInstance().getTextureManager().register(id, tex);
        }

        /** Czy minęło dość czasu na nową klatkę. */
        public boolean due() {
            long now = System.nanoTime();
            if (now - last < 33_000_000L) return false;
            last = now;
            return true;
        }

        public void upload(Iterable<Part> parts, float gloss) {
            raster(px, zb, W, H, parts, gloss);
            NativeImage img = tex.getPixels();
            for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) img.setPixel(x, y, px[y * W + x]);
            tex.upload();
        }
    }
}
