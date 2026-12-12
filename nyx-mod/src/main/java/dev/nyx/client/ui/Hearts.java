package dev.nyx.client.ui;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;

import java.util.Arrays;

/** Serca: własne tekstury (edytor), podmiana w pasku życia i serca nad głowami. */
public final class Hearts {
    public static final int S = 9;
    public static final String[] KINDS = {"full", "half", "empty", "gold", "gold_half"};
    /** Wszystkie rodzaje w jednym atlasie (KINDS.length × 9 na 9) – jedna tekstura, jedno wywołanie rysowania. */
    private static final Identifier ATLAS = Identifier.fromNamespaceAndPath("nyx", "heart_atlas");
    private static DynamicTexture atlas;
    private static int builtFor = Integer.MIN_VALUE;
    private static long checkedAt;

    private Hearts() {
    }

    // ── domyślne serca (jak vanilla) ──

    private static int[] parse(String[] rows) {
        int[] px = new int[S * S];
        for (int y = 0; y < S; y++) {
            for (int x = 0; x < S; x++) {
                px[y * S + x] = switch (rows[y].charAt(x)) {
                    case 'K' -> 0xFF1C0707;
                    case 'w' -> 0xFFFFC9C9;
                    case 'r' -> 0xFFFF1F1F;
                    case 'd' -> 0xFFB80E0E;
                    case 'e' -> 0xFF2B2B2B;
                    case 'g' -> 0xFF3D3D3D;
                    default -> 0;
                };
            }
        }
        return px;
    }

    private static final int[] DEF_FULL = buildFull(), DEF_EMPTY = buildEmpty();

    /** Kopia domyślnego pełnego serca (do edycji). */
    public static int[] defaultFull() {
        return DEF_FULL.clone();
    }

    public static int[] defaultEmpty() {
        return DEF_EMPTY.clone();
    }

    private static int[] buildFull() {
        return parse(new String[]{
                ".KK...KK.",
                "KwrK.KrrK",
                "KwrrKrrrK",
                "KrrrrrrrK",
                "KrrrrrrdK",
                ".KrrrrdK.",
                "..KrrdK..",
                "...KdK...",
                "....K...."});
    }

    private static int[] buildEmpty() {
        return parse(new String[]{
                ".KK...KK.",
                "KgeK.KeeK",
                "KgeeKeeeK",
                "KeeeeeeeK",
                "KeeeeeeeK",
                ".KeeeeeK.",
                "..KeeeK..",
                "...KeK...",
                "....K...."});
    }

    public static int[] full(MenuConfig c) {
        if (!c.customHearts) return DEF_FULL;
        if (c.heartFull == null || c.heartFull.length != S * S) c.heartFull = defaultFull();
        return c.heartFull;
    }

    public static int[] empty(MenuConfig c) {
        if (!c.customHearts) return DEF_EMPTY;
        if (c.heartEmpty == null || c.heartEmpty.length != S * S) c.heartEmpty = defaultEmpty();
        return c.heartEmpty;
    }

    /** Pół serca: lewa połowa pełnego na pustym. */
    public static int[] half(int[] full, int[] empty) {
        int[] out = empty.clone();
        for (int y = 0; y < S; y++) for (int x = 0; x < 5; x++) if (full[y * S + x] != 0) out[y * S + x] = full[y * S + x];
        return out;
    }

    /** Złote serce (absorpcja): czerwone odcienie → złote, kontur bez zmian. */
    public static int[] gold(int[] px) {
        int[] out = new int[px.length];
        for (int i = 0; i < px.length; i++) {
            int v = px[i];
            int a = v >>> 24, r = (v >> 16) & 0xFF, g = (v >> 8) & 0xFF, b = v & 0xFF;
            if (a == 0 || r < 60 || r - Math.max(g, b) < 40) {
                out[i] = v;
                continue;
            }
            float lum = (r * 0.6f + g * 0.3f + b * 0.1f) / 255f;
            int nr = Math.min(255, Math.round(255 * Math.min(1, lum * 1.3f)));
            int ng = Math.min(255, Math.round(200 * Math.min(1.1f, lum * 1.25f) + g * 0.2f));
            int nb = Math.min(255, Math.round(30 + b * 0.5f));
            out[i] = (a << 24) | (nr << 16) | (ng << 8) | nb;
        }
        return out;
    }

    /** Wymuś przebudowę tekstur (po zapisie w edytorze). */
    public static void invalidate() {
        checkedAt = 0;
    }

    /** Przebudowuje atlas tylko gdy wygląd się zmienił; sprawdza najwyżej co 250 ms. */
    private static void ensure() {
        long now = System.currentTimeMillis();
        if (atlas != null && now - checkedAt < 250) return;
        checkedAt = now;
        MenuConfig c = MenuConfig.get();
        int[] f = full(c), e = empty(c);
        int key = Arrays.hashCode(f) * 31 + Arrays.hashCode(e);
        if (key == builtFor && atlas != null) return;
        builtFor = key;
        int[] h = half(f, e);
        int[][] all = {f, h, e, gold(f), gold(h)};
        if (atlas == null) {
            atlas = new DynamicTexture(() -> "nyx hearts", S * KINDS.length, S, false);
            Minecraft.getInstance().getTextureManager().register(ATLAS, atlas);
        }
        NativeImage img = atlas.getPixels();
        for (int k = 0; k < KINDS.length; k++) {
            for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) img.setPixel(k * S + x, y, all[k][y * S + x]);
        }
        atlas.upload();
    }

    // ── pasek życia ──

    /** Zamiennik sprite'a serca w HUD; false = zostaw vanilla. */
    public static boolean hudHeart(GuiGraphics g, Identifier sprite, int x, int y) {
        MenuConfig c = MenuConfig.get();
        if (!c.customHearts) return false;
        String p = sprite.getPath();
        if (!p.startsWith("hud/heart/")) return false;
        String n = p.substring("hud/heart/".length());
        int kind;
        if (n.startsWith("container")) kind = 2;
        else if (n.startsWith("absorbing_")) kind = n.contains("half") ? 4 : 3;
        else if (n.startsWith("full") || n.startsWith("hardcore_full")) kind = 0;
        else if (n.startsWith("half") || n.startsWith("hardcore_half")) kind = 1;
        else return false;
        // pół serca: vanilla rysuje je na pojemniku – nasza wersja ma już pustą połowę
        ensure();
        g.blit(RenderPipelines.GUI_TEXTURED, ATLAS, x, y, kind * S, 0, S, S, S * KINDS.length, S);
        return true;
    }

    // ── serca nad głową ──

    public static void register() {
        WorldRenderEvents.AFTER_ENTITIES.register(Hearts::render);
    }

    private static void render(WorldRenderContext ctx) {
        MenuConfig c = MenuConfig.get();
        Minecraft mc = Minecraft.getInstance();
        if (!c.healthTags || mc.level == null || mc.player == null || mc.options.hideGui) return;
        Camera cam = mc.gameRenderer.getMainCamera();
        Vec3 cp = cam.position();
        Vector3fc L = cam.leftVector(), U = cam.upVector(), F = cam.forwardVector();
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        float size = 0.11f * (0.6f + c.htScale * 1.2f), step = size * 0.9f, h = size / 2;
        // dane do jednego wspólnego wywołania: x, y, z (względem kamery), rodzaj
        float[] buf = new float[64 * 4];
        int n = 0;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity le) || e instanceof ArmorStand) continue;
            boolean self = e == mc.player;
            if (self && (!c.htSelf || mc.options.getCameraType().isFirstPerson())) continue;
            if (!(e instanceof Player) && !c.htMobs) continue;
            if (e.isInvisible() || !le.isAlive()) continue;
            Vec3 pos = e.getPosition(pt);
            double ex = pos.x - cp.x, ey = pos.y - cp.y + le.getBbHeight() + 0.25f + c.htHeight * 0.8f + (e instanceof Player ? 0.3f : 0), ez = pos.z - cp.z;
            double d2 = ex * ex + ey * ey + ez * ez;
            // za daleko albo za kamerą – nie licz
            if (d2 > 48 * 48 || ex * F.x() + ey * F.y() + ez * F.z() < -1) continue;
            int max = Math.max(1, (int) Math.ceil(le.getMaxHealth() / 2f));
            float hp = Math.max(0, le.getHealth()), abs = c.htAbsorb ? le.getAbsorptionAmount() : 0;
            int total = Math.min(20, max + (int) Math.ceil(abs / 2f)), perRow = Math.min(10, total), rows = (total + perRow - 1) / perRow;
            if ((n + total) * 4 > buf.length) buf = Arrays.copyOf(buf, Math.max(buf.length * 2, (n + total) * 4));
            for (int i = 0; i < total; i++) {
                int kind;
                if (i < max) {
                    float v = hp - i * 2;
                    kind = v >= 2 ? 0 : v >= 1 ? 1 : 2;
                } else {
                    kind = abs - (i - max) * 2 >= 2 ? 3 : 4;
                }
                int row = i / perRow, col = i % perRow, inRow = Math.min(perRow, total - row * perRow);
                float sx = -(col - (inRow - 1) / 2f) * step, sy = (rows - 1 - row) * step;
                buf[n * 4] = (float) ex + L.x() * sx + U.x() * sy;
                buf[n * 4 + 1] = (float) ey + L.y() * sx + U.y() * sy;
                buf[n * 4 + 2] = (float) ez + L.z() * sx + U.z() * sy;
                buf[n * 4 + 3] = kind;
                n++;
            }
        }
        if (n == 0) return;
        ensure();
        final float[] data = buf;
        final int count = n;
        final float lx = L.x() * h, ly = L.y() * h, lz = L.z() * h, ux = U.x() * h, uy = U.y() * h, uz = U.z() * h, du = 1f / KINDS.length;
        ctx.commandQueue().submitCustomGeometry(ctx.matrices(), RenderTypes.entityCutoutNoCull(ATLAS), (pose, vc) -> {
            for (int i = 0; i < count; i++) {
                float px = data[i * 4], py = data[i * 4 + 1], pz = data[i * 4 + 2], u0 = data[i * 4 + 3] * du, u1 = u0 + du;
                vert(vc, pose, px + lx + ux, py + ly + uy, pz + lz + uz, u0, 0);
                vert(vc, pose, px + lx - ux, py + ly - uy, pz + lz - uz, u0, 1);
                vert(vc, pose, px - lx - ux, py - ly - uy, pz - lz - uz, u1, 1);
                vert(vc, pose, px - lx + ux, py - ly + uy, pz - lz + uz, u1, 0);
            }
        });
    }

    private static void vert(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, float u, float v) {
        vc.addVertex(pose, x, y, z).setColor(0xFFFFFFFF).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose, 0, 1, 0);
    }
}
