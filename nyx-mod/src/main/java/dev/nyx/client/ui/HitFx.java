package dev.nyx.client.ui;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Graficzne cząsteczki trafień: świecące iskry, kule, gwiazdki, odłamki, serduszka, fala uderzeniowa i błysk.
 * Wydajność: stała pula (tablice prymitywów, zero alokacji na cząsteczkę), jedna tekstura-atlas i jedno wywołanie rysowania na klatkę,
 * pomijanie cząsteczek za kamerą i daleko. Czysto kosmetyczne – tylko u ciebie.
 */
public final class HitFx {
    public static final String[] STYLES = {"sparks", "orbs", "stars", "shards", "hearts", "mix"};
    public static final String[] COLOR_MODES = {"single", "gradient", "rainbow"};
    private static final int CAP = 1024, CELL = 64;
    private static final int K_GLOW = 0, K_STREAK = 1, K_STAR = 2, K_RING = 3, K_SHARD = 4, K_HEART = 5, K_SPARKLE = 6;
    /** Rodzaje cząsteczek dla innych efektów (zabójstwa, smuga). */
    public static final int GLOW = K_GLOW, STREAK = K_STREAK, STAR = K_STAR, RING = K_RING, SHARD = K_SHARD, HEART = K_HEART, SPARKLE = K_SPARKLE;
    private static final Identifier ATLAS = Identifier.fromNamespaceAndPath("nyx", "hitfx_atlas");

    // pula cząsteczek – struktura tablic
    private static final double[] X = new double[CAP], Y = new double[CAP], Z = new double[CAP];
    private static final float[] VX = new float[CAP], VY = new float[CAP], VZ = new float[CAP];
    private static final float[] AGE = new float[CAP], LIFE = new float[CAP], SIZE = new float[CAP], ROT = new float[CAP], SPIN = new float[CAP],
            GRAV = new float[CAP];
    private static final int[] COL = new int[CAP];
    private static final byte[] KIND = new byte[CAP];
    private static int count;
    private static long last;

    private static DynamicTexture tex;
    private static RenderType type;

    private HitFx() {
    }

    public static void register() {
        WorldRenderEvents.AFTER_ENTITIES.register(HitFx::render);
    }

    public static int active() {
        return count;
    }

    // ── tekstury (generowane raz) ──

    private static float smooth(float e0, float e1, float x) {
        float t = Math.max(0, Math.min(1, (x - e0) / (e1 - e0)));
        return t * t * (3 - 2 * t);
    }

    private static float shape(int kind, float x, float y) {
        float r2 = x * x + y * y, r = (float) Math.sqrt(r2);
        float edge = 1 - smooth(0.82f, 1f, r);
        return switch (kind) {
            case K_GLOW -> (float) Math.exp(-r2 * 4.2f) * edge;
            case K_STREAK -> {
                float t = Math.abs(x);
                float body = (float) Math.exp(-(y * y) / (0.16f * 0.16f)) * (1 - t * t);
                float core = (float) Math.exp(-(y * y) / (0.05f * 0.05f)) * (float) Math.pow(1 - t, 1.5);
                yield Math.min(1, body * 0.75f + core) * (1 - smooth(0.9f, 1f, t));
            }
            case K_STAR -> {
                float core = (float) Math.exp(-r2 * 22);
                float h = (float) Math.exp(-(y * y) / 0.0016f) * (float) Math.pow(Math.max(0, 1 - Math.abs(x)), 2);
                float v = (float) Math.exp(-(x * x) / 0.0016f) * (float) Math.pow(Math.max(0, 1 - Math.abs(y)), 2);
                yield Math.min(1, core + h + v + (float) Math.exp(-r2 * 5) * 0.3f) * edge;
            }
            case K_RING -> {
                float d = r - 0.78f;
                yield Math.min(1, (float) Math.exp(-(d * d) / 0.004f) + (float) Math.exp(-(d * d) / 0.03f) * 0.3f) * edge;
            }
            case K_SHARD -> {
                float d = Math.abs(x) / 0.42f + Math.abs(y) / 0.92f;
                float body = smooth(0f, 0.25f, 1 - d);
                yield Math.min(1, body * (0.55f + 0.45f * (float) Math.exp(-r2 * 6)) + (float) Math.exp(-r2 * 3.5f) * 0.25f) * edge;
            }
            case K_HEART -> {
                float hx = x * 1.3f, hy = -y * 1.3f + 0.2f;
                float a = hx * hx + hy * hy - 1;
                float f = a * a * a - hx * hx * hy * hy * hy;
                float body = smooth(0f, 0.12f, -f);
                yield Math.min(1, body * (0.7f + 0.3f * (float) Math.exp(-r2 * 4)) + (float) Math.exp(-r2 * 3) * 0.2f) * edge;
            }
            default -> {
                float core = (float) Math.exp(-r2 * 40);
                float h = (float) Math.exp(-(y * y) / 0.0007f) * (float) Math.pow(Math.max(0, 1 - Math.abs(x)), 3);
                float v = (float) Math.exp(-(x * x) / 0.0007f) * (float) Math.pow(Math.max(0, 1 - Math.abs(y)), 3);
                float dx = (x - y) * 0.7071f, dy = (x + y) * 0.7071f;
                float d1 = (float) Math.exp(-(dx * dx) / 0.0007f) * (float) Math.pow(Math.max(0, 1 - Math.abs(dy) * 1.6f), 3);
                float d2 = (float) Math.exp(-(dy * dy) / 0.0007f) * (float) Math.pow(Math.max(0, 1 - Math.abs(dx) * 1.6f), 3);
                yield Math.min(1, core + h + v + (d1 + d2) * 0.45f + (float) Math.exp(-r2 * 8) * 0.25f) * edge;
            }
        };
    }

    private static void ensure() {
        if (type != null) return;
        tex = new DynamicTexture(() -> "nyx hitfx", CELL * 4, CELL * 2, false);
        NativeImage img = tex.getPixels();
        for (int k = 0; k < 8; k++) {
            int ox = (k % 4) * CELL, oy = (k / 4) * CELL;
            for (int py = 0; py < CELL; py++) {
                for (int px = 0; px < CELL; px++) {
                    float v = k > K_SPARKLE ? 0 : shape(k, (px + 0.5f) / CELL * 2 - 1, (py + 0.5f) / CELL * 2 - 1);
                    int c = Math.round(Math.max(0, Math.min(1, v)) * 255);
                    img.setPixel(ox + px, oy + py, (c << 24) | (c << 16) | (c << 8) | c);
                }
            }
        }
        tex.upload();
        Minecraft.getInstance().getTextureManager().register(ATLAS, tex);
        type = Fx.additive(ATLAS);
    }

    // ── kolory ──

    private static int lerp(int a, int b, float t) {
        int r = (int) (((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * t);
        int g = (int) (((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * t);
        int bl = (int) ((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
        return (r << 16) | (g << 8) | bl;
    }

    private static int pick(MenuConfig c, float rnd) {
        return switch (c.hpColorMode) {
            case 0 -> lerp(c.hpColor, 0xFFFFFF, rnd * 0.25f);
            case 2 -> java.awt.Color.HSBtoRGB((System.currentTimeMillis() % 6000) / 6000f + rnd * 0.35f, 0.75f, 1f) & 0xFFFFFF;
            default -> lerp(c.hpColor, c.hpColor2, rnd);
        };
    }

    // ── tworzenie ──

    private static void add(double x, double y, double z, float vx, float vy, float vz, float life, float size, int col, int kind, float grav) {
        if (count >= CAP) return;
        int i = count++;
        X[i] = x;
        Y[i] = y;
        Z[i] = z;
        VX[i] = vx;
        VY[i] = vy;
        VZ[i] = vz;
        AGE[i] = 0;
        LIFE[i] = life;
        SIZE[i] = size;
        COL[i] = col;
        KIND[i] = (byte) kind;
        GRAV[i] = grav;
        ThreadLocalRandom r = ThreadLocalRandom.current();
        ROT[i] = r.nextFloat() * 6.283f;
        SPIN[i] = (r.nextFloat() - 0.5f) * (kind == K_SHARD ? 14 : 5);
    }

    /** Dodaj jedną cząsteczkę (świat, prędkość w blokach/s, życie w s, kolor RGB, grawitacja w blokach/s²). */
    public static void emit(double x, double y, double z, float vx, float vy, float vz, float life, float size, int rgb, int kind, float grav) {
        add(x, y, z, vx, vy, vz, life, size, rgb & 0xFFFFFF, kind, grav);
    }

    public static int mix(int a, int b, float t) {
        return lerp(a, b, t);
    }

    private static int styleKind(int style, ThreadLocalRandom r) {
        return switch (style) {
            case 1 -> K_GLOW;
            case 2 -> r.nextFloat() < 0.65f ? K_STAR : K_SPARKLE;
            case 3 -> K_SHARD;
            case 4 -> K_HEART;
            case 5 -> switch (r.nextInt(4)) {
                case 0 -> K_STAR;
                case 1 -> K_GLOW;
                case 2 -> K_SPARKLE;
                default -> K_STREAK;
            };
            default -> K_STREAK;
        };
    }

    /** Wywoływane przy twoim uderzeniu. */
    public static void spawn(Entity target) {
        MenuConfig c = MenuConfig.get();
        Minecraft mc = Minecraft.getInstance();
        if (target == null || mc.player == null) return;
        if (c.hpVanilla) {
            int n = 1 + Math.round(c.hpMultiplier * 9);
            for (int i = 0; i < n; i++) {
                if (c.hpAlwaysCrit) mc.particleEngine.createTrackingEmitter(target, ParticleTypes.CRIT);
                if (c.hpSharpness) mc.particleEngine.createTrackingEmitter(target, ParticleTypes.ENCHANTED_HIT);
            }
        }
        ThreadLocalRandom r = ThreadLocalRandom.current();
        double cx = target.getX(), cy = target.getY() + target.getBbHeight() * 0.55, cz = target.getZ();
        float ax = (float) (cx - mc.player.getX()), az = (float) (cz - mc.player.getZ());
        float al = (float) Math.sqrt(ax * ax + az * az);
        if (al > 1e-3f) {
            ax /= al;
            az /= al;
        }
        boolean crit = mc.player.fallDistance > 0 && !mc.player.onGround() && !mc.player.isInWater() && !mc.player.onClimbable();
        int n = Math.round((4 + c.hpCount * 56) * (crit && c.hpCritBoost ? 1.6f : 1f));
        float speed = 1.5f + c.hpSpeed * 9f, life = 0.25f + c.hpLife * 1.3f, size = 0.035f + c.hpSize * 0.17f;
        float w = target.getBbWidth() * 0.3f, h = target.getBbHeight() * 0.3f;
        float grav = c.hpGravity * 16f - 1.5f;
        for (int i = 0; i < n; i++) {
            int kind = styleKind(c.hpStyle, r);
            float dx = r.nextFloat() * 2 - 1, dy = r.nextFloat() * 2 - 1, dz = r.nextFloat() * 2 - 1;
            float dl = (float) Math.sqrt(dx * dx + dy * dy + dz * dz) + 1e-4f;
            dx = dx / dl + ax * c.hpSpread * 1.6f;
            dy = dy / dl + 0.25f;
            dz = dz / dl + az * c.hpSpread * 1.6f;
            dl = (float) Math.sqrt(dx * dx + dy * dy + dz * dz) + 1e-4f;
            boolean floaty = kind == K_GLOW || kind == K_HEART;
            float sp = speed * (0.35f + r.nextFloat() * 0.65f) * (floaty ? 0.45f : 1f);
            float sz = size * (0.6f + r.nextFloat() * 0.8f) * (kind == K_STAR || kind == K_HEART ? 1.7f : kind == K_GLOW ? 1.4f : kind == K_SPARKLE ? 2f : 1f);
            float g = floaty ? -0.8f * (1 - c.hpGravity) + c.hpGravity * 4f : grav;
            add(cx + (r.nextFloat() - 0.5f) * w, cy + (r.nextFloat() - 0.5f) * h, cz + (r.nextFloat() - 0.5f) * w, dx / dl * sp, dy / dl * sp, dz / dl * sp,
                    life * (0.6f + r.nextFloat() * 0.6f), sz, pick(c, r.nextFloat()), kind, g);
        }
        if (c.hpShockwave) add(cx, cy, cz, 0, 0, 0, 0.32f + c.hpLife * 0.2f, 0.5f + c.hpSize * 0.9f, pick(c, 0.5f), K_RING, 0);
        if (c.hpFlash) add(cx, cy, cz, 0, 0, 0, 0.14f, 0.45f + c.hpSize * 0.8f, lerp(pick(c, 0.3f), 0xFFFFFF, 0.5f), K_GLOW, 0);
    }

    // ── fizyka + rysowanie ──

    private static void render(WorldRenderContext ctx) {
        long now = System.nanoTime();
        float dt = last == 0 ? 0 : Math.min(0.05f, (now - last) / 1e9f);
        last = now;
        if (count == 0) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            count = 0;
            return;
        }
        if (mc.isPaused()) dt = 0;
        MenuConfig c = MenuConfig.get();
        float drag = (float) Math.exp(-dt * (0.4f + c.hpDrag * 6f));
        for (int i = 0; i < count; i++) {
            AGE[i] += dt;
            if (AGE[i] >= LIFE[i]) {
                remove(i--);
                continue;
            }
            VY[i] -= GRAV[i] * dt;
            VX[i] *= drag;
            VY[i] *= drag;
            VZ[i] *= drag;
            X[i] += VX[i] * dt;
            Y[i] += VY[i] * dt;
            Z[i] += VZ[i] * dt;
            ROT[i] += SPIN[i] * dt;
        }
        if (count == 0) return;
        ensure();
        Camera cam = mc.gameRenderer.getMainCamera();
        Vec3 cp = cam.position();
        Vector3fc L = cam.leftVector(), U = cam.upVector(), F = cam.forwardVector();
        final double cpx = cp.x, cpy = cp.y, cpz = cp.z;
        final float lx = L.x(), ly = L.y(), lz = L.z(), ux = U.x(), uy = U.y(), uz = U.z(), fx = F.x(), fy = F.y(), fz = F.z();
        final float glow = 0.55f + c.hpGlow * 0.9f, halo = c.hpHalo ? c.hpGlow * 0.4f : 0;
        final float thick = 0.2f + c.hpThickness * 1.3f, stretch = 0.015f + c.hpLength * 0.1f;
        final boolean shrink = c.hpShrink;
        PoseStack ps = ctx.matrices();
        ctx.commandQueue().submitCustomGeometry(ps, type, (pose, vc) -> {
            for (int i = 0; i < count; i++) {
                float rx = (float) (X[i] - cpx), ry = (float) (Y[i] - cpy), rz = (float) (Z[i] - cpz);
                float depth = rx * fx + ry * fy + rz * fz;
                if (depth < -0.5f || rx * rx + ry * ry + rz * rz > 64 * 64) continue;
                float t = AGE[i] / LIFE[i];
                int kind = KIND[i];
                float fade = t < 0.08f ? t / 0.08f : (float) Math.pow(1 - t, kind == K_RING ? 1.2 : 1.6);
                float s = SIZE[i];
                if (kind == K_RING) s *= 0.25f + 1.6f * (1 - (1 - t) * (1 - t));
                else if (shrink) s *= 1 - 0.65f * t;
                int col = COL[i];
                float b = fade * glow;
                if (kind == K_STREAK) {
                    // smuga wzdłuż prędkości rzutowanej na płaszczyznę ekranu
                    float vx = VX[i], vy = VY[i], vz = VZ[i];
                    float vd = vx * fx + vy * fy + vz * fz;
                    float px = vx - vd * fx, py = vy - vd * fy, pz = vz - vd * fz;
                    float pl = (float) Math.sqrt(px * px + py * py + pz * pz);
                    if (pl > 1e-3f) {
                        float len = s + pl * stretch, wid = s * thick * 0.5f;
                        px /= pl;
                        py /= pl;
                        pz /= pl;
                        float qx = fy * pz - fz * py, qy = fz * px - fx * pz, qz = fx * py - fy * px;
                        quad(vc, pose, rx, ry, rz, px * len, py * len, pz * len, qx * wid, qy * wid, qz * wid, K_STREAK, col, b);
                        if (halo > 0) billboard(vc, pose, rx, ry, rz, lx, ly, lz, ux, uy, uz, s * 1.6f, 0, K_GLOW, col, b * halo);
                        continue;
                    }
                    kind = K_GLOW;
                }
                billboard(vc, pose, rx, ry, rz, lx, ly, lz, ux, uy, uz, s, ROT[i], kind, col, b);
                if (halo > 0 && kind != K_GLOW && kind != K_RING) billboard(vc, pose, rx, ry, rz, lx, ly, lz, ux, uy, uz, s * 2.2f, 0, K_GLOW, col, b * halo);
            }
        });
    }

    private static void remove(int i) {
        int j = --count;
        if (i == j) return;
        X[i] = X[j];
        Y[i] = Y[j];
        Z[i] = Z[j];
        VX[i] = VX[j];
        VY[i] = VY[j];
        VZ[i] = VZ[j];
        AGE[i] = AGE[j];
        LIFE[i] = LIFE[j];
        SIZE[i] = SIZE[j];
        ROT[i] = ROT[j];
        SPIN[i] = SPIN[j];
        GRAV[i] = GRAV[j];
        COL[i] = COL[j];
        KIND[i] = KIND[j];
    }

    private static void billboard(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, float lx, float ly, float lz, float ux, float uy, float uz,
                                  float s, float rot, int kind, int col, float b) {
        float co = s, si = 0;
        if (rot != 0) {
            co = (float) Math.cos(rot) * s;
            si = (float) Math.sin(rot) * s;
        }
        // obrócone osie w płaszczyźnie ekranu
        float ax = lx * co + ux * si, ay = ly * co + uy * si, az = lz * co + uz * si;
        float bx = ux * co - lx * si, by = uy * co - ly * si, bz = uz * co - lz * si;
        quad(vc, pose, x, y, z, ax, ay, az, bx, by, bz, kind, col, b);
    }

    /** Czworokąt o środku (x,y,z), półosiach a (u) i b (v). */
    private static void quad(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, float ax, float ay, float az, float bx, float by, float bz,
                             int kind, int col, float b) {
        float u0 = (kind % 4) * 0.25f, v0 = (kind / 4) * 0.5f, u1 = u0 + 0.25f, v1 = v0 + 0.5f;
        b = Math.min(1.5f, b);
        int r = Math.min(255, (int) (((col >> 16) & 0xFF) * b)), g = Math.min(255, (int) (((col >> 8) & 0xFF) * b)),
                bl = Math.min(255, (int) ((col & 0xFF) * b));
        int c = 0xFF000000 | (r << 16) | (g << 8) | bl;
        vert(vc, pose, x + ax + bx, y + ay + by, z + az + bz, u0, v0, c);
        vert(vc, pose, x + ax - bx, y + ay - by, z + az - bz, u0, v1, c);
        vert(vc, pose, x - ax - bx, y - ay - by, z - az - bz, u1, v1, c);
        vert(vc, pose, x - ax + bx, y - ay + by, z - az + bz, u1, v0, c);
    }

    private static void vert(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, float u, float v, int col) {
        vc.addVertex(pose, x, y, z).setColor(col).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose, 0, 1, 0);
    }
}
