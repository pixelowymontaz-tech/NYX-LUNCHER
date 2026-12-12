package dev.nyx.client.ui;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/** Smuga za graczem: świecąca wstęga albo iskry/kule/gwiazdki zostawiane po drodze (czysto kosmetyczne). */
public final class Trails {
    public static final String[] STYLES = {"ribbon", "sparkles", "orbs", "stars"};
    private static final int CAP = 96;
    private static Identifier band;

    /** Historia pozycji jednego gracza (bufor cykliczny). */
    private static final class Path {
        final double[] x = new double[CAP], y = new double[CAP], z = new double[CAP];
        final long[] t = new long[CAP];
        int head, size;
        long seen;

        void push(double px, double py, double pz, long now) {
            head = (head + 1) % CAP;
            x[head] = px;
            y[head] = py;
            z[head] = pz;
            t[head] = now;
            if (size < CAP) size++;
        }

        int at(int back) {
            return ((head - back) % CAP + CAP) % CAP;
        }
    }

    private static final Map<Integer, Path> PATHS = new HashMap<>();
    private static long lastEmit;

    private Trails() {
    }

    public static void register() {
        WorldRenderEvents.AFTER_ENTITIES.register(Trails::render);
    }

    private static int color(MenuConfig c, float t) {
        return switch (c.trColorMode) {
            case 0 -> c.trColor & 0xFFFFFF;
            case 2 -> java.awt.Color.HSBtoRGB((System.currentTimeMillis() % 5000) / 5000f + t * 0.6f, 0.75f, 1f) & 0xFFFFFF;
            default -> HitFx.mix(c.trColor, c.trColor2, t);
        };
    }

    private static void render(WorldRenderContext ctx) {
        MenuConfig c = MenuConfig.get();
        Minecraft mc = Minecraft.getInstance();
        if (!c.trail || mc.level == null || mc.player == null) {
            if (!PATHS.isEmpty()) PATHS.clear();
            return;
        }
        long now = System.currentTimeMillis();
        long life = 250 + Math.round(c.trLength * 1750);
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Camera cam = mc.gameRenderer.getMainCamera();
        Vec3 cp = cam.position();
        boolean emit = now - lastEmit > 30;
        if (emit) lastEmit = now;
        for (AbstractClientPlayer p : mc.level.players()) {
            boolean self = p == mc.player;
            if (!self && !c.trOthers) continue;
            if (p.isInvisible() || p.isSpectator() || p.distanceToSqr(cp) > 64 * 64) continue;
            Vec3 pos = p.getPosition(pt);
            double py = pos.y + 0.05 + c.trHeight * p.getBbHeight() * 0.9;
            Path path = PATHS.computeIfAbsent(p.getId(), k -> new Path());
            path.seen = now;
            int h = path.head;
            double dx = pos.x - path.x[h], dy = py - path.y[h], dz = pos.z - path.z[h];
            boolean moved = path.size == 0 || dx * dx + dy * dy + dz * dz > 0.0025;
            if (moved || !c.trOnlyMoving && now - path.t[h] > 40) path.push(pos.x, py, pos.z, now);
            boolean hidden = self && mc.options.getCameraType().isFirstPerson() && !c.trFirstPerson;
            if (c.trStyle != 0) {
                // styl cząsteczkowy – emituj co ~30 ms podczas ruchu
                if (emit && moved && !hidden) emitParticles(c, pos.x, py, pos.z);
                continue;
            }
            if (!hidden) ribbon(ctx, c, path, now, life, cp, cam);
        }
        // sprzątanie graczy, których już nie ma
        if (PATHS.size() > 4) {
            for (Iterator<Path> it = PATHS.values().iterator(); it.hasNext(); ) if (now - it.next().seen > 3000) it.remove();
        }
    }

    private static void emitParticles(MenuConfig c, double x, double y, double z) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        float life = 0.4f + c.trLength * 1.4f, size = (0.04f + c.trWidth * 0.12f);
        int kind = switch (c.trStyle) {
            case 2 -> HitFx.GLOW;
            case 3 -> r.nextBoolean() ? HitFx.STAR : HitFx.SPARKLE;
            default -> HitFx.SPARKLE;
        };
        if (kind == HitFx.GLOW) size *= 1.4f;
        else if (kind == HitFx.STAR) size *= 1.5f;
        HitFx.emit(x + (r.nextFloat() - 0.5f) * 0.3, y + (r.nextFloat() - 0.5f) * 0.15, z + (r.nextFloat() - 0.5f) * 0.3,
                (r.nextFloat() - 0.5f) * 0.3f, 0.15f + r.nextFloat() * 0.3f, (r.nextFloat() - 0.5f) * 0.3f, life * (0.7f + r.nextFloat() * 0.5f),
                size * (0.7f + r.nextFloat() * 0.6f), color(c, r.nextFloat()), kind, kind == HitFx.GLOW ? -0.3f : 0.4f);
    }

    /** Wstęga zwrócona do kamery wzdłuż ścieżki; zwęża się i gaśnie z wiekiem punktu. */
    private static void ribbon(WorldRenderContext ctx, MenuConfig c, Path path, long now, long life, Vec3 cp, Camera cam) {
        int n = 0;
        while (n < path.size && now - path.t[path.at(n)] < life) n++;
        if (n < 2) return;
        if (band == null) {
            band = Fx.texture("trail_band", 8, 64, (x, y) -> {
                float d = y - 0.5f;
                return (float) (Math.exp(-(d * d) / 0.008) * 0.9 + Math.exp(-(d * d) / 0.05) * 0.35) * (1 - Fx.smooth(0.42f, 0.5f, Math.abs(d)));
            });
        }
        // kopia punktów (rysowanie jest odroczone – bufor gracza zmieni się do tego czasu)
        final float[] px = new float[n], py = new float[n], pz = new float[n], age = new float[n];
        for (int i = 0; i < n; i++) {
            int k = path.at(i);
            px[i] = (float) (path.x[k] - cp.x);
            py[i] = (float) (path.y[k] - cp.y);
            pz[i] = (float) (path.z[k] - cp.z);
            age[i] = (now - path.t[k]) / (float) life;
        }
        final int count = n;
        final float width = 0.06f + c.trWidth * 0.4f, glow = 0.5f + c.trGlow;
        final int[] cols = new int[n];
        for (int i = 0; i < n; i++) cols[i] = color(c, age[i]);
        PoseStack ps = ctx.matrices();
        ctx.commandQueue().submitCustomGeometry(ps, Fx.additive(band), (pose, vc) -> {
            float prevSx = 0, prevSy = 0, prevSz = 0;
            for (int i = 0; i < count - 1; i++) {
                float ax = px[i], ay = py[i], az = pz[i], bx = px[i + 1], by = py[i + 1], bz = pz[i + 1];
                float sx, sy, sz;
                // bok = kierunek × (do kamery)
                float tx = bx - ax, ty = by - ay, tz = bz - az;
                float vx = -(ax + bx) * 0.5f, vy = -(ay + by) * 0.5f, vz = -(az + bz) * 0.5f;
                sx = ty * vz - tz * vy;
                sy = tz * vx - tx * vz;
                sz = tx * vy - ty * vx;
                float sl = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
                if (sl < 1e-6f) {
                    sx = prevSx;
                    sy = prevSy;
                    sz = prevSz;
                } else {
                    sx /= sl;
                    sy /= sl;
                    sz /= sl;
                }
                if (i == 0) {
                    prevSx = sx;
                    prevSy = sy;
                    prevSz = sz;
                }
                float fa = 1 - age[i], fb = 1 - age[i + 1];
                float wa = width * fa, wb = width * fb;
                int ca = bright(cols[i], fa * fa * glow), cb = bright(cols[i + 1], fb * fb * glow);
                vert(vc, pose, ax - prevSx * wa, ay - prevSy * wa, az - prevSz * wa, 0, 0, ca);
                vert(vc, pose, ax + prevSx * wa, ay + prevSy * wa, az + prevSz * wa, 0, 1, ca);
                vert(vc, pose, bx + sx * wb, by + sy * wb, bz + sz * wb, 1, 1, cb);
                vert(vc, pose, bx - sx * wb, by - sy * wb, bz - sz * wb, 1, 0, cb);
                prevSx = sx;
                prevSy = sy;
                prevSz = sz;
            }
        });
    }

    private static int bright(int rgb, float k) {
        k = Math.min(1.5f, k);
        int r = Math.min(255, (int) (((rgb >> 16) & 0xFF) * k)), g = Math.min(255, (int) (((rgb >> 8) & 0xFF) * k)), b = Math.min(255, (int) ((rgb & 0xFF) * k));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static void vert(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, float u, float v, int col) {
        vc.addVertex(pose, x, y, z).setColor(col).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose, 0, 1, 0);
    }
}
