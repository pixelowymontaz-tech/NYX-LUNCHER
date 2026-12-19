package dev.nyx.client.ui;

import dev.nyx.client.compat.C;
import dev.nyx.client.compat.G2;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/**
 * HUD Nyx: „wyspa” u góry ekranu (jak Dynamic Island) – w spoczynku mała pigułka
 * z godziną, światem i FPS, a przy zdarzeniach (wejście do świata, zmiana wymiaru)
 * płynnie rozszerza się w kartę z powiadomieniem. W lewym górnym rogu statystyki.
 */
public final class NyxHud {
    private static float w = 0, h = 0, content = 0;
    private static long last = System.nanoTime();
    private static long expandUntil;
    private static Component title = Component.empty(), subtitle = Component.empty();
    private static boolean showHead;
    private static ResourceKey<Level> lastDim;
    private static Vec3 lastPos;
    private static float bps;
    private static boolean wasInWorld, reported;

    private NyxHud() {}

    // ── Układ HUD (edytor) ──

    /** Prostokąt elementu na ekranie (w pikselach GUI, już po skalowaniu). */
    public record Box(float x, float y, float w, float h) {
        public boolean in(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    /** Elementy HUD, które da się przesuwać. */
    public static final java.util.List<String> ELEMENTS = java.util.List.of("island", "stats", "armor", "inventory");
    public static final java.util.Map<String, Box> boxes = new java.util.HashMap<>();
    private static final float M = 5;

    /** Domyślna pozycja: {x 0..1, y 0..1, skala}. */
    public static float[] defaults(String id) {
        return switch (id) {
            case "island" -> new float[]{0.5f, 0f, 1f};
            case "armor" -> new float[]{1f, 0.5f, 1f};
            case "inventory" -> new float[]{1f, 1f, 1f};
            default -> new float[]{0f, 0f, 1f};
        };
    }

    public static float[] pos(String id) {
        float[] p = MenuConfig.get().hudPos.get(id);
        if (p == null || p.length < 3) p = defaults(id);
        return p;
    }

    public static boolean visible(String id) {
        MenuConfig c = MenuConfig.get();
        return switch (id) {
            case "island" -> c.island;
            case "stats" -> c.stats;
            case "armor" -> c.armorHud;
            case "inventory" -> c.invHud;
            default -> false;
        };
    }

    /** Włącz/wyłącz element (edytor HUD). */
    public static void toggle(String id) {
        MenuConfig c = MenuConfig.get();
        switch (id) {
            case "island" -> c.island = !c.island;
            case "stats" -> c.stats = !c.stats;
            case "armor" -> c.armorHud = !c.armorHud;
            case "inventory" -> c.invHud = !c.invHud;
            default -> {
            }
        }
        MenuConfig.save();
    }

    /** Lewy górny róg elementu o rozmiarze w×h (przed skalą) na ekranie sw×sh. */
    private static float[] place(String id, float w, float h, float sw, float sh) {
        float[] p = pos(id);
        float s = p[2], W = w * s, H = h * s;
        float x = M + p[0] * Math.max(0, sw - 2 * M - W), y = M + p[1] * Math.max(0, sh - 2 * M - H);
        boxes.put(id, new Box(x, y, W, H));
        return new float[]{x, y, s};
    }

    /** Pokazuje powiadomienie w rozszerzonej wyspie. */
    public static void notify(Component t, Component sub, boolean head) {
        title = t;
        subtitle = sub;
        showHead = head;
        expandUntil = System.currentTimeMillis() + 4500;
    }

    public static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            wasInWorld = false;
            lastDim = null;
            lastPos = null;
            return;
        }
        if (!wasInWorld) {
            wasInWorld = true;
            notify(Component.translatable("nyx.island.welcome", mc.player.getName().getString()), Component.literal(worldName(mc)), true);
        }
        ResourceKey<Level> dim = mc.level.dimension();
        if (lastDim != null && lastDim != dim) {
            notify(Component.translatable("nyx.island.dimension"), dimName(dim), false);
        }
        lastDim = dim;
        Vec3 p = mc.player.position();
        if (lastPos != null) {
            double dx = p.x - lastPos.x, dz = p.z - lastPos.z;
            bps = bps * 0.6f + (float) Math.sqrt(dx * dx + dz * dz) * 20 * 0.4f;
        }
        lastPos = p;
    }

    private static Component dimName(ResourceKey<Level> dim) {
        if (dim == Level.NETHER) return Component.translatable("nyx.dim.nether");
        if (dim == Level.END) return Component.translatable("nyx.dim.end");
        if (dim == Level.OVERWORLD) return Component.translatable("nyx.dim.overworld");
        return Component.literal(C.keyPath(dim));
    }

    static final DateTimeFormatter HHMM = DateTimeFormatter.ofPattern("HH:mm");

    private static String worldName(Minecraft mc) {
        if (mc.getSingleplayerServer() != null) {
            return mc.getSingleplayerServer().getWorldData().getLevelName();
        }
        var server = mc.getCurrentServer();
        return server != null ? server.ip : "Multiplayer";
    }

    private static int ping(Minecraft mc) {
        if (mc.getConnection() == null || mc.player == null) return -1;
        PlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
        return info == null ? -1 : info.getLatency();
    }

    public static void render(GuiGraphics g, DeltaTracker tracker) {
        Minecraft mc = Minecraft.getInstance();
        // tylko prawdziwy ekran F3 chowa HUD (same hitboxy F3+B już nie)
        if (mc.options.hideGui || mc.player == null || C.debugScreen(mc)) {
            return;
        }
        MenuConfig cfg = MenuConfig.get();
        try {
            Waypoints.render(g, mc);
            if (cfg.island) island(g, mc);
            if (cfg.stats) renderStats(g, mc);
            if (cfg.armorHud) renderArmor(g, mc);
            else boxes.remove("armor");
            if (cfg.invHud) renderInventory(g, mc);
            else boxes.remove("inventory");
        } catch (RuntimeException e) {
            if (!reported) {
                reported = true;
                System.err.println("[Nyx] HUD: " + e);
                e.printStackTrace();
            }
        }
    }

    private static void island(GuiGraphics g, Minecraft mc) {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        int sw = g.guiWidth();

        boolean expanded = System.currentTimeMillis() < expandUntil;
        String time = LocalTime.now().format(HHMM);
        Component tTime = Draw.text(time, Draw.SEMIBOLD);
        boolean music = MenuConfig.get().music && MenuConfig.get().islandMusic && NowPlaying.active && NowPlaying.playing;
        Component tName = music ? clipText(NowPlaying.title, 130) : Draw.text(worldName(mc), Draw.SEMIBOLD);
        Component tFps = Draw.text(mc.getFps() + " FPS", Draw.SEMIBOLD);
        float sz = 0.8f;

        float tw, th;
        if (expanded) {
            float a = Draw.width(Draw.text(title, Draw.SEMIBOLD), 0.95f), b = Draw.width(Draw.text(subtitle, Draw.REGULAR), 0.8f);
            tw = Math.max(a, b) + (showHead ? 40 : 22) + 14;
            tw = Math.max(tw, 170);
            th = 34;
        } else {
            tw = Draw.width(tTime, sz) + Draw.width(tName, sz) + (music ? 22 : Draw.width(tFps, sz)) + 14 * 2 + 12 * 2 + 6 + (music ? 6 : 0);
            th = 17;
        }
        if (w == 0) {
            w = tw;
            h = th;
        }
        w = Draw.approach(w, tw, 9, dt);
        h = Draw.approach(h, th, 9, dt);
        content = Draw.approach(content, expanded ? 1 : 0, 10, dt);

        float[] pl = place("island", w, h, sw, g.guiHeight());
        G2.push(g);
        G2.translate(g, pl[0], pl[1]);
        G2.scale(g, pl[2], pl[2]);
        float x0 = 0, y0 = 0, x1 = w, y1 = h;
        float op = Math.max(0.1f, Math.min(1, MenuConfig.get().islandOpacity));
        float ir = Math.min(h / 2, 14);
        Draw.shadow(g, x0, y0, x1, y1, ir, 5, Draw.alpha(0x80000000, op));
        // przezroczyste szkło: cienka jasna krawędź + ciemne, półprzezroczyste wnętrze
        Draw.rect(g, x0 - 0.5f, y0 - 0.5f, x1 + 0.5f, y1 + 0.5f, ir + 0.5f, Draw.alpha(0x30FFFFFF, 0.4f + 0.6f * (1 - op)));
        Draw.rect(g, x0, y0, x1, y1, ir, Draw.alpha(0xF0050307, op));

        g.enableScissor(Math.round(x0), Math.round(y0), Math.round(x1), Math.round(y1));
        float small = 1 - content;
        if (small > 0.02f) {
            float cy = y0 + h / 2 - 3.5f;
            float x = x0 + 12;
            Draw.string(g, tTime, x, cy, sz, -1, Draw.alpha(0xFFFFFFFF, small));
            x += Draw.width(tTime, sz) + 12;
            if (music) {
                // okładka + tytuł + animowany korektor
                var art = NowPlaying.art();
                if (art != null) {
                    Draw.image(g, art, x, cy - 1.5f, 10, 10, 256, 256, Draw.alpha(0xFFFFFFFF, small));
                } else {
                    Draw.image(g, Draw.tex("icon_note"), x + 1, cy - 0.5f, 8, 8, 128, 128, Draw.alpha(Theme.current().accent(), small));
                }
                x += 14;
                Draw.string(g, tName, x, cy, sz, -1, Draw.alpha(0xFFFFFFFF, small));
                long t = System.currentTimeMillis();
                for (int i = 0; i < 4; i++) {
                    float bh = 2 + 5 * (0.5f + 0.5f * (float) Math.sin(t / (140.0 + i * 37) + i * 1.7));
                    float bx = x1 - 30 + i * 4.5f;
                    Draw.rect(g, bx, cy + 7.5f - bh, bx + 2.5f, cy + 7.5f, 1.2f, Draw.alpha(Theme.current().accent(), small));
                }
            } else {
                // kropka statusu: zielona w singlu, akcent na serwerze
                int dot = mc.isSingleplayer() ? 0xFF4ADE80 : Theme.current().accent();
                Draw.rect(g, x, cy + 1.5f, x + 4, cy + 5.5f, 2, Draw.alpha(dot, small));
                x += 8;
                Draw.string(g, tName, x, cy, sz, -1, Draw.alpha(0xFFE8E0EC, small));
                Draw.string(g, tFps, x1 - 12, cy, sz, 1, Draw.alpha(0xFFB9A8C4, small));
            }
        }
        if (content > 0.02f) {
            float x = x0 + 9;
            if (showHead) {
                Draw.rect(g, x - 1, y0 + 6, x + 23, y0 + 30, 7, Draw.alpha(0x30FFFFFF, content));
                PlayerFaceRenderer.draw(g, mc.player.getSkin(), Math.round(x), Math.round(y0 + 7), 22, Draw.alpha(0xFFFFFFFF, content));
                x += 31;
            } else {
                Draw.rect(g, x, y0 + 13, x + 8, y0 + 21, 4, Draw.alpha(Theme.current().accent(), content));
                x += 14;
            }
            Draw.string(g, Draw.text(title, Draw.SEMIBOLD), x, y0 + 7, 0.95f, -1, Draw.alpha(0xFFFFFFFF, content));
            Draw.string(g, Draw.text(subtitle, Draw.REGULAR), x, y0 + 19, 0.8f, -1, Draw.alpha(0xFFB9A8C4, content));
        }
        g.disableScissor();
        G2.pop(g);
    }

    private static String clipKey;
    private static float clipMax;
    private static Component clipVal;

    /** Przycięty tytuł – liczony raz na zmianę tytułu (wcześniej co klatkę, z mierzeniem tekstu w pętli). */
    private static Component clipText(String s, float max) {
        if (s != null && s.equals(clipKey) && max == clipMax && clipVal != null) return clipVal;
        clipKey = s;
        clipMax = max;
        return clipVal = clip(s == null ? "" : s, max);
    }

    private static Component clip(String s, float max) {
        Component c = Draw.text(s, Draw.SEMIBOLD);
        while (s.length() > 1 && Draw.width(c, 0.8f) > max) {
            s = s.substring(0, s.length() - 1);
            c = Draw.text(s + "…", Draw.SEMIBOLD);
        }
        return c;
    }

    /** Liczba z 2 miejscami po przecinku (bez String.format w każdej klatce). */
    private static String two(double v) {
        long r = Math.round(Math.abs(v) * 100);
        String s = (v < 0 && r != 0 ? "-" : "") + r / 100 + ".";
        long f = r % 100;
        return s + (f < 10 ? "0" : "") + f;
    }

    private static void renderStats(GuiGraphics g, Minecraft mc) {
        Vec3 p = mc.player.position();
        int ping = ping(mc);
        MenuConfig cfg = MenuConfig.get();
        java.util.List<String[]> rows = new java.util.ArrayList<>();
        if (cfg.coords) rows.add(new String[]{"XYZ", (int) Math.floor(p.x) + " " + (int) Math.floor(p.y) + " " + (int) Math.floor(p.z)});
        if (cfg.ping) rows.add(new String[]{mc.isSingleplayer() ? "Single" : "Multi", ping >= 0 && !mc.isSingleplayer() ? ping + " ms" : ""});
        if (cfg.fps) rows.add(new String[]{"FPS", String.valueOf(mc.getFps())});
        if (cfg.bps) rows.add(new String[]{"BPS", two(bps)});
        if (rows.isEmpty()) {
            boxes.remove("stats");
            return;
        }
        float bw = 0;
        float[] ws = new float[rows.size()];
        for (int i = 0; i < rows.size(); i++) {
            String[] r = rows.get(i);
            float kw = Draw.width(Draw.text(r[0], Draw.SEMIBOLD), 0.75f), vw = Draw.width(Draw.text(r[1], Draw.SEMIBOLD), 0.75f);
            ws[i] = kw + (vw > 0 ? vw + 5 : 0) + 12;
            bw = Math.max(bw, ws[i]);
        }
        float bh = rows.size() * 16 - 3;
        float[] pl = place("stats", bw, bh, g.guiWidth(), g.guiHeight());
        // po prawej stronie ekranu wiersze wyrównane do prawej
        boolean right = pos("stats")[0] > 0.66f;
        G2.push(g);
        G2.translate(g, pl[0], pl[1]);
        G2.scale(g, pl[2], pl[2]);
        float y = 0;
        for (int i = 0; i < rows.size(); i++) {
            String[] r = rows.get(i);
            Component k = Draw.text(r[0], Draw.SEMIBOLD), v = Draw.text(r[1], Draw.SEMIBOLD);
            float kw = Draw.width(k, 0.75f);
            float x0 = right ? bw - ws[i] : 0, x1 = x0 + ws[i];
            Draw.rect(g, x0, y, x1, y + 13, 6.5f, 0x88050307);
            Draw.string(g, k, x0 + 6, y + 3.5f, 0.75f, -1, Theme.current().accent());
            Draw.string(g, v, x0 + 6 + kw + 5, y + 3.5f, 0.75f, -1, 0xFFFFFFFF);
            y += 16;
        }
        G2.pop(g);
    }

    /** Zbroja (i przedmioty w rękach) z wytrzymałością. */
    private static void renderArmor(GuiGraphics g, Minecraft mc) {
        MenuConfig cfg = MenuConfig.get();
        java.util.List<net.minecraft.world.item.ItemStack> items = new java.util.ArrayList<>();
        for (var slot : new net.minecraft.world.entity.EquipmentSlot[]{net.minecraft.world.entity.EquipmentSlot.HEAD,
                net.minecraft.world.entity.EquipmentSlot.CHEST, net.minecraft.world.entity.EquipmentSlot.LEGS,
                net.minecraft.world.entity.EquipmentSlot.FEET}) {
            items.add(mc.player.getItemBySlot(slot));
        }
        if (cfg.armorHands) {
            items.add(mc.player.getMainHandItem());
            items.add(mc.player.getOffhandItem());
        }
        items.removeIf(net.minecraft.world.item.ItemStack::isEmpty);
        boolean editing = mc.screen instanceof HudEditor;
        if (items.isEmpty() && !editing) {
            boxes.remove("armor");
            return;
        }
        if (items.isEmpty()) items.add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_CHESTPLATE));
        boolean vertical = cfg.armorLayout == 0;
        boolean right = pos("armor")[0] > 0.5f;
        String[] labels = new String[items.size()];
        float textW = 0;
        for (int i = 0; i < items.size(); i++) {
            labels[i] = durability(items.get(i), cfg.armorDurability);
            if (!labels[i].isEmpty()) textW = Math.max(textW, Draw.width(Draw.text(labels[i], Draw.SEMIBOLD), 0.7f));
        }
        float cellW = 18 + (textW > 0 ? textW + 4 : 0), cellH = 18;
        float w = vertical ? cellW + 6 : items.size() * cellW + 6, h = vertical ? items.size() * cellH + 6 : cellH + 6;
        float[] pl = place("armor", w, h, g.guiWidth(), g.guiHeight());
        G2.push(g);
        G2.translate(g, pl[0], pl[1]);
        G2.scale(g, pl[2], pl[2]);
        Draw.rect(g, 0, 0, w, h, 7, 0x88050307);
        for (int i = 0; i < items.size(); i++) {
            var st = items.get(i);
            float x = vertical ? 3 : 3 + i * cellW, y = vertical ? 3 + i * cellH : 3;
            float ix = vertical && right && textW > 0 ? x + textW + 4 : x;
            g.renderItem(st, Math.round(ix + 1), Math.round(y + 1));
            if (cfg.armorDurability == 2) g.renderItemDecorations(mc.font, st, Math.round(ix + 1), Math.round(y + 1));
            if (!labels[i].isEmpty()) {
                float tx = vertical && right ? x : ix + 19;
                Draw.string(g, Draw.text(labels[i], Draw.SEMIBOLD), tx, y + 5.5f, 0.7f, -1, durabilityColor(st));
            }
        }
        G2.pop(g);
    }

    private static String durability(net.minecraft.world.item.ItemStack st, int mode) {
        if (mode == 2) return st.getCount() > 1 ? "" : "";
        if (!st.isDamageableItem()) return st.getCount() > 1 ? String.valueOf(st.getCount()) : "";
        int max = st.getMaxDamage(), left = max - st.getDamageValue();
        return mode == 0 ? Math.round(left * 100f / max) + "%" : String.valueOf(left);
    }

    private static int durabilityColor(net.minecraft.world.item.ItemStack st) {
        if (!st.isDamageableItem()) return 0xFFFFFFFF;
        float f = 1 - st.getDamageValue() / (float) st.getMaxDamage();
        return f > 0.6f ? 0xFF86EFAC : f > 0.3f ? 0xFFFDE047 : 0xFFF87171;
    }

    /** Ekwipunek (27 slotów) jako mała siatka. */
    private static void renderInventory(GuiGraphics g, Minecraft mc) {
        MenuConfig cfg = MenuConfig.get();
        float w = 9 * 18 + 6, h = 3 * 18 + 6;
        float[] pl = place("inventory", w, h, g.guiWidth(), g.guiHeight());
        G2.push(g);
        G2.translate(g, pl[0], pl[1]);
        G2.scale(g, pl[2], pl[2]);
        if (cfg.invBg) Draw.rect(g, 0, 0, w, h, 7, 0x88050307);
        var inv = mc.player.getInventory();
        for (int i = 0; i < 27; i++) {
            int x = 3 + (i % 9) * 18, y = 3 + (i / 9) * 18;
            if (cfg.invBg) Draw.rect(g, x + 1, y + 1, x + 17, y + 17, 3, 0x22FFFFFF);
            var st = inv.getItem(9 + i);
            if (st.isEmpty()) continue;
            g.renderItem(st, x + 1, y + 1);
            g.renderItemDecorations(mc.font, st, x + 1, y + 1);
        }
        G2.pop(g);
    }
}
