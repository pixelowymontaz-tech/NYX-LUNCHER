package dev.nyx.client.ui;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.nyx.client.compat.W3;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.joml.Vector4f;
//#if MC >= 12111
import net.minecraft.world.attribute.EnvironmentAttributes;
//#endif

/**
 * Atmosfera – wspólne dane dla obu wersji gry: światło, nastrój, wysokość mgły i drobinki w powietrzu.
 * Mgłę i promienie rysuje {@link AtmoPass} jednym pełnoekranowym przebiegiem.
 */
public final class Atmo {
    private static final Identifier SPARK = Identifier.fromNamespaceAndPath("nyx", "textures/gui/spark.png");
    private static final Identifier PETAL = Identifier.fromNamespaceAndPath("nyx", "textures/gui/petal.png");
    private static final long START = System.nanoTime();
    /** Kolory nastrojów: mgła i światło. */
    private static final float[][] FOG = {{1, 1, 1}, {1f, 0.72f, 0.42f}, {0.76f, 0.87f, 0.97f}, {0.97f, 0.62f, 0.80f}, {0.31f, 0.33f, 0.40f}};
    private static final float[][] LIGHT = {null, {1f, 0.66f, 0.30f}, {0.82f, 0.92f, 1f}, {1f, 0.62f, 0.78f}, {0.60f, 0.62f, 0.72f}};
    private static final int[] COUNT = {0, 240, 90, 420, 130, 110};
    private static final double BX = 28, BY = 14;

    // ── dane klatki dla przebiegu mgły ──
    static final Vector3f sun = new Vector3f();
    static final float[] light = new float[3];
    static float power, day, outdoor, height, rayX, rayY, rayVis;

    /** Próbki promieni na piksel; ziarno rozprasza szum, więc wystarcza niewiele. */
    static final float RAY_STEPS = 10;

    private static float ground = Float.NaN;
    private static long last;

    private Atmo() {
    }

    public static void register() {
        W3.afterEntities(Atmo::motes);
    }

    public static boolean on() {
        return MenuConfig.get().atmo && !Wet.shaderPack();
    }

    static float seconds() {
        return (System.nanoTime() - START) / 1e9f;
    }

    static int mood() {
        return Math.max(0, Math.min(FOG.length - 1, MenuConfig.get().atmoMood));
    }

    static float[] fogColor() {
        return FOG[mood()];
    }

    /** Ile koloru nastroju, a ile nieba. */
    static float tint() {
        int m = mood();
        return m == 0 ? 0 : m == 4 ? 0.85f : 0.6f;
    }

    /** Policz światło, wysokość gruntu i miejsce słońca na ekranie. Raz na klatkę. */
    static void update(Vec3 cam, Matrix4f viewProj) {
        Minecraft mc = Minecraft.getInstance();
        long now = System.nanoTime();
        float dt = last == 0 ? 1 : Math.min(0.25f, (now - last) / 1e9f);
        last = now;
        boolean sky = mc.level.dimensionType().hasSkyLight();

        // w jaskini i w domu mgła znika
        float open = sky ? mc.level.getBrightness(LightLayer.SKY, BlockPos.containing(cam)) / 15f : 1;
        outdoor = Draw.approach(outdoor, open * open, 2.5f, dt);

        // poziom gruntu: najniższy z kilku punktów wokół, żeby dach nad głową nie podnosił mgły
        Wet.scan(cam);
        int x = (int) Math.floor(cam.x), z = (int) Math.floor(cam.z), low = Integer.MAX_VALUE, fallback = (int) Math.floor(cam.y) - 1;
        for (int i = 0; i < 5; i++) {
            int t = Wet.top(mc.level, x + (i == 1 ? 9 : i == 2 ? -9 : 0), z + (i == 3 ? 9 : i == 4 ? -9 : 0), fallback);
            if (t > mc.level.getMinY()) low = Math.min(low, t);
        }
        if (low == Integer.MAX_VALUE) low = fallback;
        if (Float.isNaN(ground) || Math.abs(ground - low) > 40) ground = low;
        ground = Draw.approach(ground, low, 0.8f, dt);
        height = (float) (cam.y - ground);

        //#if MC >= 12111
        float ang = mc.gameRenderer.getMainCamera().attributeProbe().getValue(EnvironmentAttributes.SUN_ANGLE, 1f) * (float) (Math.PI / 180);
        //#else
        //$$ float ang = mc.level.getSunAngle(1f);
        //#endif
        float sy = (float) Math.cos(ang), sx = -(float) Math.sin(ang);
        day = sky ? smooth(-0.18f, 0.25f, sy) : 0.4f;
        boolean moon = sy < -0.04f;
        sun.set(moon ? -sx : sx, moon ? -sy : sy, 0);
        float up = moon ? -sy : sy, rain = mc.level.getRainLevel(1f);
        // tuż przy horyzoncie słońce zamienia się z księżycem – światło gaśnie na chwilę, więc nic nie przeskakuje
        power = sky ? smooth(moon ? 0.04f : -0.04f, moon ? 0.2f : 0.08f, up) * (moon ? 0.4f : 1) * (1 - 0.75f * rain) * outdoor : 0;
        float k = smooth(0, 0.5f, up);
        light[0] = moon ? 0.60f : 1;
        light[1] = moon ? 0.72f : 0.56f + 0.37f * k;
        light[2] = moon ? 1 : 0.26f + 0.54f * k;
        float[] m = LIGHT[mood()];
        if (m != null) for (int i = 0; i < 3; i++) light[i] += (m[i] - light[i]) * 0.7f;

        Vector4f q = viewProj.transform(new Vector4f(sun.x, sun.y, sun.z, 0));
        rayVis = 0;
        if (q.w > 0.05f) {
            rayX = q.x / q.w * 0.5f + 0.5f;
            rayY = q.y / q.w * 0.5f + 0.5f;
            float out = Math.max(Math.abs(rayX - 0.5f), Math.abs(rayY - 0.5f)) - 0.5f;
            rayVis = power * Math.max(0, Math.min(1, 1 - out / 0.7f)) * smooth(0.05f, 0.3f, q.w);
        }
    }

    private static float smooth(float a, float b, float x) {
        float t = Math.max(0, Math.min(1, (x - a) / (b - a)));
        return t * t * (3 - 2 * t);
    }

    // ── drobinki ──

    private static float rnd(int i, int s) {
        int h = i * 374761393 + s * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xFFFFFF) / 16777216f;
    }

    /** Losowe cechy drobinek (po 5) i tablica sinusa: w pętli co klatkę zostają same odczyty. */
    private static final int MAX = 700, TAB = 4096;
    private static final float[] RND = new float[MAX * 5], SIN = new float[TAB + 1];

    static {
        for (int i = 0; i < RND.length; i++) RND[i] = rnd(i / 5, i % 5 + 1);
        for (int i = 0; i <= TAB; i++) SIN[i] = (float) Math.sin(2 * Math.PI * i / TAB);
    }

    private static float sin(double x) {
        double p = x * (TAB / (2 * Math.PI)), k = Math.floor(p);
        int i = (int) ((long) k & TAB - 1);
        return SIN[i] + (SIN[i + 1] - SIN[i]) * (float) (p - k);
    }

    private static float cos(double x) {
        return sin(x + Math.PI / 2);
    }

    /** Położenie w pudełku wokół kamery: drobinka, która wyleci z jednej strony, wraca z drugiej. */
    private static double wrap(double p, double size) {
        p = p % size;
        return (p < 0 ? p + size : p) - size / 2;
    }

    /** Drobinki nie mają stanu: miejsce każdej wynika z jej numeru i czasu, więc prawie nic nie kosztują. */
    private static void motes(W3.Frame f) {
        Minecraft mc = Minecraft.getInstance();
        MenuConfig c = MenuConfig.get();
        if (!on() || c.atmoMotes < 0.01f || mc.level == null || outdoor < 0.02f) return;
        int type = c.atmoType == 0 ? day > 0.35f ? 1 : 2 : Math.max(1, Math.min(5, c.atmoType));
        Camera cam = mc.gameRenderer.getMainCamera();
        Vec3 cp = W3.pos(cam);
        Vector3f left = new Vector3f(W3.left(cam)), up = new Vector3f(W3.up(cam));
        int n = Math.min(MAX, Math.round(COUNT[type] * c.atmoMotes * (c.atmoMotes + 0.6f)));
        double t = seconds();
        ViewCull.begin(mc);
        f.glow(type == 5 ? PETAL : SPARK, (pose, vc) -> {
            for (int i = 0; i < n; i++) mote(pose, vc, i, type, t, cp, left, up);
        });
    }

    private static void mote(PoseStack.Pose pose, VertexConsumer vc, int i, int type, double t, Vec3 cam, Vector3fc left, Vector3fc up) {
        float r1 = RND[i * 5], r2 = RND[i * 5 + 1], r3 = RND[i * 5 + 2], r4 = RND[i * 5 + 3], r5 = RND[i * 5 + 4];
        double ph = r4 * Math.PI * 2, x = r1 * BX, y = r2 * BY, z = r3 * BX;
        float size, alpha, spin = 0;
        int rgb;
        switch (type) {
            case 2 -> {
                x += sin(t * 0.31 + ph) * 2.2 + sin(t * 0.83 + ph * 3) * 0.6;
                y += sin(t * 0.47 + ph * 2) * 1.1;
                z += cos(t * 0.27 + ph * 1.7) * 2.2 + cos(t * 0.71 + ph) * 0.6;
                float blink = sin(t * (1.1 + r5) + ph * 5);
                alpha = smooth(-0.25f, 0.75f, blink);
                size = 0.10f + 0.05f * r5;
                rgb = r5 > 0.5f ? 0xE4FF7A : 0xFFE27A;
            }
            case 3 -> {
                y -= t * (0.9 + r5 * 0.7);
                x += sin(t * 0.6 + ph) * 0.7 + t * 0.35;
                z += cos(t * 0.5 + ph * 2) * 0.7;
                alpha = 0.85f;
                size = 0.045f + 0.045f * r5;
                rgb = 0xF4F8FF;
            }
            case 4 -> {
                y += t * (0.7 + r5 * 0.9);
                x += sin(t * 1.3 + ph) * 0.5;
                z += cos(t * 1.1 + ph * 2) * 0.5;
                alpha = 0.55f + 0.45f * sin(t * (4 + 3 * r5) + ph);
                size = 0.035f + 0.04f * r5;
                rgb = r5 > 0.6f ? 0xFFC46B : 0xFF7A2E;
            }
            case 5 -> {
                y -= t * (0.55 + r5 * 0.4);
                x += sin(t * 0.7 + ph) * 1.1 + t * 0.5;
                z += cos(t * 0.6 + ph * 2) * 1.1;
                alpha = 0.95f;
                size = 0.09f + 0.05f * r5;
                spin = (float) (t * (0.6 + r5) + ph);
                rgb = r5 > 0.5f ? 0xFFC4DC : 0xFFE3EE;
            }
            default -> {
                x += t * 0.22 + sin(t * 0.25 + ph) * 0.8;
                y += sin(t * 0.33 + ph * 2) * 0.6 - t * 0.04;
                z += cos(t * 0.21 + ph) * 0.8;
                alpha = 0.30f + 0.35f * (0.5f + 0.5f * sin(t * 0.9 + ph * 4));
                size = 0.022f + 0.03f * r5;
                rgb = Math.round(light[0] * 255) << 16 | Math.round((0.35f + 0.65f * light[1]) * 255) << 8 | Math.round((0.35f + 0.65f * light[2]) * 255);
            }
        }
        double dx = wrap(x - cam.x, BX), dy = wrap(y - cam.y, BY), dz = wrap(z - cam.z, BX);
        // za plecami i poza ekranem – nic do rysowania
        if (!ViewCull.visible(dx, dy, dz, 0.3)) return;
        float d = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        float edge = (float) Math.min(1, Math.min(BX / 2 - Math.max(Math.abs(dx), Math.abs(dz)), BY / 2 - Math.abs(dy)) / 2);
        // nic tuż przed oczami; śnieg i płatki świecą słabiej w nocy
        alpha *= Math.max(0, edge) * smooth(0.7f, 1.8f, d) * outdoor * (type == 3 || type == 5 ? 0.35f + 0.65f * day : 1);
        int a = Math.round(alpha * 255);
        if (a < 4 || Wet.covered(cam.x + dx, cam.y + dy, cam.z + dz)) return;
        int color = a << 24 | rgb;
        float cs = cos(spin) * size, sn = sin(spin) * size;
        float sq = type == 5 ? 0.45f + 0.55f * Math.abs(cos(t * 1.7 + ph)) : 1;
        corner(pose, vc, dx, dy, dz, left, up, -cs + sn * sq, -sn - cs * sq, 0, 1, color);
        corner(pose, vc, dx, dy, dz, left, up, cs + sn * sq, sn - cs * sq, 1, 1, color);
        corner(pose, vc, dx, dy, dz, left, up, cs - sn * sq, sn + cs * sq, 1, 0, color);
        corner(pose, vc, dx, dy, dz, left, up, -cs - sn * sq, -sn + cs * sq, 0, 0, color);
    }

    private static void corner(PoseStack.Pose pose, VertexConsumer vc, double x, double y, double z, Vector3fc l, Vector3fc u, float a, float b,
                               float tu, float tv, int color) {
        vc.addVertex(pose, (float) x - l.x() * a + u.x() * b, (float) y - l.y() * a + u.y() * b, (float) z - l.z() * a + u.z() * b).setColor(color)
                .setUv(tu, tv).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
    }
}
