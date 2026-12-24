package dev.nyx.client.ui;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerSkin;
//#if MC >= 12111
import net.minecraft.world.entity.player.PlayerModelType;
//#endif
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Pracownia podglądów w panelu: miniatury 3D rzeczy i obracająca się postać. Obrazy liczą się w tle (dwa wątki o niskim priorytecie),
 * panel tylko wgrywa gotowe – otwarcie zakładki nie przycina gry.
 */
final class GearStudio {
    private static final ExecutorService STAGE = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Nyx gear stage");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });

    private GearStudio() {
    }

    /** Obraz liczony w tle i wgrywany na wątku gry. */
    private static final class Picture {
        final int w, h;
        final int[] px;
        final Render3D r;
        final Identifier id;
        final DynamicTexture tex;
        volatile boolean busy, ready;
        boolean shown;
        String want = "";

        Picture(String name, int w, int h) {
            this.w = w;
            this.h = h;
            px = new int[w * h];
            r = new Render3D(w, h);
            id = Identifier.fromNamespaceAndPath("nyx", "gear_" + name);
            tex = Textures.linear(id.toString(), new NativeImage(w, h, true));
            Minecraft.getInstance().getTextureManager().register(id, tex);
        }

        /** Wgraj, jeśli gotowe; false = nic jeszcze nie ma. */
        boolean pull() {
            if (ready && budget-- > 0) {
                NativeImage img = tex.getPixels();
                for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) img.setPixel(x, y, px[y * w + x]);
                tex.upload();
                ready = false;
                busy = false;
                shown = true;
            }
            return shown;
        }

        void draw(ExecutorService on, java.util.function.Supplier<List<Render3D.Item>> scene) {
            busy = true;
            on.execute(() -> {
                try {
                    r.render(scene.get(), px);
                    ready = true;
                } catch (Throwable e) {
                    System.err.println("[Nyx] Podgląd kosmetyku: " + e);
                    busy = false;
                }
            });
        }
    }

    /** Ile obrazów wolno wgrać w tej klatce. */
    private static int budget;

    static void frame() {
        budget = 4;
    }

    // ── miniatury ──

    private static final class Thumb {
        Picture pic;
        float yaw, t;
    }

    private static final Map<String, Thumb> THUMBS = new HashMap<>();
    private static int thumbSize;

    /** Miniatura rzeczy; pod kursorem się obraca. Null, dopóki się nie policzy. */
    static Identifier thumb(Gear.Piece p, int variant, int size, boolean hover, float dt) {
        size = Math.max(64, Math.min(256, size));
        if (Math.abs(size - thumbSize) > 6) {
            // inna skala interfejsu: miniatury liczymy od nowa w nowym rozmiarze
            thumbSize = size;
            THUMBS.clear();
        }
        Thumb th = THUMBS.computeIfAbsent(p.id(), k -> new Thumb());
        if (th.pic == null) th.pic = new Picture("thumb_" + p.id(), thumbSize, thumbSize);
        float full = (float) (Math.PI * 2);
        if (hover) {
            th.yaw = (th.yaw + dt * 2.1f) % full;
            th.t += dt;
        } else if (th.yaw != 0) {
            // wraca krótszą drogą do pozycji wyjściowej
            float to = th.yaw > Math.PI ? full : 0;
            th.yaw = Draw.approach(th.yaw, to, 9, dt);
            if (Math.abs(th.yaw - to) < 0.02f) th.yaw = 0;
        }
        boolean ok = th.pic.pull();
        String want = variant + ":" + Math.round(th.yaw * 100) + ":" + Math.round(th.t * 30);
        if (!th.pic.busy && !want.equals(th.pic.want)) {
            th.pic.want = want;
            float yaw = th.yaw, t = 0.4f + th.t;
            Render3D r = th.pic.r;
            th.pic.draw(GearWorld.POOL, () -> GearScene.item(p, variant, yaw, t, r, 0.90f));
        }
        return ok ? th.pic.id : null;
    }

    static int thumbSize() {
        return thumbSize;
    }

    // ── postać ──

    private static Picture stage;
    private static long lastStage;

    /** Postać w rzeczach {@code worn}; {@code span} – ile pikseli modelu mieści się w pionie, {@code cy} – wysokość środka kadru, {@code mid} – gdzie on wypada w obrazie (0..1). */
    static Identifier stage(Supply skin, List<GearScene.Worn> worn, float yaw, float pitch, float span, float cy, float mid, int w, int h, float time) {
        float k = Math.min(1, 520f / h);
        w = Math.max(64, Math.round(w * k)) & ~1;
        h = Math.max(64, Math.round(h * k)) & ~1;
        if (stage == null || !stage.busy && (Math.abs(stage.w - w) > 2 || Math.abs(stage.h - h) > 2)) stage = new Picture("stage", w, h);
        boolean ok = stage.pull();
        long now = System.nanoTime();
        if (!stage.busy && now - lastStage > 25_000_000L) {
            lastStage = now;
            Picture s = stage;
            s.draw(STAGE, () -> {
                s.r.scale = s.h / span;
                s.r.cx = s.w / 2f;
                s.r.cy = s.h * mid;
                s.r.dist = 110;
                Matrix4f v = GearScene.view(yaw, pitch, cy);
                return GearScene.character(skin.px, skin.w, skin.h, skin.slim, worn, v, time);
            });
        }
        return ok ? stage.id : null;
    }

    static int stageW() {
        return stage.w;
    }

    static int stageH() {
        return stage.h;
    }

    // ── skórka gracza ──

    record Supply(int[] px, int w, int h, boolean slim) {
    }

    private static Supply skin;
    private static Identifier skinId;
    private static long skinAt;

    /** Piksele skórki gracza (dopóki się nie pobierze – szary manekin). */
    static Supply skin(PlayerSkin s) {
        long now = System.nanoTime();
        if (skin != null && now - skinAt < 1_000_000_000L) return skin;
        skinAt = now;
        try {
            if (s != null) {
                //#if MC >= 12111
                Identifier id = s.body().texturePath();
                boolean slim = s.model() == PlayerModelType.SLIM;
                //#else
                //$$ Identifier id = s.texture();
                //$$ boolean slim = s.model() == PlayerSkin.Model.SLIM;
                //#endif
                if (id.equals(skinId)) return skin;
                Minecraft mc = Minecraft.getInstance();
                if (mc.getTextureManager().getTexture(id) instanceof DynamicTexture d && d.getPixels() != null) {
                    skin = copy(d.getPixels(), slim);
                    skinId = id;
                    return skin;
                }
                var res = mc.getResourceManager().getResource(id);
                if (res.isPresent()) {
                    try (var in = res.get().open(); NativeImage img = NativeImage.read(in)) {
                        skin = copy(img, slim);
                        skinId = id;
                        return skin;
                    }
                }
            }
        } catch (Throwable e) {
            System.err.println("[Nyx] Skórka do podglądu: " + e);
        }
        if (skin == null) {
            int[] px = new int[64 * 64];
            for (int i = 0; i < px.length; i++) {
                int x = i % 64, y = i / 64;
                boolean second = y < 16 ? x >= 32 : y >= 32 && y < 48 || y >= 48 && (x < 16 || x >= 48);
                px[i] = second ? 0 : 0xFF000000 | 0x010101 * (int) (0x9C + 10 * Math.sin(x * 0.7) * Math.cos(y * 0.6));
            }
            skin = new Supply(px, 64, 64, false);
        }
        return skin;
    }

    private static Supply copy(NativeImage img, boolean slim) {
        int w = img.getWidth(), h = img.getHeight();
        int[] px = new int[w * h];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) px[y * w + x] = img.getPixel(x, y);
        return new Supply(px, w, h, slim);
    }
}
