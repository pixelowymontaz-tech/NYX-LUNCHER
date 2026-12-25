package dev.nyx.client.ui;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.nyx.client.compat.C;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
//#if MC >= 12111
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.entity.player.PlayerModelType;
//#else
//$$ import net.minecraft.client.model.PlayerModel;
//$$ import net.minecraft.client.renderer.MultiBufferSource;
//$$ import net.minecraft.client.renderer.RenderType;
//$$ import net.minecraft.client.renderer.entity.state.PlayerRenderState;
//$$ import net.minecraft.client.resources.PlayerSkin;
//#endif

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Kosmetyki 3D na postaci w świecie: twoje i innych graczy z Nyxem. Modele liczą się w tle i raz; z daleka rysujemy lżejszą siatkę,
 * a bardzo daleko nic. Metal i klejnoty dostają odbicia policzone w kolorach wierzchołków – bez dodatkowych przebiegów.
 */
public final class GearWorld {
    /** Wątek modeli i podglądów (niski priorytet, żeby nie zabierać klatek). */
    static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Nyx gear");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });

    /** Założona rzecz: dwie dokładności modelu, null dopóki się nie policzą. */
    public static final class Worn {
        public final Gear.Piece piece;
        public final int variant;
        volatile Shape3D near, far;

        Worn(Gear.Piece piece, int variant) {
            this.piece = piece;
            this.variant = variant;
            POOL.execute(() -> {
                near = Gear.shape(piece, variant, 0.5f);
                far = Gear.shape(piece, variant, 0.3f);
            });
        }
    }

    private static final double NEAR = 9 * 9, NEAR_FLAME = 14 * 14, SMALL = 40 * 40, MAX = 72 * 72;
    private static final long START = System.nanoTime();
    private static List<Worn> mine = List.of();
    private static String mineKey = "";
    private static Identifier atlas;
    private static CompletableFuture<int[]> atlasPx;

    private GearWorld() {
    }

    // ── co jest założone ──

    /** „id:kolor,…” – klucz pamięci i zapis na serwer kosmetyków. */
    public static String encode() {
        MenuConfig c = MenuConfig.get();
        if (!c.gear || c.gearWorn == null || c.gearWorn.isEmpty()) return "";
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String, String> e : c.gearWorn.entrySet()) {
            if (Gear.get(e.getValue()) == null) continue;
            if (!b.isEmpty()) b.append(',');
            b.append(e.getValue()).append(':').append(variant(e.getValue()));
        }
        return b.toString();
    }

    public static List<Worn> decode(String s) {
        if (s == null || s.isEmpty()) return List.of();
        List<Worn> out = new ArrayList<>();
        boolean[] used = new boolean[Gear.Slot.values().length];
        for (String k : s.split(",")) {
            String[] p = k.split(":");
            Gear.Piece g = Gear.get(p[0]);
            if (g == null || used[g.slot().ordinal()]) continue;
            used[g.slot().ordinal()] = true;
            int v = 0;
            try {
                v = p.length > 1 ? Integer.parseInt(p[1]) : 0;
            } catch (NumberFormatException ignored) {
            }
            out.add(new Worn(g, Math.max(0, Math.min(Gear.COLORS.length - 1, v))));
        }
        return out;
    }

    public static int variant(String id) {
        MenuConfig c = MenuConfig.get();
        Integer v = c.gearColor == null ? null : c.gearColor.get(id);
        return v == null ? 0 : Math.max(0, Math.min(Gear.COLORS.length - 1, v));
    }

    public static boolean wearing(Gear.Piece p) {
        MenuConfig c = MenuConfig.get();
        return c.gearWorn != null && p.id().equals(c.gearWorn.get(p.slot().name()));
    }

    /** Załóż albo zdejmij. */
    public static void toggle(Gear.Piece p) {
        MenuConfig c = MenuConfig.get();
        if (c.gearWorn == null) c.gearWorn = new java.util.LinkedHashMap<>();
        if (wearing(p)) c.gearWorn.remove(p.slot().name());
        else {
            c.gearWorn.put(p.slot().name(), p.id());
            c.gear = true;
        }
        changed();
    }

    public static void color(Gear.Piece p, int variant) {
        MenuConfig c = MenuConfig.get();
        if (c.gearColor == null) c.gearColor = new java.util.LinkedHashMap<>();
        if (variant == 0) c.gearColor.remove(p.id());
        else c.gearColor.put(p.id(), variant);
        changed();
    }

    /** Zmiana w ustawieniach: przelicz założone rzeczy i zapisz. */
    public static void changed() {
        refresh();
        MenuConfig.save();
    }

    private static boolean loaded;

    static void refresh() {
        loaded = true;
        String k = encode();
        if (k.equals(mineKey)) return;
        mineKey = k;
        mine = decode(k);
    }

    // ── tekstura ──

    /** Atlas faktur: liczony w tle, wgrywany przy pierwszym użyciu. Null, dopóki nie gotowy. */
    private static Identifier atlas() {
        if (atlas != null) return atlas;
        if (atlasPx == null) atlasPx = CompletableFuture.supplyAsync(GearScene::atlas, POOL);
        if (!atlasPx.isDone()) return null;
        int n = GearScene.ATLAS;
        int[] px = atlasPx.join();
        DynamicTexture tex = C.texture("nyx_gear", n, n);
        NativeImage img = tex.getPixels();
        for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) img.setPixel(x, y, px[y * n + x]);
        tex.upload();
        Identifier id = Identifier.fromNamespaceAndPath("nyx", "gear_atlas");
        Minecraft.getInstance().getTextureManager().register(id, tex);
        return atlas = id;
    }

    // ── rysowanie ──

    //#if MC >= 12111
    public static void render(PoseStack ps, SubmitNodeCollector q, int light, AvatarRenderState st, PlayerModel model) {
    //#else
    //$$ public static void render(PoseStack ps, MultiBufferSource q, int light, PlayerRenderState st, PlayerModel model) {
    //#endif
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || st.isInvisible || st.distanceToCameraSq > MAX) return;
        List<Worn> worn;
        if (st.id == mc.player.getId()) {
            if (!loaded) refresh();
            worn = mine;
        } else {
            Cosmetics.Remote r = MenuConfig.get().gearOthers ? Cosmetics.forEntity(st.id) : null;
            worn = r == null ? List.of() : r.gear();
        }
        if (worn.isEmpty()) return;
        Identifier tex = atlas();
        if (tex == null) return;
        double dist = st.distanceToCameraSq;
        //#if MC >= 12111
        boolean slim = st.skin.model() == PlayerModelType.SLIM;
        //#else
        //$$ boolean slim = st.skin.model() == PlayerSkin.Model.SLIM;
        //#endif
        for (Worn w : worn) {
            boolean flame = w.piece.id().equals("flamehands");
            // drobiazgi mają z daleka po piksel na ekranie: zostają czapki i ogień
            if (dist > SMALL && !flame && w.piece.slot() != Gear.Slot.HEAD) continue;
            Shape3D s = dist < (flame ? NEAR_FLAME : NEAR) ? w.near : w.far;
            if (s == null) continue;
            switch (w.piece.slot()) {
                case HEAD, FACE -> {
                    ps.pushPose();
                    model.head.translateAndRotate(ps);
                    px(ps);
                    // z hełmem rzecz siedzi na nim, a nie w środku
                    if (!st.headEquipment.isEmpty()) scaleAt(ps, 1.14f, 1.10f, 1.14f, 4);
                    draw(ps, q, light, s, tex);
                    ps.popPose();
                }
                case NECK -> {
                    ps.pushPose();
                    model.body.translateAndRotate(ps);
                    px(ps);
                    if (!st.chestEquipment.isEmpty()) scaleAt(ps, 1.12f, 1.02f, 1.32f, 0);
                    draw(ps, q, light, s, tex);
                    ps.popPose();
                }
                case HANDS -> {
                    if (!w.piece.single()) arm(ps, q, light, model.rightArm, false, slim, s, tex);
                    arm(ps, q, light, model.leftArm, true, slim, s, tex);
                }
                case FEET -> {
                    boolean boots = !st.feetEquipment.isEmpty();
                    for (int i = 0; i < 2; i++) {
                        ps.pushPose();
                        (i == 0 ? model.rightLeg : model.leftLeg).translateAndRotate(ps);
                        px(ps);
                        ps.translate(0, -12, 0);
                        // buty stykają się w środku: jeden minimalnie większy, żeby ściany nie migały
                        if (i == 0) ps.scale(-1, 1.004f, 1.008f);
                        if (boots) scaleAt(ps, 1.24f, 1.08f, 1.24f, 0);
                        draw(ps, q, light, s, tex);
                        ps.popPose();
                    }
                }
            }
        }
    }

    //#if MC >= 12111
    private static void arm(PoseStack ps, SubmitNodeCollector q, int light, ModelPart arm, boolean left, boolean slim, Shape3D s, Identifier tex) {
    //#else
    //$$ private static void arm(PoseStack ps, MultiBufferSource q, int light, ModelPart arm, boolean left, boolean slim, Shape3D s, Identifier tex) {
    //#endif
        ps.pushPose();
        arm.translateAndRotate(ps);
        px(ps);
        ps.translate((left ? 1 : -1) * (slim ? 0.5f : 1), -10, 0);
        float k = slim ? 0.86f : 1;
        ps.scale(left ? k : -k, 1, 1);
        draw(ps, q, light, s, tex);
        ps.popPose();
    }

    /** Ręka w pierwszej osobie. */
    //#if MC >= 12111
    public static void hand(PoseStack ps, SubmitNodeCollector q, int light, ModelPart arm, boolean left) {
    //#else
    //$$ public static void hand(PoseStack ps, MultiBufferSource q, int light, ModelPart arm, boolean left) {
    //#endif
        Minecraft mc = Minecraft.getInstance();
        if (!loaded) refresh();
        if (mine.isEmpty() || mc.player == null || !MenuConfig.get().gearHand) return;
        for (Worn w : mine) {
            if (w.piece.slot() != Gear.Slot.HANDS || w.near == null || w.piece.single() && !left) continue;
            Identifier tex = atlas();
            if (tex == null) return;
            //#if MC >= 12111
            boolean slim = mc.player.getSkin().model() == PlayerModelType.SLIM;
            //#else
            //$$ boolean slim = mc.player.getSkin().model() == PlayerSkin.Model.SLIM;
            //#endif
            arm(ps, q, light, arm, left, slim, w.near, tex);
        }
    }

    /** Układ modeli kosmetyków: piksele, Y w górę. */
    private static void px(PoseStack ps) {
        ps.scale(1 / 16f, -1 / 16f, 1 / 16f);
    }

    private static void scaleAt(PoseStack ps, float x, float y, float z, float cy) {
        ps.translate(0, cy, 0);
        ps.scale(x, y, z);
        ps.translate(0, -cy, 0);
    }

    //#if MC >= 12111
    private static void draw(PoseStack ps, SubmitNodeCollector q, int light, Shape3D s, Identifier tex) {
    //#else
    //$$ private static void draw(PoseStack ps, MultiBufferSource q, int light, Shape3D s, Identifier tex) {
    //#endif
        float t = (System.nanoTime() - START) / 1e9f;
        for (int pass = 0; pass < 2; pass++) {
            for (Shape3D.Part p : s.parts) {
                if ((p.mat == Shape3D.Mat.GLASS) != (pass == 1)) continue;
                boolean anim = p.anim != Shape3D.Anim.NONE;
                if (anim) {
                    Matrix4f m = new Matrix4f();
                    p.animate(m, t);
                    ps.pushPose();
                    ps.mulPose(m);
                }
                //#if MC >= 12111
                RenderType type = pass == 1 ? RenderTypes.entityTranslucent(tex) : RenderTypes.entityCutoutNoCull(tex);
                q.submitCustomGeometry(ps, type, (pose, vc) -> put(p, pose, vc, light));
                if (p.mat == Shape3D.Mat.GLOW) {
                    // miękka otoczka: ta sama siatka lekko napompowana, dodawana do obrazu
                    q.submitCustomGeometry(ps, Fx.additive(tex), (pose, vc) -> {
                        shell(p, pose, vc, 0.22f, 0.30f);
                        shell(p, pose, vc, 0.55f, 0.14f);
                    });
                }
                //#else
                //$$ RenderType type = pass == 1 ? RenderType.entityTranslucent(tex) : RenderType.entityCutoutNoCull(tex);
                //$$ put(p, ps.last(), q.getBuffer(type), light);
                //#endif
                if (anim) ps.popPose();
            }
        }
    }

    private static final Vector3f P = new Vector3f(), N = new Vector3f();

    private static void put(Shape3D.Part p, PoseStack.Pose pose, VertexConsumer vc, int light) {
        float[] a = p.d;
        Shape3D.Mat mat = p.mat;
        if (mat == Shape3D.Mat.GLOW) {
            // świeci samo: pełne światło i normalna w górę, żeby gra jej nie przyciemniała
            for (int i = 0, o = 0; i < p.verts; i++, o += Shape3D.STRIDE) {
                vc.addVertex(pose, a[o], a[o + 1], a[o + 2]).setColor(Float.floatToRawIntBits(a[o + 8])).setUv(a[o + 3], a[o + 4]).setOverlay(OverlayTexture.NO_OVERLAY)
                        .setLight(0xF000F0).setNormal(0, 1, 0);
            }
            return;
        }
        boolean shiny = mat == Shape3D.Mat.METAL || mat == Shape3D.Mat.GEM, satin = mat == Shape3D.Mat.SATIN || mat == Shape3D.Mat.GLASS;
        Matrix4f m = pose.pose();
        Matrix3f nm = pose.normal();
        float lx = Float.NaN, ly = 0, lz = 0;
        for (int i = 0, o = 0; i < p.verts; i++, o += Shape3D.STRIDE) {
            int c = Float.floatToRawIntBits(a[o + 8]);
            // ściany klocków są płaskie: cztery rogi mają tę samą normalną
            if (a[o + 5] != lx || a[o + 6] != ly || a[o + 7] != lz) {
                nm.transform(lx = a[o + 5], ly = a[o + 6], lz = a[o + 7], N).normalize();
            }
            if (shiny || satin) {
                m.transformPosition(a[o], a[o + 1], a[o + 2], P);
                c = shine(c, shiny, mat == Shape3D.Mat.GEM);
            }
            vc.addVertex(pose, a[o], a[o + 1], a[o + 2]).setColor(c).setUv(a[o + 3], a[o + 4]).setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(light).setNormal(N.x, N.y, N.z);
        }
    }

    /** Odbicie nieba, horyzontu i ziemi dla normalnej N i punktu P (względem kamery), wpisane w kolor. */
    private static int shine(int c, boolean metal, boolean gem) {
        float l = P.length();
        if (l < 1e-5f) return c;
        float vx = -P.x / l, vy = -P.y / l, vz = -P.z / l, nv = N.x * vx + N.y * vy + N.z * vz;
        float s = nv < 0 ? -1 : 1, nx = N.x * s, ny = N.y * s, nz = N.z * s;
        nv = Math.abs(nv);
        float ry = 2 * nv * ny - vy, rx = 2 * nv * nx - vx, rz = 2 * nv * nz - vz;
        float sun = Math.max(0, rx * 0.35f + ry * 0.80f + rz * 0.48f);
        sun *= sun;
        sun *= sun;
        sun *= sun;
        float k, w;
        if (metal) {
            float env = ry > 0 ? 0.62f + 0.62f * Math.min(1, ry * 1.4f) : 0.62f + 0.18f * -ry;
            k = gem ? 0.35f + 0.8f * env : 0.18f + 0.95f * env;
            w = sun * (gem ? 0.75f : 0.55f) + (1 - nv) * (1 - nv) * 0.10f;
        } else {
            k = 1;
            w = sun * sun * 0.45f;
        }
        int o = c & 0xFF000000;
        for (int sft = 0; sft < 24; sft += 8) o |= Math.min(255, (int) (((c >> sft) & 255) * k + 255 * w)) << sft;
        return o;
    }

    //#if MC >= 12111
    private static void shell(Shape3D.Part p, PoseStack.Pose pose, VertexConsumer vc, float grow, float k) {
        float[] a = p.d;
        for (int i = 0, o = 0; i < p.verts; i++, o += Shape3D.STRIDE) {
            int c = Shape3D.sh(Float.floatToRawIntBits(a[o + 8]), k);
            vc.addVertex(pose, a[o] + a[o + 5] * grow, a[o + 1] + a[o + 6] * grow, a[o + 2] + a[o + 7] * grow).setColor(c).setUv(0.1f, 0.1f)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(0, 1, 0);
        }
    }
    //#endif
}
