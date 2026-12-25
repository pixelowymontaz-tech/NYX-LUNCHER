package dev.nyx.client.ui;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
//#if MC >= 12111
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.BlockOutlineRenderState;
//#endif
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Drobne efekty wizualne: obrys bloku, kolor trafienia, cząsteczki, czas/pogoda, ogień, tarcza, machanie. */
public final class Visuals {
    private Visuals() {
    }

    private static MenuConfig c() {
        return MenuConfig.get();
    }

    // ── obrys bloku ──

    private static int outlineRgb() {
        MenuConfig c = c();
        if (c.outlineRainbow) return java.awt.Color.HSBtoRGB((System.currentTimeMillis() % 4000) / 4000f, 0.7f, 1f) & 0xFFFFFF;
        return c.outlineColor & 0xFFFFFF;
    }

    public static int outlineColor(int vanilla) {
        MenuConfig c = c();
        if (!c.outline) return vanilla;
        return (Math.round(Math.max(0.05f, c.outlineAlpha) * 255) << 24) | outlineRgb();
    }

    public static float outlineWidth(float vanilla) {
        MenuConfig c = c();
        if (!c.outline) return vanilla;
        return vanilla * (0.5f + c.outlineWidth * 3.5f);
    }

    //#if MC >= 12111
    /** Półprzezroczyste wypełnienie bloku pod obrysem. */
    public static void outlineFill(MultiBufferSource.BufferSource buffers, PoseStack ps, BlockOutlineRenderState st) {
        MenuConfig c = c();
        if (!c.outline || !c.outlineFill || st == null) return;
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().position();
        int col = (Math.round(c.outlineFillAlpha * 255) << 24) | outlineRgb();
        VertexConsumer vc = buffers.getBuffer(RenderTypes.debugQuads());
        Matrix4f m = ps.last().pose();
        double ox = st.pos().getX() - cam.x, oy = st.pos().getY() - cam.y, oz = st.pos().getZ() - cam.z;
        for (AABB b : st.shape().toAabbs()) {
            float e = 0.002f;
            float x0 = (float) (b.minX + ox) - e, y0 = (float) (b.minY + oy) - e, z0 = (float) (b.minZ + oz) - e;
            float x1 = (float) (b.maxX + ox) + e, y1 = (float) (b.maxY + oy) + e, z1 = (float) (b.maxZ + oz) + e;
            quad(vc, m, col, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
            quad(vc, m, col, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
            quad(vc, m, col, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0);
            quad(vc, m, col, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
            quad(vc, m, col, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
            quad(vc, m, col, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1);
        }
    }
    //#endif

    /** Wypełnione pudełko (6 ścian) dla typu debugQuads. */
    public static void box(VertexConsumer vc, Matrix4f m, int col, float x0, float y0, float z0, float x1, float y1, float z1) {
        quad(vc, m, col, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
        quad(vc, m, col, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
        quad(vc, m, col, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0);
        quad(vc, m, col, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
        quad(vc, m, col, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
        quad(vc, m, col, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1);
    }

    private static void quad(VertexConsumer vc, Matrix4f m, int col, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy,
                             float cz, float dx, float dy, float dz) {
        vc.addVertex(m, ax, ay, az).setColor(col);
        vc.addVertex(m, bx, by, bz).setColor(col);
        vc.addVertex(m, cx, cy, cz).setColor(col);
        vc.addVertex(m, dx, dy, dz).setColor(col);
    }

    // ── kolor trafienia ──

    private static DynamicTexture overlay;
    private static long overlayKey = Long.MIN_VALUE;

    public static void setOverlay(DynamicTexture t) {
        overlay = t;
        overlayKey = Long.MIN_VALUE;
        updateOverlay();
    }

    /** Górne 8 wierszy tekstury nakładki to kolor obrażeń (vanilla: czerwony, krycie 0xB3). */
    public static void updateOverlay() {
        if (overlay == null) return;
        MenuConfig c = c();
        int col = c.hitColor ? (Math.round(c.hitAlpha * 255) << 24) | (c.hitColorRgb & 0xFFFFFF) : 0xB3FF0000;
        if (col == overlayKey) return;
        overlayKey = col;
        NativeImage img = overlay.getPixels();
        if (img == null) return;
        for (int y = 0; y < 8; y++) for (int x = 0; x < 16; x++) img.setPixel(x, y, col);
        overlay.upload();
    }

    // ── trafienia: dźwięki i cząsteczki ──

    public static void onAttack(Entity target) {
        HitSounds.onAttack(target);
        //#if MC >= 12111
        if (c().hitParticles) HitFx.spawn(target);
        KillFx.onAttack(target);
        //#endif
    }

    // ── czas i pogoda ──

    public static long dayTime(long server) {
        MenuConfig c = c();
        if (!c.timeChanger) return server;
        // zachowaj numer dnia (fazy księżyca), podmień porę
        return (server / 24000L) * 24000L + Math.round(c.tcTime * 24000) % 24000;
    }

    /** −1 = bez zmian, inaczej poziom deszczu/burzy. */
    public static float rain(float server) {
        MenuConfig c = c();
        server = Wet.rain(server);
        if (Wet.weatherPass && c.wet && c.wetRain) return server;
        if (!c.timeChanger) return server;
        return switch (c.tcWeather) {
            case 1 -> 0;
            case 2, 3 -> 1;
            default -> server;
        };
    }

    public static float thunder(float server) {
        MenuConfig c = c();
        if (!c.timeChanger) return server;
        return switch (c.tcWeather) {
            case 1, 2 -> 0;
            case 3 -> 1;
            default -> server;
        };
    }

    // ── niski ogień i tarcza ──

    public static void fire(PoseStack ps) {
        MenuConfig c = c();
        if (c.lowFire) ps.translate(0, -c.fireOffset * 0.45f, 0);
    }

    public static void shield(PoseStack ps, ItemStack stack) {
        MenuConfig c = c();
        if (c.lowFire && stack.is(Items.SHIELD)) ps.translate(0, -c.shieldOffset * 0.5f, 0);
    }

    // ── prędkość machania ──

    public static int swingDuration(int vanilla) {
        MenuConfig c = c();
        if (!c.vm || Math.abs(c.vmSwingSpeed - 0.5f) < 0.01f) return vanilla;
        double factor = Math.pow(2, (0.5 - c.vmSwingSpeed) * 2);
        return Math.max(1, (int) Math.round(vanilla * factor));
    }
}
