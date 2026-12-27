package dev.nyx.client.ui;

import dev.nyx.client.compat.G2;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

/**
 * Pakiet HUD: klawisze z licznikiem CPS, aktywne efekty mikstur i liczba wybranych przedmiotów.
 * Tylko pokazuje to, co gracz i tak robi albo ma u siebie. Listy liczone raz na tick, nie co klatkę.
 */
public final class HudPack {
    private HudPack() {
    }

    /** Przezroczystość podglądu w ustawieniach (na ekranie gry zawsze 1). */
    private static float fade = 1;

    private static int a(int argb) {
        return fade >= 1 ? argb : Draw.alpha(argb, fade);
    }

    private static void plate(GuiGraphics g, float w, float h, float r) {
        Draw.rect(g, 0, 0, w, h, r, a(0x8C08080B));
        Draw.stroke(g, 0, 0, w, h, r, a(0x24FFFFFF), a(0x24FFFFFF));
    }

    private static void text(GuiGraphics g, String s, float x, float y, float size, int align, int color) {
        Draw.string(g, Draw.label(s, Draw.SEMIBOLD), x, y, size, align, a(color));
    }

    private static float width(String s, float size) {
        return Draw.width(Draw.label(s, Draw.SEMIBOLD), size);
    }

    static void render(GuiGraphics g, Minecraft mc, MenuConfig c) {
        boolean editing = mc.screen instanceof HudEditor;
        if (c.keys) element(g, "keys", keysSize(c), () -> keys(g, mc, c, false));
        else NyxHud.boxes.remove("keys");

        List<Fx> f = !c.effects ? List.of() : fx.isEmpty() && editing ? sampleFx() : fx;
        if (!f.isEmpty()) element(g, "effects", fxSize(c, f), () -> effects(g, c, f, NyxHud.pos("effects")[0] > 0.5f));
        else NyxHud.boxes.remove("effects");

        List<Count> n = !c.counter ? List.of() : counts.isEmpty() && editing ? sampleCounts(c) : counts;
        if (!n.isEmpty()) element(g, "counter", countSize(c, n), () -> counter(g, mc, c, n));
        else NyxHud.boxes.remove("counter");
    }

    private static void element(GuiGraphics g, String id, float[] size, Runnable draw) {
        float[] p = NyxHud.place(id, size[0], size[1], g.guiWidth(), g.guiHeight());
        G2.push(g);
        G2.translate(g, p[0], p[1]);
        G2.scale(g, p[2], p[2]);
        draw.run();
        G2.pop(g);
    }

    /** Żywy podgląd nad ustawieniami modułu; zwraca wysokość. */
    static float preview(GuiGraphics g, String id, float x, float y, float w, float alpha) {
        Minecraft mc = Minecraft.getInstance();
        MenuConfig c = MenuConfig.get();
        List<Fx> f = sampleFx();
        List<Count> n = sampleCounts(c);
        float[] s = switch (id) {
            case "keys" -> keysSize(c);
            case "effects" -> fxSize(c, f);
            default -> countSize(c, n);
        };
        float k = Math.min(1.15f, (w - 20) / Math.max(1, s[0])), h = Math.max(46, s[1] * k + 20);
        Draw.rect(g, x, y, x + w, y + h, 12, Draw.alpha(0x59000000, alpha));
        Draw.stroke(g, x, y, x + w, y + h, 12, Draw.alpha(0x14FFFFFF, alpha), Draw.alpha(0x0CFFFFFF, alpha));
        fade = alpha;
        boolean hud = Fonts.inHud;
        Fonts.inHud = true;
        G2.push(g);
        try {
            G2.translate(g, x + (w - s[0] * k) / 2, y + (h - s[1] * k) / 2);
            G2.scale(g, k, k);
            switch (id) {
                case "keys" -> keys(g, mc, c, true);
                case "effects" -> effects(g, c, f, false);
                default -> counter(g, mc, c, n);
            }
        } finally {
            G2.pop(g);
            Fonts.inHud = hud;
            fade = 1;
        }
        return h;
    }

    public static void tick(Minecraft mc) {
        MenuConfig c = MenuConfig.get();
        if (mc.player == null) {
            fx = List.of();
            counts = List.of();
            return;
        }
        fx = c.effects ? readFx(mc) : List.of();
        counts = c.counter ? readCounts(mc, c) : List.of();
    }

    // ── CPS ──

    private static final long[][] CLICKS = new long[2][64];
    private static final int[] AT = new int[2];

    /** Wciśnięto atak (0) albo użycie (1). */
    private static void clicked(int button) {
        CLICKS[button][AT[button]++ & 63] = System.nanoTime();
    }

    /** Z KeyMapping.set: klawisz dopiero się wciska (powtórzenia przy trzymaniu się nie liczą). */
    public static void pressed(String key) {
        var o = Minecraft.getInstance().options;
        if (o == null || o.keyAttack == null) return;
        if (!o.keyAttack.isDown() && o.keyAttack.saveString().equals(key)) clicked(0);
        if (!o.keyUse.isDown() && o.keyUse.saveString().equals(key)) clicked(1);
    }

    /** Kliknięcia z ostatniej sekundy. */
    static int cps(int button) {
        long now = System.nanoTime();
        int n = 0;
        for (long t : CLICKS[button]) if (t != 0 && now - t < 1_000_000_000L) n++;
        return n;
    }

    // ── Klawisze ──

    private static final float KEY = 22, GAP = 2, KW = KEY * 3 + GAP * 2, MOUSE = 24, SPACE = 12;
    private static final float[] down = new float[7];
    private static final String[] names = new String[7];
    private static long namesAt, keysAt = System.nanoTime();

    private static float[] keysSize(MenuConfig c) {
        return new float[]{KW, KEY * 2 + GAP + (c.keysMouse ? MOUSE + GAP : 0) + (c.keysSpace ? SPACE + GAP : 0)};
    }

    private static String keyName(KeyMapping k) {
        return switch (k.saveString()) {
            case "key.mouse.left" -> Component.translatable("nyx.hud.lmb").getString();
            case "key.mouse.right" -> Component.translatable("nyx.hud.rmb").getString();
            // spacja to kreska, nie napis
            case "key.keyboard.space" -> "";
            case "key.keyboard.up" -> "↑";
            case "key.keyboard.down" -> "↓";
            case "key.keyboard.left" -> "←";
            case "key.keyboard.right" -> "→";
            default -> k.getTranslatedKeyMessage().getString().toUpperCase(java.util.Locale.ROOT);
        };
    }

    private static int keyColor(MenuConfig c, int i) {
        return 0xFF000000 | switch (c.keysColor) {
            case 1 -> c.keysOwn;
            case 2 -> java.awt.Color.HSBtoRGB((System.currentTimeMillis() % 4000) / 4000f + i * 0.07f, 0.55f, 1);
            default -> Theme.current().accent();
        };
    }

    private static void keys(GuiGraphics g, Minecraft mc, MenuConfig c, boolean demo) {
        var o = mc.options;
        KeyMapping[] k = {o.keyUp, o.keyLeft, o.keyDown, o.keyRight, o.keyAttack, o.keyUse, o.keyJump};
        long now = System.nanoTime(), ms = System.currentTimeMillis();
        float dt = Math.min(0.1f, (now - keysAt) / 1e9f);
        keysAt = now;
        if (names[0] == null || ms - namesAt > 1000) {
            namesAt = ms;
            for (int i = 0; i < k.length; i++) names[i] = keyName(k[i]);
        }
        // w podglądzie klawisze „grają” same
        int step = (int) (ms / 260 % 8);
        for (int i = 0; i < k.length; i++) {
            boolean on = demo ? i == 0 && step < 6 || i == 4 && step % 2 == 0 || i == 3 && step > 3 || i == 6 && step == 5 : k[i].isDown();
            down[i] = Draw.approach(down[i], on ? 1 : 0, on ? 32 : 13, dt);
        }
        key(g, c, 0, KEY + GAP, 0, KEY, KEY, -1);
        key(g, c, 1, 0, KEY + GAP, KEY, KEY, -1);
        key(g, c, 2, KEY + GAP, KEY + GAP, KEY, KEY, -1);
        key(g, c, 3, 2 * (KEY + GAP), KEY + GAP, KEY, KEY, -1);
        float y = 2 * (KEY + GAP);
        if (c.keysMouse) {
            float w = (KW - GAP) / 2;
            key(g, c, 4, 0, y, w, MOUSE, !c.keysCps ? -1 : demo ? 9 : cps(0));
            key(g, c, 5, w + GAP, y, w, MOUSE, !c.keysCps ? -1 : demo ? 3 : cps(1));
            y += MOUSE + GAP;
        }
        if (c.keysSpace) key(g, c, 6, 0, y, KW, SPACE, -1);
    }

    private static void key(GuiGraphics g, MenuConfig c, int i, float x, float y, float w, float h, int cps) {
        float p = down[i], r = Math.min(h / 2, 2 + c.keysRound * 9);
        int col = keyColor(c, i);
        G2.push(g);
        G2.translate(g, x, y);
        Draw.rect(g, 0, 0, w, h, r, a(Draw.withAlpha(0x08080B, Math.round(c.keysOpacity * 255))));
        if (p > 0.01f) Draw.rect(g, 0, 0, w, h, r, a(Draw.alpha(col, p * 0.92f)));
        int edge = a(Draw.lerpColor(0x24FFFFFF, 0x66FFFFFF, p));
        Draw.stroke(g, 0, 0, w, h, r, edge, edge);
        int ink = Draw.lerpColor(Ui.T1, Ui.on(col), p);
        String n = names[i];
        if (n.isEmpty()) {
            float b = w * 0.34f;
            Draw.rect(g, w / 2 - b / 2, h / 2 - 0.9f, w / 2 + b / 2, h / 2 + 0.9f, 0.9f, a(ink));
        } else {
            float max = Math.min(0.95f, h / 20), size = Math.max(0.3f, Math.min(cps >= 0 ? 0.74f : max, (w - 4) / Math.max(1, width(n, 1))));
            text(g, n, w / 2, (cps >= 0 ? 8.2f : h / 2) - 4.4f * size, size, 0, ink);
            if (cps >= 0) text(g, cps + " CPS", w / 2, 14.2f, 0.52f, 0, Draw.alpha(ink, 0.72f));
        }
        G2.pop(g);
    }

    // ── Efekty mikstur ──

    record Fx(Holder<MobEffect> effect, String name, String time, int ticks, boolean good) {
    }

    private static List<Fx> fx = List.of(), sampleFx;
    private static final String[] ROMAN = {"", " II", " III", " IV", " V", " VI", " VII", " VIII", " IX", " X"};

    /** Efekty ma na głowie Nyx – zwykłe ikony w rogu są zbędne. */
    public static boolean hidesVanilla() {
        MenuConfig c = MenuConfig.get();
        return c.effects && c.fxHide && !dev.nyx.client.compat.C.debugScreen(Minecraft.getInstance());
    }

    private static Fx fx(MobEffectInstance e) {
        int t = e.isInfiniteDuration() ? -1 : e.getDuration(), amp = e.getAmplifier();
        MobEffect m = e.getEffect().value();
        return new Fx(e.getEffect(), m.getDisplayName().getString() + (amp >= 0 && amp < ROMAN.length ? ROMAN[amp] : " " + (amp + 1)), time(t), t, m.isBeneficial());
    }

    static String time(int ticks) {
        if (ticks < 0) return "∞";
        int s = ticks / 20, h = s / 3600, m = s / 60 % 60;
        String sec = (s % 60 < 10 ? "0" : "") + s % 60;
        return h > 0 ? h + ":" + (m < 10 ? "0" : "") + m + ":" + sec : m + ":" + sec;
    }

    private static List<Fx> readFx(Minecraft mc) {
        var active = mc.player.getActiveEffects();
        if (active.isEmpty()) return List.of();
        List<Fx> out = new ArrayList<>();
        for (MobEffectInstance e : active) if (e.showIcon()) out.add(fx(e));
        // dobre na górze, potem po nazwie: kolejność nie skacze, gdy czas ucieka
        out.sort(Comparator.comparing((Fx f) -> !f.good()).thenComparing(Fx::name));
        return out;
    }

    private static List<Fx> sampleFx() {
        if (sampleFx == null) {
            sampleFx = List.of(fx(new MobEffectInstance(MobEffects.REGENERATION, 140, 1)), fx(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 20 * 402)),
                    fx(new MobEffectInstance(MobEffects.ABSORPTION, 20 * 96, 3)));
        }
        return sampleFx;
    }

    private static float cellW(MenuConfig c, List<Fx> l) {
        float w = width("00:00", 0.68f);
        for (Fx f : l) w = Math.max(w, Math.max(c.fxNames ? width(f.name(), 0.7f) : 0, width(f.time(), 0.68f) - 3));
        return 18 + 5 + w;
    }

    private static final float FX_H = 21;

    private static float[] fxSize(MenuConfig c, List<Fx> l) {
        float w = cellW(c, l);
        return c.fxLayout == 0 ? new float[]{w + 12, l.size() * FX_H + 5} : new float[]{l.size() * (w + 8) + 4, FX_H + 5};
    }

    private static void effects(GuiGraphics g, MenuConfig c, List<Fx> l, boolean right) {
        float cw = cellW(c, l);
        float[] s = fxSize(c, l);
        if (c.fxBg) plate(g, s[0], s[1], 9);
        boolean flip = right && c.fxLayout == 0;
        for (int i = 0; i < l.size(); i++) {
            Fx f = l.get(i);
            float x = 6 + (c.fxLayout == 0 ? 0 : i * (cw + 8)), y = 4 + (c.fxLayout == 0 ? i * FX_H : 0);
            boolean ending = f.ticks() >= 0 && f.ticks() < 200;
            float pulse = ending && c.fxBlink ? 0.62f + 0.38f * (float) Math.cos(System.currentTimeMillis() % 700 / 700.0 * Math.PI * 2) : 1;
            G2.effect(g, f.effect(), Math.round(flip ? x + cw - 18 : x), Math.round(y), 18, a(Draw.alpha(0xFFFFFFFF, pulse)));
            float tx = flip ? x + cw - 23 : x + 23;
            int al = flip ? 1 : -1, tc = ending ? Ui.RED : c.fxNames ? Ui.T2 : Ui.T1;
            if (c.fxNames) text(g, f.name(), tx, y + 2, 0.7f, al, f.good() ? Ui.T1 : 0xFFFCA5A5);
            text(g, f.time(), tx, y + (c.fxNames ? 10.5f : 6), 0.68f, al, Draw.alpha(tc, pulse));
        }
    }

    // ── Liczniki przedmiotów ──

    record Kind(String id, ItemStack icon, Predicate<ItemStack> test) {
    }

    record Count(Kind kind, int n) {
    }

    private static List<Kind> kinds;
    private static List<Count> counts = List.of();

    private static Kind kind(String id, Item... items) {
        return new Kind(id, new ItemStack(items[0]), s -> {
            for (Item i : items) if (s.is(i)) return true;
            return false;
        });
    }

    private static boolean heals(ItemStack s) {
        if (!s.is(Items.SPLASH_POTION)) return false;
        PotionContents p = s.get(DataComponents.POTION_CONTENTS);
        return p != null && (p.is(Potions.HEALING) || p.is(Potions.STRONG_HEALING));
    }

    /** Wszystko, co można policzyć (tworzone dopiero, gdy potrzebne). */
    static List<Kind> kinds() {
        if (kinds == null) {
            kinds = List.of(kind("totem", Items.TOTEM_OF_UNDYING), kind("pearl", Items.ENDER_PEARL), kind("gapple", Items.GOLDEN_APPLE),
                    kind("egapple", Items.ENCHANTED_GOLDEN_APPLE), new Kind("heal", PotionContents.createItemStack(Items.SPLASH_POTION, Potions.STRONG_HEALING), HudPack::heals),
                    kind("arrow", Items.ARROW, Items.TIPPED_ARROW, Items.SPECTRAL_ARROW), kind("xp", Items.EXPERIENCE_BOTTLE), kind("crystal", Items.END_CRYSTAL),
                    kind("obsidian", Items.OBSIDIAN), kind("cobweb", Items.COBWEB), kind("wind", Items.WIND_CHARGE), kind("carrot", Items.GOLDEN_CARROT));
        }
        return kinds;
    }

    private static List<Count> readCounts(Minecraft mc, MenuConfig c) {
        if (c.countItems.isEmpty()) return List.of();
        List<Kind> want = new ArrayList<>();
        for (Kind k : kinds()) if (c.countItems.contains(k.id())) want.add(k);
        int[] n = new int[want.size()];
        var inv = mc.player.getInventory();
        for (int i = 0, size = inv.getContainerSize(); i < size; i++) {
            ItemStack s = inv.getItem(i);
            if (s.isEmpty()) continue;
            for (int j = 0; j < n.length; j++) {
                if (want.get(j).test().test(s)) {
                    n[j] += s.getCount();
                    break;
                }
            }
        }
        List<Count> out = new ArrayList<>();
        for (int j = 0; j < n.length; j++) if (n[j] > 0 || c.countZero) out.add(new Count(want.get(j), n[j]));
        return out;
    }

    private static List<Count> sampleCounts(MenuConfig c) {
        List<Count> out = new ArrayList<>();
        int[] n = {3, 14, 9, 1, 12, 87, 32, 24, 40, 6, 16, 28};
        for (int i = 0; i < n.length; i++) if (c.countItems.contains(kinds().get(i).id())) out.add(new Count(kinds().get(i), n[i]));
        return out;
    }

    private static float countW(List<Count> l) {
        float w = width("00", 0.8f);
        for (Count x : l) w = Math.max(w, width(String.valueOf(x.n()), 0.8f));
        return 16 + 3 + w;
    }

    private static float[] countSize(MenuConfig c, List<Count> l) {
        if (l.isEmpty()) return new float[]{0, 0};
        float w = countW(l);
        return c.countLayout == 0 ? new float[]{l.size() * (w + 7) + 3, 22} : new float[]{w + 10, l.size() * 18 + 6};
    }

    private static void counter(GuiGraphics g, Minecraft mc, MenuConfig c, List<Count> l) {
        if (l.isEmpty()) return;
        float w = countW(l);
        float[] s = countSize(c, l);
        if (c.countBg) plate(g, s[0], s[1], 9);
        for (int i = 0; i < l.size(); i++) {
            Count x = l.get(i);
            float px = 5 + (c.countLayout == 0 ? i * (w + 7) : 0), py = 3 + (c.countLayout == 0 ? 0 : i * 18);
            // przedmiotów nie da się rysować półprzezroczyście
            if (fade > 0.5f) g.renderItem(x.kind().icon(), Math.round(px), Math.round(py));
            text(g, String.valueOf(x.n()), px + 19, py + 4.6f, 0.8f, -1, x.n() == 0 ? Ui.RED : Ui.T1);
        }
    }
}
