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
 * z godziną, światem i FPS, a przy zdarzeniach (wejście do świata, zmiana wymiaru, nowa
 * piosenka) rozwija się na sprężynie w kartę. W lewym górnym rogu statystyki.
 */
public final class NyxHud {
    private static final Draw.Spring W = new Draw.Spring(0), H = new Draw.Spring(0), OPEN = new Draw.Spring(0);
    private static String lastTrack = "";
    private static boolean showTrack;
    /** Rozmiar wyspy i statystyk przy skali 100% z edytora HUD. */
    private static final float SIZE = 0.8f;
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
    public static final java.util.List<String> ELEMENTS = java.util.List.of("island", "stats", "armor", "inventory", "target", "keys", "effects", "counter");
    public static final java.util.Map<String, Box> boxes = new java.util.HashMap<>();
    private static final float M = 5;

    /** Domyślna pozycja: {x 0..1, y 0..1, skala}. */
    public static float[] defaults(String id) {
        return switch (id) {
            case "island" -> new float[]{0.5f, 0f, 1f};
            case "armor" -> new float[]{1f, 0.5f, 1f};
            case "inventory" -> new float[]{1f, 1f, 1f};
            // obok celownika: nie zasłania ani jego, ani paska życia
            case "target" -> new float[]{0.82f, 0.5f, 1f};
            case "keys" -> new float[]{0f, 0.42f, 1f};
            case "effects" -> new float[]{1f, 0f, 1f};
            // nad paskiem przedmiotów, pod celownikiem
            case "counter" -> new float[]{0.5f, 0.72f, 1f};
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
            case "target" -> c.target;
            case "keys" -> c.keys;
            case "effects" -> c.effects;
            case "counter" -> c.counter;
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
            case "target" -> c.target = !c.target;
            case "keys" -> c.keys = !c.keys;
            case "effects" -> c.effects = !c.effects;
            case "counter" -> c.counter = !c.counter;
            default -> {
            }
        }
        MenuConfig.save();
    }

    /** Lewy górny róg elementu o rozmiarze w×h (przed skalą) na ekranie sw×sh. */
    static float[] place(String id, float w, float h, float sw, float sh) {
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
        showTrack = false;
        expandUntil = System.currentTimeMillis() + 4500;
    }

    public static void tick(Minecraft mc) {
        TargetCard.tick(mc);
        HudPack.tick(mc);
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

    private static String clock = "";
    private static long clockAt;

    /** Godzina „HH:mm” – formatowana raz na sekundę, nie co klatkę. */
    private static String clock() {
        long s = System.currentTimeMillis() / 1000;
        if (s != clockAt) {
            clockAt = s;
            clock = LocalTime.now().format(HHMM);
        }
        return clock;
    }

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
        if (mc.options.hideGui || mc.player == null || mc.screen instanceof MotionEditor || C.debugScreen(mc)) {
            return;
        }
        MenuConfig cfg = MenuConfig.get();
        Fonts.inHud = true;
        try {
            if (cfg.island) island(g, mc);
            if (cfg.stats) renderStats(g, mc);
            if (cfg.armorHud) renderArmor(g, mc);
            else boxes.remove("armor");
            if (cfg.invHud) renderInventory(g, mc);
            else boxes.remove("inventory");
            if (cfg.target) TargetCard.render(g, mc);
            else boxes.remove("target");
            HudPack.render(g, mc, cfg);
        } catch (RuntimeException e) {
            if (!reported) {
                reported = true;
                System.err.println("[Nyx] HUD: " + e);
                e.printStackTrace();
            }
        } finally {
            Fonts.inHud = false;
        }
    }

    /** Tło elementów HUD: ciemne szkło z cienką krawędzią. */
    private static void plate(GuiGraphics g, float w, float h, float r) {
        Draw.rect(g, 0, 0, w, h, r, 0x8C08080B);
        Draw.stroke(g, 0, 0, w, h, r, 0x24FFFFFF, 0x24FFFFFF);
    }

    /** Nowa piosenka: wyspa na chwilę pokazuje okładkę, tytuł i wykonawcę. */
    private static void watchTrack(boolean music) {
        String track = music ? NowPlaying.title + "\n" + NowPlaying.artist : "";
        if (track.equals(lastTrack)) return;
        boolean fresh = music && !NowPlaying.title.isBlank();
        lastTrack = track;
        // powiadomienie o świecie ma pierwszeństwo
        if (!fresh || (System.currentTimeMillis() < expandUntil && !showTrack)) return;
        title = Component.literal(NowPlaying.title);
        subtitle = Component.literal(NowPlaying.artist == null ? "" : NowPlaying.artist);
        showHead = false;
        showTrack = true;
        expandUntil = System.currentTimeMillis() + 3800;
    }

    private static void island(GuiGraphics g, Minecraft mc) {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        MenuConfig cfg = MenuConfig.get();
        boolean music = cfg.music && cfg.islandMusic && NowPlaying.active && NowPlaying.playing;
        watchTrack(music);
        boolean expanded = System.currentTimeMillis() < expandUntil;

        float sz = 0.78f, padX = 13, gap = 10;
        Component tTime = Draw.label(clock(), Draw.SEMIBOLD);
        Component tName = music ? Ui.clip(NowPlaying.title, Draw.SEMIBOLD, sz, 120) : Ui.clip(worldName(mc), Draw.SEMIBOLD, sz, 140);
        String fps = String.valueOf(mc.getFps());
        Component tFps = Draw.label(fps + " FPS", Draw.SEMIBOLD);
        float timeW = Draw.width(tTime, sz), nameW = Draw.width(tName, sz);
        // miejsce na FPS zależy od liczby cyfr, nie od samych cyfr – wyspa nie drga przy każdej zmianie
        float fpsW = Draw.width(Draw.label("0".repeat(fps.length()) + " FPS", Draw.SEMIBOLD), sz);

        float lead = showHead || showTrack ? 28 : 6, tw, th;
        Component big = null, small = null;
        if (expanded || OPEN.x > 0.02f) {
            big = Ui.clip(title.getString(), Draw.SEMIBOLD, 0.92f, 190);
            small = Ui.clip(subtitle.getString(), Draw.REGULAR, 0.74f, 190);
        }
        if (expanded) {
            tw = Math.max(150, 11 + lead + 9 + Math.max(Draw.width(big, 0.92f), Draw.width(small, 0.74f)) + (showTrack ? 34 : 18));
            th = 42;
        } else {
            tw = padX + timeW + gap + (music ? 16 + nameW + gap + 12 : 8 + nameW + gap + fpsW) + padX;
            th = 20;
        }
        if (W.x == 0) {
            W.x = tw;
            H.x = th;
        }
        // rozwijanie żywe, zwijanie spokojniejsze
        float w = Math.max(20, W.update(tw, dt, 230, expanded ? 19 : 25)), h = Math.max(12, H.update(th, dt, 230, expanded ? 20 : 26));
        float k = Math.max(0, Math.min(1, OPEN.update(expanded ? 1 : 0, dt, 170, 25)));

        float[] pl = place("island", w * SIZE, h * SIZE, g.guiWidth(), g.guiHeight());
        G2.push(g);
        G2.translate(g, pl[0], pl[1]);
        G2.scale(g, pl[2] * SIZE, pl[2] * SIZE);
        // pierwiastek: wyspa zostaje prawie czarna także przy średnich ustawieniach krycia
        float op = (float) Math.sqrt(Math.max(0.1f, Math.min(1, cfg.islandOpacity)));
        float r = Math.min(h / 2, 10 + 4 * k);
        Draw.shadow(g, 0, 0, w, h, r, 7, Draw.alpha(0x70000000, op));
        Draw.rect(g, 0, 0, w, h, r, Draw.alpha(0xF4060608, op));
        Draw.stroke(g, 0, 0, w, h, r, 0x34FFFFFF, 0x12FFFFFF);

        g.enableScissor(1, 0, Math.round(w - 1), Math.round(h));
        // stara treść znika, zanim pojawi się nowa – teksty się nie nakładają
        float rest = Math.max(0, 1 - k * 2.4f), open = Math.max(0, k * 1.9f - 0.9f);
        int accent = Ui.accent();
        if (rest > 0.02f) {
            float cy = h / 2, x = padX, ty = cy - 3.5f;
            Draw.string(g, tTime, x, ty, sz, -1, Draw.alpha(Ui.T1, rest));
            x += timeW + gap;
            if (music) {
                art(g, x, cy - 5.5f, 11, 3, rest);
                Draw.string(g, tName, x + 16, ty, sz, -1, Draw.alpha(0xE0FFFFFF, rest));
                Ui.equalizer(g, w - padX - 12, cy, 8, Draw.alpha(accent, rest), true);
            } else {
                // kropka: zielona w singlu, akcent na serwerze
                Draw.rect(g, x, cy - 1.75f, x + 3.5f, cy + 1.75f, 1.75f, Draw.alpha(mc.isSingleplayer() ? Ui.GREEN : accent, rest));
                Draw.string(g, tName, x + 8, ty, sz, -1, Draw.alpha(0xE0FFFFFF, rest));
                Draw.string(g, tFps, w - padX, ty, sz, 1, Draw.alpha(Ui.T2, rest));
            }
        }
        if (open > 0.02f && big != null) {
            float x = 11 + (1 - open) * 5, cy = h / 2;
            if (showTrack) {
                art(g, x, cy - 14, 28, 7, open);
                Ui.equalizer(g, w - 26, cy, 10, Draw.alpha(accent, open), music);
            } else if (showHead) {
                PlayerFaceRenderer.draw(g, mc.player.getSkin(), Math.round(x + 2), Math.round(cy - 12), 24, Draw.alpha(0xFFFFFFFF, open));
            } else {
                Draw.shadow(g, x, cy - 3, x + 6, cy + 3, 3, 5, Draw.alpha(Draw.withAlpha(accent, 0x90), open));
                Draw.rect(g, x, cy - 3, x + 6, cy + 3, 3, Draw.alpha(accent, open));
            }
            x += lead + 9;
            boolean two = !subtitle.getString().isEmpty();
            Draw.string(g, big, x, cy - (two ? 9.5f : 4), 0.92f, -1, Draw.alpha(Ui.T1, open));
            if (two) Draw.string(g, small, x, cy + 3, 0.74f, -1, Draw.alpha(Ui.T2, open));
        }
        g.disableScissor();
        G2.pop(g);
    }

    private static void art(GuiGraphics g, float x, float y, float s, float r, float a) {
        var art = NowPlaying.art();
        if (art != null) Draw.image(g, art, x, y, s, s, 256, 256, Draw.alpha(0xFFFFFFFF, a), r);
        else Ui.icon(g, "icon_note", x + s / 2, y + s / 2, s * 0.8f, Draw.alpha(Ui.accent(), a));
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
        if (cfg.ping) rows.add(mc.isSingleplayer() || ping < 0 ? new String[]{mc.isSingleplayer() ? "Single" : "Multi", ""} : new String[]{"Ping", ping + " ms"});
        if (cfg.fps) rows.add(new String[]{"FPS", String.valueOf(mc.getFps())});
        if (cfg.cps) rows.add(new String[]{"CPS", HudPack.cps(0) + " | " + HudPack.cps(1)});
        if (cfg.bps) rows.add(new String[]{"BPS", two(bps)});
        if (rows.isEmpty()) {
            boxes.remove("stats");
            return;
        }
        // jedna tafla: etykiety po lewej, wartości wyrównane do prawej
        float sz = 0.74f, rowH = 12.5f, need = 58;
        for (String[] r : rows) {
            need = Math.max(need, Draw.width(Draw.label(r[0], Draw.SEMIBOLD), sz) + (r[1].isEmpty() ? 0 : 14 + Draw.width(Draw.label(r[1], Draw.SEMIBOLD), sz)) + 18);
        }
        // rośnie od razu, zwęża się dopiero przy wyraźnej różnicy – bez drgania przy zmianie cyfr
        if (need > statsW || need < statsW - 10) statsW = need;
        float w = statsW, h = rows.size() * rowH + 9;
        float[] pl = place("stats", w * SIZE, h * SIZE, g.guiWidth(), g.guiHeight());
        G2.push(g);
        G2.translate(g, pl[0], pl[1]);
        G2.scale(g, pl[2] * SIZE, pl[2] * SIZE);
        plate(g, w, h, 9);
        float y = 7.5f;
        for (String[] r : rows) {
            Draw.string(g, Draw.label(r[0], Draw.SEMIBOLD), 9, y, sz, -1, Ui.T2);
            if (!r[1].isEmpty()) Draw.string(g, Draw.label(r[1], Draw.SEMIBOLD), w - 9, y, sz, 1, Ui.T1);
            y += rowH;
        }
        G2.pop(g);
    }

    private static float statsW;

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
            if (!labels[i].isEmpty()) textW = Math.max(textW, Draw.width(Draw.label(labels[i], Draw.SEMIBOLD), 0.7f));
        }
        float cellW = 18 + (textW > 0 ? textW + 4 : 0), cellH = 18;
        float w = vertical ? cellW + 6 : items.size() * cellW + 6, h = vertical ? items.size() * cellH + 6 : cellH + 6;
        float[] pl = place("armor", w, h, g.guiWidth(), g.guiHeight());
        G2.push(g);
        G2.translate(g, pl[0], pl[1]);
        G2.scale(g, pl[2], pl[2]);
        plate(g, w, h, 9);
        for (int i = 0; i < items.size(); i++) {
            var st = items.get(i);
            float x = vertical ? 3 : 3 + i * cellW, y = vertical ? 3 + i * cellH : 3;
            float ix = vertical && right && textW > 0 ? x + textW + 4 : x;
            g.renderItem(st, Math.round(ix + 1), Math.round(y + 1));
            if (cfg.armorDurability == 2) g.renderItemDecorations(mc.font, st, Math.round(ix + 1), Math.round(y + 1));
            if (!labels[i].isEmpty()) {
                float tx = vertical && right ? x : ix + 19;
                Draw.string(g, Draw.label(labels[i], Draw.SEMIBOLD), tx, y + 5.5f, 0.7f, -1, durabilityColor(st));
            }
        }
        G2.pop(g);
    }

    static String durability(net.minecraft.world.item.ItemStack st, int mode) {
        if (mode == 2) return st.getCount() > 1 ? "" : "";
        if (!st.isDamageableItem()) return st.getCount() > 1 ? String.valueOf(st.getCount()) : "";
        int max = st.getMaxDamage(), left = max - st.getDamageValue();
        return mode == 0 ? Math.round(left * 100f / max) + "%" : String.valueOf(left);
    }

    static int durabilityColor(net.minecraft.world.item.ItemStack st) {
        if (!st.isDamageableItem()) return 0xFFFFFFFF;
        float f = 1 - st.getDamageValue() / (float) st.getMaxDamage();
        return f > 0.6f ? Ui.T1 : f > 0.3f ? Ui.YELLOW : Ui.RED;
    }

    /** Ekwipunek (27 slotów) jako mała siatka. */
    private static void renderInventory(GuiGraphics g, Minecraft mc) {
        MenuConfig cfg = MenuConfig.get();
        float w = 9 * 18 + 6, h = 3 * 18 + 6;
        float[] pl = place("inventory", w, h, g.guiWidth(), g.guiHeight());
        G2.push(g);
        G2.translate(g, pl[0], pl[1]);
        G2.scale(g, pl[2], pl[2]);
        if (cfg.invBg) plate(g, w, h, 9);
        var inv = mc.player.getInventory();
        for (int i = 0; i < 27; i++) {
            int x = 3 + (i % 9) * 18, y = 3 + (i / 9) * 18;
            if (cfg.invBg) Draw.rect(g, x + 1, y + 1, x + 17, y + 17, 4, 0x14FFFFFF);
            var st = inv.getItem(9 + i);
            if (st.isEmpty()) continue;
            g.renderItem(st, x + 1, y + 1);
            g.renderItemDecorations(mc.font, st, x + 1, y + 1);
        }
        G2.pop(g);
    }
}
