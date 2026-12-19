package dev.nyx.client.ui;

import dev.nyx.client.compat.C;
import dev.nyx.client.compat.G2;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerSkin;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Menu Nyx pod prawym Shiftem – okno w stylu aplikacji (nie Minecrafta):
 * ciemne, przezroczyste szkło, pasek boczny z kategoriami, przełączniki i suwaki z płynnymi animacjami.
 */
public class NyxPanel extends dev.nyx.client.compat.NyxScreen {
    private static int lastTab;

    private final Screen parent;
    private final List<Hit> hits = new ArrayList<>();
    private final Map<String, float[]> hover = new HashMap<>();
    private final Map<String, Draw.Spring> springs = new HashMap<>();
    private final Draw.Spring openSpring = new Draw.Spring(0);
    private final Draw.Spring tabSpring;
    private Supplier<PlayerSkin> skin;
    private int tab = Math.max(0, Math.min(lastTab, TABS.length - 1));
    private float tabAnim = 1, dt = 1 / 60f, time;
    private long last = System.nanoTime();
    private boolean closing;
    private float offX, offY;
    private boolean draggingWin;
    private String dragSlider;
    private float sliderX0, sliderX1;
    private Consumer<Float> sliderSet;
    private float scroll, scrollTarget, scrollMax;
    /** Visuals: otwarty moduł (null = siatka), animacja przejścia, kategoria i moduł czekający na klawisz. */
    private String module, listening, cat = "all";
    private float modAnim = 1;
    private int modDir = 1;

    private record Hit(float x0, float y0, float x1, float y1, Runnable action) {
        boolean in(double x, double y) {
            return x >= x0 && x < x1 && y >= y0 && y < y1;
        }
    }

    private static final String[][] TABS = {
            {"hud", "icon_mods"},
            {"mods", "icon_sparkle"},
            {"cosmetics", "icon_star"},
            {"look", "icon_customize"},
            {"perf", "icon_bolt"},
            {"music", "icon_note"},
            {"about", "icon_settings"},
    };

    /** Test: która zakładka otworzy się przy następnym otwarciu. */
    public static void lastTab(int t) {
        lastTab = t;
    }

    public NyxPanel(Screen parent) {
        super(Component.literal("Nyx"));
        this.parent = parent;
        tabSpring = new Draw.Spring(lastTab);
    }

    @Override
    protected void init() {
        Minecraft mc = Minecraft.getInstance();
        skin = C.skin(mc);
        NowPlaying.start();
    }

    @Override
    public void tick() {
        if (parent != null) parent.tick();
    }

    private float hov(String key, boolean over) {
        float[] h = hover.computeIfAbsent(key, k -> new float[1]);
        h[0] = Draw.approach(h[0], over ? 1 : 0, 14, dt);
        return h[0];
    }

    private Draw.Spring spring(String key, float init) {
        return springs.computeIfAbsent(key, k -> new Draw.Spring(init));
    }

    private static boolean in(double mx, double my, float x0, float y0, float x1, float y1) {
        return mx >= x0 && mx < x1 && my >= y0 && my < y1;
    }

    private int accent() {
        return Theme.current().accent();
    }

    // ── tło: rozmyty świat (w grze) albo tapeta menu ──

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        long now = System.nanoTime();
        dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        time += dt;
        float o = openSpring.update(closing ? 0 : 1, dt, 170, 19);
        if (closing && o < 0.04f) {
            Minecraft.getInstance().setScreen(parent);
            return;
        }
        float a = Math.max(0, Math.min(1, o));
        if (parent != null) {
            parent.renderBackground(g, -1000, -1000, delta);
        }
        if (Minecraft.getInstance().level != null) {
            //#if MC >= 12111
            g.blurBeforeThisStratum();
            //#endif
        }
        g.fill(0, 0, width, height, Draw.alpha(0x66000000, a));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        hits.clear();
        float o = Math.max(0, openSpring.x);
        float a = Math.min(1, o);
        tabAnim = Math.min(1, tabAnim + dt * 4.5f);

        float W = Math.min(480, width - 30), H = Math.min(300, height - 24);
        float x0 = width / 2f - W / 2 + offX, y0 = height / 2f - H / 2 + offY + (1 - o) * 18;
        float x1 = x0 + W, y1 = y0 + H;
        // okno „wyskakuje” lekko ze skali 0.96 (sprężyna) – od środka
        float sc = 0.96f + 0.04f * o;
        G2.push(g);
        G2.translate(g, (x0 + x1) / 2, (y0 + y1) / 2);
        G2.scale(g, sc, sc);
        G2.translate(g, -(x0 + x1) / 2, -(y0 + y1) / 2);

        Draw.frost(g, x0, y0, x1, y1, 18, a, 0x9A0B0B0F);
        float sw = 118;
        // pasek boczny
        Draw.rect(g, x0, y0, x0 + sw, y1, 18, Draw.alpha(0x22000000, a));
        Draw.rect(g, x0 + sw, y0 + 14, x0 + sw + 0.5f, y1 - 14, 0, Draw.alpha(0x14FFFFFF, a));
        Draw.rect(g, x0 + 14, y0 + 17, x0 + 20, y0 + 23, 3, Draw.alpha(accent(), a));
        Draw.string(g, Draw.text("Nyx", Draw.BOLD), x0 + 25, y0 + 15, 1.2f, -1, Draw.alpha(0xFFFFFFFF, a));
        Draw.string(g, Draw.text("Client", Draw.REGULAR), x0 + 25 + Draw.width(Draw.text("Nyx", Draw.BOLD), 1.2f) + 4, y0 + 17.5f, 0.75f, -1,
                Draw.alpha(0x77FFFFFF, a));
        // przesuwanie okna za nagłówek
        hits.add(new Hit(x0, y0, x0 + sw, y0 + 34, () -> draggingWin = true));

        float ty = y0 + 44, th = 24;
        float sel = tabSpring.update(tab, dt, 260, 22);
        Draw.rect(g, x0 + 8, ty + sel * (th + 3), x0 + sw - 8, ty + sel * (th + 3) + th, 9, Draw.alpha(0x1CFFFFFF, a));
        Draw.rect(g, x0 + 8, ty + sel * (th + 3) + 7, x0 + 10, ty + sel * (th + 3) + th - 7, 1, Draw.alpha(accent(), a));
        for (int i = 0; i < TABS.length; i++) {
            float yy = ty + i * (th + 3);
            boolean over = in(mouseX, mouseY, x0 + 8, yy, x0 + sw - 8, yy + th);
            float h = hov("tab" + i, over && i != tab);
            if (h > 0.01f) Draw.rect(g, x0 + 8, yy, x0 + sw - 8, yy + th, 9, Draw.alpha(0x0CFFFFFF, a * h));
            boolean on = i == tab;
            Draw.image(g, Draw.tex(TABS[i][1]), x0 + 18, yy + 7.5f, 9, 9, 128, 128, Draw.alpha(on ? 0xFFFFFFFF : 0x99FFFFFF, a));
            Draw.string(g, Draw.text(Component.translatable("nyx.panel.tab." + TABS[i][0]), Draw.SEMIBOLD), x0 + 33, yy + 8.5f, 0.82f, -1,
                    Draw.alpha(on ? 0xFFFFFFFF : 0x99FFFFFF, a));
            final int idx = i;
            hits.add(new Hit(x0 + 8, yy, x0 + sw - 8, yy + th, () -> {
                if (tab != idx) {
                    tab = lastTab = idx;
                    tabAnim = 0;
                    module = null;
                    listening = null;
                    scroll = scrollTarget = 0;
                }
            }));
        }
        // gracz na dole paska
        String name = Minecraft.getInstance().getUser().getName();
        PlayerFaceRenderer.draw(g, skin.get(), Math.round(x0 + 14), Math.round(y1 - 26), 12, Draw.alpha(0xFFFFFFFF, a));
        Draw.string(g, clipText(name, Draw.SEMIBOLD, 0.8f, sw - 46), x0 + 32, y1 - 23, 0.8f, -1, Draw.alpha(0xD0FFFFFF, a));

        // zamknij
        float cx = x1 - 16, cy = y0 + 16;
        boolean overClose = in(mouseX, mouseY, cx - 8, cy - 8, cx + 8, cy + 8);
        float hc = hov("close", overClose);
        Draw.rect(g, cx - 8, cy - 8, cx + 8, cy + 8, 8, Draw.alpha(0x12FFFFFF + ((int) (hc * 0x20) << 24), a));
        Draw.image(g, Draw.tex("icon_close"), cx - 3.5f, cy - 3.5f, 7, 7, 128, 128, Draw.alpha(0xDDFFFFFF, a));
        hits.add(new Hit(cx - 8, cy - 8, cx + 8, cy + 8, this::onClose));

        // treść zakładki: wjeżdża z prawej
        float ta = Draw.ease(tabAnim);
        float cx0 = x0 + sw + 18 + (1 - ta) * 12, cy0 = y0 + 16, cx1 = x1 - 18;
        float ca = a * ta;
        Draw.string(g, Draw.text(Component.translatable("nyx.panel.tab." + TABS[tab][0]), Draw.BOLD), cx0, cy0, 1.25f, -1, Draw.alpha(0xFFFFFFFF, ca));
        Draw.string(g, Draw.text(Component.translatable("nyx.panel.sub." + TABS[tab][0]), Draw.REGULAR), cx0, cy0 + 14, 0.72f, -1,
                Draw.alpha(0x77FFFFFF, ca));
        float top = cy0 + 32, bottom = y1 - 12;
        g.enableScissor(Math.round(x0 + sw + 1), Math.round(top - 2), Math.round(x1), Math.round(bottom));
        scroll = Draw.approach(scroll, scrollTarget, 16, dt);
        float end = switch (TABS[tab][0]) {
            case "hud" -> hudTab(g, cx0, top - scroll, cx1, ca, mouseX, mouseY, top, bottom);
            case "mods" -> visualsTab(g, cx0, top - scroll, cx1, ca, mouseX, mouseY, top, bottom, null);
            case "cosmetics" -> visualsTab(g, cx0, top - scroll, cx1, ca, mouseX, mouseY, top, bottom, "cosmetics");
            case "look" -> lookTab(g, cx0, top - scroll, cx1, ca, mouseX, mouseY, top, bottom);
            case "perf" -> perfTab(g, cx0, top - scroll, cx1, ca, mouseX, mouseY, top, bottom);
            case "music" -> musicTab(g, cx0, top - scroll, cx1, ca, mouseX, mouseY, top, bottom);
            default -> aboutTab(g, cx0, top - scroll, ca);
        };
        g.disableScissor();
        scrollMax = Math.max(0, end + scroll - bottom);
        G2.pop(g);
        Draw.clearScene();
    }

    // ── elementy ──

    private float toggle(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom,
                         String key, boolean value, Consumer<Boolean> set) {
        float rh = 30;
        boolean vis = in(mx, my, x0 - 6, Math.max(y, top), x1 + 6, Math.min(y + rh, bottom));
        float h = hov("row" + key, vis);
        if (h > 0.01f) Draw.rect(g, x0 - 6, y, x1 + 6, y + rh, 9, Draw.alpha(0x0CFFFFFF, a * h));
        Draw.string(g, Draw.text(Component.translatable("nyx.panel." + key), Draw.SEMIBOLD), x0, y + 6, 0.85f, -1, Draw.alpha(0xFFFFFFFF, a));
        Draw.string(g, Draw.text(Component.translatable("nyx.panel." + key + ".desc"), Draw.REGULAR), x0, y + 17, 0.68f, -1,
                Draw.alpha(0x77FFFFFF, a));
        // przełącznik
        float tw = 24, tH = 13, tx = x1 - tw, ty = y + rh / 2 - tH / 2;
        float k = Math.max(0, Math.min(1, spring("sw" + key, value ? 1 : 0).update(value ? 1 : 0, dt, 300, 20)));
        int off = 0x30FFFFFF, on = accent();
        Draw.rect(g, tx, ty, tx + tw, ty + tH, tH / 2, Draw.alpha(off, a * (1 - k)));
        Draw.rect(g, tx, ty, tx + tw, ty + tH, tH / 2, Draw.alpha(on, a * k));
        float kx = tx + 2 + (tw - tH) * spring("swk" + key, value ? 1 : 0).update(value ? 1 : 0, dt, 260, 15);
        Draw.shadow(g, kx, ty + 2, kx + tH - 4, ty + tH - 2, (tH - 4) / 2, 2, Draw.alpha(0x50000000, a));
        Draw.rect(g, kx, ty + 2, kx + tH - 4, ty + tH - 2, (tH - 4) / 2, Draw.alpha(0xFFFFFFFF, a));
        if (vis) hits.add(new Hit(x0 - 6, y, x1 + 6, y + rh, () -> {
            set.accept(!value);
            MenuConfig.save();
        }));
        return y + rh + 2;
    }

    private float slider(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom,
                         String key, float value, Consumer<Float> set) {
        return slider(g, x0, y, x1, a, mx, my, top, bottom, key, value, Math.round(value * 100) + "%", set);
    }

    private float slider(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom,
                         String key, float value, String shownValue, Consumer<Float> set) {
        float rh = 34;
        Draw.string(g, Draw.text(Component.translatable("nyx.panel." + key), Draw.SEMIBOLD), x0, y + 6, 0.85f, -1, Draw.alpha(0xFFFFFFFF, a));
        Draw.string(g, Draw.text(shownValue, Draw.SEMIBOLD), x1, y + 6, 0.8f, 1, Draw.alpha(0xAAFFFFFF, a));
        float sx0 = x0, sx1 = x1, sy = y + 22;
        float shown = spring("sl" + key, value).update(value, dt, 400, 30);
        Draw.rect(g, sx0, sy, sx1, sy + 3, 1.5f, Draw.alpha(0x26FFFFFF, a));
        Draw.rect(g, sx0, sy, sx0 + (sx1 - sx0) * shown, sy + 3, 1.5f, Draw.alpha(accent(), a));
        float kx = sx0 + (sx1 - sx0) * shown;
        boolean over = in(mx, my, sx0 - 4, sy - 6, sx1 + 4, sy + 9) && my >= top && my < bottom;
        float kr = 4.5f + hov("knob" + key, over || key.equals(dragSlider)) * 1.2f;
        Draw.shadow(g, kx - kr, sy + 1.5f - kr, kx + kr, sy + 1.5f + kr, kr, 3, Draw.alpha(0x60000000, a));
        Draw.rect(g, kx - kr, sy + 1.5f - kr, kx + kr, sy + 1.5f + kr, kr, Draw.alpha(0xFFFFFFFF, a));
        if (over) hits.add(new Hit(sx0 - 4, sy - 6, sx1 + 4, sy + 9, () -> {
            dragSlider = key;
            sliderX0 = sx0;
            sliderX1 = sx1;
            sliderSet = set;
        }));
        return y + rh + 4;
    }

    /** Przełącznik segmentowy: tytuł i opcje z przesuwaną pigułką. */
    private float choice(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom,
                         String key, String[] options, int value, java.util.function.IntConsumer set) {
        Draw.string(g, Draw.text(Component.translatable("nyx.panel." + key), Draw.SEMIBOLD), x0, y + 6, 0.85f, -1, Draw.alpha(0xFFFFFFFF, a));
        float sy = y + 19, sh = 17, n = options.length, segW = (x1 - x0) / n;
        Draw.rect(g, x0, sy, x1, sy + sh, 8.5f, Draw.alpha(0x14FFFFFF, a));
        float sel = spring("ch" + key, value).update(value, dt, 320, 26);
        Draw.shadow(g, x0 + 2 + sel * segW, sy + 2, x0 + (sel + 1) * segW - 2, sy + sh - 2, 6.5f, 2, Draw.alpha(0x40000000, a));
        Draw.rect(g, x0 + 2 + sel * segW, sy + 2, x0 + (sel + 1) * segW - 2, sy + sh - 2, 6.5f, Draw.alpha(0x30FFFFFF, a));
        for (int i = 0; i < n; i++) {
            float sx = x0 + i * segW;
            boolean over = in(mx, my, sx, sy, sx + segW, sy + sh) && my >= top && my < bottom;
            float h = hov("chh" + key + i, over && i != value);
            int col = i == value ? 0xFFFFFFFF : Draw.lerpColor(0x88FFFFFF, 0xDDFFFFFF, h);
            Component label = clipText(Component.translatable("nyx.panel." + options[i]).getString(), Draw.SEMIBOLD, 0.68f, segW - 6);
            Draw.string(g, label, sx + segW / 2, sy + 5.5f, 0.68f, 0, Draw.alpha(col, a));
            final int idx = i;
            if (over) hits.add(new Hit(sx, sy, sx + segW, sy + sh, () -> {
                set.accept(idx);
                MenuConfig.save();
            }));
        }
        return y + 42;
    }

    private static final int[] SWATCHES = {0xFFFFFFFF, 0xFFD4D4D8, 0xFF9CA3AF, 0xFFF472B6, 0xFFC084FC, 0xFF818CF8,
            0xFF7DD3FC, 0xFF5EEAD4, 0xFF86EFAC, 0xFFFDE047, 0xFFFB923C, 0xFFF87171};

    /** Rząd próbek kolorów. */
    private static final int[] DARK_SWATCHES = {0xFF000000, 0xFF1F2937, 0xFF374151, 0xFFFFFFFF, 0xFF831843, 0xFF581C87,
            0xFF1E3A8A, 0xFF164E63, 0xFF14532D, 0xFF713F12, 0xFF7C2D12, 0xFF7F1D1D};

    private float swatches(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom,
                           String key, int value, java.util.function.IntConsumer set) {
        return swatches(g, x0, y, x1, a, mx, my, top, bottom, key, value, set, SWATCHES);
    }

    private float swatches(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom,
                           String key, int value, java.util.function.IntConsumer set, int[] SWATCHES) {
        Draw.string(g, Draw.text(Component.translatable("nyx.panel." + key), Draw.SEMIBOLD), x0, y + 6, 0.85f, -1, Draw.alpha(0xFFFFFFFF, a));
        float r = 6.5f, gap = ((x1 - x0) - SWATCHES.length * r * 2) / (SWATCHES.length - 1), cy = y + 27;
        for (int i = 0; i < SWATCHES.length; i++) {
            int col = SWATCHES[i];
            float cx = x0 + r + i * (r * 2 + gap);
            boolean over = in(mx, my, cx - r - 2, cy - r - 2, cx + r + 2, cy + r + 2) && my >= top && my < bottom;
            boolean sel = (value & 0xFFFFFF) == (col & 0xFFFFFF);
            float h = hov("sw" + key + i, over);
            float pop = spring("swp" + key + i, sel ? 1 : 0).update(sel ? 1 : 0, dt, 260, 14);
            float rr = r + h * 1.2f;
            if (pop > 0.01f) {
                float ring = rr + 2.5f * pop;
                Draw.rect(g, cx - ring, cy - ring, cx + ring, cy + ring, ring, Draw.alpha(0xFFFFFFFF, a * Math.min(1, pop)));
                Draw.rect(g, cx - rr - 1, cy - rr - 1, cx + rr + 1, cy + rr + 1, rr + 1, Draw.alpha(0xFF0B0B0F, a * Math.min(1, pop)));
            }
            Draw.rect(g, cx - rr, cy - rr, cx + rr, cy + rr, rr, Draw.alpha(col, a));
            if (over) hits.add(new Hit(cx - r - 2, cy - r - 2, cx + r + 2, cy + r + 2, () -> {
                set.accept(col);
                MenuConfig.save();
            }));
        }
        return y + 40;
    }

    private float section(GuiGraphics g, float x0, float y, float a, String key) {
        Draw.string(g, Draw.text(Component.translatable("nyx.panel.section." + key), Draw.SEMIBOLD), x0, y + 4, 0.7f, -1,
                Draw.alpha(Draw.withAlpha(accent(), 0xFF), a));
        return y + 16;
    }

    // ── zakładki ──

    private float hudTab(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        if (Minecraft.getInstance().level != null) {
            // duży przycisk: edytor układu HUD
            float bh = 38;
            boolean over = in(mx, my, x0, y, x1, y + bh) && my >= top && my < bottom;
            float h = hov("hudEdit", over);
            Draw.rect(g, x0, y - h, x1, y + bh - h, 12, Draw.alpha(Draw.lerpColor(0x14FFFFFF, Draw.withAlpha(accent(), 0x2E), h), a));
            float ir = 11, icx = x0 + 10 + ir, icy = y + bh / 2 - h;
            Draw.rect(g, icx - ir, icy - ir, icx + ir, icy + ir, ir, Draw.alpha(accent() | 0xFF000000, a));
            Draw.image(g, Draw.tex("icon_customize"), icx - 6, icy - 6, 12, 12, 128, 128, Draw.alpha(0xFF0B0B0F, a));
            Draw.string(g, Draw.text(Component.translatable("nyx.hudEditor"), Draw.SEMIBOLD), icx + ir + 10, y + 9 - h, 0.88f, -1, Draw.alpha(0xFFFFFFFF, a));
            Draw.string(g, Draw.text(Component.translatable("nyx.hudEditor.desc"), Draw.REGULAR), icx + ir + 10, y + 21 - h, 0.64f, -1,
                    Draw.alpha(0x88FFFFFF, a));
            Draw.string(g, Draw.text("›", Draw.BOLD), x1 - 14 + h * 2, y + bh / 2 - 5 - h, 1.2f, 0, Draw.alpha(0x88FFFFFF, a));
            if (over) hits.add(new Hit(x0, y, x1, y + bh, () -> Minecraft.getInstance().setScreen(new HudEditor(this))));
            y += bh + 10;
        }
        y = section(g, x0, y, a, "island");
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "island", c.island, v -> c.island = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "islandMusic", c.islandMusic, v -> c.islandMusic = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "islandOpacity", (c.islandOpacity - 0.1f) / 0.9f,
                Math.round(c.islandOpacity * 100) + "%", v -> c.islandOpacity = 0.1f + v * 0.9f);
        y = section(g, x0, y + 4, a, "stats");
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "stats", c.stats, v -> c.stats = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "coords", c.coords, v -> c.coords = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "fps", c.fps, v -> c.fps = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "bps", c.bps, v -> c.bps = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "ping", c.ping, v -> c.ping = v);
        y = section(g, x0, y + 4, a, "armorHud");
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "armorHud", c.armorHud, v -> c.armorHud = v);
        if (c.armorHud) {
            y = choice(g, x0, y, x1, a, mx, my, top, bottom, "armorLayout", new String[]{"armorLayout.vertical", "armorLayout.horizontal"},
                    c.armorLayout, v -> c.armorLayout = v);
            y = choice(g, x0, y, x1, a, mx, my, top, bottom, "armorDurability",
                    new String[]{"armorDurability.percent", "armorDurability.number", "armorDurability.bar"}, c.armorDurability, v -> c.armorDurability = v);
            y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "armorHands", c.armorHands, v -> c.armorHands = v);
        }
        y = section(g, x0, y + 4, a, "invHud");
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "invHud", c.invHud, v -> c.invHud = v);
        if (c.invHud) y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "invBg", c.invBg, v -> c.invBg = v);
        return y;
    }

    // ── Visuals: moduły ──

    private float visualsTab(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom, String forced) {
        modAnim = Math.min(1, modAnim + dt * 5);
        float e = Draw.ease(modAnim);
        float off = (1 - e) * 16 * modDir;
        float ma = a * e;
        if (module == null) return moduleGrid(g, x0 + off, y, x1 + off, ma, mx, my, top, bottom, forced);
        return modulePage(g, x0 + off, y, x1 + off, ma, mx, my, top, bottom);
    }

    private void openModule(String id) {
        module = id;
        modAnim = 0;
        modDir = id == null ? -1 : 1;
        scroll = scrollTarget = 0;
        listening = null;
    }

    private static final String[] CATS = {"all", "world", "player", "ui"};

    private float moduleGrid(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom, String forced) {
        if (forced != null) return cosmeticsGrid(g, x0, y, x1, a, mx, my, top, bottom);
        // zakładki kategorii z przesuwaną pigułką
        float cx = x0, chH = 17;
        float[] xs = new float[CATS.length + 1], tw = new float[CATS.length];
        float sum = 0;
        for (int i = 0; i < CATS.length; i++) sum += tw[i] = Draw.width(Draw.text(Component.translatable("nyx.module.cat." + CATS[i]), Draw.SEMIBOLD), 0.72f);
        // wąskie okno: mniejsze odstępy, żeby wszystkie kategorie zmieściły się w jednym rzędzie
        float pad = Math.max(8, Math.min(18, (x1 - x0 - sum) / CATS.length - 4));
        for (int i = 0; i < CATS.length; i++) {
            xs[i] = cx;
            cx += tw[i] + pad + 4;
        }
        xs[CATS.length] = cx;
        int sel = Math.max(0, java.util.Arrays.asList(CATS).indexOf(cat));
        float sx = spring("catx", xs[sel]).update(xs[sel], dt, 300, 26);
        float sw = spring("catw", xs[sel + 1] - xs[sel] - 4).update(xs[sel + 1] - xs[sel] - 4, dt, 300, 26);
        Draw.rect(g, sx, y, sx + sw, y + chH, chH / 2, Draw.alpha(0x26FFFFFF, a));
        for (int i = 0; i < CATS.length; i++) {
            float w = xs[i + 1] - xs[i] - 4;
            boolean over = in(mx, my, xs[i], y, xs[i] + w, y + chH) && my >= top && my < bottom;
            float h = hov("cat" + i, over && i != sel);
            if (h > 0.01f) Draw.rect(g, xs[i], y, xs[i] + w, y + chH, chH / 2, Draw.alpha(0x10FFFFFF, a * h));
            Draw.string(g, Draw.text(Component.translatable("nyx.module.cat." + CATS[i]), Draw.SEMIBOLD), xs[i] + w / 2, y + 5.5f, 0.72f, 0,
                    Draw.alpha(i == sel ? 0xFFFFFFFF : 0x88FFFFFF, a));
            final String c = CATS[i];
            if (over) hits.add(new Hit(xs[i], y, xs[i] + w, y + chH, () -> cat = c));
        }
        y += chH + 10;

        // „Wszystkie”: grupy według kategorii z nagłówkiem; w każdej grupie alfabetycznie
        int idx = 0;
        for (int ci = 1; ci < CATS.length; ci++) {
            if (!cat.equals("all") && !cat.equals(CATS[ci])) continue;
            List<Modules.Module> list = new ArrayList<>();
            for (Modules.Module m : Modules.ALL) if (m.category().equals(CATS[ci])) list.add(m);
            if (list.isEmpty()) continue;
            list.sort(java.util.Comparator.comparing(m -> m.name().getString().toLowerCase(java.util.Locale.ROOT)));
            if (cat.equals("all")) y = groupHeader(g, x0, y, x1, a, CATS[ci], list);
            y = cards(g, list, x0, y, x1, a, mx, my, top, bottom, idx) + 6;
            idx += list.size();
        }
        return y;
    }

    /** Nagłówek grupy modów: nazwa kategorii, ile włączonych, linia. */
    private float groupHeader(GuiGraphics g, float x0, float y, float x1, float a, String category, List<Modules.Module> list) {
        int on = 0;
        for (Modules.Module m : list) if (m.enabled()) on++;
        String name = Component.translatable("nyx.module.cat." + category).getString().toUpperCase(java.util.Locale.ROOT);
        float nw = Draw.width(Draw.text(name, Draw.BOLD), 0.66f);
        Draw.string(g, Draw.text(name, Draw.BOLD), x0 + 2, y + 4, 0.66f, -1, Draw.alpha(Draw.withAlpha(accent(), 0xFF), a));
        String cnt = on + " / " + list.size();
        float cw = Draw.width(Draw.text(cnt, Draw.SEMIBOLD), 0.62f);
        Draw.rect(g, x1 - cw - 12, y + 1, x1, y + 13, 6, Draw.alpha(on > 0 ? Draw.withAlpha(accent(), 0x40) : 0x14FFFFFF, a));
        Draw.string(g, Draw.text(cnt, Draw.SEMIBOLD), x1 - cw / 2 - 6, y + 4.2f, 0.62f, 0, Draw.alpha(on > 0 ? 0xFFFFFFFF : 0x88FFFFFF, a));
        Draw.rect(g, x0 + nw + 10, y + 7, x1 - cw - 20, y + 8, 0, Draw.alpha(0x14FFFFFF, a));
        return y + 20;
    }

    /** Kosmetyki: duże karty modeli 3D z podglądem, pod nimi peleryny i animacje. */
    private float cosmeticsGrid(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        //#if MC >= 12111
        y = section(g, x0, y, a, "models");
        float gap = 8, cw = (x1 - x0 - gap) / 2, ch = 150;
        previewCard(g, Modules.get("knives"), Knives.preview(160, time), 160, 160, x0, y, x0 + cw, y + ch, a, mx, my, top, bottom, 0, Knives.SOON);
        previewCard(g, Modules.get("wings"), Wings.preview(time), 200, 140, x0 + cw + gap, y, x1, y + ch, a, mx, my, top, bottom, 1, false);
        y += ch + gap + 6;
        //#endif
        y = section(g, x0, y, a, "capesAnims");
        List<Modules.Module> rest = new ArrayList<>();
        for (Modules.Module m : Modules.ALL) {
            if (m.category().equals("cosmetics") && !m.id().equals("knives") && !m.id().equals("wings")) rest.add(m);
        }
        return cards(g, rest, x0, y, x1, a, mx, my, top, bottom);
    }

    private void previewCard(GuiGraphics g, Modules.Module m, net.minecraft.resources.Identifier img, int iw, int ih, float x0, float y0, float x1,
                             float y1, float a, int mx, int my, float top, float bottom, int idx, boolean soon) {
        if (m == null) return;
        if (soon) {
            // karta „Wkrótce”: przygaszony podgląd, bez przełącznika i bez strony ustawień
            float pop = Draw.ease(Math.min(1, modAnim * 1.6f - idx * 0.12f + 0.2f));
            Draw.rect(g, x0, y0, x1, y1, 14, Draw.alpha(0x0CFFFFFF, a * pop));
            float ph = y1 - y0 - 44, pw = ph * iw / (float) ih;
            if (pw > x1 - x0 - 16) {
                pw = x1 - x0 - 16;
                ph = pw * ih / (float) iw;
            }
            Draw.image(g, img, (x0 + x1) / 2 - pw / 2, y0 + 6, pw, ph, iw, ih, Draw.alpha(0x66FFFFFF, a * pop));
            Component badge = Draw.text(Component.translatable("nyx.panel.soon"), Draw.BOLD);
            float bw = Draw.width(badge, 0.7f) + 16;
            Draw.rect(g, x1 - 10 - bw, y1 - 34, x1 - 10, y1 - 20, 7, Draw.alpha(Draw.withAlpha(accent(), 0x99), a * pop));
            Draw.string(g, badge, x1 - 10 - bw / 2, y1 - 30.5f, 0.7f, 0, Draw.alpha(0xFFFFFFFF, a * pop));
            Draw.string(g, clipText(m.name().getString(), Draw.SEMIBOLD, 0.9f, x1 - x0 - bw - 30), x0 + 10, y1 - 34, 0.9f, -1,
                    Draw.alpha(0xAAFFFFFF, a * pop));
            Draw.string(g, clipText(Component.translatable("nyx.module." + m.id() + ".desc").getString(), Draw.REGULAR, 0.62f, x1 - x0 - 20),
                    x0 + 10, y1 - 18, 0.62f, -1, Draw.alpha(0x55FFFFFF, a * pop));
            return;
        }
        String id = m.id();
        boolean on = m.enabled();
        boolean over = in(mx, my, x0, y0, x1, y1) && my >= top && my < bottom;
        float hv = hov("pc" + id, over);
        float onk = Math.max(0, Math.min(1, spring("mon" + id, on ? 1 : 0).update(on ? 1 : 0, dt, 240, 22)));
        float pop = Draw.ease(Math.min(1, modAnim * 1.6f - idx * 0.12f + 0.2f));
        float lift = hv * 2 + (1 - pop) * 8;
        y0 -= lift;
        y1 -= lift;
        int accent = accent();
        if (onk > 0.01f) Draw.shadow(g, x0, y0, x1, y1, 14, 7, Draw.alpha(Draw.withAlpha(accent, 0x55), a * onk * pop));
        Draw.rect(g, x0, y0, x1, y1, 14, Draw.alpha(Draw.lerpColor(0x12FFFFFF, Draw.withAlpha(accent, 0x22), onk * 0.8f), a * pop));
        if (hv > 0.01f) Draw.rect(g, x0, y0, x1, y1, 14, Draw.alpha(0x0AFFFFFF, a * hv * pop));
        // podgląd 3D
        float ph = y1 - y0 - 44, pw = ph * iw / (float) ih;
        if (pw > x1 - x0 - 16) {
            pw = x1 - x0 - 16;
            ph = pw * ih / (float) iw;
        }
        Draw.image(g, img, (x0 + x1) / 2 - pw / 2, y0 + 6, pw, ph, iw, ih, Draw.alpha(0xFFFFFFFF, a * pop));
        float tw = 24, tH = 13, tx = x1 - 10 - tw, ty = y1 - 32;
        drawSwitch(g, tx, ty, tw, tH, on, "msw" + id, a * pop);
        Draw.string(g, clipText(m.name().getString(), Draw.SEMIBOLD, 0.9f, x1 - x0 - 50), x0 + 10, y1 - 34, 0.9f, -1, Draw.alpha(0xFFFFFFFF, a * pop));
        Draw.string(g, clipText(Component.translatable("nyx.module." + id + ".desc").getString(), Draw.REGULAR, 0.62f, x1 - x0 - 20),
                x0 + 10, y1 - 18, 0.62f, -1, Draw.alpha(0x77FFFFFF, a * pop));
        if (over) {
            hits.add(new Hit(x0, y0, x1, y1, () -> openModule(id)));
            hits.add(new Hit(tx - 4, ty - 4, tx + tw + 4, ty + tH + 4, () -> Modules.toggle(m)));
        }
    }

    /** Siatka „pigułek” do wyboru (modele, skórki); opcjonalna kropka koloru przy każdej. */
    private float chips(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom, String key, String[] options,
                        int value, int cols, int[] dots, java.util.function.IntConsumer set) {
        Draw.string(g, Draw.text(Component.translatable("nyx.panel." + key), Draw.SEMIBOLD), x0, y + 6, 0.85f, -1, Draw.alpha(0xFFFFFFFF, a));
        y += 19;
        float gap = 5, w = (x1 - x0 - gap * (cols - 1)) / cols, h = 18;
        for (int i = 0; i < options.length; i++) {
            float cx = x0 + (i % cols) * (w + gap), cy = y + (i / cols) * (h + gap);
            boolean over = in(mx, my, cx, cy, cx + w, cy + h) && my >= top && my < bottom;
            float hv = hov("chip" + key + i, over);
            boolean sel = i == value;
            int bg = sel ? Draw.withAlpha(accent(), 0x55) : 0x12FFFFFF + ((int) (hv * 0x12) << 24);
            Draw.rect(g, cx, cy, cx + w, cy + h, 9, Draw.alpha(bg, a));
            float tx = cx + w / 2;
            Component t = Draw.text(Component.translatable("nyx.panel." + options[i]), Draw.SEMIBOLD);
            if (dots != null) {
                Draw.rect(g, cx + 6, cy + 5, cx + 14, cy + 13, 4, Draw.alpha(dots[i], a));
                tx += 5;
            }
            Draw.string(g, t, tx, cy + 5.5f, 0.68f, 0, Draw.alpha(sel ? 0xFFFFFFFF : 0xBBFFFFFF, a));
            final int v = i;
            if (over) hits.add(new Hit(cx, cy, cx + w, cy + h, () -> {
                set.accept(v);
                MenuConfig.save();
            }));
        }
        return y + ((options.length + cols - 1) / cols) * (h + gap) + 4;
    }

    private float bigPreview(GuiGraphics g, net.minecraft.resources.Identifier img, int iw, int ih, float x0, float y, float x1, float a) {
        float h = 150, w = h * iw / ih;
        Draw.rect(g, x0, y, x1, y + h + 8, 14, Draw.alpha(0x10FFFFFF, a));
        Draw.image(g, img, (x0 + x1) / 2 - w / 2, y + 4, w, h, iw, ih, Draw.alpha(0xFFFFFFFF, a));
        return y + h + 16;
    }

    //#if MC >= 12111
    private float knifeSettings(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        y = bigPreview(g, Knives.preview(160, time), 160, 160, x0, y, x1, a);
        float bx = x0;
        float y2 = button(g, bx, y, a, mx, my, top, bottom, "nyx.panel.kn.inspect", Knives::inspect);
        Component t = Draw.text(Component.translatable("nyx.panel.kn.inspect"), Draw.SEMIBOLD);
        button(g, bx + Draw.width(t, 0.75f) + 32, y, a, mx, my, top, bottom, "nyx.panel.kn.equip", Knives::previewEquip);
        y = y2 + 6;
        y = chips(g, x0, y, x1, a, mx, my, top, bottom, "knModel", keys("knModel", Knives.MODELS), c.knModel, 3, null, v -> c.knModel = v);
        int[] dots = new int[Knives.SKINS.length];
        for (int i = 0; i < dots.length; i++) dots[i] = Knives.skinColor(i);
        y = chips(g, x0, y, x1, a, mx, my, top, bottom, "knSkin", keys("knSkin", Knives.SKINS), c.knSkin, 3, dots, v -> c.knSkin = v);
        if (c.knSkin == Knives.SKINS.length - 1) {
            y = swatches(g, x0, y, x1, a, mx, my, top, bottom, "knColor", c.knColor, v -> c.knColor = v);
            y = swatches(g, x0, y, x1, a, mx, my, top, bottom, "knColor2", c.knColor2, v -> c.knColor2 = v);
        }
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "knGloss", c.knGloss, v -> c.knGloss = v);
        y = section(g, x0, y + 4, a, "knAnim");
        y = choice(g, x0, y, x1, a, mx, my, top, bottom, "knKey", Knives.KEY_NAMES.clone(), c.knKey, v -> c.knKey = v);
        y = infoRow(g, x0, y, x1, a, "nyx.panel.kn.help");
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "knEquip", c.knEquip, v -> c.knEquip = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "knSpin", c.knSpin, v -> c.knSpin = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "knSound", c.knSound, v -> c.knSound = v);
        if (c.knSound) y = slider(g, x0, y, x1, a, mx, my, top, bottom, "knVolume", c.knVolume, Math.round(c.knVolume * 100) + "%", v -> c.knVolume = v);
        y = section(g, x0, y + 4, a, "knPos");
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "knScale", c.knScale, v -> c.knScale = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "knX", c.knX, v -> c.knX = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "knY", c.knY, v -> c.knY = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "knZ", c.knZ, v -> c.knZ = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "knRoll", c.knRoll, Math.round(c.knRoll * 360) + "°", v -> c.knRoll = v);
        return button(g, x0, y + 4, a, mx, my, top, bottom, "nyx.panel.kn.reset", () -> {
            c.knX = c.knY = c.knZ = c.knScale = 0.5f;
            c.knRoll = 0;
            MenuConfig.save();
        });
    }
    //#endif

    //#if MC >= 12111
    private float wingSettings(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        y = bigPreview(g, Wings.preview(time), 200, 140, x0, y, x1, a);
        y = chips(g, x0, y, x1, a, mx, my, top, bottom, "wgModel", keys("wgModel", Wings.MODELS), c.wgModel, 3, null, v -> c.wgModel = v);
        y = swatches(g, x0, y, x1, a, mx, my, top, bottom, "wgColor", c.wgColor, v -> c.wgColor = v);
        y = swatches(g, x0, y, x1, a, mx, my, top, bottom, "wgColor2", c.wgColor2, v -> c.wgColor2 = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "wgSize", c.wgSize, v -> c.wgSize = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "wgFlap", c.wgFlap, v -> c.wgFlap = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "wgGlow", c.wgGlow, v -> c.wgGlow = v);
        return infoRow(g, x0, y, x1, a, "nyx.panel.wg.info");
    }
    //#endif

    private float cards(GuiGraphics g, List<Modules.Module> list, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        return cards(g, list, x0, y, x1, a, mx, my, top, bottom, 0);
    }

    /** Siatka kart: 3 kolumny w szerokim oknie, 2 w węższym; karty poza widokiem pomijane. */
    private float cards(GuiGraphics g, List<Modules.Module> list, float x0, float y, float x1, float a, int mx, int my, float top, float bottom, int idx0) {
        int cols = x1 - x0 >= 520 ? 3 : 2;
        float gap = 8, cw = (x1 - x0 - gap * (cols - 1)) / cols, chh = 74;
        for (int i = 0; i < list.size(); i++) {
            float mx0 = x0 + (i % cols) * (cw + gap), my0 = y + (i / cols) * (chh + gap);
            if (my0 + chh < top - 10 || my0 > bottom + 10) continue;
            moduleCard(g, list.get(i), mx0, my0, mx0 + cw, my0 + chh, a, mx, my, top, bottom, Math.min(idx0 + i, 8));
        }
        return y + ((list.size() + cols - 1) / cols) * (chh + gap);
    }

    private void moduleCard(GuiGraphics g, Modules.Module m, float x0, float y0, float x1, float y1, float a, int mx, int my, float top, float bottom,
                            int idx) {
        String id = m.id();
        boolean on = m.enabled();
        boolean over = in(mx, my, x0, y0, x1, y1) && my >= top && my < bottom;
        float hv = hov("mc" + id, over);
        float onk = Math.max(0, Math.min(1, spring("mon" + id, on ? 1 : 0).update(on ? 1 : 0, dt, 240, 22)));
        // wejście kart po kolei
        float pop = Draw.ease(Math.min(1, modAnim * 1.6f - idx * 0.12f + 0.2f));
        float lift = hv * 2 + (1 - pop) * 8;
        y0 -= lift;
        y1 -= lift;
        int accent = accent();
        if (onk > 0.01f) Draw.shadow(g, x0, y0, x1, y1, 13, 6, Draw.alpha(Draw.withAlpha(accent, 0x55), a * onk * pop));
        Draw.rect(g, x0, y0, x1, y1, 13, Draw.alpha(Draw.lerpColor(0x12FFFFFF, Draw.withAlpha(accent, 0x22), onk * 0.8f), a * pop));
        if (hv > 0.01f) Draw.rect(g, x0, y0, x1, y1, 13, Draw.alpha(0x0AFFFFFF, a * hv * pop));
        // włączony: świecący pasek akcentu u dołu karty
        if (onk > 0.01f) {
            float bw = (x1 - x0 - 26) * onk, bx = (x0 + x1) / 2 - bw / 2;
            Draw.rect(g, bx, y1 - 3, bx + bw, y1 - 1.5f, 1, Draw.alpha(Draw.withAlpha(accent, 0xCC), a * pop));
        }
        // najechany: strzałka „ustawienia”
        if (hv > 0.01f) Draw.string(g, Draw.text("›", Draw.BOLD), x1 - 44 + hv * 3, y0 + 15, 1.1f, 0, Draw.alpha(0x88FFFFFF, a * hv * pop));
        // ikona
        float ir = 12, icx = x0 + 10 + ir, icy = y0 + 10 + ir;
        Draw.rect(g, icx - ir, icy - ir, icx + ir, icy + ir, ir, Draw.alpha(Draw.lerpColor(0x1CFFFFFF, accent | 0xFF000000, onk), a * pop));
        Draw.image(g, Draw.tex(m.icon()), icx - 6, icy - 6, 12, 12, 128, 128,
                Draw.alpha(Draw.lerpColor(0xFFFFFFFF, 0xFF0B0B0F, onk), a * pop));
        // przełącznik
        float tw = 24, tH = 13, tx = x1 - 10 - tw, ty = y0 + 10 + ir - tH / 2;
        drawSwitch(g, tx, ty, tw, tH, on, "msw" + id, a * pop);
        // nazwa, opis, skrót
        Draw.string(g, clipText(m.name().getString(), Draw.SEMIBOLD, 0.88f, x1 - x0 - 20), x0 + 10, y0 + 42, 0.88f, -1, Draw.alpha(0xFFFFFFFF, a * pop));
        float chipW = bindChip(g, m, x1 - 10, y1 - 9 - 13, a * pop, mx, my, top, bottom, true);
        Draw.string(g, clipText(Component.translatable("nyx.module." + id + ".desc").getString(), Draw.REGULAR, 0.62f, x1 - x0 - 26 - chipW),
                x0 + 10, y0 + 56, 0.62f, -1, Draw.alpha(0x77FFFFFF, a * pop));
        if (over) {
            hits.add(new Hit(x0, y0, x1, y1, () -> openModule(id)));
            hits.add(new Hit(tx - 4, ty - 4, tx + tw + 4, ty + tH + 4, () -> Modules.toggle(m)));
        }
    }

    private void drawSwitch(GuiGraphics g, float tx, float ty, float tw, float tH, boolean value, String key, float a) {
        float k = Math.max(0, Math.min(1, spring(key, value ? 1 : 0).update(value ? 1 : 0, dt, 300, 20)));
        Draw.rect(g, tx, ty, tx + tw, ty + tH, tH / 2, Draw.alpha(0x30FFFFFF, a * (1 - k)));
        Draw.rect(g, tx, ty, tx + tw, ty + tH, tH / 2, Draw.alpha(accent(), a * k));
        float kx = tx + 2 + (tw - tH) * spring(key + "k", value ? 1 : 0).update(value ? 1 : 0, dt, 260, 15);
        Draw.shadow(g, kx, ty + 2, kx + tH - 4, ty + tH - 2, (tH - 4) / 2, 2, Draw.alpha(0x50000000, a));
        Draw.rect(g, kx, ty + 2, kx + tH - 4, ty + tH - 2, (tH - 4) / 2, Draw.alpha(0xFFFFFFFF, a));
    }

    /** Lock items: klawisz blokowania slotu (kliknij i naciśnij nowy). */
    private float lockSettings(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        return keyRow(g, x0, y, x1, a, mx, my, top, bottom, "lockKey", MenuConfig.get().lockKey);
    }

    /** Wiersz z klawiszem do ustawienia (kliknij i naciśnij nowy); id = nazwa pola i klucz tłumaczenia. */
    private float keyRow(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom, String id, int keyCode) {
        float rh = 30;
        boolean wait = id.equals(listening);
        boolean vis = in(mx, my, x0 - 6, Math.max(y, top), x1 + 6, Math.min(y + rh, bottom));
        float h = hov("row" + id, vis);
        if (h > 0.01f) Draw.rect(g, x0 - 6, y, x1 + 6, y + rh, 9, Draw.alpha(0x0CFFFFFF, a * h));
        Draw.string(g, Draw.text(Component.translatable("nyx.panel." + id), Draw.SEMIBOLD), x0, y + 6, 0.85f, -1, Draw.alpha(0xFFFFFFFF, a));
        Draw.string(g, Draw.text(Component.translatable("nyx.panel." + id + ".desc"), Draw.REGULAR), x0, y + 17, 0.68f, -1,
                Draw.alpha(0x77FFFFFF, a));
        String label = wait ? Component.translatable("nyx.module.press").getString() : Modules.keyName(keyCode);
        float sz = 0.66f, ch = 13;
        float w = Draw.width(Draw.text(label, Draw.SEMIBOLD), sz) + 22, cx = x1 - w, cy = y + rh / 2 - ch / 2;
        int bg = wait ? Draw.withAlpha(accent(), 0x50 + (int) (0x30 * (0.5f + 0.5f * Math.sin(time * 6)))) : 0x16FFFFFF + ((int) (h * 0x14) << 24);
        Draw.rect(g, cx, cy, x1, cy + ch, ch / 2, Draw.alpha(bg, a));
        Draw.image(g, Draw.tex("icon_key"), cx + 6, cy + 3.5f, 6, 6, 128, 128, Draw.alpha(0xFFFFFFFF, a));
        Draw.string(g, Draw.text(label, Draw.SEMIBOLD), cx + 15, cy + 3.8f, sz, -1, Draw.alpha(0xFFFFFFFF, a));
        if (vis) hits.add(new Hit(x0 - 6, y, x1 + 6, y + rh, () -> listening = wait ? null : id));
        return y + rh + 2;
    }

    /** Pigułka ze skrótem (wyrównana do prawej krawędzi xr). Zwraca jej szerokość. */
    private float bindChip(GuiGraphics g, Modules.Module m, float xr, float y, float a, int mx, int my, float top, float bottom, boolean small) {
        boolean wait = m.id().equals(listening);
        int key = Modules.bind(m);
        String label = wait ? Component.translatable("nyx.module.press").getString()
                : key >= 0 ? Modules.keyName(key) : Component.translatable("nyx.module.bind").getString();
        float sz = 0.66f, h = 13;
        float w = Draw.width(Draw.text(label, Draw.SEMIBOLD), sz) + 22;
        float x0 = xr - w;
        boolean over = in(mx, my, x0, y, xr, y + h) && my >= top && my < bottom;
        float hv = hov("bind" + m.id(), over);
        int bg = wait ? Draw.withAlpha(accent(), 0x50 + (int) (0x30 * (0.5f + 0.5f * Math.sin(time * 6)))) : 0x16FFFFFF + ((int) (hv * 0x14) << 24);
        Draw.rect(g, x0, y, xr, y + h, h / 2, Draw.alpha(bg, a));
        Draw.image(g, Draw.tex("icon_key"), x0 + 6, y + 3.5f, 6, 6, 128, 128, Draw.alpha(key >= 0 || wait ? 0xFFFFFFFF : 0x88FFFFFF, a));
        Draw.string(g, Draw.text(label, Draw.SEMIBOLD), x0 + 15, y + 3.8f, sz, -1, Draw.alpha(key >= 0 || wait ? 0xFFFFFFFF : 0x88FFFFFF, a));
        if (over) hits.add(new Hit(x0, y, xr, y + h, () -> listening = wait ? null : m.id()));
        return w;
    }

    private float modulePage(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        Modules.Module m = Modules.get(module);
        if (m == null) {
            module = null;
            return y;
        }
        MenuConfig c = MenuConfig.get();
        // wstecz
        Component back = Draw.text("‹  " + Component.translatable("nyx.module.back").getString(), Draw.SEMIBOLD);
        float bw = Draw.width(back, 0.72f) + 16;
        boolean overB = in(mx, my, x0, y, x0 + bw, y + 16) && my >= top && my < bottom;
        float hb = hov("back", overB);
        Draw.rect(g, x0, y, x0 + bw, y + 16, 8, Draw.alpha(0x14FFFFFF + ((int) (hb * 0x18) << 24), a));
        Draw.string(g, back, x0 + 8, y + 5, 0.72f, -1, Draw.alpha(0xDDFFFFFF, a));
        if (overB) hits.add(new Hit(x0, y, x0 + bw, y + 16, () -> openModule(null)));
        y += 24;
        // nagłówek modułu
        boolean on = m.enabled();
        float onk = Math.max(0, Math.min(1, spring("mon" + m.id(), on ? 1 : 0).update(on ? 1 : 0, dt, 240, 22)));
        float hh = 46;
        Draw.rect(g, x0, y, x1, y + hh, 13, Draw.alpha(Draw.lerpColor(0x12FFFFFF, Draw.withAlpha(accent(), 0x22), onk * 0.8f), a));
        float ir = 13, icx = x0 + 10 + ir, icy = y + hh / 2;
        Draw.rect(g, icx - ir, icy - ir, icx + ir, icy + ir, ir, Draw.alpha(Draw.lerpColor(0x1CFFFFFF, accent() | 0xFF000000, onk), a));
        Draw.image(g, Draw.tex(m.icon()), icx - 6.5f, icy - 6.5f, 13, 13, 128, 128, Draw.alpha(Draw.lerpColor(0xFFFFFFFF, 0xFF0B0B0F, onk), a));
        float tw = 24, tH = 13, tx = x1 - 12 - tw, ty = icy - tH / 2;
        drawSwitch(g, tx, ty, tw, tH, on, "msw" + m.id(), a);
        boolean overS = in(mx, my, tx - 4, ty - 4, tx + tw + 4, ty + tH + 4) && my >= top && my < bottom;
        if (overS) hits.add(new Hit(tx - 4, ty - 4, tx + tw + 4, ty + tH + 4, () -> Modules.toggle(m)));
        float chipW = bindChip(g, m, tx - 8, icy - 6.5f, a, mx, my, top, bottom, false);
        float tmax = tx - 16 - chipW - (icx + ir + 10);
        Draw.string(g, clipText(m.name().getString(), Draw.BOLD, 1f, tmax), icx + ir + 10, y + 13, 1f, -1, Draw.alpha(0xFFFFFFFF, a));
        Draw.string(g, clipText(Component.translatable("nyx.module." + m.id() + ".desc").getString(), Draw.REGULAR, 0.66f, tmax),
                icx + ir + 10, y + 27, 0.66f, -1, Draw.alpha(0x88FFFFFF, a));
        y += hh + 10;
        return switch (m.id()) {
            //#if MC >= 12111
            case "lyrics" -> lyricsSettings(g, x0, y, x1, a, mx, my, top, bottom);
            //#endif
            case "hand" -> handSettings(g, x0, y, x1, a, mx, my, top, bottom);
            //#if MC >= 12111
            case "shaders" -> shaderSettings(g, x0, y, x1, a, mx, my, top, bottom);
            //#endif
            //#if MC >= 12111
            case "sky" -> skySettings(g, x0, y, x1, a, mx, my, top, bottom);
            //#endif
            case "crosshair" -> crosshairSettings(g, x0, y, x1, a, mx, my, top, bottom);
            case "outline" -> {
                float yy = swatches(g, x0, y, x1, a, mx, my, top, bottom, "outlineColor", c.outlineColor, v -> c.outlineColor = v);
                yy = toggle(g, x0, yy, x1, a, mx, my, top, bottom, "outlineRainbow", c.outlineRainbow, v -> c.outlineRainbow = v);
                yy = slider(g, x0, yy, x1, a, mx, my, top, bottom, "outlineWidth", c.outlineWidth, v -> c.outlineWidth = v);
                yy = slider(g, x0, yy, x1, a, mx, my, top, bottom, "outlineAlpha", c.outlineAlpha, v -> c.outlineAlpha = v);
                yy = toggle(g, x0, yy, x1, a, mx, my, top, bottom, "outlineFill", c.outlineFill, v -> c.outlineFill = v);
                if (c.outlineFill) yy = slider(g, x0, yy, x1, a, mx, my, top, bottom, "outlineFillAlpha", c.outlineFillAlpha, v -> c.outlineFillAlpha = v);
                yield yy;
            }
            case "hitcolor" -> {
                float yy = swatches(g, x0, y, x1, a, mx, my, top, bottom, "hitColorRgb", c.hitColorRgb, v -> c.hitColorRgb = v);
                yield slider(g, x0, yy, x1, a, mx, my, top, bottom, "hitAlpha", c.hitAlpha, v -> c.hitAlpha = v);
            }
            //#if MC >= 12111
            case "hitparticles" -> hitFxSettings(g, x0, y, x1, a, mx, my, top, bottom);
            //#endif
            //#if MC >= 12111
            case "killfx" -> killFxSettings(g, x0, y, x1, a, mx, my, top, bottom);
            //#endif
            //#if MC >= 12111
            case "trail" -> trailSettings(g, x0, y, x1, a, mx, my, top, bottom);
            //#endif
            //#if MC >= 12111
            case "hitboxes" -> hitboxSettings(g, x0, y, x1, a, mx, my, top, bottom);
            //#endif
            //#if MC >= 12111
            case "knives" -> Knives.SOON ? infoRow(g, x0, y, x1, a, "nyx.panel.soon.desc") : knifeSettings(g, x0, y, x1, a, mx, my, top, bottom);
            //#endif
            //#if MC >= 12111
            case "wings" -> wingSettings(g, x0, y, x1, a, mx, my, top, bottom);
            //#endif
            case "wavey" -> waveySettings(g, x0, y, x1, a, mx, my, top, bottom);
            case "nyxcape" -> nyxCapeSettings(g, x0, y, x1, a, mx, my, top, bottom);
            case "lockitems" -> lockSettings(g, x0, y, x1, a, mx, my, top, bottom);
            case "voicecmd" -> {
                float yy = infoRow(g, x0, y, x1, a, "nyx.vc.status." + switch (VoiceCmd.status()) {
                    case "mic", "net", "key", "limit", "ok", "premium", "server", "slow" -> VoiceCmd.status();
                    default -> VoiceCmd.status().isEmpty() ? (c.voiceCmd ? "listen" : "ready") : "error";
                });
                yy = toggle(g, x0, yy, x1, a, mx, my, top, bottom, "vcAlways", c.vcAlways, v -> c.vcAlways = v);
                if (c.vcAlways) yy = slider(g, x0, yy, x1, a, mx, my, top, bottom, "vcSensitivity", c.vcSensitivity, v -> c.vcSensitivity = v);
                else yy = keyRow(g, x0, yy, x1, a, mx, my, top, bottom, "vcKey", c.vcKey);
                yy = toggle(g, x0, yy, x1, a, mx, my, top, bottom, "vcReply", c.vcReply, v -> c.vcReply = v);
                if (c.vcReply) yy = slider(g, x0, yy, x1, a, mx, my, top, bottom, "vcVolume", c.vcVolume, v -> c.vcVolume = v);
                yy = toggle(g, x0, yy, x1, a, mx, my, top, bottom, "waypoints", c.waypoints, v -> c.waypoints = v);
                yy = infoRow(g, x0, yy + 2, x1, a, "nyx.vc.examples");
                yy = button(g, x0, yy + 2, a, mx, my, top, bottom, "nyx.vc.clear", Waypoints::clear) + 4;
                // własny klucz Google AI – opcjonalnie (domyślnie przez serwer Nyx)
                yy = button(g, x0, yy + 2, a, mx, my, top, bottom, "nyx.vc.paste", () -> {
                    if (!VoiceCmd.pasteKey()) Minecraft.getInstance().gui.setOverlayMessage(Component.translatable("nyx.vc.pasteFail"), false);
                }) + 4;
                if (VoiceCmd.key() != null) yy = button(g, x0, yy + 2, a, mx, my, top, bottom, "nyx.vc.removeKey", VoiceCmd::removeKey) + 4;
                yield yy;
            }
            case "lowhp" -> {
                float yy = slider(g, x0, y, x1, a, mx, my, top, bottom, "lhHealth", c.lhHealth, LowHp.hearts(c) + " \u2764", v -> c.lhHealth = v);
                yy = toggle(g, x0, yy, x1, a, mx, my, top, bottom, "lhVoice", c.lhVoice, v -> c.lhVoice = v);
                yy = toggle(g, x0, yy, x1, a, mx, my, top, bottom, "lhSound", c.lhSound, v -> c.lhSound = v);
                yy = slider(g, x0, yy, x1, a, mx, my, top, bottom, "lhVolume", c.lhVolume, v -> c.lhVolume = v);
                yy = toggle(g, x0, yy, x1, a, mx, my, top, bottom, "lhFood", c.lhFood, v -> c.lhFood = v);
                if (c.lhFood) yy = slider(g, x0, yy, x1, a, mx, my, top, bottom, "lhFoodLevel", c.lhFoodLevel, LowHp.food(c) + " / 10", v -> c.lhFoodLevel = v);
                yield toggle(g, x0, yy, x1, a, mx, my, top, bottom, "lhTest", false, v -> LowHp.test());
            }
            case "inspect" -> inspectSettings(g, x0, y, x1, a, mx, my, top, bottom);
            case "time" -> {
                int nyxTick = Math.round(c.tcTime * 24000) % 24000, nyxHour = (nyxTick / 1000 + 6) % 24, nyxMin = (nyxTick % 1000) * 60 / 1000;
                float yy = slider(g, x0, y, x1, a, mx, my, top, bottom, "tcTime", c.tcTime, String.format("%02d:%02d", nyxHour, nyxMin), v -> c.tcTime = v);
                yield choice(g, x0, yy, x1, a, mx, my, top, bottom, "tcWeather",
                        new String[]{"tcWeather.server", "tcWeather.clear", "tcWeather.rain", "tcWeather.thunder"}, c.tcWeather, v -> c.tcWeather = v);
            }
            case "lowfire" -> {
                float yy = slider(g, x0, y, x1, a, mx, my, top, bottom, "fireOffset", c.fireOffset, v -> c.fireOffset = v);
                yield slider(g, x0, yy, x1, a, mx, my, top, bottom, "shieldOffset", c.shieldOffset, v -> c.shieldOffset = v);
            }
            case "nametags" -> {
                float yy = slider(g, x0, y, x1, a, mx, my, top, bottom, "ntBackground", c.ntBackground, v -> c.ntBackground = v);
                yy = toggle(g, x0, yy, x1, a, mx, my, top, bottom, "ntShadow", c.ntShadow, v -> c.ntShadow = v);
                yield toggle(g, x0, yy, x1, a, mx, my, top, bottom, "ntSelf", c.ntSelf, v -> c.ntSelf = v);
            }
            case "healthtags" -> {
                float yy = slider(g, x0, y, x1, a, mx, my, top, bottom, "htScale", c.htScale, v -> c.htScale = v);
                yy = slider(g, x0, yy, x1, a, mx, my, top, bottom, "htHeight", c.htHeight, v -> c.htHeight = v);
                yy = toggle(g, x0, yy, x1, a, mx, my, top, bottom, "htAbsorb", c.htAbsorb, v -> c.htAbsorb = v);
                yy = toggle(g, x0, yy, x1, a, mx, my, top, bottom, "htNumber", c.htNumber, v -> c.htNumber = v);
                yy = toggle(g, x0, yy, x1, a, mx, my, top, bottom, "htMobs", c.htMobs, v -> c.htMobs = v);
                yy = toggle(g, x0, yy, x1, a, mx, my, top, bottom, "htSelf", c.htSelf, v -> c.htSelf = v);
                yield button(g, x0, yy + 4, a, mx, my, top, bottom, "nyx.heartEditor.open", () -> Minecraft.getInstance().setScreen(new HeartEditor(this)));
            }
            case "hearts" -> {
                float yy = heartPreview(g, x0, y, x1, a);
                yield button(g, x0, yy + 4, a, mx, my, top, bottom, "nyx.heartEditor.open", () -> Minecraft.getInstance().setScreen(new HeartEditor(this)));
            }
            //#if MC >= 12111
            case "gloss" -> glossSettings(g, x0, y, x1, a, mx, my, top, bottom);
            //#endif
            //#if MC >= 12111
            case "aura" -> auraSettings(g, x0, y, x1, a, mx, my, top, bottom);
            //#endif
            case "blur" -> {
                float yy = slider(g, x0, y, x1, a, mx, my, top, bottom, "mbStrength", c.mbStrength, v -> c.mbStrength = v);
                yield choice(g, x0, yy, x1, a, mx, my, top, bottom, "mbQuality", new String[]{"mbQuality.low", "mbQuality.mid", "mbQuality.high"},
                        c.mbQuality, v -> c.mbQuality = v);
            }
            //#if MC >= 12111
            case "guiblur" -> blurSettings(g, x0, y, x1, a, mx, my, top, bottom);
            //#endif
            default -> infoRow(g, x0, y, x1, a, "nyx.module." + m.id() + ".info");
        };
    }

    private float infoRow(GuiGraphics g, float x0, float y, float x1, float a, String key) {
        Draw.string(g, Draw.text(Component.translatable(key), Draw.REGULAR), x0, y + 2, 0.72f, -1, Draw.alpha(0x88FFFFFF, a));
        return y + 18;
    }

    //#if MC >= 12111
    private float lyricsSettings(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        y = lyricsPreview(g, x0, y, x1, a);
        y = choice(g, x0, y, x1, a, mx, my, top, bottom, "lyMode", new String[]{"lyMode.line", "lyMode.word", "lyMode.scatter"}, c.lyMode,
                v -> c.lyMode = v);
        y = choice(g, x0, y, x1, a, mx, my, top, bottom, "lyAnchor", new String[]{"lyAnchor.follow", "lyAnchor.fixed", "lyAnchor.sky"}, c.lyAnchor,
                v -> c.lyAnchor = v);
        y = choice(g, x0, y, x1, a, mx, my, top, bottom, "lyFont",
                new String[]{"lyFont.bold", "lyFont.semi", "lyFont.regular", "lyFont.mc", "lyFont.uniform"}, c.lyFont, v -> c.lyFont = v);
        y = section(g, x0, y + 4, a, "lyColors");
        y = swatches(g, x0, y, x1, a, mx, my, top, bottom, "lyColor", c.lyColor, v -> c.lyColor = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "lyGradient", c.lyGradient, v -> c.lyGradient = v);
        if (c.lyGradient) y = swatches(g, x0, y, x1, a, mx, my, top, bottom, "lyColor2", c.lyColor2, v -> c.lyColor2 = v);
        y = section(g, x0, y + 4, a, "lyEffects");
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "lyGlow", c.lyGlow, v -> c.lyGlow = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "lyComets", c.lyComets, v -> c.lyComets = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "lyOutline", c.lyOutline, v -> c.lyOutline = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "lyShadow", c.lyShadow, v -> c.lyShadow = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "lyThrough", c.lyThrough, v -> c.lyThrough = v);
        y = choice(g, x0, y, x1, a, mx, my, top, bottom, "lyEnter", new String[]{"fx.fade", "fx.slide", "fx.pop", "fx.type"}, c.lyEnter,
                v -> c.lyEnter = v);
        y = choice(g, x0, y, x1, a, mx, my, top, bottom, "lyExit", new String[]{"fx.fade", "fx.up", "fx.shrink", "fx.glitch"}, c.lyExit,
                v -> c.lyExit = v);
        y = section(g, x0, y + 4, a, "lyPlace");
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "lySize", c.lySize, Math.round((0.5f + c.lySize * 1.5f) * 100) + "%", v -> c.lySize = v);
        // na niebie odległość nie ma znaczenia (tekst jest jak niebo), a wysokość to kąt nad horyzontem
        if (c.lyAnchor != 2) y = slider(g, x0, y, x1, a, mx, my, top, bottom, "lyDistance", c.lyDistance,
                String.format(java.util.Locale.ROOT, "%.0f", 2 + c.lyDistance * 28) + " " + Component.translatable("nyx.panel.unit.blocks").getString(),
                v -> c.lyDistance = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "lyHeight", c.lyHeight,
                c.lyAnchor == 2 ? Math.round(18 + c.lyHeight * 50) + "°" : String.format(java.util.Locale.ROOT, "%+.1f", (c.lyHeight - 0.5f) * 3),
                v -> c.lyHeight = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "lyHistory", c.lyHistory / 3f, String.valueOf(c.lyHistory),
                v -> c.lyHistory = Math.round(v * 3));
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "lyOffset", (c.lyOffset + 2000) / 4000f,
                String.format(java.util.Locale.ROOT, "%+.1f s", c.lyOffset / 1000f), v -> c.lyOffset = Math.round((v * 4000 - 2000) / 100f) * 100);
        return y;
    }
    //#endif

    private float handSettings(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "vmScale", (c.vmScale - 0.3f) / 1.2f, Math.round(c.vmScale * 100) + "%",
                v -> c.vmScale = Math.round((0.3f + v * 1.2f) * 20) / 20f);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "vmX", c.vmX + 0.5f, String.format(java.util.Locale.ROOT, "%+.2f", c.vmX),
                v -> c.vmX = Math.round((v - 0.5f) * 50) / 50f);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "vmY", c.vmY + 0.5f, String.format(java.util.Locale.ROOT, "%+.2f", c.vmY),
                v -> c.vmY = Math.round((v - 0.5f) * 50) / 50f);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "vmZ", c.vmZ + 0.5f, String.format(java.util.Locale.ROOT, "%+.2f", c.vmZ),
                v -> c.vmZ = Math.round((v - 0.5f) * 50) / 50f);
        y = choice(g, x0, y, x1, a, mx, my, top, bottom, "vmSwing", new String[]{"vmSwing.vanilla", "vmSwing.updown", "vmSwing.smooth", "vmSwing.none"},
                c.vmSwing, v -> c.vmSwing = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "vmSwingAmount", c.vmSwingAmount / 2f, Math.round(c.vmSwingAmount * 100) + "%",
                v -> c.vmSwingAmount = Math.round(v * 40) / 20f);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "vmSwingSpeed", c.vmSwingSpeed,
                Math.round(100 / Math.pow(2, (0.5 - c.vmSwingSpeed) * 2)) + "%", v -> c.vmSwingSpeed = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "vmToolsOnly", c.vmToolsOnly, v -> c.vmToolsOnly = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "vmNoEquip", c.vmNoEquip, v -> c.vmNoEquip = v);
        return y;
    }

    //#if MC >= 12111
    private float shaderSettings(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        if (!Shaders.available()) return infoRow(g, x0, y, x1, a, "nyx.shader.noiris");
        y = section(g, x0, y, a, "shaderPacks");
        String cur = Shaders.current();
        boolean enabled = Shaders.enabled();
        java.util.Set<String> known = new java.util.HashSet<>();
        for (Shaders.Pack p : Shaders.PACKS) {
            String file = Shaders.fileOf(p);
            if (file != null) known.add(file);
            y = packRow(g, x0, y, x1, a, mx, my, top, bottom, p.name(), Component.translatable(p.desc()).getString(), p.weight(), file,
                    enabled && file != null && file.equals(cur), Shaders.progress.get(p.project()), () -> Shaders.download(p));
        }
        for (String f : Shaders.installed()) {
            if (known.contains(f)) continue;
            String nm = f.replaceAll("\\.zip$", "");
            y = packRow(g, x0, y, x1, a, mx, my, top, bottom, nm, Component.translatable("nyx.shader.own").getString(), 0, f,
                    enabled && f.equals(cur), null, null);
        }
        y += 6;
        // opcje paczki w Irisie
        Component opt = Draw.text(Component.translatable("nyx.shader.options"), Draw.SEMIBOLD);
        float ow = Draw.width(opt, 0.75f) + 24;
        boolean over = in(mx, my, x0, y, x0 + ow, y + 18) && my >= top && my < bottom;
        float h = hov("shopt", over);
        Draw.rect(g, x0, y, x0 + ow, y + 18, 9, Draw.alpha(0x16FFFFFF + ((int) (h * 0x18) << 24), a));
        Draw.string(g, opt, x0 + 12, y + 5.5f, 0.75f, -1, Draw.alpha(0xFFFFFFFF, a));
        if (over) hits.add(new Hit(x0, y, x0 + ow, y + 18, () -> Shaders.openIrisScreen(this)));
        return y + 26;
    }
    //#endif

    //#if MC >= 12111
    private float packRow(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom, String name, String desc,
                          int weight, String file, boolean active, Float prog, Runnable download) {
        float rh = 34;
        boolean over = in(mx, my, x0 - 6, y, x1 + 6, y + rh) && my >= top && my < bottom;
        float hv = hov("pk" + name, over);
        if (active) Draw.rect(g, x0 - 6, y, x1 + 6, y + rh, 10, Draw.alpha(Draw.withAlpha(accent(), 0x1E), a));
        if (hv > 0.01f) Draw.rect(g, x0 - 6, y, x1 + 6, y + rh, 10, Draw.alpha(0x0CFFFFFF, a * hv));
        // waga: 1–3 kreski (lekki → ciężki)
        for (int i = 0; i < 3 && weight > 0; i++) {
            float bh = 4 + i * 3;
            Draw.rect(g, x0 + i * 4, y + 22 - bh, x0 + i * 4 + 2.5f, y + 22, 1, Draw.alpha(i < weight ? (weight == 1 ? 0xFF4ADE80 : weight == 2 ? 0xFFFACC15 : 0xFFFB923C) : 0x26FFFFFF, a));
        }
        float tx = x0 + 18;
        // przycisk po prawej
        String label;
        int bg;
        if (active) {
            label = Component.translatable("nyx.shader.active").getString();
            bg = accent() | 0xFF000000;
        } else if (prog != null && prog >= 0) {
            label = Math.round(prog * 100) + "%";
            bg = 0x26FFFFFF;
        } else if (prog != null) {
            label = Component.translatable("nyx.shader.retry").getString();
            bg = 0x55F87171;
        } else if (file != null) {
            label = Component.translatable("nyx.shader.use").getString();
            bg = 0x26FFFFFF;
        } else {
            label = Component.translatable("nyx.shader.get").getString();
            bg = 0x26FFFFFF;
        }
        float bw = Math.max(54, Draw.width(Draw.text(label, Draw.SEMIBOLD), 0.7f) + 18), bx0 = x1 - bw, by0 = y + rh / 2 - 8;
        Draw.rect(g, bx0, by0, x1, by0 + 16, 8, Draw.alpha(bg, a));
        if (prog != null && prog >= 0) Draw.rect(g, bx0, by0, bx0 + bw * prog, by0 + 16, 8, Draw.alpha(Draw.withAlpha(accent(), 0x99), a));
        Draw.string(g, Draw.text(label, Draw.SEMIBOLD), bx0 + bw / 2, by0 + 5, 0.7f, 0, Draw.alpha(active ? 0xFF0B0B0F : 0xFFFFFFFF, a));
        Draw.string(g, clipText(name, Draw.SEMIBOLD, 0.85f, bx0 - tx - 8), tx, y + 7, 0.85f, -1, Draw.alpha(0xFFFFFFFF, a));
        Draw.string(g, clipText(desc, Draw.REGULAR, 0.64f, bx0 - tx - 8), tx, y + 19, 0.64f, -1, Draw.alpha(0x77FFFFFF, a));
        if (over && !active && (prog == null || prog < 0)) {
            hits.add(new Hit(x0 - 6, y, x1 + 6, y + rh, () -> {
                if (file != null) Shaders.select(file);
                else if (download != null) download.run();
            }));
        }
        return y + rh + 2;
    }
    //#endif

    //#if MC >= 12111
    private float blurSettings(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        if (!BlurPlus.loaded()) {
            Float p = BlurPlus.progress;
            if (p != null && p >= 0) return infoRow(g, x0, y, x1, a, "nyx.blurplus.installing");
            if (BlurPlus.pendingRestart()) return infoRow(g, x0, y, x1, a, "nyx.blurplus.restart");
            y = infoRow(g, x0, y, x1, a, p != null ? "nyx.blurplus.failed" : "nyx.blurplus.missing");
            return button(g, x0, y + 4, a, mx, my, top, bottom, "nyx.blurplus.install", BlurPlus::install);
        }
        y = section(g, x0, y, a, "blurScreens");
        for (String s : BlurPlus.SCREENS) {
            y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "bp." + s, BlurPlus.screen(s), v -> BlurPlus.setScreen(s, v));
        }
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "bp.reduceInGameBlur", BlurPlus.bool("reduceInGameBlur"),
                v -> BlurPlus.set("reduceInGameBlur", v));
        y = section(g, x0, y + 4, a, "blurStyle");
        boolean grad = BlurPlus.bool("useGradient");
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "bp.useGradient", grad, v -> BlurPlus.set("useGradient", v));
        if (grad) {
            y = swatches(g, x0, y, x1, a, mx, my, top, bottom, "bp.gradientStart", BlurPlus.color("gradientStart"),
                    v -> BlurPlus.setColor("gradientStart", v));
            y = slider(g, x0, y, x1, a, mx, my, top, bottom, "bp.gradientStartAlpha", BlurPlus.integer("gradientStartAlpha") / 255f,
                    v -> BlurPlus.set("gradientStartAlpha", Math.round(v * 255)));
            y = swatches(g, x0, y, x1, a, mx, my, top, bottom, "bp.gradientEnd", BlurPlus.color("gradientEnd"),
                    v -> BlurPlus.setColor("gradientEnd", v));
            y = slider(g, x0, y, x1, a, mx, my, top, bottom, "bp.gradientEndAlpha", BlurPlus.integer("gradientEndAlpha") / 255f,
                    v -> BlurPlus.set("gradientEndAlpha", Math.round(v * 255)));
            int rot = BlurPlus.integer("gradientRotation");
            y = slider(g, x0, y, x1, a, mx, my, top, bottom, "bp.gradientRotation", rot / 360f, rot + "°",
                    v -> BlurPlus.set("gradientRotation", Math.round(v * 360)));
            y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "bp.rainbowMode", BlurPlus.bool("rainbowMode"), v -> BlurPlus.set("rainbowMode", v));
        }
        y = section(g, x0, y + 4, a, "blurAnim");
        int fin = BlurPlus.integer("fadeTimeMillis"), fout = BlurPlus.integer("fadeOutTimeMillis");
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "bp.fadeTimeMillis", fin / 2000f, fin + " ms",
                v -> BlurPlus.set("fadeTimeMillis", Math.max(1, Math.round(v * 2000))));
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "bp.fadeOutTimeMillis", fout / 2000f, fout + " ms",
                v -> BlurPlus.set("fadeOutTimeMillis", Math.max(1, Math.round(v * 2000))));
        return button(g, x0, y + 4, a, mx, my, top, bottom, "nyx.blurplus.more", () -> BlurPlus.openScreen(this));
    }
    //#endif

    /** Mały przycisk-pigułka. */
    private float button(GuiGraphics g, float x0, float y, float a, int mx, int my, float top, float bottom, String key, Runnable run) {
        Component t = Draw.text(Component.translatable(key), Draw.SEMIBOLD);
        float w = Draw.width(t, 0.75f) + 24;
        boolean over = in(mx, my, x0, y, x0 + w, y + 18) && my >= top && my < bottom;
        float h = hov("btn" + key, over);
        Draw.rect(g, x0, y, x0 + w, y + 18, 9, Draw.alpha(0x16FFFFFF + ((int) (h * 0x18) << 24), a));
        Draw.string(g, t, x0 + 12, y + 5.5f, 0.75f, -1, Draw.alpha(0xFFFFFFFF, a));
        if (over) hits.add(new Hit(x0, y, x0 + w, y + 18, run));
        return y + 26;
    }

    private static String[] keys(String prefix, String[] ids) {
        String[] out = new String[ids.length];
        for (int i = 0; i < ids.length; i++) out[i] = prefix + "." + ids[i];
        return out;
    }

    private static final String[] COLOR_MODES = {"colorMode.single", "colorMode.gradient", "colorMode.rainbow"};

    //#if MC >= 12111
    private float killFxSettings(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        y = choice(g, x0, y, x1, a, mx, my, top, bottom, "kfStyle", keys("kfStyle", KillFx.STYLES), c.kfStyle, v -> c.kfStyle = v);
        if (c.kfStyle != 1) {
            y = choice(g, x0, y, x1, a, mx, my, top, bottom, "kfColorMode", COLOR_MODES, c.kfColorMode, v -> c.kfColorMode = v);
            if (c.kfColorMode != 2) y = swatches(g, x0, y, x1, a, mx, my, top, bottom, "kfColor", c.kfColor, v -> c.kfColor = v);
            if (c.kfColorMode == 1) y = swatches(g, x0, y, x1, a, mx, my, top, bottom, "kfColor2", c.kfColor2, v -> c.kfColor2 = v);
        }
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "kfSize", c.kfSize, v -> c.kfSize = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "kfAmount", c.kfAmount, v -> c.kfAmount = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "kfSound", c.kfSound, v -> c.kfSound = v);
        return button(g, x0, y + 4, a, mx, my, top, bottom, "nyx.panel.kfPreview", () -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null) return;
            mc.setScreen(null);
            // podgląd 3 bloki przed tobą
            net.minecraft.world.entity.decoration.ArmorStand dummy = new net.minecraft.world.entity.decoration.ArmorStand(mc.level,
                    mc.player.getX() + mc.player.getLookAngle().x * 3, mc.player.getY(), mc.player.getZ() + mc.player.getLookAngle().z * 3);
            KillFx.play(dummy, c);
        });
    }
    //#endif

    //#if MC >= 12111
    private float trailSettings(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        y = choice(g, x0, y, x1, a, mx, my, top, bottom, "trStyle", keys("trStyle", Trails.STYLES), c.trStyle, v -> c.trStyle = v);
        y = choice(g, x0, y, x1, a, mx, my, top, bottom, "trColorMode", COLOR_MODES, c.trColorMode, v -> c.trColorMode = v);
        if (c.trColorMode != 2) y = swatches(g, x0, y, x1, a, mx, my, top, bottom, "trColor", c.trColor, v -> c.trColor = v);
        if (c.trColorMode == 1) y = swatches(g, x0, y, x1, a, mx, my, top, bottom, "trColor2", c.trColor2, v -> c.trColor2 = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "trWidth", c.trWidth, v -> c.trWidth = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "trLength", c.trLength, String.format("%.1fs", 0.25f + c.trLength * 1.75f), v -> c.trLength = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "trGlow", c.trGlow, v -> c.trGlow = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "trHeight", c.trHeight, v -> c.trHeight = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "trOnlyMoving", c.trOnlyMoving, v -> c.trOnlyMoving = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "trFirstPerson", c.trFirstPerson, v -> c.trFirstPerson = v);
        return toggle(g, x0, y, x1, a, mx, my, top, bottom, "trOthers", c.trOthers, v -> c.trOthers = v);
    }
    //#endif

    private float hitboxSettings(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        y = section(g, x0, y, a, "hbWho");
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "hbPlayers", c.hbPlayers, v -> c.hbPlayers = v);
        if (c.hbPlayers) y = swatches(g, x0, y, x1, a, mx, my, top, bottom, "hbPlayerColor", c.hbPlayerColor, v -> c.hbPlayerColor = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "hbMobs", c.hbMobs, v -> c.hbMobs = v);
        if (c.hbMobs) y = swatches(g, x0, y, x1, a, mx, my, top, bottom, "hbMobColor", c.hbMobColor, v -> c.hbMobColor = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "hbAnimals", c.hbAnimals, v -> c.hbAnimals = v);
        if (c.hbAnimals) y = swatches(g, x0, y, x1, a, mx, my, top, bottom, "hbAnimalColor", c.hbAnimalColor, v -> c.hbAnimalColor = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "hbItems", c.hbItems, v -> c.hbItems = v);
        if (c.hbItems) y = swatches(g, x0, y, x1, a, mx, my, top, bottom, "hbItemColor", c.hbItemColor, v -> c.hbItemColor = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "hbProjectiles", c.hbProjectiles, v -> c.hbProjectiles = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "hbSelf", c.hbSelf, v -> c.hbSelf = v);
        y = section(g, x0, y + 4, a, "hbLook");
        y = choice(g, x0, y, x1, a, mx, my, top, bottom, "hbStyle", new String[]{"hbStyle.corners", "hbStyle.box", "hbStyle.glow"}, c.hbStyle,
                v -> c.hbStyle = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "hbWidth", c.hbWidth, v -> c.hbWidth = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "hbAlpha", c.hbAlpha, v -> c.hbAlpha = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "hbFill", c.hbFill / 0.5f, Math.round(c.hbFill * 200) + "%", v -> c.hbFill = v * 0.5f);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "hbDistance", c.hbDistance, Math.round(16 + c.hbDistance * 112) + " m", v -> c.hbDistance = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "hbFade", c.hbFade, v -> c.hbFade = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "hbRainbow", c.hbRainbow, v -> c.hbRainbow = v);
        y = section(g, x0, y + 4, a, "hbExtra");
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "hbTarget", c.hbTarget, v -> c.hbTarget = v);
        if (c.hbTarget) y = swatches(g, x0, y, x1, a, mx, my, top, bottom, "hbTargetColor", c.hbTargetColor, v -> c.hbTargetColor = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "hbHurt", c.hbHurt, v -> c.hbHurt = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "hbEyeLine", c.hbEyeLine, v -> c.hbEyeLine = v);
        return toggle(g, x0, y, x1, a, mx, my, top, bottom, "hbLook", c.hbLook, v -> c.hbLook = v);
    }

    /** Stan dodatku z Modrinth; zwraca y albo −y−1, gdy mod nie jest jeszcze gotowy (bez dalszych ustawień). */
    private float addonStatus(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom, Addons.Addon ad,
                              boolean on) {
        if (Addons.loaded(ad)) {
            if (Addons.pendingRemoval(ad)) y = infoRow(g, x0, y, x1, a, "nyx.addon.removal");
            return y;
        }
        Float p = Addons.progress(ad);
        if (p != null && p >= 0) return -infoRow(g, x0, y, x1, a, "nyx.addon.installing") - 1;
        if (Addons.pendingRestart(ad)) return -infoRow(g, x0, y, x1, a, "nyx.addon.restart") - 1;
        y = infoRow(g, x0, y, x1, a, p != null ? "nyx.addon.failed" : on ? "nyx.addon.missing" : "nyx.addon.off");
        return -button(g, x0, y + 4, a, mx, my, top, bottom, "nyx.addon.install", () -> Addons.enable(ad)) - 1;
    }

    private float configButton(GuiGraphics g, float x0, float y, float a, int mx, int my, float top, float bottom, Addons.Addon ad) {
        if (!Addons.hasConfigScreen(ad)) return y;
        return button(g, x0, y + 4, a, mx, my, top, bottom, "nyx.addon.config", () -> Addons.openConfig(ad, Minecraft.getInstance().screen));
    }

    private float waveySettings(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        y = addonStatus(g, x0, y, x1, a, mx, my, top, bottom, Addons.WAVEY, c.wavey);
        if (y < 0) return -y - 1;
        Runnable ap = Addons::applyWavey;
        y = choice(g, x0, y, x1, a, mx, my, top, bottom, "wcMovement", new String[]{"wcMovement.basic", "wcMovement.3d", "wcMovement.dungeons"},
                c.wcMovement, v -> {
                    c.wcMovement = v;
                    ap.run();
                });
        y = choice(g, x0, y, x1, a, mx, my, top, bottom, "wcStyle", new String[]{"wcStyle.smooth", "wcStyle.blocky"}, c.wcStyle, v -> {
            c.wcStyle = v;
            ap.run();
        });
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "wcWind", c.wcWind, v -> {
            c.wcWind = v;
            ap.run();
        });
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "wcGravity", c.wcGravity, v -> {
            c.wcGravity = v;
            ap.run();
        });
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "wcHeight", c.wcHeight, v -> {
            c.wcHeight = v;
            ap.run();
        });
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "wcStrafe", c.wcStrafe, v -> {
            c.wcStrafe = v;
            ap.run();
        });
        return y;
    }

    /** Peleryny Nyx: galeria gotowych wzorów (przód peleryny), kliknięcie wybiera i włącza. */
    private float nyxCapeSettings(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        y = infoRow(g, x0, y, x1, a, "nyx.panel.nyxcape.info");
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "nyxCapeAnim", c.nyxCapeAnim, v -> c.nyxCapeAnim = v);
        y = section(g, x0, y + 4, a, "nyxCapes");
        int cols = 3;
        float gap = 8, cw = (x1 - x0 - gap * (cols - 1)) / cols, ph = cw * 0.62f * 1.6f, ch = ph + 30;
        for (int n = 0; n < NyxCapes.ORDER.length; n++) {
            int i = NyxCapes.ORDER[n];
            int col = n % cols, row = n / cols;
            float cx0 = x0 + col * (cw + gap), cy0 = y + row * (ch + gap), cx1 = cx0 + cw, cy1 = cy0 + ch;
            // poza widokiem: nie rysuj (i nie animuj tekstury)
            if (cy1 < top || cy0 > bottom) continue;
            boolean sel = c.nyxCape && c.nyxCapeId == i;
            boolean over = in(mx, my, cx0, cy0, cx1, cy1) && my >= top && my < bottom;
            float hv = hov("cape" + i, over);
            float sk = Math.max(0, Math.min(1, spring("capesel" + i, sel ? 1 : 0).update(sel ? 1 : 0, dt, 260, 22)));
            if (sk > 0.01f) Draw.shadow(g, cx0, cy0, cx1, cy1, 12, 6, Draw.alpha(Draw.withAlpha(accent(), 0x55), a * sk));
            Draw.rect(g, cx0, cy0, cx1, cy1, 12, Draw.alpha(Draw.lerpColor(0x12FFFFFF, Draw.withAlpha(accent(), 0x2A), sk), a));
            if (hv > 0.01f) Draw.rect(g, cx0, cy0, cx1, cy1, 12, Draw.alpha(0x0AFFFFFF, a * hv));
            // przód peleryny: 10×16 jednostek od (1, 1)
            float pw = ph / 1.6f, px = (cx0 + cx1) / 2 - pw / 2, py = cy0 + 8 - hv * 2;
            Draw.rect(g, px - 1, py - 1, px + pw + 1, py + ph + 1, 3, Draw.alpha(0x40000000, a));
            // animuje się tylko wybrana i najechana (reszta stoi – inaczej 14 animacji naraz)
            int k = NyxCapes.width(i) / 64;
            Draw.region(g, NyxCapes.texture(i, c.nyxCapeAnim && (sel || over)), px, py, pw, ph, k, k, 10 * k, 16 * k, NyxCapes.width(i), NyxCapes.height(i),
                    Draw.alpha(0xFFFFFFFF, a));
            Draw.string(g, Draw.text(Component.translatable("nyx.cape." + NyxCapes.IDS[i]), Draw.SEMIBOLD), (cx0 + cx1) / 2, cy1 - 17, 0.78f, 0,
                    Draw.alpha(sel ? 0xFFFFFFFF : 0xAAFFFFFF, a));
            if (NyxCapes.animated(i)) {
                // znaczek „animowana” w rogu karty
                String an = Component.translatable("nyx.cape.animated").getString();
                float bw = Draw.width(Draw.text(an, Draw.BOLD), 0.5f) + 8;
                Draw.rect(g, cx1 - bw - 5, cy0 + 5, cx1 - 5, cy0 + 13, 4, Draw.alpha(Draw.withAlpha(accent(), 0xCC), a));
                Draw.string(g, Draw.text(an, Draw.BOLD), cx1 - 5 - bw / 2, cy0 + 7, 0.5f, 0, Draw.alpha(0xFFFFFFFF, a));
            }
            final int idx = i;
            if (over) hits.add(new Hit(cx0, cy0, cx1, cy1, () -> {
                boolean off = c.nyxCape && c.nyxCapeId == idx;
                c.nyxCapeId = idx;
                c.nyxCape = !off;
                MenuConfig.save();
            }));
        }
        int rows = (NyxCapes.ORDER.length + cols - 1) / cols;
        return y + rows * (ch + gap) + 4;
    }

    private float inspectSettings(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        y = addonStatus(g, x0, y, x1, a, mx, my, top, bottom, Addons.INSPECT, c.inspect);
        if (y < 0) return -y - 1;
        y = infoRow(g, x0, y, x1, a, "nyx.panel.inspect.key");
        y = infoRow(g, x0, y, x1, a, "nyx.panel.inspect.cycle");
        y = infoRow(g, x0, y, x1, a, "nyx.panel.inspect.anims");
        return configButton(g, x0, y, a, mx, my, top, bottom, Addons.INSPECT);
    }

    //#if MC >= 12111
    private float hitFxSettings(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        String[] styles = new String[HitFx.STYLES.length];
        for (int i = 0; i < styles.length; i++) styles[i] = "hpStyle." + HitFx.STYLES[i];
        String[] modes = new String[HitFx.COLOR_MODES.length];
        for (int i = 0; i < modes.length; i++) modes[i] = "hpColorMode." + HitFx.COLOR_MODES[i];
        y = section(g, x0, y, a, "hpLook");
        y = choice(g, x0, y, x1, a, mx, my, top, bottom, "hpStyle", styles, c.hpStyle, v -> c.hpStyle = v);
        y = choice(g, x0, y, x1, a, mx, my, top, bottom, "hpColorMode", modes, c.hpColorMode, v -> c.hpColorMode = v);
        if (c.hpColorMode != 2) y = swatches(g, x0, y, x1, a, mx, my, top, bottom, "hpColor", c.hpColor, v -> c.hpColor = v);
        if (c.hpColorMode == 1) y = swatches(g, x0, y, x1, a, mx, my, top, bottom, "hpColor2", c.hpColor2, v -> c.hpColor2 = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "hpGlow", c.hpGlow, v -> c.hpGlow = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "hpHalo", c.hpHalo, v -> c.hpHalo = v);
        y = section(g, x0, y + 4, a, "hpShape");
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "hpCount", c.hpCount, String.valueOf(Math.round(4 + c.hpCount * 56)), v -> c.hpCount = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "hpSize", c.hpSize, v -> c.hpSize = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "hpThickness", c.hpThickness, v -> c.hpThickness = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "hpLength", c.hpLength, v -> c.hpLength = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "hpShrink", c.hpShrink, v -> c.hpShrink = v);
        y = section(g, x0, y + 4, a, "hpMotion");
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "hpSpeed", c.hpSpeed, v -> c.hpSpeed = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "hpLife", c.hpLife, String.format("%.1fs", 0.25f + c.hpLife * 1.3f), v -> c.hpLife = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "hpGravity", c.hpGravity, v -> c.hpGravity = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "hpDrag", c.hpDrag, v -> c.hpDrag = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "hpSpread", c.hpSpread, v -> c.hpSpread = v);
        y = section(g, x0, y + 4, a, "hpExtra");
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "hpShockwave", c.hpShockwave, v -> c.hpShockwave = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "hpFlash", c.hpFlash, v -> c.hpFlash = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "hpCritBoost", c.hpCritBoost, v -> c.hpCritBoost = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "hpVanilla", c.hpVanilla, v -> c.hpVanilla = v);
        if (c.hpVanilla) {
            y = slider(g, x0, y, x1, a, mx, my, top, bottom, "hpMultiplier", c.hpMultiplier, "×" + (1 + Math.round(c.hpMultiplier * 9)), v -> c.hpMultiplier = v);
            y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "hpAlwaysCrit", c.hpAlwaysCrit, v -> c.hpAlwaysCrit = v);
            y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "hpSharpness", c.hpSharpness, v -> c.hpSharpness = v);
        }
        return y;
    }
    //#endif

    /** Rząd serc (pełne, pół, puste, złote) w obecnym wyglądzie. */
    private float heartPreview(GuiGraphics g, float x0, float y, float x1, float a) {
        MenuConfig c = MenuConfig.get();
        int[] f = Hearts.full(c), e = Hearts.empty(c), h = Hearts.half(f, e), gold = Hearts.gold(f);
        int[][] row = {f, f, f, f, f, h, e, e, gold, gold};
        Draw.rect(g, x0, y, x1, y + 30, 8, Draw.alpha(0x14FFFFFF, a));
        float p = 2, x = x0 + (x1 - x0) / 2 - row.length * 8 * p / 2;
        for (int[] img : row) {
            for (int j = 0; j < Hearts.S; j++) {
                for (int i = 0; i < Hearts.S; i++) {
                    int v = img[j * Hearts.S + i];
                    if (v != 0) g.fill(Math.round(x + i * p), Math.round(y + 6 + j * p), Math.round(x + (i + 1) * p), Math.round(y + 6 + (j + 1) * p),
                            Draw.alpha(v, a));
                }
            }
            x += 8 * p;
        }
        return y + 36;
    }

    private float crosshairSettings(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        // kafelki z podglądem kształtów
        int cols = 5;
        float gap = 6, tw = ((x1 - x0) - gap * (cols - 1)) / cols, th = tw;
        double s = Minecraft.getInstance().getWindow().getGuiScale();
        for (int i = 0; i < Crosshair.STYLES.length; i++) {
            float tx = x0 + (i % cols) * (tw + gap), ty = y + (i / cols) * (th + 14 + gap);
            boolean sel = c.chStyle == i;
            boolean over = in(mx, my, tx, ty, tx + tw, ty + th) && my >= top && my < bottom;
            float h = hov("cht" + i, over);
            Draw.rect(g, tx, ty, tx + tw, ty + th, 9, Draw.alpha(sel ? Draw.withAlpha(accent(), 0x40) : 0x10FFFFFF + ((int) (h * 0x14) << 24), a));
            if (sel) {
                Draw.rect(g, tx, ty, tx + tw, ty + 1.5f, 1, Draw.alpha(accent() | 0xFF000000, a));
            }
            Crosshair.Mask m = Crosshair.mask(c, i, 0, c.chColor | 0xFF000000);
            float px = (float) Math.max(1, Math.floor(Math.min(3, (th - 12) * s / Math.max(1, m.size()))));
            G2.push(g);
            G2.scale(g, (float) (1 / s), (float) (1 / s));
            float cx = (float) Math.floor((tx + tw / 2) * s - m.size() * px / 2), cy = (float) Math.floor((ty + th / 2) * s - m.size() * px / 2);
            Crosshair.draw(g, m, cx, cy, px, c.chOutline, 0xFF000000 | c.chOutlineColor, a);
            G2.pop(g);
            Draw.string(g, Draw.text(Component.translatable("nyx.panel.chStyle." + Crosshair.STYLES[i]), Draw.SEMIBOLD), tx + tw / 2, ty + th + 3,
                    0.6f, 0, Draw.alpha(sel ? 0xFFFFFFFF : 0x99FFFFFF, a));
            final int idx = i;
            if (over) hits.add(new Hit(tx, ty, tx + tw, ty + th, () -> {
                c.chStyle = idx;
                MenuConfig.save();
            }));
        }
        y += ((Crosshair.STYLES.length + cols - 1) / cols) * (th + 14 + gap) + 2;
        y = button(g, x0, y, a, mx, my, top, bottom, "nyx.chEditor.open", () -> Minecraft.getInstance().setScreen(new CrosshairEditor(this)));
        y = section(g, x0, y + 2, a, "chLook");
        if (c.chStyle != Crosshair.CUSTOM || c.chCustomTint) {
            y = swatches(g, x0, y, x1, a, mx, my, top, bottom, "chColor", c.chColor, v -> c.chColor = v);
        }
        if (c.chStyle == Crosshair.CUSTOM) {
            y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "chCustomTint", c.chCustomTint, v -> c.chCustomTint = v);
        }
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "chSize", c.chSize, v -> c.chSize = v);
        if (c.chStyle != Crosshair.CUSTOM) {
            y = slider(g, x0, y, x1, a, mx, my, top, bottom, "chThickness", c.chThickness, Crosshair.thickness(c) + " px", v -> c.chThickness = v);
            y = slider(g, x0, y, x1, a, mx, my, top, bottom, "chGap", c.chGap, Crosshair.gap(c) + " px", v -> c.chGap = v);
            if (c.chStyle != 1) y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "chDot", c.chDot, v -> c.chDot = v);
        }
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "chOpacity", c.chOpacity, v -> c.chOpacity = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "chOutline", c.chOutline, v -> c.chOutline = v);
        if (c.chOutline) y = swatches(g, x0, y, x1, a, mx, my, top, bottom, "chOutlineColor", c.chOutlineColor, v -> c.chOutlineColor = v,
                DARK_SWATCHES);
        y = section(g, x0, y + 4, a, "chExtra");
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "chDynamic", c.chDynamic, v -> c.chDynamic = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "chTarget", c.chTarget, v -> c.chTarget = v);
        if (c.chTarget) y = swatches(g, x0, y, x1, a, mx, my, top, bottom, "chTargetColor", c.chTargetColor, v -> c.chTargetColor = v);
        return y;
    }

    //#if MC >= 12111
    private float glossSettings(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        String[] st = new String[Gloss.STYLES.length];
        for (int i = 0; i < st.length; i++) st[i] = "glossStyle." + Gloss.STYLES[i];
        y = choice(g, x0, y, x1, a, mx, my, top, bottom, "glossStyle", st, c.glossStyle, v -> c.glossStyle = v);
        y = section(g, x0, y + 4, a, "glossLook");
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "glossStrength", c.glossStrength, Math.round(c.glossStrength * 200) + "%",
                v -> c.glossStrength = v);
        y = swatches(g, x0, y, x1, a, mx, my, top, bottom, "glossColor", c.glossColor, v -> c.glossColor = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "glossWidth", c.glossWidth, v -> c.glossWidth = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "glossSize", c.glossSize, v -> c.glossSize = v);
        if (c.glossStyle != 2) {
            y = choice(g, x0, y, x1, a, mx, my, top, bottom, "glossBands", new String[]{"auraRings.1", "auraRings.2", "auraRings.3"},
                    c.glossBands - 1, v -> c.glossBands = v + 1);
        }
        y = section(g, x0, y + 4, a, "glossMotion");
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "glossSpeed", c.glossSpeed, v -> c.glossSpeed = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "glossAngle", c.glossAngle, Math.round(c.glossAngle * 90) + "°", v -> c.glossAngle = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "glossReverse", c.glossReverse, v -> c.glossReverse = v);
        y = section(g, x0, y + 4, a, "glossExtra");
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "glossOnlyEnchanted", c.glossOnlyEnchanted, v -> c.glossOnlyEnchanted = v);
        return y;
    }
    //#endif

    //#if MC >= 12111
    private float auraSettings(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        String[] st = new String[Aura.STYLES.length];
        for (int i = 0; i < st.length; i++) st[i] = "auraStyle." + Aura.STYLES[i];
        y = choice(g, x0, y, x1, a, mx, my, top, bottom, "auraStyle", st, c.auraStyle, v -> c.auraStyle = v);
        y = choice(g, x0, y, x1, a, mx, my, top, bottom, "auraRings", new String[]{"auraRings.1", "auraRings.2", "auraRings.3"}, c.auraRings - 1,
                v -> c.auraRings = v + 1);
        y = section(g, x0, y + 4, a, "auraLook");
        y = swatches(g, x0, y, x1, a, mx, my, top, bottom, "auraColor", c.auraColor, v -> c.auraColor = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "auraGradient", c.auraGradient, v -> c.auraGradient = v);
        if (c.auraGradient) y = swatches(g, x0, y, x1, a, mx, my, top, bottom, "auraColor2", c.auraColor2, v -> c.auraColor2 = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "auraRainbow", c.auraRainbow, v -> c.auraRainbow = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "auraGlow", c.auraGlow, v -> c.auraGlow = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "auraThickness", c.auraThickness, v -> c.auraThickness = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "auraSize", c.auraSize, v -> c.auraSize = v);
        y = section(g, x0, y + 4, a, "auraMotion");
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "auraSpeed", c.auraSpeed, v -> c.auraSpeed = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "auraWobble", c.auraWobble, v -> c.auraWobble = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "auraFlow", c.auraFlow, v -> c.auraFlow = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "auraBob", c.auraBob, v -> c.auraBob = v);
        y = section(g, x0, y + 4, a, "auraExtra");
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "auraGround", c.auraGround, v -> c.auraGround = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "auraSparks", c.auraSparks, v -> c.auraSparks = v);
        if (c.auraSparks) y = slider(g, x0, y, x1, a, mx, my, top, bottom, "auraSparkCount", c.auraSparkCount,
                String.valueOf(6 + Math.round(c.auraSparkCount * 40)), v -> c.auraSparkCount = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "auraFirstPerson", c.auraFirstPerson, v -> c.auraFirstPerson = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "auraOthers", c.auraOthers, v -> c.auraOthers = v);
        return y;
    }
    //#endif

    //#if MC >= 12111
    private float skySettings(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        if (Shaders.enabled()) {
            // shadery rysują własne niebo i przykrywają nasze
            Draw.rect(g, x0, y, x1, y + 30, 10, Draw.alpha(0x30FBBF24, a));
            Draw.string(g, Draw.text(Component.translatable("nyx.sky.shaders"), Draw.SEMIBOLD), x0 + 10, y + 7, 0.72f, -1, Draw.alpha(0xFFFDE68A, a));
            Draw.string(g, Draw.text(Component.translatable("nyx.sky.shaders.desc"), Draw.REGULAR), x0 + 10, y + 18, 0.62f, -1,
                    Draw.alpha(0xAAFFFFFF, a));
            y += 38;
        }
        y = section(g, x0, y, a, "skyDay");
        y = skyGrid(g, x0, y, x1, a, mx, my, top, bottom, CustomSky.DAY_SKIES, c.skyDayId, id -> c.skyDayId = id, "d");
        y = section(g, x0, y + 4, a, "skyNight");
        y = skyGrid(g, x0, y, x1, a, mx, my, top, bottom, CustomSky.SKIES, c.skyId, id -> c.skyId = id, "n");
        y = slider(g, x0, y + 4, x1, a, mx, my, top, bottom, "skyBrightness", c.skyBrightness, v -> c.skyBrightness = v);
        return y;
    }
    //#endif

    /** Siatka miniatur nieba (3 kolumny) z kafelkiem „Zwykłe” na początku. */
    private float skyGrid(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom, List<String> skies, String selected,
                          java.util.function.Consumer<String> set, String key) {
        List<String> ids = new ArrayList<>();
        ids.add("");
        ids.addAll(skies);
        int cols = 3;
        float gap = 6, cw = (x1 - x0 - gap * (cols - 1)) / cols, ch = cw * 60 / 320 + 6;
        for (int i = 0; i < ids.size(); i++) {
            String id = ids.get(i);
            float sx = x0 + (i % cols) * (cw + gap), sy = y + (i / cols) * (ch + 16);
            boolean sel = id.equals(selected);
            boolean over = in(mx, my, sx, sy, sx + cw, sy + ch) && my >= top && my < bottom;
            float h = hov("sky" + key + i, over), grow = h * 1.5f;
            if (sel) Draw.rect(g, sx - 1.5f - grow, sy - 1.5f - grow, sx + cw + 1.5f + grow, sy + ch + 1.5f + grow, 7, Draw.alpha(0xFFFFFFFF, a));
            if (id.isEmpty()) {
                Draw.rect(g, sx - grow, sy - grow, sx + cw + grow, sy + ch + grow, 6, Draw.alpha(0xFF1A1A20, a));
                Draw.image(g, Draw.tex("icon_close"), sx + cw / 2 - 4, sy + ch / 2 - 4, 8, 8, 128, 128, Draw.alpha(0x88FFFFFF, a));
            } else {
                Draw.image(g, Draw.tex("sky_" + id + "_thumb"), sx - grow, sy - grow, cw + grow * 2, ch + grow * 2, 320, 60,
                        Draw.alpha(sel || over ? 0xFFFFFFFF : 0xFFAAAAAA, a));
            }
            Draw.string(g, Draw.text(Component.translatable(id.isEmpty() ? "nyx.sky.none" : "nyx.sky." + id), Draw.SEMIBOLD), sx + cw / 2, sy + ch + 4,
                    0.62f, 0, Draw.alpha(sel ? 0xFFFFFFFF : 0x88FFFFFF, a));
            if (over) hits.add(new Hit(sx, sy, sx + cw, sy + ch, () -> {
                set.accept(id);
                MenuConfig c = MenuConfig.get();
                if (!c.sky && !id.isEmpty()) c.sky = true;
                MenuConfig.save();
            }));
        }
        return y + ((ids.size() + cols - 1) / cols) * (ch + 16);
    }

    //#if MC >= 12111
    /** Podgląd: status tekstu i aktualny wers z podświetleniem jak w grze. */
    private float lyricsPreview(GuiGraphics g, float x0, float y, float x1, float a) {
        MenuConfig c = MenuConfig.get();
        float h = 50;
        Draw.rect(g, x0, y, x1, y + h, 12, Draw.alpha(0x14FFFFFF, a));
        Lyrics.update();
        Lyrics.State st = NowPlaying.active ? Lyrics.state() : Lyrics.State.IDLE;
        String sk = switch (st) {
            case LOADING -> "loading";
            case SYNCED -> "synced";
            case PLAIN -> "plain";
            case NONE -> "none";
            default -> "idle";
        };
        int dot = switch (st) {
            case SYNCED -> 0xFF4ADE80;
            case PLAIN, LOADING -> 0xFFFACC15;
            case NONE -> 0xFFF87171;
            default -> 0x66FFFFFF;
        };
        if (st == Lyrics.State.LOADING) dot = Draw.alpha(dot, 0.4f + 0.6f * (0.5f + 0.5f * (float) Math.sin(time * 6)));
        Draw.rect(g, x0 + 10, y + 10, x0 + 15, y + 15, 2.5f, Draw.alpha(dot, a));
        String head = Component.translatable("nyx.panel.ly." + sk).getString();
        if (NowPlaying.active) head += "  ·  " + NowPlaying.title;
        Draw.string(g, clipText(head, Draw.SEMIBOLD, 0.68f, x1 - x0 - 30), x0 + 20, y + 9, 0.68f, -1, Draw.alpha(0x99FFFFFF, a));
        Lyrics.Line ln = Lyrics3D.currentLine();
        if (ln == null && (st == Lyrics.State.SYNCED || st == Lyrics.State.PLAIN)) {
            int i = Lyrics.index(NowPlaying.position() + c.lyOffset / 1000.0);
            List<Lyrics.Line> l = Lyrics.lines();
            if (i >= 0 && i < l.size()) ln = l.get(i);
        }
        if (ln != null && !ln.blank()) {
            net.minecraft.network.chat.FontDescription f = Lyrics3D.FONTS[Math.max(0, Math.min(4, c.lyFont))];
            double clk = Lyrics3D.clock() >= 0 ? Lyrics3D.clock() : NowPlaying.position();
            float size = 0.95f, space = Draw.width(Draw.text(" ", f), size);
            float total = 0;
            String[] w = ln.words();
            for (int i = 0; i < w.length; i++) total += Draw.width(Draw.text(w[i], f), size) + (i > 0 ? space : 0);
            float sc = Math.min(1, (x1 - x0 - 24) / Math.max(1, total));
            float xx = (x0 + x1) / 2 - total * sc / 2;
            int chars = 0, len = Math.max(1, ln.text().length());
            for (int i = 0; i < w.length; i++) {
                float t = c.lyGradient ? (chars + w[i].length() / 2f) / len : 0;
                int rgb = c.lyGradient ? Draw.lerpColor(c.lyColor | 0xFF000000, c.lyColor2 | 0xFF000000, t) : c.lyColor | 0xFF000000;
                boolean sung = c.lyMode != 1 || clk >= ln.wordT()[i];
                Draw.string(g, Draw.text(w[i], f), xx, y + 27, size * sc, -1, Draw.alpha(rgb, a * (sung ? 1 : 0.32f)));
                xx += (Draw.width(Draw.text(w[i], f), size) + space) * sc;
                chars += w[i].length() + 1;
            }
        } else {
            Draw.string(g, Draw.text(Component.translatable(NowPlaying.active ? "nyx.panel.ly.wait" : "nyx.panel.nomusic"), Draw.REGULAR),
                    (x0 + x1) / 2, y + 28, 0.8f, 0, Draw.alpha(0x66FFFFFF, a));
        }
        return y + h + 6;
    }
    //#endif

    private float perfTab(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        Minecraft mc = Minecraft.getInstance();
        // podsumowanie: FPS na żywo i zasięgi
        float h = 50;
        Draw.rect(g, x0, y, x1, y + h, 12, Draw.alpha(0x14FFFFFF, a));
        Draw.string(g, Draw.text(String.valueOf(mc.getFps()), Draw.BOLD), x0 + 14, y + 12, 2f, -1, Draw.alpha(0xFFFFFFFF, a));
        float fw = Draw.width(Draw.text(String.valueOf(mc.getFps()), Draw.BOLD), 2f);
        Draw.string(g, Draw.text("FPS", Draw.SEMIBOLD), x0 + 18 + fw, y + 24, 0.7f, -1, Draw.alpha(0x88FFFFFF, a));
        String far = Perf.dhInstalled() && c.farChunks ? String.valueOf(c.farDistance) : "–";
        Draw.string(g, Draw.text(Component.translatable("nyx.panel.perf.summary", mc.options.renderDistance().get(), far), Draw.SEMIBOLD),
                x1 - 14, y + 15, 0.72f, 1, Draw.alpha(0xCCFFFFFF, a));
        Draw.string(g, Draw.text(Component.translatable(Perf.dhInstalled() ? "nyx.panel.perf.dh" : "nyx.panel.perf.nodh"), Draw.REGULAR),
                x1 - 14, y + 28, 0.62f, 1, Draw.alpha(Perf.dhInstalled() ? 0x7786EFAC : 0x88FACC15, a));
        y += h + 8;
        y = section(g, x0, y, a, "far");
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "farChunks", c.farChunks, v -> {
            c.farChunks = v;
            Perf.applyDh();
        });
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "perf.far", (c.farDistance - 32) / 224f,
                c.farDistance + " " + Component.translatable("nyx.panel.unit.chunks").getString(),
                v -> c.farDistance = 32 + Math.round(v * 14) * 16);
        if (c.farChunks) y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "dhLight", c.dhLight, v -> {
            c.dhLight = v;
            Perf.applyDh();
        });
        y = section(g, x0, y + 4, a, "real");
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "perf.real", (c.realDistance - 2) / 30f,
                c.realDistance + " " + Component.translatable("nyx.panel.unit.chunks").getString(),
                v -> c.realDistance = 2 + Math.round(v * 30));
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "unlimitedFps", c.unlimitedFps, v -> {
            c.unlimitedFps = v;
            Perf.applyOptions(Minecraft.getInstance());
        });
        y = section(g, x0, y + 4, a, "auto");
        Draw.string(g, Draw.text(AutoOpt.summary(), Draw.REGULAR), x0, y + 2, 0.68f, -1, Draw.alpha(0x99FFFFFF, a));
        Draw.string(g, Draw.text(Component.translatable("nyx.panel.auto.tier." + AutoOpt.tier()), Draw.SEMIBOLD), x1, y + 2, 0.68f, 1,
                Draw.alpha(0xCCFFFFFF, a));
        y += 18;
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "autoOpt", c.autoOpt, v -> c.autoOpt = v);
        y = button(g, x0, y + 2, a, mx, my, top, bottom, "nyx.panel.auto.apply", () -> AutoOpt.apply(Minecraft.getInstance())) + 4;
        y = button(g, x0, y + 2, a, mx, my, top, bottom, "nyx.panel.auto.max", () -> AutoOpt.maxFps(Minecraft.getInstance())) + 4;
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "adaptive", c.adaptive, v -> c.adaptive = v);
        if (c.adaptive) y = choice(g, x0, y, x1, a, mx, my, top, bottom, "fpsTarget", new String[]{"fpsTarget.60", "fpsTarget.90", "fpsTarget.144",
                "fpsTarget.240"}, c.fpsTarget, v -> c.fpsTarget = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "bgFps", c.bgFps, v -> c.bgFps = v);
        return y;
    }

    private float lookTab(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        y = section(g, x0, y, a, "theme");
        List<Theme> all = Theme.all();
        int cols = 4;
        float gap = 7, cw = (x1 - x0 - gap * (cols - 1)) / cols, ch = cw * 9 / 16;
        for (int i = 0; i < all.size(); i++) {
            Theme t = all.get(i);
            float tx = x0 + (i % cols) * (cw + gap), ty = y + (i / cols) * (ch + 17);
            boolean sel = t.id().equals(Theme.current().id());
            boolean over = in(mx, my, tx, ty, tx + cw, ty + ch) && my >= top && my < bottom;
            float h = hov("th" + i, over);
            float grow = h * 1.5f;
            if (sel) Draw.rect(g, tx - 1.5f - grow, ty - 1.5f - grow, tx + cw + 1.5f + grow, ty + ch + 1.5f + grow, 7, Draw.alpha(0xFFFFFFFF, a));
            int tint = Draw.alpha(sel || over ? 0xFFFFFFFF : 0xFF9A9A9A, a);
            if (t.id().startsWith("wall:")) {
                Draw.image(g, t.blur(), tx - grow, ty - grow, cw + grow * 2, ch + grow * 2, t.blurW(), t.blurH(), tint);
            } else {
                Draw.image(g, Draw.tex("bg_" + t.id() + "_thumb"), tx - grow, ty - grow, cw + grow * 2, ch + grow * 2, 320,
                        Math.round(320f * t.bgH() / t.bgW()), tint);
            }
            Draw.string(g, clipText(t.name().getString(), Draw.SEMIBOLD, 0.66f, cw), tx + cw / 2, ty + ch + 4, 0.66f, 0,
                    Draw.alpha(sel ? 0xFFFFFFFF : 0x88FFFFFF, a));
            if (over) hits.add(new Hit(tx, ty, tx + cw, ty + ch, () -> Theme.set(t)));
        }
        y += ((all.size() + cols - 1) / cols) * (ch + 17) + 4;
        y = section(g, x0, y, a, "effects");
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "petals", c.petals, v -> c.petals = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "glitch", c.glitch, v -> c.glitch = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "blur", c.blur, v -> c.blur = v);
        return y;
    }

    private float musicTab(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        float h = 74;
        Draw.rect(g, x0, y, x1, y + h, 14, Draw.alpha(0x14FFFFFF, a));
        if (NowPlaying.active) {
            float as = 54, ax = x0 + 10, ay = y + 10;
            Identifier art = NowPlaying.art();
            if (art != null) {
                Draw.image(g, art, ax, ay, as, as, 256, 256, Draw.alpha(0xFFFFFFFF, a));
            } else {
                Draw.rect(g, ax, ay, ax + as, ay + as, 9, Draw.alpha(0x30FFFFFF, a));
                Draw.image(g, Draw.tex("icon_note"), ax + 17, ay + 17, 20, 20, 128, 128, Draw.alpha(0xCCFFFFFF, a));
            }
            float tx = ax + as + 12, right = x1 - 12;
            Draw.string(g, clipText(NowPlaying.title, Draw.SEMIBOLD, 1f, right - tx), tx, ay + 3, 1f, -1, Draw.alpha(0xFFFFFFFF, a));
            Draw.string(g, clipText(NowPlaying.artist, Draw.REGULAR, 0.8f, right - tx), tx, ay + 16, 0.8f, -1, Draw.alpha(0x99FFFFFF, a));
            double pos = NowPlaying.position(), dur = NowPlaying.duration();
            float f = dur > 0 ? (float) Math.min(1, pos / dur) : 0;
            float py = ay + 32;
            Draw.rect(g, tx, py, right, py + 2.5f, 1.25f, Draw.alpha(0x30FFFFFF, a));
            Draw.rect(g, tx, py, tx + (right - tx) * f, py + 2.5f, 1.25f, Draw.alpha(0xF0FFFFFF, a));
            float bcx = (tx + right) / 2, bcy = ay + 46;
            media(g, "prev", bcx - 24, bcy, 5.5f, a, mx, my, () -> NowPlaying.command("prev"));
            media(g, NowPlaying.playing ? "pause" : "play", bcx, bcy, 7, a, mx, my, () -> NowPlaying.command("toggle"));
            media(g, "next", bcx + 24, bcy, 5.5f, a, mx, my, () -> NowPlaying.command("next"));
        } else {
            Draw.image(g, Draw.tex("icon_note"), x0 + 14, y + h / 2 - 8, 16, 16, 128, 128, Draw.alpha(0x88FFFFFF, a));
            Draw.string(g, Draw.text(Component.translatable("nyx.panel.nomusic"), Draw.SEMIBOLD), x0 + 40, y + h / 2 - 4, 0.85f, -1,
                    Draw.alpha(0x99FFFFFF, a));
        }
        y += h + 8;
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "music", c.music, v -> c.music = v);
        return y;
    }

    private void media(GuiGraphics g, String icon, float cx, float cy, float r, float a, int mx, int my, Runnable action) {
        boolean over = in(mx, my, cx - r - 4, cy - r - 4, cx + r + 4, cy + r + 4);
        float h = hov("m" + icon + (int) cx, over);
        if (h > 0.01f) Draw.rect(g, cx - r - 4, cy - r - 4, cx + r + 4, cy + r + 4, r + 4, Draw.alpha(0x22FFFFFF, a * h));
        Draw.image(g, Draw.tex("icon_" + icon), cx - r, cy - r, r * 2, r * 2, 128, 128, Draw.alpha(0xF0FFFFFF, a));
        hits.add(new Hit(cx - r - 4, cy - r - 4, cx + r + 4, cy + r + 4, action));
    }

    private float aboutTab(GuiGraphics g, float x0, float y, float a) {
        String ver = FabricLoader.getInstance().getModContainer("nyx").map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("?");
        Draw.string(g, Draw.text("Nyx Client", Draw.BOLD), x0, y + 4, 1.6f, -1, Draw.alpha(0xFFFFFFFF, a));
        Draw.string(g, Draw.text("v" + ver + "  ·  Minecraft " + C.gameVersion(), Draw.REGULAR), x0, y + 22, 0.75f, -1,
                Draw.alpha(0x88FFFFFF, a));
        y += 42;
        String[][] keys = {{"Right Shift", "nyx.panel.key.menu"}, {"Esc", "nyx.panel.key.close"}};
        for (String[] k : keys) {
            Component key = Draw.text(k[0], Draw.SEMIBOLD);
            float kw = Draw.width(key, 0.75f) + 12;
            Draw.rect(g, x0, y, x0 + kw, y + 15, 5, Draw.alpha(0x1CFFFFFF, a));
            Draw.string(g, key, x0 + 6, y + 4, 0.75f, -1, Draw.alpha(0xFFFFFFFF, a));
            Draw.string(g, Draw.text(Component.translatable(k[1]), Draw.REGULAR), x0 + kw + 8, y + 4, 0.75f, -1, Draw.alpha(0xAAFFFFFF, a));
            y += 20;
        }
        return y;
    }

    private static Component clipText(String s, net.minecraft.network.chat.FontDescription f, float size, float max) {
        if (s == null) s = "";
        Component c = Draw.text(s, f);
        if (Draw.width(c, size) <= max) return c;
        while (s.length() > 1 && Draw.width(Draw.text(s + "…", f), size) > max) s = s.substring(0, s.length() - 1);
        return Draw.text(s + "…", f);
    }

    // ── sterowanie ──

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (h.in(e.x(), e.y())) {
                h.action().run();
                if (dragSlider != null) updateSlider(e.x());
                return true;
            }
        }
        return true;
    }

    private void updateSlider(double x) {
        float v = (float) ((x - sliderX0) / (sliderX1 - sliderX0));
        sliderSet.accept(Math.max(0, Math.min(1, v)));
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (dragSlider != null) {
            updateSlider(e.x());
            return true;
        }
        if (draggingWin) {
            offX += (float) dx;
            offY += (float) dy;
            return true;
        }
        return super.mouseDragged(e, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        if (dragSlider != null) MenuConfig.save();
        if (dragSlider != null && dragSlider.startsWith("perf.")) Perf.apply();
        dragSlider = null;
        draggingWin = false;
        return super.mouseReleased(e);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double sx, double sy) {
        scrollTarget = Math.max(0, Math.min(scrollMax, scrollTarget - (float) sy * 26));
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if ("lockKey".equals(listening) || "vcKey".equals(listening)) {
            if (e.key() != GLFW.GLFW_KEY_ESCAPE && e.key() != GLFW.GLFW_KEY_RIGHT_SHIFT) {
                if ("vcKey".equals(listening)) MenuConfig.get().vcKey = e.key();
                else MenuConfig.get().lockKey = e.key();
                MenuConfig.save();
            }
            listening = null;
            return true;
        }
        if (listening != null) {
            Modules.Module m = Modules.get(listening);
            if (m != null && e.key() != GLFW.GLFW_KEY_ESCAPE) {
                Modules.setBind(m, e.key() == GLFW.GLFW_KEY_BACKSPACE || e.key() == GLFW.GLFW_KEY_DELETE ? -1 : e.key());
            }
            listening = null;
            return true;
        }
        if (e.key() == GLFW.GLFW_KEY_RIGHT_SHIFT || e.key() == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        if (e.key() == GLFW.GLFW_KEY_TAB) {
            tab = lastTab = (tab + 1) % TABS.length;
            tabAnim = 0;
            scroll = scrollTarget = 0;
            return true;
        }
        return super.keyPressed(e);
    }

    @Override
    public void onClose() {
        closing = true;
        MenuConfig.save();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
