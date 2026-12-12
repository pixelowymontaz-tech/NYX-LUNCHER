package dev.nyx.client.ui;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * Skrzydła Nyx (kosmetyka, tylko u ciebie): smocze, anielskie, demoniczne, motyle, feniksa i kryształowe.
 * Machają w spoczynku, szybciej w biegu, rozkładają się w locie (elytra), składają przy kucaniu.
 */
public final class Wings {
    public static final String[] MODELS = {"dragon", "angel", "demon", "butterfly", "phoenix", "crystal"};
    /** Siatki według (model, kolor 1, kolor 2) – twoje i innych graczy z Nyxem; najstarsze wypadają. */
    private static final java.util.Map<Long, Mesh3D> MESHES = new java.util.LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(java.util.Map.Entry<Long, Mesh3D> e) {
            return size() > 24;
        }
    };
    /** Kolory siatki w trakcie budowania. */
    private static int buildC1, buildC2;
    private static final Mesh3D.Tex[] TEX = new Mesh3D.Tex[MODELS.length];

    private Wings() {
    }

    static MenuConfig c() {
        return MenuConfig.get();
    }

    // ── geometria (układ skrzydła: x na zewnątrz, y w górę, z do tyłu; nasada w 0,0) ──

    private static int col(float t) {
        return Mesh3D.lerp(buildC1, buildC2, t);
    }

    private static float dist(float x, float y) {
        return (float) Math.min(1, Math.sqrt(x * x + y * y) / 1.1f);
    }

    private static float[] pm(float x, float y, float z) {
        // płaska mapa UV błony: lewa połowa tekstury
        return Mesh3D.p(x, y, z, Math.max(0.005f, Math.min(0.495f, x / 1.15f * 0.5f)), Math.max(0.005f, Math.min(0.995f, (0.65f - y) / 1.3f)));
    }

    /** Dwustronny czworokąt błony z kolorem wg odległości od nasady. */
    private static void membrane(Mesh3D m, float[]... q) {
        float[] a = pm(q[0][0], q[0][1], 0), b = pm(q[1][0], q[1][1], 0), cc = pm(q[2][0], q[2][1], 0), d = pm(q[3][0], q[3][1], 0);
        int ca = col(dist(a[0], a[1])), cb = col(dist(b[0], b[1])), c3 = col(dist(cc[0], cc[1])), cd = col(dist(d[0], d[1]));
        m.quad(a, b, cc, d, ca, cb, c3, cd);
        float[] a2 = a.clone(), b2 = b.clone(), c2 = cc.clone(), d2 = d.clone();
        for (float[] p : new float[][]{a2, b2, c2, d2}) p[2] = 0.004f;
        m.quad(a2, d2, c2, b2, ca, cd, c3, cb);
    }

    private static void bone(Mesh3D m, float x0, float y0, float x1, float y1, float r0, float r1, int col) {
        m.tube(new float[]{x0, x1}, new float[]{y0, y1}, new float[]{r0, r1}, new float[]{r0, r1}, 6, false, 0.75f, 1f, col);
    }

    private static void bat(Mesh3D m, float[][] tips, float spike) {
        float[] root = {0, 0}, elbow = {0.3f, 0.22f}, wrist = {0.55f, 0.3f}, low = {0.04f, -0.34f};
        int bc = Mesh3D.shade(col(0.2f), 0.55f);
        bone(m, 0, 0, elbow[0], elbow[1], 0.03f, 0.024f, bc);
        bone(m, elbow[0], elbow[1], wrist[0], wrist[1], 0.024f, 0.02f, bc);
        bone(m, wrist[0], wrist[1], wrist[0] + 0.07f, wrist[1] + 0.06f + spike, 0.014f, 0.002f, bc); // pazur
        float[] prev = null;
        for (float[] t : tips) {
            bone(m, wrist[0], wrist[1], t[0], t[1], 0.014f, 0.004f, bc);
            if (prev != null) {
                float sx = wrist[0] + ((prev[0] + t[0]) / 2 - wrist[0]) * (0.72f - spike), sy = wrist[1] + ((prev[1] + t[1]) / 2 - wrist[1]) * (0.72f - spike);
                membrane(m, wrist, prev, new float[]{sx, sy}, t);
            }
            prev = t;
        }
        float sx = (prev[0] + low[0]) / 2 + 0.06f, sy = (prev[1] + low[1]) / 2 + 0.08f;
        membrane(m, wrist, prev, new float[]{sx, sy}, low);
        membrane(m, root, elbow, wrist, low);
        membrane(m, elbow, new float[]{(elbow[0] + wrist[0]) / 2, (elbow[1] + wrist[1]) / 2 + 0.01f}, wrist, wrist);
    }

    /** Pióro: podstawa, kierunek (stopnie), długość, szerokość, warstwa z. */
    private static void feather(Mesh3D m, float x, float y, float deg, float len, float w, float z, float tc) {
        double a = Math.toRadians(deg);
        float dx = (float) Math.cos(a), dy = (float) Math.sin(a), px = -dy, py = dx;
        float[] base = Mesh3D.p(x, y, z, 0.625f, 0.02f);
        float[] s1 = Mesh3D.p(x + dx * len * 0.45f + px * w, y + dy * len * 0.45f + py * w, z, 0.5f, 0.45f);
        float[] tip = Mesh3D.p(x + dx * len, y + dy * len, z, 0.625f, 0.98f);
        float[] s2 = Mesh3D.p(x + dx * len * 0.45f - px * w * 0.7f, y + dy * len * 0.45f - py * w * 0.7f, z, 0.75f, 0.45f);
        int cb = col(tc * 0.6f), ct = col(tc);
        m.quad(base, s1, tip, s2, cb, ct, ct, ct);
        float[][] back = {base.clone(), s1.clone(), tip.clone(), s2.clone()};
        for (float[] p : back) p[2] += 0.003f;
        m.quad(back[0], back[3], back[2], back[1], cb, ct, ct, ct);
    }

    private static void birdWing(Mesh3D m, boolean fire) {
        // ramię skrzydła: krzywa od nasady w górę i na zewnątrz
        int n = 9;
        float[] ax = new float[n], ay = new float[n], h = new float[n], d = new float[n];
        for (int i = 0; i < n; i++) {
            float s = i / (n - 1f);
            ax[i] = 0.9f * s;
            ay[i] = 0.42f * s - 0.36f * s * s;
            h[i] = 0.035f * (1 - 0.6f * s);
            d[i] = 0.03f * (1 - 0.6f * s);
        }
        m.tube(ax, ay, h, d, 6, false, 0.75f, 1f, col(0.15f));
        // lotki I rzędu (na końcu), II rzędu (wzdłuż), pokrywy (małe, na wierzchu)
        for (int i = 0; i < 8; i++) {
            float s = 0.55f + 0.45f * i / 7f;
            float x = 0.9f * s, y = 0.42f * s - 0.36f * s * s;
            feather(m, x, y, -100 + 85 * i / 7f, (fire ? 0.62f : 0.56f) - 0.18f * i / 7f, 0.07f, 0, 0.7f + 0.3f * i / 7f);
        }
        for (int i = 0; i < 8; i++) {
            float s = 0.04f + 0.5f * i / 7f;
            float x = 0.9f * s, y = 0.42f * s - 0.36f * s * s;
            feather(m, x, y, -96 + 8 * i / 7f, 0.5f - 0.05f * i / 7f, 0.065f, -0.008f, 0.35f + 0.35f * i / 7f);
        }
        for (int i = 0; i < 11; i++) {
            float s = 0.02f + 0.86f * i / 10f;
            float x = 0.9f * s, y = 0.42f * s - 0.36f * s * s;
            feather(m, x, y, -92 + 30 * i / 10f, 0.2f, 0.05f, -0.016f, 0.15f + 0.4f * i / 10f);
        }
    }

    private static void butterfly(Mesh3D m) {
        int seg = 14;
        float[] root = {0, 0};
        for (int lobe = 0; lobe < 2; lobe++) {
            float a0 = lobe == 0 ? 105 : -8, a1 = lobe == 0 ? -5 : -95;
            float[] prev = null;
            for (int i = 0; i <= seg; i++) {
                float t = i / (float) seg;
                double a = Math.toRadians(a0 + (a1 - a0) * t);
                float r = lobe == 0 ? 0.25f + 0.62f * (float) Math.pow(Math.sin(Math.PI * Math.pow(t, 0.8)), 0.6) : 0.18f + 0.42f * (float) Math.sin(Math.PI * t);
                float[] p = {r * (float) Math.cos(a), r * (float) Math.sin(a)};
                if (prev != null) membrane(m, root, prev, p, p);
                prev = p;
            }
        }
        bone(m, 0, 0, 0.05f, 0.02f, 0.02f, 0.015f, col(0));
    }

    private static void crystal(Mesh3D m) {
        float[] ang = {72, 46, 20, -6, -32, -58};
        float[] len = {0.78f, 0.95f, 0.88f, 0.75f, 0.62f, 0.48f};
        for (int i = 0; i < ang.length; i++) {
            double a = Math.toRadians(ang[i]);
            float dx = (float) Math.cos(a), dy = (float) Math.sin(a);
            int n = 5;
            float[] cx = new float[n], cy = new float[n], h = new float[n], d = new float[n];
            for (int k = 0; k < n; k++) {
                float t = k / (n - 1f);
                cx[k] = 0.05f * dx + dx * len[i] * t;
                cy[k] = 0.05f * dy + dy * len[i] * t;
                float w = t < 0.25f ? t / 0.25f : 1 - (t - 0.25f) / 0.75f;
                h[k] = 0.002f + 0.06f * w;
                d[k] = 0.002f + 0.02f * w;
            }
            int before = m.verts;
            m.tube(cx, cy, h, d, 4, false, 0.5f, 0.75f, -1);
            // kolor wzdłuż odłamka
            for (int v = before; v < m.verts; v++) {
                int o = v * Mesh3D.STRIDE;
                m.d[o + 8] = Float.intBitsToFloat(col(dist(m.d[o], m.d[o + 1])));
            }
        }
    }

    static Mesh3D mesh(int i) {
        MenuConfig c = c();
        return mesh(i, c.wgColor, c.wgColor2);
    }

    static Mesh3D mesh(int i, int c1, int c2) {
        int mi = Math.max(0, Math.min(MODELS.length - 1, i));
        long key = ((long) mi << 56) ^ ((long) c1 << 28) ^ (c2 & 0xFFFFFFFFL);
        Mesh3D cached = MESHES.get(key);
        if (cached != null) return cached;
        buildC1 = c1;
        buildC2 = c2;
        Mesh3D m = new Mesh3D();
            switch (mi) {
                case 0 -> bat(m, new float[][]{{1.0f, 0.2f}, {0.93f, -0.08f}, {0.74f, -0.32f}, {0.44f, -0.46f}}, 0);
                case 2 -> bat(m, new float[][]{{1.08f, 0.32f}, {1.02f, -0.04f}, {0.82f, -0.4f}, {0.46f, -0.58f}}, 0.12f);
                case 1 -> birdWing(m, false);
                case 4 -> birdWing(m, true);
                case 3 -> butterfly(m);
                default -> crystal(m);
            }
        MESHES.put(key, m);
        return m;
    }

    /** Tekstura szczegółów (biała/szara – kolor daje wierzchołek). Lewa połowa: błona, 0.5–0.75: pióro, 0.75–1: kości. */
    static Mesh3D.Tex tex(int i) {
        i = Math.max(0, Math.min(MODELS.length - 1, i));
        if (TEX[i] == null) {
            final int k = i;
            TEX[i] = Mesh3D.texture("wings_" + MODELS[i], 128, 128, (u, v) -> paint(k, u, v));
        }
        return TEX[i];
    }

    private static int paint(int k, float u, float v) {
        float n = Mesh3D.fbm(u * 8, v * 8, 64, 4);
        if (u < 0.5f) {
            float mu = u / 0.5f;
            float g = 0.78f + 0.22f * n;
            if (k == 0 || k == 2) {
                // żyłki błony
                float vein = Math.abs((float) Math.sin(mu * 40 + v * 14 + n * 6));
                if (vein < 0.06f) g *= 0.7f;
                if (k == 2 && Mesh3D.fbm(mu * 3, v * 3, 64, 4) > 0.68f) g *= 0.55f; // „poszarpana”, ciemne plamy
            } else if (k == 3) {
                // motyl: plamy-oczka, żyłki i ciemny brzeg
                float x = mu * 1.15f, y = 0.65f - v * 1.3f;
                float r = (float) Math.sqrt(x * x + y * y);
                float e1 = (float) Math.hypot(x - 0.55f, y - 0.35f), e2 = (float) Math.hypot(x - 0.35f, y + 0.28f);
                if (e1 < 0.07f || e2 < 0.05f) g = 1.15f;
                else if (e1 < 0.11f || e2 < 0.08f) g = 0.15f;
                double ang = Math.atan2(y, x);
                if (Math.abs(Math.sin(ang * 9)) < 0.08f && r > 0.12f) g *= 0.45f;
                if (r > 0.7f) g *= 0.35f;
            } else if (k == 5) {
                g = 0.85f + 0.3f * (float) Math.abs(Math.sin(u * 30 + v * 9));
            }
            return Mesh3D.rgb(g, g, g);
        }
        if (u < 0.75f) {
            float fu = (u - 0.5f) / 0.25f;
            float shaft = Math.abs(fu - 0.5f);
            float g = shaft < 0.04f ? 1f : 0.75f + 0.2f * (float) Math.abs(Math.sin((v * 30 + shaft * 22)));
            g *= 0.85f + 0.15f * n;
            if (k == 4) g = Math.min(1.2f, g + v * 0.3f);
            if (k == 5) g = 0.75f + 0.45f * (float) Math.abs(Math.sin(fu * 9 + v * 4)); // fasety kryształu
            return Mesh3D.rgb(g, g, g);
        }
        float g = 0.55f + 0.25f * n + ((v * 12 % 1) < 0.1f ? -0.15f : 0);
        return Mesh3D.rgb(g, g, g);
    }

    // ── animacja i rysowanie na plecach ──

    /** Kąt rozłożenia i machania (stopnie) dla stanu gracza. */
    private static float[] flap(float age, float walk, boolean crouch, boolean flying, int model) {
        MenuConfig c = c();
        float speed = (0.08f + c.wgFlap * 0.22f) * (model == 3 ? 1.8f : 1);
        float amp = 8 + walk * 22 + (model == 3 ? 10 : 0);
        float f = (float) Math.sin(age * speed) * amp;
        float sweep = 28 + f;
        float tilt = 8 + (float) Math.sin(age * speed + 0.6f) * amp * 0.25f;
        if (flying) {
            sweep = 4 + (float) Math.sin(age * speed * 0.5f) * 4;
            tilt = -6;
        }
        if (crouch) sweep += 35;
        return new float[]{sweep, tilt};
    }

    /** Wywoływane z warstwy peleryny: rysuje skrzydła na plecach twojej postaci. */
    public static void render(PoseStack ps, SubmitNodeCollector q, int light, AvatarRenderState st, PlayerModel model) {
        MenuConfig c = c();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || st.isInvisible) return;
        int wm, c1, c2;
        float wSize;
        boolean wGlow;
        if (st.id == mc.player.getId()) {
            if (!c.wings) return;
            wm = c.wgModel;
            c1 = c.wgColor;
            c2 = c.wgColor2;
            wSize = c.wgSize;
            wGlow = c.wgGlow;
        } else {
            // inni gracze z Nyxem: ich ustawienia z serwera kosmetyków
            Cosmetics.Remote r = Cosmetics.forEntity(st.id);
            if (r == null || !r.wings()) return;
            wm = r.wgModel();
            c1 = r.wgColor();
            c2 = r.wgColor2();
            wSize = r.wgSize();
            wGlow = r.wgGlow();
        }
        int mi = Math.max(0, Math.min(MODELS.length - 1, wm));
        Mesh3D mesh = mesh(mi, c1, c2);
        Mesh3D.Tex tex = tex(mi);
        boolean glow = wGlow || mi == 4;
        int li = glow ? 0xF000F0 : light;
        RenderType type = RenderTypes.entityCutoutNoCull(tex.id);
        float[] f = flap(st.ageInTicks, Math.min(1, st.walkAnimationSpeed), st.isCrouching, st.isFallFlying, mi);
        float size = 0.55f + wSize * 0.6f;
        ps.pushPose();
        model.body.translateAndRotate(ps);
        ps.translate(0, 0.22f, 0.15f);
        for (int side = 0; side < 2; side++) {
            ps.pushPose();
            if (side == 1) ps.scale(-1, 1, 1);
            ps.translate(0.04f, 0, 0);
            ps.mulPose(Axis.YP.rotationDegrees(-f[0]));
            ps.mulPose(Axis.ZP.rotationDegrees(f[1]));
            ps.scale(size, -size, size);
            q.submitCustomGeometry(ps, type, (pose, vc) -> mesh.draw(pose, vc, li));
            if (glow) {
                RenderType add = Fx.additive(tex.id);
                q.submitCustomGeometry(ps, add, (pose, vc) -> mesh.draw(pose, vc, 0xF000F0, 0xFF555555));
            }
            ps.popPose();
        }
        ps.popPose();
    }

    // ── podgląd w panelu ──

    private static Mesh3D.Preview preview;

    public static Identifier preview(float time) {
        if (preview == null) preview = new Mesh3D.Preview("wings", 200, 140);
        if (!preview.due()) return preview.id;
        MenuConfig c = c();
        int mi = Math.max(0, Math.min(MODELS.length - 1, c.wgModel));
        Mesh3D mesh = mesh(mi);
        Mesh3D.Tex tex = tex(mi);
        float[] f = flap(time * 20, 0, false, false, mi);
        float s = 78;
        List<Mesh3D.Part> parts = new ArrayList<>();
        float yaw = (float) Math.sin(time * 0.6f) * 0.5f;
        for (int side = 0; side < 2; side++) {
            Matrix4f m = new Matrix4f().translate(100, 82, 0).scale(s, -s, s).rotateX(0.15f).rotateY(yaw + (float) Math.PI);
            if (side == 1) m.scale(-1, 1, 1);
            m.translate(0.04f, 0, 0).rotateY((float) Math.toRadians(-f[0])).rotateZ((float) Math.toRadians(f[1]));
            parts.add(new Mesh3D.Part(mesh, tex, m, -1));
        }
        preview.upload(parts, 0.15f);
        return preview.id;
    }
}
