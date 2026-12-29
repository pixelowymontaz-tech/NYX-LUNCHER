package dev.nyx.client.ui;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Szklana kałuża pod nogami: płynie za graczem po ziemi, w ruchu rozciąga się w smugę, po zatrzymaniu spływa z powrotem
 * w okrąg, a przy lądowaniu się rozchlapuje. Tylko wygląd na twoim ekranie.
 */
public final class Puddle {
    /** Siatka szklanego pierścienia (kółko skoku). */
    private static final int U = 40, V = 14;
    /** Oczek siatki na blok i największy bok siatki. */
    private static final int CELL = 8, MAX = 96;
    /** Brak ziemi pod oczkiem siatki. */
    static final float NONE = Float.NaN;

    interface Ground {
        /** Wysokość ziemi w punkcie, szukana w pobliżu `near`, albo NONE. */
        float at(double x, double z, double near);
    }

    /** Ślad jednego gracza: x, y, z, czas (s), 1 = połączony z poprzednim punktem. */
    static final class Body {
        final List<double[]> trail = new ArrayList<>();
        double x, y, z;
        float grow, splash, splashV;
        boolean air = true, started;
        long seen;

        void step(MenuConfig c, double px, double py, double pz, boolean onGround, boolean visible, double time, float dt) {
            if (onGround) {
                double d = started ? Math.hypot(px - x, pz - z) : 99;
                double[] end = trail.isEmpty() ? null : trail.get(trail.size() - 1);
                double gap = end == null ? 99 : Math.hypot(px - end[0], pz - end[2]);
                boolean join = !air && d < 3 && Math.abs(py - y) < 1.3;
                if (air && started) splashV += 4.5f * c.buWobble + 1;
                // punkt co ćwierć bloku; w miejscu ostatni punkt się nie starzeje, więc smuga spływa do nóg
                if (!join || gap > 0.25 || end != null && Math.abs(end[1] - py) > 0.2) trail.add(new double[]{px, py, pz, time, join ? 1 : 0});
                else if (gap < 0.02) end[3] = time;
                x = px;
                y = py;
                z = pz;
                started = true;
            }
            air = !onGround;
            float life = life(c);
            while (!trail.isEmpty() && time - (trail.size() > 1 && trail.get(1)[4] != 0 ? trail.get(1) : trail.get(0))[3] > life) trail.remove(0);
            float want = visible && onGround ? 1 : 0;
            grow += (want - grow) * (1 - (float) Math.exp(-dt * (want > 0 ? 9 : 5)));
            for (float left = dt; left > 0; left -= 0.01f) {
                float h = Math.min(0.01f, left);
                splashV += (-splash * 150 - splashV * (13 - c.buWobble * 9)) * h;
                splash += splashV * h;
            }
        }
    }

    private static float life(MenuConfig c) {
        return 0.12f + c.buStretch * 1.1f;
    }

    /** Jedna szklana bryła i kwadrat jej odległości od kamery. */
    record Shape(double far, java.util.function.Consumer<VertexConsumer> draw) {
    }

    private static final Map<Integer, Body> BODIES = new HashMap<>();
    private static final float[][] POS = new float[(U + 1) * (V + 1)][3], NOR = new float[(U + 1) * (V + 1)][3];
    private static final float[] D = new float[(MAX + 3) * (MAX + 3)], Y = new float[(MAX + 3) * (MAX + 3)];
    private static final float[] WX = new float[MAX + 3], WZ = new float[MAX + 3], WD = new float[2 * MAX + 6];
    private static final Map<Long, Float> GROUND = new HashMap<>();
    private static long last = System.nanoTime(), groundTick;

    private Puddle() {
    }

    public static void register() {
        GlassLook.afterWorld(Puddle::render);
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
        double time = now / 1e9;
        List<Shape> pools = new ArrayList<>(), rings = new ArrayList<>();
        if (c.jumpCircles && JumpCircles.glassy(c)) JumpCircles.glass(cam, now, rings);
        if (c.bubble) {
            // ziemia zmienia się najwyżej co tick
            if (groundTick != mc.level.getGameTime()) {
                groundTick = mc.level.getGameTime();
                GROUND.clear();
            }
            for (AbstractClientPlayer p : mc.level.players()) {
                if (p != mc.player && (!c.buOthers || p.distanceToSqr(mc.player) > 32 * 32)) continue;
                Body b = BODIES.computeIfAbsent(p.getId(), k -> new Body());
                b.seen = now;
                Vec3 at = p.getPosition(pt);
                double vx = p.getX() - p.xo, vz = p.getZ() - p.zo;
                boolean ok = !p.isSpectator() && !p.isInvisible() && !p.isSleeping() && !p.isPassenger() && (!c.buMove || vx * vx + vz * vz > 0.001);
                b.step(c, at.x, at.y, at.z, p.onGround(), ok, time, dt);
                if (b.grow < 0.02f) continue;
                pools.add(new Shape(at.distanceToSqr(cam), vc -> mesh(vc, c, b, cam.x, cam.y, cam.z, time, Puddle::ground)));
            }
            BODIES.values().removeIf(b -> now - b.seen > 2_000_000_000L);
        }
        // najdalsze najpierw: bliższe zasłania dalsze
        draw(pools, true, true);
        draw(rings, false, pools.isEmpty());
    }

    private static void draw(List<Shape> shapes, boolean pool, boolean fresh) {
        if (shapes.isEmpty()) return;
        shapes.sort((p, q) -> Double.compare(q.far, p.far));
        GlassLook.liquid(pool, fresh, vc -> shapes.forEach(d -> d.draw.accept(vc)));
    }

    /** Wierzch bloku pod punktem (z dokładnością do pół bloku – schody i płyty). */
    private static float ground(double x, double z, double near) {
        int hx = (int) Math.floor(x * 2), hz = (int) Math.floor(z * 2), hy = (int) Math.floor(near * 4 + 0.01);
        long key = (hx & 0x3FFFFFL) << 42 | (hz & 0x3FFFFFL) << 20 | hy & 0xFFFFFL;
        return GROUND.computeIfAbsent(key, k -> {
            var level = Minecraft.getInstance().level;
            double fx = hx * 0.5 + 0.25, fz = hz * 0.5 + 0.25;
            int bx = (int) Math.floor(fx), bz = (int) Math.floor(fz);
            for (int by = (int) Math.floor(near + 0.7); by >= Math.floor(near - 1.1); by--) {
                BlockPos pos = new BlockPos(bx, by, bz);
                VoxelShape s = level.getBlockState(pos).getCollisionShape(level, pos);
                if (s.isEmpty()) continue;
                double top = s.max(Direction.Axis.Y, fz - bz, fx - bx);
                if (top < -1) continue;
                float y = (float) (by + top);
                return y > near + 0.62 || y < near - 1.1 ? NONE : y;
            }
            return NONE;
        });
    }

    private static float width(float age, float r, float wobble, double time) {
        return r * (float) Math.pow(Math.max(0, 1 - age), 0.65) * (1 + 0.10f * wobble * (float) Math.sin(age * 11 - time * 5 % (Math.PI * 2)));
    }

    /** Dolicza odcinek śladu (od A do B, z różną szerokością) tylko do pobliskich punktów siatki. */
    private static void splat(double ax, double az, float aw, double bx, double bz, float bw, float ya, float yb, int gx, int gz, int row, int rows) {
        double pad = Math.max(aw, bw) + 0.45;
        int i0 = Math.max(0, (int) ((Math.min(ax, bx) - pad) * CELL - gx + 1)), i1 = Math.min(row - 1, (int) Math.ceil((Math.max(ax, bx) + pad) * CELL - gx + 1));
        int j0 = Math.max(0, (int) ((Math.min(az, bz) - pad) * CELL - gz + 1)), j1 = Math.min(rows - 1, (int) Math.ceil((Math.max(az, bz) + pad) * CELL - gz + 1));
        // liczby względem początku siatki: float wystarcza nawet daleko od środka świata
        float x0 = (float) (ax - (gx - 1) / (double) CELL), z0 = (float) (az - (gz - 1) / (double) CELL), dx = (float) (bx - ax), dz = (float) (bz - az);
        float inv = dx * dx + dz * dz < 1e-9f ? 0 : 1 / (dx * dx + dz * dz), step = 1f / CELL;
        for (int j = j0; j <= j1; j++) {
            float pz = j * step - z0;
            for (int i = i0; i <= i1; i++) {
                float px = i * step - x0, f = Math.max(0, Math.min(1, (px * dx + pz * dz) * inv)), cx = px - dx * f, cz = pz - dz * f;
                float d = aw + (bw - aw) * f - (float) Math.sqrt(cx * cx + cz * cz);
                int k = j * row + i;
                if (d > D[k]) {
                    D[k] = d;
                    Y[k] = f < 0.5f ? ya : yb;
                }
            }
        }
    }

    /** Odległości od brzegu kałuży (w środku dodatnie) i wysokość najbliższego punktu śladu dla całej siatki. */
    private static void field(MenuConfig c, Body b, double time, float r, float life, int gx, int gz, int row, int rows) {
        java.util.Arrays.fill(D, 0, row * rows, -1);
        splat(b.x, b.z, r, b.x, b.z, r, (float) b.y, (float) b.y, gx, gz, row, rows);
        for (int k = 0; k < b.trail.size(); k++) {
            double[] p = b.trail.get(k), q = k + 1 < b.trail.size() ? b.trail.get(k + 1) : null;
            if (q != null && q[4] == 0) continue;
            double bx = q == null ? b.x : q[0], bz = q == null ? b.z : q[2], ax = p[0], az = p[2];
            float old = (float) ((time - p[3]) / life), young = q == null ? 0 : (float) ((time - q[3]) / life);
            if (young >= 1) continue;
            if (old > 1) {
                // koniec smugi już wysechł: utnij odcinek dokładnie tam, gdzie wiek = życie
                double f = (old - 1) / (old - young);
                ax += (bx - ax) * f;
                az += (bz - az) * f;
                old = 1;
            }
            splat(ax, az, width(old, r, c.buWobble, time), bx, bz, width(young, r, c.buWobble, time), (float) p[1], (float) (q == null ? b.y : q[1]), gx, gz, row, rows);
        }
        // żywy, lekko falujący brzeg
        double t = time % 1000;
        float amp = c.buWobble * 0.045f;
        for (int i = 0; i < row; i++) WX[i] = amp * (float) Math.sin((gx + i - 1) / (double) CELL * 4.1 + t * 2.3);
        for (int j = 0; j < rows; j++) WZ[j] = amp * (float) Math.sin((gz + j - 1) / (double) CELL * 4.7 - t * 1.9);
        for (int k = 0; k < row + rows; k++) WD[k] = amp * (float) Math.sin((gx + gz + k - 2) / (double) CELL * 2.9 + t * 1.3);
        for (int j = 0; j < rows; j++) for (int i = 0; i < row; i++) D[j * row + i] += WX[i] + WZ[j] + WD[i + j];
    }

    /** Powierzchnia kałuży; ox, oy, oz = kamera. Siatka jest wyrównana do bloków, więc układa się na schodkach. */
    static void mesh(VertexConsumer vc, MenuConfig c, Body b, double ox, double oy, double oz, double time, Ground ground) {
        float life = life(c), r = (0.45f + c.buSize * 1.1f) * b.grow * Math.max(0.3f, 1 + b.splash);
        double x0 = b.x, x1 = b.x, z0 = b.z, z1 = b.z;
        for (double[] q : b.trail) {
            x0 = Math.min(x0, q[0]);
            x1 = Math.max(x1, q[0]);
            z0 = Math.min(z0, q[2]);
            z1 = Math.max(z1, q[2]);
        }
        double pad = r * 1.12 + 0.2;
        int gx = (int) Math.floor((x0 - pad) * CELL), gz = (int) Math.floor((z0 - pad) * CELL);
        int nx = (int) Math.ceil((x1 + pad) * CELL) - gx, nz = (int) Math.ceil((z1 + pad) * CELL) - gz;
        if (nx > MAX) {
            gx = Math.max(gx, (int) (b.x * CELL) - MAX / 2);
            nx = MAX;
        }
        if (nz > MAX) {
            gz = Math.max(gz, (int) (b.z * CELL) - MAX / 2);
            nz = MAX;
        }
        // o jeden punkt szerzej z każdej strony – potrzebne do nachylenia
        int row = nx + 3;
        field(c, b, time, r, life, gx, gz, row, nz + 3);
        int col = Math.round(Math.max(0, Math.min(1, b.grow * 1.5f)) * (0.35f + 0.65f * c.buStrength) * 255) << 24 | c.buColor & 0xFFFFFF;
        for (int j = 1; j <= nz; j++) {
            for (int i = 1; i <= nx; i++) {
                int a = j * row + i;
                if (D[a] < 0 && D[a + 1] < 0 && D[a + row] < 0 && D[a + row + 1] < 0) continue;
                float y = ground.at((gx + i - 0.5) / CELL, (gz + j - 0.5) / CELL, Y[a]);
                if (Float.isNaN(y)) continue;
                float h = (float) (y - oy) + 0.02f;
                point(vc, c, b, a, row, gx + i - 1, gz + j - 1, h, ox, oz, col, time);
                point(vc, c, b, a + row, row, gx + i - 1, gz + j, h, ox, oz, col, time);
                point(vc, c, b, a + row + 1, row, gx + i, gz + j, h, ox, oz, col, time);
                point(vc, c, b, a + 1, row, gx + i, gz + j - 1, h, ox, oz, col, time);
            }
        }
    }

    /** UV: odległość od brzegu i faza fal; normalna: x, z = kierunek na zewnątrz, y = tęczowy połysk. */
    private static void point(VertexConsumer vc, MenuConfig c, Body b, int i, int row, int gx, int gz, float h, double ox, double oz, int col, double time) {
        float dx = D[i - 1] - D[i + 1], dz = D[i - row] - D[i + row], l = Math.max(0.02f, (float) Math.sqrt(dx * dx + dz * dz));
        double x = gx / (double) CELL, z = gz / (double) CELL;
        float wave = (float) (Math.hypot(x - b.x, z - b.z) * 9 - time % 1000 * 6);
        vc.addVertex((float) (x - ox), h, (float) (z - oz)).setColor(col).setUv(D[i], wave).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                .setNormal(dx / l, c.buFilm, dz / l);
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
        emit(vc, U, V, x, y, z, rgb, alpha, film);
    }

    /** Normalne z sąsiadów siatki i czworokąty: najpierw tylne ścianki, potem przednie, więc widać zawsze bliższą. */
    private static void emit(VertexConsumer vc, int un, int vn, float x, float y, float z, int rgb, float alpha, float film) {
        int row = un + 1;
        for (int j = 0; j <= vn; j++) {
            for (int i = 0; i <= un; i++) {
                float[] a = POS[j * row + (i + 1 > un ? 1 : i + 1)], b = POS[j * row + (i == 0 ? un - 1 : i - 1)];
                int up = j == 0 ? vn - 1 : j - 1, dn = j == vn ? 1 : j + 1;
                float[] p = POS[up * row + i], d = POS[dn * row + i], n = NOR[j * row + i];
                float ax = a[0] - b[0], ay = a[1] - b[1], az = a[2] - b[2], bx = d[0] - p[0], by = d[1] - p[1], bz = d[2] - p[2];
                float cx = ay * bz - az * by, cy = az * bx - ax * bz, cz = ax * by - ay * bx, l = (float) Math.sqrt(cx * cx + cy * cy + cz * cz);
                float s = -1 / Math.max(l, 1e-7f);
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
                    vert(vc, a, x, y, z, col, film);
                    vert(vc, b, x, y, z, col, film);
                    vert(vc, c, x, y, z, col, film);
                    vert(vc, d, x, y, z, col, film);
                }
            }
        }
    }

    private static void vert(VertexConsumer vc, int i, float x, float y, float z, int col, float film) {
        float[] p = POS[i], n = NOR[i];
        vc.addVertex(p[0] + x, p[1] + y, p[2] + z).setColor(col).setUv(9, film).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                .setNormal(n[0], n[1], n[2]);
    }
}
