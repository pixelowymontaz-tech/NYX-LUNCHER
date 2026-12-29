package dev.nyx.client.ui;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Szklana bańka wokół postaci: załamuje obraz za sobą, w ruchu rozciąga się do tyłu jak kropla, a po zatrzymaniu
 * sprężyście wraca do kształtu. Tylko wygląd na twoim ekranie.
 */
public final class Bubble {
    private static final int U = 40, V = 22;
    /** Wysokość podawana tam, gdzie nie ma świecić linia przy ziemi. */
    private static final float NO_GROUND = 9;

    /** Bańka jednego gracza: pull = rozciągnięcie (kierunek i siła), v = jego prędkość na sprężynie. */
    static final class Body {
        final float[] pull = new float[3], v = new float[3];
        float show, ground = 1;
        long seen;

        /** Krok sprężyny w stronę ruchu (bloki/s). */
        void step(MenuConfig c, double mx, double my, double mz, boolean visible, boolean onGround, float dt) {
            double[] m = {mx, my * 0.6, mz};
            double len = Math.sqrt(m[0] * m[0] + m[1] * m[1] + m[2] * m[2]), max = 9;
            float k = (len > max ? (float) (max / len) : 1) * 0.24f * c.buStretch, damp = 16 - c.buWobble * 13;
            for (float left = dt; left > 0; left -= 0.01f) {
                float h = Math.min(0.01f, left);
                for (int i = 0; i < 3; i++) {
                    v[i] += ((float) -m[i] * k - pull[i]) * 95 * h - v[i] * damp * h;
                    pull[i] += v[i] * h;
                }
            }
            show += ((visible ? 1 : 0) - show) * (1 - (float) Math.exp(-dt * (visible ? 7 : 4)));
            ground += ((onGround ? 1 : 0) - ground) * (1 - (float) Math.exp(-dt * 12));
        }
    }

    /** Jedna szklana bryła i kwadrat jej odległości od kamery. */
    record Shape(double far, java.util.function.Consumer<VertexConsumer> draw) {
    }

    private static final Map<Integer, Body> BODIES = new HashMap<>();
    private static final float[][] POS = new float[(U + 1) * (V + 1)][3], NOR = new float[(U + 1) * (V + 1)][3];
    private static long last = System.nanoTime();

    private Bubble() {
    }

    public static void register() {
        GlassLook.afterWorld(Bubble::render);
    }

    /** Czy w tej klatce trzeba policzyć odbicie nieba. */
    public static boolean wanted() {
        MenuConfig c = MenuConfig.get();
        return c.bubble || c.jumpCircles && JumpCircles.glassy(c);
    }

    private static void render() {
        long now = System.nanoTime();
        float dt = Math.min(0.05f, (now - last) / 1e9f);
        last = now;
        MenuConfig c = MenuConfig.get();
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || !wanted() || !GlassLook.ready()) {
            if (!BODIES.isEmpty()) BODIES.clear();
            return;
        }
        Vec3 cam = dev.nyx.client.compat.W3.pos(mc.gameRenderer.getMainCamera());
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        List<Shape> draw = new ArrayList<>();
        if (c.jumpCircles && JumpCircles.glassy(c)) JumpCircles.glass(cam, now, draw);
        if (c.bubble) {
            for (AbstractClientPlayer p : mc.level.players()) {
                boolean self = p == mc.player;
                if (!self && (!c.buOthers || p.distanceToSqr(mc.player) > 32 * 32)) continue;
                boolean inside = self && mc.options.getCameraType().isFirstPerson();
                Body b = BODIES.computeIfAbsent(p.getId(), k -> new Body());
                b.seen = now;
                double vx = (p.getX() - p.xo) * 20, vy = p.onGround() ? 0 : (p.getY() - p.yo) * 20, vz = (p.getZ() - p.zo) * 20;
                boolean moving = vx * vx + vz * vz > 0.5 || Math.abs(vy) > 2;
                boolean ok = !p.isSpectator() && !p.isInvisible() && !p.isSleeping() && (!inside || c.buFirst) && (c.buAlways || moving);
                b.step(c, vx, vy, vz, ok, p.onGround(), dt);
                if (b.show < 0.01f) continue;
                Vec3 at = p.getPosition(pt).subtract(cam);
                float h = p.getBbHeight();
                draw.add(new Shape(at.lengthSqr(), vc -> mesh(vc, c, b, (float) at.x, (float) at.y, (float) at.z, h, now / 1e9 % 1000, inside ? 0.75f : 1)));
            }
            BODIES.values().removeIf(b -> now - b.seen > 2_000_000_000L);
        }
        // najdalsze najpierw: bliższa bańka zasłania dalszą
        if (draw.isEmpty()) return;
        draw.sort((p, q) -> Double.compare(q.far, p.far));
        GlassLook.bubble(vc -> draw.forEach(d -> d.draw.accept(vc)));
    }

    /** Powierzchnia bańki; x, y, z = stopy gracza względem kamery. */
    static void mesh(VertexConsumer vc, MenuConfig c, Body b, float x, float y, float z, float height, double time, float power) {
        float pop = 0.75f + 0.25f * b.show, rx = (0.7f + c.buSize * 0.75f) * pop, ry = (height * 0.5f + 0.18f + c.buSize * 0.5f) * pop, cy = y + height * 0.5f;
        float m = (float) Math.sqrt(b.pull[0] * b.pull[0] + b.pull[1] * b.pull[1] + b.pull[2] * b.pull[2]);
        float dx = m > 1e-4f ? b.pull[0] / m : 0, dy = m > 1e-4f ? b.pull[1] / m : 0, dz = m > 1e-4f ? b.pull[2] / m : 0;
        float shake = Math.min(1, (float) Math.sqrt(b.v[0] * b.v[0] + b.v[1] * b.v[1] + b.v[2] * b.v[2]) * 0.12f + m * 0.35f) * c.buWobble * 0.05f;
        // wzdłuż ruchu dłuższa, w poprzek węższa – jakby objętość się nie zmieniała; w górę prawie bez zmian, żeby nie ścinała głowy
        float slim = 1 / (float) Math.sqrt(1 + m * 0.35f), tail = m * 1.5f, tall = 1 - (1 - slim) * 0.2f;
        for (int j = 0; j <= V; j++) {
            double lat = Math.PI * j / V;
            float sy = (float) Math.sin(lat), ny = (float) Math.cos(lat);
            for (int i = 0; i <= U; i++) {
                double lon = Math.PI * 2 * i / U;
                float nx = (float) Math.cos(lon) * sy, nz = (float) Math.sin(lon) * sy;
                float px = nx * rx, py = ny * ry, pz = nz * rx;
                float s = nx * dx + ny * dy + nz * dz, along = px * dx + py * dy + pz * dz, out, narrow;
                if (s > 0) {
                    out = along + tail * s * s * (1.6f - 0.6f * s);
                    narrow = slim * (1 - Math.min(0.55f, m * 0.4f) * s * s);
                } else {
                    out = along * (1 - Math.min(0.2f, m * 0.12f));
                    narrow = slim;
                }
                double w = 1 + shake * (Math.sin(ny * 6 + time * 7) + Math.sin(nx * 5 - time * 5.3) + Math.sin(nz * 5 + time * 6.1));
                float[] q = POS[j * (U + 1) + i];
                q[0] = (float) ((dx * out + (px - dx * along) * narrow) * w);
                q[1] = (float) ((dy * out + (py - dy * along) * narrow / slim * tall) * w);
                q[2] = (float) ((dz * out + (pz - dz * along) * narrow) * w);
            }
        }
        float half = height * 0.5f, away = (1 - b.ground) * 0.4f;
        emit(vc, U, V, true, x, cy, z, c.buColor, Math.min(1, b.show) * (0.35f + 0.65f * c.buStrength) * power, c.buFilm, q -> Math.abs(q[1] + half) + away);
    }

    interface Height {
        float at(float[] q);
    }

    /** Szklany pierścień (kółko skoku): spłaszczony torus o promieniu r i grubości t. */
    static void ring(VertexConsumer vc, float x, float y, float z, float r, float t, int rgb, float alpha, float film) {
        for (int j = 0; j <= V; j++) {
            double a = Math.PI * 2 * j / V;
            float side = r + (float) Math.cos(a) * t, up = (float) Math.sin(a) * t * 0.6f;
            for (int i = 0; i <= U; i++) {
                double lon = Math.PI * 2 * i / U;
                float[] q = POS[j * (U + 1) + i];
                q[0] = (float) Math.cos(lon) * side;
                q[1] = up;
                q[2] = (float) Math.sin(lon) * side;
            }
        }
        emit(vc, U, V, false, x, y, z, rgb, alpha, film, q -> NO_GROUND);
    }

    /** Normalne z sąsiadów siatki i czworokąty: najpierw tylne ścianki, potem przednie, więc widać zawsze bliższą. */
    private static void emit(VertexConsumer vc, int un, int vn, boolean sphere, float x, float y, float z, int rgb, float alpha, float film, Height height) {
        int row = un + 1;
        for (int j = 0; j <= vn; j++) {
            for (int i = 0; i <= un; i++) {
                float[] a = POS[j * row + (i + 1 > un ? 1 : i + 1)], b = POS[j * row + (i == 0 ? un - 1 : i - 1)];
                int up = sphere ? Math.max(0, j - 1) : j == 0 ? vn - 1 : j - 1, dn = sphere ? Math.min(vn, j + 1) : j == vn ? 1 : j + 1;
                float[] p = POS[up * row + i], d = POS[dn * row + i], n = NOR[j * row + i];
                float ax = a[0] - b[0], ay = a[1] - b[1], az = a[2] - b[2], bx = d[0] - p[0], by = d[1] - p[1], bz = d[2] - p[2];
                float cx = ay * bz - az * by, cy = az * bx - ax * bz, cz = ax * by - ay * bx, l = (float) Math.sqrt(cx * cx + cy * cy + cz * cz);
                if (sphere && (j == 0 || j == vn) || l < 1e-7f) {
                    n[0] = n[2] = 0;
                    n[1] = j == 0 ? 1 : -1;
                    continue;
                }
                // torus jest obchodzony w drugą stronę niż kula
                float s = (sphere ? 1 : -1) / l;
                n[0] = cx * s;
                n[1] = cy * s;
                n[2] = cz * s;
            }
        }
        int col = Math.round(Math.max(0, Math.min(1, alpha)) * 255) << 24 | rgb & 0xFFFFFF;
        for (int pass = 0; pass < 2; pass++) {
            for (int j = 0; j < vn; j++) {
                for (int i = 0; i < un; i++) {
                    int a = j * row + i, b = a + 1, c = b + row, d = a + row;
                    float[] p = POS[a], r = POS[c], n = NOR[a], o = NOR[c];
                    float mx = (p[0] + r[0]) / 2 + x, my = (p[1] + r[1]) / 2 + y, mz = (p[2] + r[2]) / 2 + z;
                    boolean front = mx * (n[0] + o[0]) + my * (n[1] + o[1]) + mz * (n[2] + o[2]) < 0;
                    if (front != (pass == 1)) continue;
                    vert(vc, a, x, y, z, col, film, height);
                    vert(vc, b, x, y, z, col, film, height);
                    vert(vc, c, x, y, z, col, film, height);
                    vert(vc, d, x, y, z, col, film, height);
                }
            }
        }
    }

    private static void vert(VertexConsumer vc, int i, float x, float y, float z, int col, float film, Height h) {
        float[] p = POS[i], n = NOR[i];
        vc.addVertex(p[0] + x, p[1] + y, p[2] + z).setColor(col).setUv(h.at(p), film).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                .setNormal(n[0], n[1], n[2]);
    }
}
