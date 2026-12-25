package dev.nyx.client.ui;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Aura: neonowe, falujące pierścienie wokół gracza z poświatą na ziemi i iskrami (czysto kosmetyczne).
 * Rysowana normalnie w świecie – ściany ją zasłaniają, więc nie pokazuje graczy przez bloki.
 */
public final class Aura {
    /** Tekstury generowane w kodzie (miękkie, bez szwów): pas neonu, poświata, ściana, iskra. */
    private static Identifier BAND, WALL, GLOW, SPARK;
    public static final String[] STYLES = {"rings", "orbit", "halo", "spiral"};
    private static final int SEG = 96;
    /** Tablice trygonometryczne (kąt i harmoniczne falowania) – liczone raz zamiast tysięcy sin/cos na klatkę. */
    private static final float[] COS = new float[SEG + 1], SIN = new float[SEG + 1], S2 = new float[SEG + 1], C2 = new float[SEG + 1],
            S3 = new float[SEG + 1], C3 = new float[SEG + 1], S5 = new float[SEG + 1], C5 = new float[SEG + 1];

    static {
        for (int i = 0; i <= SEG; i++) {
            double a = 2 * Math.PI * i / SEG;
            COS[i] = (float) Math.cos(a);
            SIN[i] = (float) Math.sin(a);
            S2[i] = (float) Math.sin(2 * a);
            C2[i] = (float) Math.cos(2 * a);
            S3[i] = (float) Math.sin(3 * a);
            C3[i] = (float) Math.cos(3 * a);
            S5[i] = (float) Math.sin(5 * a);
            C5[i] = (float) Math.cos(5 * a);
        }
    }

    private Aura() {
    }

    public static void register() {
        WorldRenderEvents.AFTER_ENTITIES.register(Aura::render);
    }

    private static void textures() {
        if (BAND != null) return;
        // przekrój pasa: jasny rdzeń + miękka poświata (stałe wzdłuż pierścienia – bez widocznych szwów)
        BAND = Fx.texture("aura_band", 8, 64, (x, y) -> {
            float d = y - 0.5f;
            return (float) (Math.exp(-(d * d) / 0.0065) * 0.85 + Math.exp(-(d * d) / 0.045) * 0.4) * (1 - Fx.smooth(0.42f, 0.5f, Math.abs(d)));
        });
        GLOW = Fx.texture("aura_glow", 64, 64, (x, y) -> {
            float dx = x - 0.5f, dy = y - 0.5f, r2 = (dx * dx + dy * dy) * 4;
            return (float) Math.exp(-r2 * 3.2) * (1 - Fx.smooth(0.8f, 1f, (float) Math.sqrt(r2)));
        });
        // ściana: jasno przy ziemi, zanika do góry; miękkie brzegi
        WALL = Fx.texture("aura_wall", 8, 64, (x, y) -> (float) Math.pow(1 - y, 2.2) * Fx.smooth(0f, 0.06f, y));
        SPARK = Fx.texture("aura_spark", 32, 32, (x, y) -> {
            float dx = (x - 0.5f) * 2, dy = (y - 0.5f) * 2, r2 = dx * dx + dy * dy;
            float core = (float) Math.exp(-r2 * 14);
            float h = (float) Math.exp(-(dy * dy) / 0.004) * (float) Math.pow(Math.max(0, 1 - Math.abs(dx)), 2);
            float v = (float) Math.exp(-(dx * dx) / 0.004) * (float) Math.pow(Math.max(0, 1 - Math.abs(dy)), 2);
            return Math.min(1, core + (h + v) * 0.8f + (float) Math.exp(-r2 * 4) * 0.3f) * (1 - Fx.smooth(0.85f, 1f, (float) Math.sqrt(r2)));
        });
    }

    private static void render(WorldRenderContext ctx) {
        MenuConfig c = MenuConfig.get();
        Minecraft mc = Minecraft.getInstance();
        if (!c.aura || mc.level == null || mc.player == null) return;
        textures();
        Camera cam = mc.gameRenderer.getMainCamera();
        Vec3 cp = cam.position();
        Vector3f left = new Vector3f(cam.leftVector()), up = new Vector3f(cam.upVector());
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        float t = (System.nanoTime() % 3_600_000_000_000L) / 1e9f * (0.3f + c.auraSpeed * 1.7f);
        ViewCull.begin(mc);
        for (AbstractClientPlayer p : mc.level.players()) {
            boolean self = p == mc.player;
            if (self && mc.options.getCameraType().isFirstPerson() && !c.auraFirstPerson) continue;
            if (!self && !c.auraOthers) continue;
            if (p.isInvisible() || p.isSpectator() || p.distanceToSqr(cp) > 64 * 64) continue;
            Vec3 pos = p.getPosition(pt);
            float size = 0.6f + c.auraSize * 0.9f;
            if (!self && !ViewCull.visible(pos.x - cp.x, pos.y - cp.y + 1, pos.z - cp.z, 2.5 * size + 1)) continue;
            PoseStack ps = ctx.matrices();
            ps.pushPose();
            ps.translate(pos.x - cp.x, pos.y - cp.y, pos.z - cp.z);
            ps.scale(size, size, size);
            float tt = t + (self ? 0 : p.getId() * 0.37f);
            float h = p.getBbHeight() / size;
            // z daleka pierścień ma kilkanaście pikseli: rzadsza siatka wygląda tak samo, a tłum graczy nie zjada FPS
            double d2 = self ? 0 : pos.distanceToSqr(cp);
            step = d2 < 12 * 12 ? 1 : d2 < 26 * 26 ? 2 : 4;
            if (c.auraGround) ground(ctx, ps, c, tt);
            draw(ctx, ps, c, tt, h);
            if (c.auraSparks) sparks(ctx, ps, c, tt, h, left, up, size);
            ps.popPose();
        }
    }

    /** Co który segment pierścienia rysować (1 – z bliska, 4 – daleko). */
    private static int step = 1;

    private static int color(MenuConfig c, float t, int which) {
        if (c.auraRainbow) {
            float h = (t * 0.12f + which * 0.18f) % 1f;
            return 0xFF000000 | java.awt.Color.HSBtoRGB(h, 0.7f, 1f);
        }
        return which > 0 && c.auraGradient ? c.auraColor2 : c.auraColor;
    }

    private static void draw(WorldRenderContext ctx, PoseStack ps, MenuConfig c, float t, float height) {
        int rings = Math.max(1, Math.min(3, c.auraRings));
        float th = 0.08f + c.auraThickness * 0.22f;
        switch (c.auraStyle) {
            case 1 -> {
                // orbita: przechylone pierścienie krążące wokół tułowia
                for (int i = 0; i < rings + 1; i++) {
                    ps.pushPose();
                    ps.translate(0, height * 0.5f, 0);
                    ps.mulPose(Axis.YP.rotation(t * 0.9f + i * 6.283f / (rings + 1)));
                    ps.mulPose(Axis.XP.rotationDegrees(64));
                    ring(ctx, ps, c, 0.85f, th * 0.8f, color(c, t, i), 1f, t + i);
                    ps.popPose();
                }
            }
            case 2 -> {
                // aureola nad głową + poświata od stóp
                ps.pushPose();
                ps.translate(0, height + 0.28f + 0.05f * (float) Math.sin(t * 2), 0);
                ps.mulPose(Axis.YP.rotation(t));
                ring(ctx, ps, c, 0.32f, th * 0.8f, color(c, t, 0), 1f, t);
                ps.popPose();
                wall(ctx, ps, 0.62f, height * 0.9f, color(c, t, 1), 0.35f + c.auraGlow * 0.4f);
                ring(ctx, ps, c, 0.62f, th, color(c, t, 1), 1f, t * 1.3f);
            }
            case 3 -> {
                // spirala: dwie wstęgi wznoszące się wokół gracza
                spiral(ctx, ps, c, t, height, color(c, t, 0), color(c, t, 1), th);
                ring(ctx, ps, c, 0.72f, th, color(c, t, 0), 1f, t);
            }
            default -> {
                // jak na screenie: gruby neonowy pierścień przy stopach + drugi, przechylony i unoszący się
                ps.pushPose();
                ps.translate(0, 0.03f, 0);
                ps.mulPose(Axis.YP.rotation(t * 0.5f));
                ring(ctx, ps, c, 0.82f, th, color(c, t, 0), 1f, t);
                ps.popPose();
                for (int i = 1; i < rings; i++) {
                    float ph = t * (1.3f + i * 0.4f) + i * 2.1f;
                    float bob = 0.5f + 0.5f * (float) Math.sin(ph);
                    ps.pushPose();
                    ps.translate(0.12f * (float) Math.sin(t * 0.8f + i), 0.06f + bob * height * (0.15f + c.auraBob * 0.6f),
                            0.12f * (float) Math.cos(t * 0.7f + i));
                    ps.mulPose(Axis.YP.rotation(-t * 0.7f + i));
                    ps.mulPose(Axis.XP.rotationDegrees(16 * (float) Math.sin(ph * 0.9f)));
                    ps.mulPose(Axis.ZP.rotationDegrees(18 * (float) Math.cos(ph * 0.7f)));
                    ring(ctx, ps, c, 0.64f - i * 0.06f, th * 0.9f, color(c, t, i), 0.95f, ph);
                    ps.popPose();
                }
            }
        }
    }

    static int withAlpha(int argb, float a) {
        int al = Math.round(((argb >>> 24) & 0xFF) * Math.max(0, Math.min(1, a)));
        return (al << 24) | (argb & 0xFFFFFF);
    }

    private static int lighten(int argb, float k) {
        int r = (argb >> 16) & 0xFF, g = (argb >> 8) & 0xFF, b = argb & 0xFF;
        r += (int) ((255 - r) * k);
        g += (int) ((255 - g) * k);
        b += (int) ((255 - b) * k);
        return (argb & 0xFF000000) | (r << 16) | (g << 8) | b;
    }

    /** Neonowy pierścień: szeroka poświata + kolorowy pas + biały rdzeń; po pierścieniu płyną fale jasności. */
    private static void ring(WorldRenderContext ctx, PoseStack ps, MenuConfig c, float r, float w, int color, float alpha, float phase) {
        float glow = c.auraGlow;
        float[] rad = radii(r, c.auraWobble, phase);
        float[] lum = flow(c.auraFlow, phase);
        layer(ctx, ps, rad, lum, w * (3.2f + glow * 3.5f), color, alpha * (0.18f + glow * 0.35f));
        layer(ctx, ps, rad, lum, w * 1.5f, color, alpha * 0.95f);
        layer(ctx, ps, rad, lum, w * 0.55f, lighten(color, 0.6f + glow * 0.3f), alpha * 0.8f);
    }

    /** Jasność wzdłuż pierścienia: 2 fale energii krążące dookoła (z tablic, bez sin w pętli). */
    private static float[] flow(float amount, float phase) {
        float[] out = new float[SEG + 1];
        float p = phase * 2.4f, cp = (float) Math.cos(p), sp = (float) Math.sin(p);
        for (int i = 0; i <= SEG; i++) {
            float wave = S2[i] * cp - C2[i] * sp; // sin(2a - p)
            float pulse = wave * wave * wave * wave; // ostre, wąskie fale
            out[i] = 1 - amount * 0.55f + amount * 1.1f * pulse;
        }
        return out;
    }

    private static int scale(int col, float k) {
        int r = Math.min(255, (int) (((col >> 16) & 0xFF) * k)), g = Math.min(255, (int) (((col >> 8) & 0xFF) * k)),
                b = Math.min(255, (int) ((col & 0xFF) * k));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static void layer(WorldRenderContext ctx, PoseStack ps, float[] rad, float[] lum, float w, int color, float alpha) {
        RenderType rt = Fx.additive(BAND);
        int col = Fx.premultiply(withAlpha(color, alpha));
        float hw = w / 2;
        int st = step;
        ctx.commandQueue().submitCustomGeometry(ps, rt, (pose, vc) -> {
            int cb = scale(col, lum[0]);
            for (int i = 0; i < SEG; i += st) {
                float rr0 = rad[i], rr1 = rad[i + st];
                float c0 = COS[i], s0 = SIN[i], c1 = COS[i + st], s1 = SIN[i + st];
                float i0 = rr0 - hw, o0 = rr0 + hw, i1 = rr1 - hw, o1 = rr1 + hw;
                int ca = cb;
                cb = scale(col, lum[i + st]);
                // a,d: wewnętrzna krawędź (v=0), b,c: zewnętrzna (v=1)
                vert(vc, pose, i0 * c0, 0, i0 * s0, 0, 0, ca);
                vert(vc, pose, o0 * c0, 0, o0 * s0, 0, 1, ca);
                vert(vc, pose, o1 * c1, 0, o1 * s1, 1, 1, cb);
                vert(vc, pose, i1 * c1, 0, i1 * s1, 1, 0, cb);
            }
        });
    }

    /** Promienie z falowaniem: kilka nałożonych fal, które powoli płyną (sin(ka+p) z tablic, bez wywołań trygonometrii w pętli). */
    private static float[] radii(float r, float wob, float phase) {
        float[] out = new float[SEG + 1];
        float k = wob * 1.6f;
        if (k == 0) {
            java.util.Arrays.fill(out, r);
            return out;
        }
        float p3 = phase * 1.1f, p5 = -phase * 1.7f, p2 = phase * 0.6f;
        float cp3 = (float) Math.cos(p3), sp3 = (float) Math.sin(p3), cp5 = (float) Math.cos(p5), sp5 = (float) Math.sin(p5);
        float cp2 = (float) Math.cos(p2), sp2 = (float) Math.sin(p2);
        for (int i = 0; i <= SEG; i++) {
            float w = (S3[i] * cp3 + C3[i] * sp3) * 0.06f + (S5[i] * cp5 + C5[i] * sp5) * 0.035f + (S2[i] * cp2 + C2[i] * sp2) * 0.05f;
            out[i] = r * (1 + w * k);
        }
        return out;
    }

    /** Miękka poświata na ziemi pod graczem (jakby pierścień oświetlał podłoże). */
    private static void ground(WorldRenderContext ctx, PoseStack ps, MenuConfig c, float t) {
        int col = withAlpha(color(c, t, 0), 0.25f + c.auraGlow * 0.35f);
        float s = 1.5f;
        ctx.commandQueue().submitCustomGeometry(ps, Fx.additive(GLOW), (pose, vc) ->
                quadUv(vc, pose, -s, 0.015f, -s, -s, 0.015f, s, s, 0.015f, s, s, 0.015f, -s, col));
    }

    /** Iskry unoszące się z pierścienia i gasnące w górze. */
    private static void sparks(WorldRenderContext ctx, PoseStack ps, MenuConfig c, float t, float height, Vector3f left, Vector3f up, float size) {
        int n = (6 + Math.round(c.auraSparkCount * 40)) / step;
        ctx.commandQueue().submitCustomGeometry(ps, Fx.additive(SPARK), (pose, vc) -> {
            for (int i = 0; i < n; i++) {
                float seed = i * 12.9898f;
                float rnd = (float) (Math.sin(seed) * 43758.5453 % 1 + 1) % 1;
                float life = (t * (0.25f + rnd * 0.2f) + rnd * 7.3f) % 1f;
                float ang = rnd * 6.283f + t * 0.4f + i;
                float rad = 0.8f * (1 - life * 0.35f);
                float x = (float) Math.cos(ang) * rad, z = (float) Math.sin(ang) * rad, y = life * height * 0.9f;
                float a = (float) Math.sin(Math.PI * life);
                int col = withAlpha(lighten(color(c, t, i % 2), 0.3f), a * 0.9f);
                float s = (0.07f + rnd * 0.08f) * (1 - life * 0.5f) / size;
                float lx = left.x * s, ly = left.y * s, lz = left.z * s, ux = up.x * s, uy = up.y * s, uz = up.z * s;
                quadUv(vc, pose, x - lx - ux, y - ly - uy, z - lz - uz, x - lx + ux, y - ly + uy, z - lz + uz,
                        x + lx + ux, y + ly + uy, z + lz + uz, x + lx - ux, y + ly - uy, z + lz - uz, col);
            }
        });
    }

    /** Pionowa, zanikająca ku górze ściana poświaty (cylinder). */
    private static void wall(WorldRenderContext ctx, PoseStack ps, float r, float h, int color, float alpha) {
        int col = withAlpha(color, alpha), st = step;
        ctx.commandQueue().submitCustomGeometry(ps, Fx.additive(WALL), (pose, vc) -> {
            for (int i = 0; i < SEG; i += st) {
                float x0 = COS[i] * r, z0 = SIN[i] * r, x1 = COS[i + st] * r, z1 = SIN[i + st] * r;
                quad(vc, pose, x0, 0, z0, x0, h, z0, x1, h, z1, x1, 0, z1, 0, 1, col);
            }
        });
    }

    /** Spiralne wstęgi wokół gracza. */
    private static void spiral(WorldRenderContext ctx, PoseStack ps, MenuConfig c, float t, float height, int colA, int colB, float th) {
        ctx.commandQueue().submitCustomGeometry(ps, Fx.additive(BAND), (pose, vc) -> {
            int n = 90;
            for (int k = 0; k < 2; k++) {
                int col = k == 0 ? colA : colB;
                for (int i = 0; i < n; i++) {
                    float f0 = (float) i / n, f1 = (float) (i + 1) / n;
                    float a0 = f0 * 12.566f + t * 2 + k * 3.1416f, a1 = f1 * 12.566f + t * 2 + k * 3.1416f;
                    float r = 0.6f, w = th * 0.9f;
                    float y0 = f0 * height, y1 = f1 * height;
                    int cc = withAlpha(col, (float) Math.sin(Math.PI * (f0 + f1) / 2));
                    float x0 = (float) Math.cos(a0) * r, z0 = (float) Math.sin(a0) * r, x1 = (float) Math.cos(a1) * r, z1 = (float) Math.sin(a1) * r;
                    quad(vc, pose, x0, y0 - w, z0, x0, y0 + w, z0, x1, y1 + w, z1, x1, y1 - w, z1, f0, f1, cc);
                }
            }
        });
    }

    /** Czworokąt (render bez odrzucania tylnych ścian, więc widać go z obu stron); a,d: v=0  b,c: v=1. */
    private static void quad(VertexConsumer vc, PoseStack.Pose pose, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz,
                             float dx, float dy, float dz, float u0, float u1, int col) {
        vert(vc, pose, ax, ay, az, u0, 0, col);
        vert(vc, pose, bx, by, bz, u0, 1, col);
        vert(vc, pose, cx, cy, cz, u1, 1, col);
        vert(vc, pose, dx, dy, dz, u1, 0, col);
    }

    /** Czworokąt z pełną teksturą (0..1 w obu osiach). */
    private static void quadUv(VertexConsumer vc, PoseStack.Pose pose, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy,
                               float cz, float dx, float dy, float dz, int col) {
        vert(vc, pose, ax, ay, az, 0, 0, col);
        vert(vc, pose, bx, by, bz, 0, 1, col);
        vert(vc, pose, cx, cy, cz, 1, 1, col);
        vert(vc, pose, dx, dy, dz, 1, 0, col);
    }

    private static void vert(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, float u, float v, int col) {
        vc.addVertex(pose, x, y, z).setColor(Fx.premultiply(col)).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose, 0, 1, 0);
    }
}
