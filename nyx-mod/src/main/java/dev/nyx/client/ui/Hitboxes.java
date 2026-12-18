package dev.nyx.client.ui;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Własne hitboxy Nyx (niezależne od F3+B): narożniki / pudełko / poświata: kolory wg typu, grubość, wypełnienie, linia oczu, kierunek patrzenia,
 * podświetlenie celu i mignięcie przy obrażeniach. Rysowane z testem głębi – ściany je zasłaniają (jak w vanilli).
 */
public final class Hitboxes {
    private Hitboxes() {
    }

    public static void register() {
        WorldRenderEvents.AFTER_ENTITIES.register(Hitboxes::render);
    }

    private static int baseColor(MenuConfig c, Entity e) {
        if (e instanceof Player) return c.hbPlayers ? c.hbPlayerColor : 0;
        if (e instanceof Enemy) return c.hbMobs ? c.hbMobColor : 0;
        if (e instanceof LivingEntity) return c.hbAnimals ? c.hbAnimalColor : 0;
        if (e instanceof ItemEntity) return c.hbItems ? c.hbItemColor : 0;
        if (e instanceof Projectile) return c.hbProjectiles ? c.hbMobColor : 0;
        return 0;
    }

    private static void render(WorldRenderContext ctx) {
        MenuConfig c = MenuConfig.get();
        Minecraft mc = Minecraft.getInstance();
        if (!c.hitboxes || mc.level == null || mc.player == null || mc.options.hideGui) return;
        Camera cam = mc.gameRenderer.getMainCamera();
        Vec3 cp = cam.position();
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        double maxD = 16 + c.hbDistance * 112;
        double maxD2 = maxD * maxD;
        Entity target = mc.crosshairPickEntity;
        int rainbow = java.awt.Color.HSBtoRGB((System.currentTimeMillis() % 4000) / 4000f, 0.7f, 1f) & 0xFFFFFF;
        ViewCull.begin(mc);
        // zbierz dane wszystkich pudełek do jednego wywołania (linie) i jednego (wypełnienie);
        // dwa zestawy buforów na zmianę – rysowanie jest odroczone, więc nie nadpisujemy danych bieżącej klatki
        frame ^= 1;
        float[] box = BOX[frame], look = LOOK[frame];
        int n = 0;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e == mc.player && (!c.hbSelf || mc.options.getCameraType().isFirstPerson())) continue;
            if (e.isInvisible()) continue;
            int col = baseColor(c, e);
            if (col == 0) continue;
            Vec3 p = e.getPosition(pt);
            double rx = p.x - cp.x, ry = p.y - cp.y, rz = p.z - cp.z, d2 = rx * rx + ry * ry + rz * rz;
            if (d2 > maxD2) continue;
            // za kamerą (z zapasem na wielkość bytu)
            // poza ekranem (kula wokół bytu w całości poza stożkiem widzenia) – nie liczymy wcale
            if (!ViewCull.visible(rx, ry + e.getBbHeight() / 2, rz, e.getBbWidth() + e.getBbHeight())) continue;
            if (c.hbRainbow) col = rainbow;
            if (c.hbTarget && e == target) col = c.hbTargetColor;
            if (c.hbHurt && e instanceof LivingEntity le && le.hurtTime > 0) col = HitFx.mix(col, 0xFF3B3B, le.hurtTime / 10f);
            float alpha = c.hbAlpha;
            if (c.hbFade) alpha *= (float) Math.max(0.25, 1 - Math.sqrt(d2) / maxD * 0.75);
            AABB bb = e.getBoundingBox();
            Vec3 cur = e.position();
            float ox = (float) (rx - cur.x), oy = (float) (ry - cur.y), oz = (float) (rz - cur.z);
            if (n * 8 + 8 > box.length) {
                box = BOX[frame] = java.util.Arrays.copyOf(box, box.length * 2);
                look = LOOK[frame] = java.util.Arrays.copyOf(look, look.length * 2);
            }
            if (c.hbLook && e instanceof LivingEntity) {
                Vec3 v = e.getViewVector(pt);
                look[n * 3] = (float) v.x;
                look[n * 3 + 1] = (float) v.y;
                look[n * 3 + 2] = (float) v.z;
            }
            box[n * 8] = (float) bb.minX + ox;
            box[n * 8 + 1] = (float) bb.minY + oy;
            box[n * 8 + 2] = (float) bb.minZ + oz;
            box[n * 8 + 3] = (float) bb.maxX + ox;
            box[n * 8 + 4] = (float) bb.maxY + oy;
            box[n * 8 + 5] = (float) bb.maxZ + oz;
            box[n * 8 + 6] = Float.intBitsToFloat((Math.round(alpha * 255) << 24) | (col & 0xFFFFFF));
            // wysokość oczu (0 = brak), do linii oczu i wektora patrzenia
            box[n * 8 + 7] = e instanceof LivingEntity ? e.getEyeHeight() : 0;
            n++;
        }
        if (n == 0) return;
        final float[] data = box;
        final int count = n;
        final float width = 1.5f + c.hbWidth * 6f;
        final boolean eye = c.hbEyeLine, showLook = c.hbLook;
        final int style = c.hbStyle;
        PoseStack ps = ctx.matrices();
        final float[] dirs = look;
        ctx.commandQueue().submitCustomGeometry(ps, RenderTypes.lines(), (pose, vc) -> {
            for (int i = 0; i < count; i++) {
                int o = i * 8;
                float x0 = data[o], y0 = data[o + 1], z0 = data[o + 2], x1 = data[o + 3], y1 = data[o + 4], z1 = data[o + 5];
                int col = Float.floatToRawIntBits(data[o + 6]);
                if (style == 0) {
                    corners(vc, pose, x0, y0, z0, x1, y1, z1, col, width * 1.3f);
                } else {
                    if (style == 2) {
                        // poświata: szeroka, półprzezroczysta linia pod cienką
                        int glow = (((col >>> 24) * 70 / 255) << 24) | (col & 0xFFFFFF);
                        edges(vc, pose, x0, y0, z0, x1, y1, z1, glow, width * 3.2f);
                    }
                    edges(vc, pose, x0, y0, z0, x1, y1, z1, col, width);
                }
                float eh = data[o + 7];
                if (eh > 0) {
                    float ey = y0 + eh, cx = (x0 + x1) / 2, cz = (z0 + z1) / 2;
                    if (eye) {
                        int red = (col & 0xFF000000) | 0xFF4D4D;
                        line(vc, pose, x0, ey, z0, x1, ey, z0, red, width * 0.7f);
                        line(vc, pose, x1, ey, z0, x1, ey, z1, red, width * 0.7f);
                        line(vc, pose, x1, ey, z1, x0, ey, z1, red, width * 0.7f);
                        line(vc, pose, x0, ey, z1, x0, ey, z0, red, width * 0.7f);
                    }
                    if (showLook) {
                        float dx = dirs[i * 3], dy = dirs[i * 3 + 1], dz = dirs[i * 3 + 2];
                        if (dx != 0 || dy != 0 || dz != 0)
                            line(vc, pose, cx, ey, cz, cx + dx * 2, ey + dy * 2, cz + dz * 2, (col & 0xFF000000) | 0x60A5FA, width * 0.8f);
                    }
                }
            }
        });
        if (c.hbFill > 0.005f) {
            final int fa = Math.round(c.hbFill * 255);
            ctx.commandQueue().submitCustomGeometry(ps, RenderTypes.debugQuads(), (pose, vc) -> {
                for (int i = 0; i < count; i++) {
                    int o = i * 8;
                    int col = (fa << 24) | (Float.floatToRawIntBits(data[o + 6]) & 0xFFFFFF);
                    Visuals.box(vc, pose.pose(), col, data[o], data[o + 1], data[o + 2], data[o + 3], data[o + 4], data[o + 5]);
                }
            });
        }
    }

    private static int frame;
    private static final float[][] BOX = {new float[64 * 8], new float[64 * 8]}, LOOK = {new float[64 * 3], new float[64 * 3]};

    /** Same narożniki pudełka (3 krótkie kreski w każdym rogu). */
    private static void corners(VertexConsumer vc, PoseStack.Pose pose, float x0, float y0, float z0, float x1, float y1, float z1, int col, float w) {
        float kx = (x1 - x0) * 0.28f, ky = Math.min((y1 - y0) * 0.2f, kx * 1.6f), kz = (z1 - z0) * 0.28f;
        for (int i = 0; i < 8; i++) {
            float x = (i & 1) == 0 ? x0 : x1, y = (i & 2) == 0 ? y0 : y1, z = (i & 4) == 0 ? z0 : z1;
            float sx = (i & 1) == 0 ? kx : -kx, sy = (i & 2) == 0 ? ky : -ky, sz = (i & 4) == 0 ? kz : -kz;
            line(vc, pose, x, y, z, x + sx, y, z, col, w);
            line(vc, pose, x, y, z, x, y + sy, z, col, w);
            line(vc, pose, x, y, z, x, y, z + sz, col, w);
        }
    }

    private static void edges(VertexConsumer vc, PoseStack.Pose pose, float x0, float y0, float z0, float x1, float y1, float z1, int col, float w) {
        line(vc, pose, x0, y0, z0, x1, y0, z0, col, w);
        line(vc, pose, x1, y0, z0, x1, y0, z1, col, w);
        line(vc, pose, x1, y0, z1, x0, y0, z1, col, w);
        line(vc, pose, x0, y0, z1, x0, y0, z0, col, w);
        line(vc, pose, x0, y1, z0, x1, y1, z0, col, w);
        line(vc, pose, x1, y1, z0, x1, y1, z1, col, w);
        line(vc, pose, x1, y1, z1, x0, y1, z1, col, w);
        line(vc, pose, x0, y1, z1, x0, y1, z0, col, w);
        line(vc, pose, x0, y0, z0, x0, y1, z0, col, w);
        line(vc, pose, x1, y0, z0, x1, y1, z0, col, w);
        line(vc, pose, x1, y0, z1, x1, y1, z1, col, w);
        line(vc, pose, x0, y0, z1, x0, y1, z1, col, w);
    }

    private static void line(VertexConsumer vc, PoseStack.Pose pose, float x0, float y0, float z0, float x1, float y1, float z1, int col, float w) {
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0, l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (l < 1e-6f) return;
        dx /= l;
        dy /= l;
        dz /= l;
        vc.addVertex(pose, x0, y0, z0).setColor(col).setNormal(pose, dx, dy, dz).setLineWidth(w);
        vc.addVertex(pose, x1, y1, z1).setColor(col).setNormal(pose, dx, dy, dz).setLineWidth(w);
    }
}
