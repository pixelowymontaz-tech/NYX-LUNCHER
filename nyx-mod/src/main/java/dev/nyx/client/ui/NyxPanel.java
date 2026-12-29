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
 * Panel Nyx pod prawym Shiftem. Dwie tafle matowego szkła: pływający pasek zakładek
 * (po najechaniu rozwija się z nazwami) i okno z treścią. Ustawienia leżą w kartach,
 * których wysokość płynnie dopasowuje się do zawartości.
 */
public class NyxPanel extends dev.nyx.client.compat.NyxScreen {
    private static int lastTab;
    /** Odstęp treści od krawędzi karty z ustawieniami. */
    private static final float P = 12;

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
    private boolean draggingWin, draggingStage;
    /** Przebieralnia: kategoria, rzecz pod kursorem (przymierzana) i ostatnio wybrana, obrót postaci. */
    private String gearCat = "all";
    private Gear.Piece gearTry, gearFocus;
    private float gearYaw, gearPitch;
    private static boolean gearOther;
    private String dragSlider;
    private float sliderX0, sliderX1;
    private Consumer<Float> sliderSet;
    private float scroll, scrollTarget, scrollMax, gridScroll;
    /** Prawa krawędź treści karty (nagłówki sekcji otwierają kolejną kartę). */
    private float groupX1;
    private String group;
    private float groupY;
    private boolean firstRow;
    private final Map<String, Float> groupH = new HashMap<>();
    /** Otwarty moduł (null = siatka), animacja przejścia, kategoria i moduł czekający na klawisz. */
    private String module, listening, cat = "all", search = "";
    private float modAnim = 1;
    private int modDir = 1;
    /** Dodatek (peleryny, animacje) nie jest gotowy – pod statusem nie ma ustawień. */
    private boolean addonStop;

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
        tabSpring = new Draw.Spring(tab);
    }

    @Override
    protected void init() {
        Minecraft mc = Minecraft.getInstance();
        skin = C.skin(mc);
        NowPlaying.start();
        Ui.forget();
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
        return Ui.accent();
    }

    // ── tło: rozmyty świat (w grze) albo tapeta menu ──

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        long now = System.nanoTime();
        dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        time += dt;
        float o = openSpring.update(closing ? 0 : 1, dt, closing ? 320 : 210, closing ? 34 : 21);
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
        g.fill(0, 0, width, height, Draw.alpha(0x52000000, a));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        hits.clear();
        float o = Math.max(0, openSpring.x);
        float a = Math.min(1, o);
        tabAnim = Math.min(1, tabAnim + dt * 4.5f);
        modAnim = Math.min(1, modAnim + dt * 4.5f);

        float rail = 34, gap = 8;
        float W = Math.min(640, width - 24), H = Math.min(392, height - 22);
        float rx0 = width / 2f - W / 2 + offX, y0 = height / 2f - H / 2 + offY + (1 - o) * 14;
        float x0 = rx0 + rail + gap, x1 = rx0 + W, y1 = y0 + H;
        // całość „wyrasta” ze środka na sprężynie
        float sc = 0.94f + 0.06f * o;
        G2.push(g);
        G2.translate(g, width / 2f + offX, (y0 + y1) / 2);
        G2.scale(g, sc, sc);
        G2.translate(g, -(width / 2f + offX), -(y0 + y1) / 2);

        // pasek zakładek: rozwinięty zasłania okno, więc okno nie widzi wtedy myszy
        float th = Math.min(28, (H - 24) / TABS.length), railH = TABS.length * th + 6;
        float ry0 = (y0 + y1) / 2 - railH / 2, ry1 = ry0 + railH;
        float labels = 0;
        for (String[] t : TABS) labels = Math.max(labels, Draw.width(Draw.text(Component.translatable("nyx.panel.tab." + t[0]), Draw.SEMIBOLD), 0.8f));
        Draw.Spring rs = spring("rail", 0);
        float shown = Math.max(0, rs.x), rx1 = rx0 + rail + shown * (labels + 14);
        boolean overRail = !draggingWin && dragSlider == null && in(mouseX, mouseY, rx0, ry0, rx1, ry1);
        rs.update(overRail ? 1 : 0, dt, 300, 26);
        int cmx = overRail ? -1000 : mouseX;

        window(g, x0, y0, x1, y1, a, cmx, mouseY);
        C.layer(g);
        rail(g, rx0, ry0, rx1, ry1, rail, th, Math.min(1, shown), a, mouseX, mouseY, overRail);
        G2.pop(g);
        Draw.clearScene();
    }

    private void rail(GuiGraphics g, float x0, float y0, float x1, float y1, float w, float th, float open, float a, int mx, int my, boolean over) {
        Draw.frost(g, x0, y0, x1, y1, 15, a, (int) (0xB4 + 0x48 * open) << 24 | 0x0C0C10);
        float ty = y0 + 3, sel = tabSpring.update(tab, dt, 300, 23);
        // znacznik zakładki rozciąga się w trakcie skoku
        float lag = Math.min(6, Math.abs(tabSpring.v) * 0.5f);
        float sy0 = Math.max(ty + 1, ty + sel * th + 2 - (tabSpring.v < 0 ? 0 : lag)), sy1 = Math.min(y1 - 4, ty + (sel + 1) * th - 2 + (tabSpring.v < 0 ? lag : 0));
        Draw.rect(g, x0 + 5, sy0, x1 - 5, sy1, 11, Draw.alpha(0x22FFFFFF, a));
        Draw.stroke(g, x0 + 5, sy0, x1 - 5, sy1, 11, Draw.alpha(0x26FFFFFF, a), Draw.alpha(0x0CFFFFFF, a));
        for (int i = 0; i < TABS.length; i++) {
            float y = ty + i * th, cy = y + th / 2;
            boolean on = i == tab;
            float h = hov("tab" + i, over && !on && my >= y && my < y + th);
            if (h > 0.01f) Draw.rect(g, x0 + 5, y + 2, x1 - 5, y + th - 2, 11, Draw.alpha(Ui.HOVER, a * h));
            float k = Math.max(0, 1 - Math.abs(sel - i));
            int col = Draw.lerpColor(Draw.lerpColor(0x80FFFFFF, 0xE0FFFFFF, h), accent(), k);
            Ui.icon(g, TABS[i][1], x0 + w / 2, cy, 11 + h, Draw.alpha(col, a));
            if (open > 0.05f) {
                g.enableScissor(Math.round(x0), Math.round(y0), Math.round(x1 - 4), Math.round(y1));
                Draw.string(g, Draw.text(Component.translatable("nyx.panel.tab." + TABS[i][0]), Draw.SEMIBOLD), x0 + w - 3 - (1 - open) * 6, cy - 3.6f, 0.8f, -1,
                        Draw.alpha(on ? Ui.T1 : Draw.lerpColor(Ui.T2, Ui.T1, h), a * open));
                g.disableScissor();
            }
            final int idx = i;
            hits.add(new Hit(x0, y, x1, y + th, () -> openTab(idx)));
        }
    }

    private void openTab(int idx) {
        if (tab == idx) {
            if (module != null) openModule(null);
            return;
        }
        tab = lastTab = idx;
        tabAnim = 0;
        module = null;
        listening = null;
        scroll = scrollTarget = gridScroll = 0;
    }

    private void window(GuiGraphics g, float x0, float y0, float x1, float y1, float a, int mx, int my) {
        Draw.frost(g, x0, y0, x1, y1, 18, a);
        // przesuwanie okna za nagłówek
        hits.add(new Hit(x0, y0, x1, y0 + 42, () -> draggingWin = true));

        float ta = Draw.ease(tabAnim), ca = a * ta;
        float cx0 = x0 + 16 + (1 - ta) * 10, cx1 = x1 - 16 + (1 - ta) * 10, right = x1 - 14;

        // zamknij i gracz
        float r = 9, bx = right - r, by = y0 + 21;
        roundButton(g, "close", "icon_close", bx, by, r, a, mx, my, this::onClose);
        String name = Minecraft.getInstance().getUser().getName();
        Component nc = Ui.clip(name, Draw.SEMIBOLD, 0.72f, 90);
        float nw = Draw.width(nc, 0.72f), px = bx - r - 6 - nw - 24;
        Draw.rect(g, px, by - r, bx - r - 6, by + r, r, Draw.alpha(Ui.FILL, a));
        PlayerFaceRenderer.draw(g, skin.get(), Math.round(px + 5), Math.round(by - 5), 10, Draw.alpha(0xFFFFFFFF, a));
        Draw.string(g, nc, px + 19, by - 3.4f, 0.72f, -1, Draw.alpha(0xCCFFFFFF, a));

        Modules.Module m = module == null ? null : Modules.get(module);
        String id = TABS[tab][0];
        if (m != null) {
            moduleHeader(g, m, cx0, by, px - 8, ca * Draw.ease(modAnim), mx, my);
        } else {
            Draw.string(g, Draw.text(Component.translatable("nyx.panel.tab." + id), Draw.BOLD), cx0, y0 + 12, 1.3f, -1, Draw.alpha(Ui.T1, ca));
            float sub = id.equals("cosmetics") ? gearSwitch(g, cx0, px - 10, by, ca, mx, my) : px - 10;
            Draw.string(g, Ui.clip(Component.translatable("nyx.panel.sub." + id).getString(), Draw.REGULAR, 0.68f, sub - cx0), cx0, y0 + 27, 0.68f, -1,
                    Draw.alpha(Ui.T3, ca));
        }

        float top = y0 + 42, bottom = y1 - 5;
        // linia pod nagłówkiem dopiero, gdy treść pod niego wjeżdża
        Draw.hairline(g, x0 + 1, x1 - 1, top, Draw.alpha(Ui.LINE, a * Math.min(1, scroll / 12)));
        g.enableScissor(Math.round(x0 + 1), Math.round(top + 1), Math.round(x1 - 1), Math.round(bottom));
        scroll = Draw.approach(scroll, scrollTarget, 16, dt);
        float y = top + 5 - scroll;
        group = null;
        groupX1 = cx1 - P;
        float gx0 = cx0 + P, gx1 = cx1 - P;
        float end = switch (id) {
            case "hud" -> hudTab(g, gx0, y, gx1, ca, mx, my, top, bottom);
            case "mods" -> visualsTab(g, cx0, y, cx1, ca, mx, my, top, bottom, null);
            case "cosmetics" -> module == null && !gearOther ? dressing(g, cx0, y, cx1, ca, mx, my, top, bottom) : visualsTab(g, cx0, y, cx1, ca, mx, my, top, bottom, "cosmetics");
            case "look" -> lookTab(g, gx0, y, gx1, ca, mx, my, top, bottom);
            case "perf" -> perfTab(g, gx0, y, gx1, ca, mx, my, top, bottom);
            case "music" -> musicTab(g, gx0, y, gx1, ca, mx, my, top, bottom);
            default -> aboutTab(g, gx0, y, gx1, ca);
        };
        closeGroup(end);
        g.disableScissor();
        scrollMax = Math.max(0, end + scroll - bottom + 8);
        scrollTarget = Math.min(scrollTarget, scrollMax);
        // pasek przewijania
        if (scrollMax > 1) {
            float vh = bottom - top - 12, bar = Math.max(18, vh * vh / (vh + scrollMax)), sy = top + 6 + (vh - bar) * Math.min(1, scroll / scrollMax);
            float k = hov("bar", Math.abs(scroll - scrollTarget) > 0.5f || in(mx, my, x1 - 14, top, x1, bottom));
            Draw.rect(g, x1 - 6, sy, x1 - 4, sy + bar, 1, Draw.alpha(0xFFFFFFFF, a * (0.12f + 0.25f * k)));
        }
    }

    private void roundButton(GuiGraphics g, String key, String icon, float cx, float cy, float r, float a, int mx, int my, Runnable run) {
        boolean over = in(mx, my, cx - r, cy - r, cx + r, cy + r);
        float h = hov(key, over), s = r * spring("rb" + key, 1).update(over ? 1.08f : 1, dt, 340, 16);
        Draw.rect(g, cx - s, cy - s, cx + s, cy + s, s, Draw.alpha(Draw.lerpColor(Ui.FILL, 0x30FFFFFF, h), a));
        Ui.icon(g, icon, cx, cy, r * 0.8f, Draw.alpha(Draw.lerpColor(0xB0FFFFFF, 0xFFFFFFFF, h), a));
        hits.add(new Hit(cx - r, cy - r, cx + r, cy + r, run));
    }

    // ── karty z ustawieniami ──

    /**
     * Otwiera kartę. Jej wysokość znamy dopiero po narysowaniu wierszy, więc tło bierze wysokość z poprzedniej klatki
     * i dojeżdża do niej na sprężynie – karta płynnie rośnie, gdy przełącznik odsłania kolejne opcje.
     */
    private void openGroup(GuiGraphics g, float x0, float y, float a, String key) {
        group = tab + ":" + module + ":" + key;
        groupY = y;
        firstRow = true;
        Float h = groupH.get(group);
        if (h == null || h < 8) return;
        float hh = Math.max(8, spring("grp" + group, h).update(h, dt, 420, 36));
        Draw.card(g, x0 - P, y, groupX1 + P, y + hh, 13, a);
    }

    private void closeGroup(float y) {
        if (group != null) groupH.put(group, y - groupY);
        group = null;
    }

    /** Nagłówek sekcji: domyka poprzednią kartę i otwiera następną. */
    private float section(GuiGraphics g, float x0, float y, float a, String key) {
        boolean top = group == null || y - groupY < 8;
        if (!top) y -= 4;
        closeGroup(y);
        y += top ? 1 : 10;
        Draw.string(g, Draw.text(Component.translatable("nyx.panel.section." + key), Draw.SEMIBOLD), x0, y, 0.72f, -1, Draw.alpha(Ui.T2, a));
        y += 12;
        openGroup(g, x0, y, a, key);
        return y;
    }

    /** Cienka linia nad wierszem (oprócz pierwszego w karcie). */
    private void line(GuiGraphics g, float x0, float y, float a) {
        if (!firstRow) Draw.hairline(g, x0, groupX1 + P, y, Draw.alpha(0x0EFFFFFF, a));
        firstRow = false;
    }

    private void rowHover(GuiGraphics g, float x0, float y, float x1, float rh, float h, float a) {
        if (h > 0.01f) Draw.rect(g, x0 - P + 3, y + 3, x1 + P - 3, y + rh - 3, 10, Draw.alpha(0x0AFFFFFF, a * h));
    }

    private void title(GuiGraphics g, String key, float x0, float y, float max, float a) {
        Draw.string(g, Ui.clip(Component.translatable("nyx.panel." + key).getString(), Draw.SEMIBOLD, 0.82f, max), x0, y, 0.82f, -1, Draw.alpha(Ui.T1, a));
    }

    // ── elementy ──

    private float toggle(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom,
                         String key, boolean value, Consumer<Boolean> set) {
        float rh = 34, tw = 27, tH = 16;
        line(g, x0, y, a);
        boolean over = in(mx, my, x0 - P, Math.max(y, top), x1 + P, Math.min(y + rh, bottom));
        rowHover(g, x0, y, x1, rh, hov("row" + key, over), a);
        title(g, key, x0, y + 8, x1 - x0 - tw - 12, a);
        Draw.string(g, Ui.clip(Component.translatable("nyx.panel." + key + ".desc").getString(), Draw.REGULAR, 0.66f, x1 - x0 - tw - 12), x0, y + 19.5f, 0.66f, -1,
                Draw.alpha(Ui.T3, a));
        drawSwitch(g, x1 - tw, y + (rh - tH) / 2, tw, tH, value, "sw" + key, a);
        if (over) hits.add(new Hit(x0 - P, y, x1 + P, y + rh, () -> {
            set.accept(!value);
            MenuConfig.save();
        }));
        return y + rh;
    }

    private float slider(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom,
                         String key, float value, Consumer<Float> set) {
        return slider(g, x0, y, x1, a, mx, my, top, bottom, key, value, Math.round(value * 100) + "%", set);
    }

    private float slider(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom,
                         String key, float value, String shownValue, Consumer<Float> set) {
        float rh = 39, sy = y + 27;
        line(g, x0, y, a);
        boolean drag = key.equals(dragSlider);
        boolean over = in(mx, my, x0 - 5, sy - 8, x1 + 5, sy + 8) && my >= top && my < bottom;
        float h = hov("knob" + key, over || drag);
        Component val = Draw.text(shownValue, Draw.SEMIBOLD);
        title(g, key, x0, y + 8, x1 - x0 - Draw.width(val, 0.74f) - 10, a);
        Draw.string(g, val, x1, y + 8.5f, 0.74f, 1, Draw.alpha(Draw.lerpColor(Ui.T2, Ui.T1, h), a));
        float shown = Math.max(0, Math.min(1, spring("sl" + key, value).update(value, dt, 460, 34)));
        float t = 1.75f + h * 0.5f, kr = 5 + h * 1.2f, kx = x0 + kr + (x1 - x0 - 2 * kr) * shown;
        Draw.rect(g, x0, sy - t, x1, sy + t, t, Draw.alpha(0x20FFFFFF, a));
        Draw.rect(g, x0, sy - t, kx, sy + t, t, Draw.alpha(accent(), a));
        Draw.shadow(g, kx - kr, sy - kr, kx + kr, sy + kr, kr, 3, Draw.alpha(0x58000000, a));
        Draw.rect(g, kx - kr, sy - kr, kx + kr, sy + kr, kr, Draw.alpha(0xFFFFFFFF, a));
        if (over) hits.add(new Hit(x0 - 5, sy - 8, x1 + 5, sy + 8, () -> {
            dragSlider = key;
            sliderX0 = x0 + 5;
            sliderX1 = x1 - 5;
            sliderSet = set;
        }));
        return y + rh;
    }

    /** Przełącznik segmentowy: tytuł i opcje z przesuwaną pigułką. */
    private float choice(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom,
                         String key, String[] options, int value, java.util.function.IntConsumer set) {
        line(g, x0, y, a);
        title(g, key, x0, y + 8, x1 - x0, a);
        float sy = y + 21, sh = 20, segW = (x1 - x0 - 4) / options.length;
        Draw.rect(g, x0, sy, x1, sy + sh, sh / 2, Draw.alpha(0x30000000, a));
        Draw.stroke(g, x0, sy, x1, sy + sh, sh / 2, Draw.alpha(0x0AFFFFFF, a), Draw.alpha(0x16FFFFFF, a));
        float sel = Math.max(-0.02f, Math.min(options.length - 0.98f, spring("ch" + key, value).update(value, dt, 340, 25)));
        float px = x0 + 2 + sel * segW;
        Draw.rect(g, px, sy + 2, px + segW, sy + sh - 2, sh / 2 - 2, Draw.alpha(0x2CFFFFFF, a));
        Draw.stroke(g, px, sy + 2, px + segW, sy + sh - 2, sh / 2 - 2, Draw.alpha(0x2EFFFFFF, a), Draw.alpha(0x0CFFFFFF, a));
        for (int i = 0; i < options.length; i++) {
            float sx = x0 + 2 + i * segW;
            boolean over = in(mx, my, sx, sy, sx + segW, sy + sh) && my >= top && my < bottom;
            float h = hov("chh" + key + i, over && i != value);
            Component label = Ui.clip(Component.translatable("nyx.panel." + options[i]).getString(), Draw.SEMIBOLD, 0.68f, segW - 6);
            Draw.string(g, label, sx + segW / 2, sy + sh / 2 - 3.1f, 0.68f, 0, Draw.alpha(i == value ? Ui.T1 : Draw.lerpColor(Ui.T2, 0xE0FFFFFF, h), a));
            final int idx = i;
            if (over) hits.add(new Hit(sx, sy, sx + segW, sy + sh, () -> {
                set.accept(idx);
                MenuConfig.save();
            }));
        }
        return y + 50;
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
        line(g, x0, y, a);
        title(g, key, x0, y + 8, x1 - x0, a);
        float r = 7, gap = ((x1 - x0) - SWATCHES.length * r * 2) / (SWATCHES.length - 1), cy = y + 30;
        for (int i = 0; i < SWATCHES.length; i++) {
            int col = SWATCHES[i];
            float cx = x0 + r + i * (r * 2 + gap);
            boolean over = in(mx, my, cx - r - 2, cy - r - 2, cx + r + 2, cy + r + 2) && my >= top && my < bottom;
            boolean sel = (value & 0xFFFFFF) == (col & 0xFFFFFF);
            float h = hov("sw" + key + i, over);
            float pop = spring("swp" + key + i, sel ? 1 : 0).update(sel ? 1 : 0, dt, 300, 15);
            // wybrany kurczy się i dostaje pierścień
            float rr = r + h - pop * 2.2f;
            if (pop > 0.02f) {
                float ring = r * Math.min(1.1f, 0.6f + 0.4f * pop) + 0.5f;
                int w = Draw.alpha(0xFFFFFFFF, a * Math.min(1, pop));
                Draw.stroke(g, cx - ring, cy - ring, cx + ring, cy + ring, ring, w, w, 1);
            }
            Draw.rect(g, cx - rr, cy - rr, cx + rr, cy + rr, rr, Draw.alpha(col, a));
            Draw.stroke(g, cx - rr, cy - rr, cx + rr, cy + rr, rr, Draw.alpha(0x30FFFFFF, a), Draw.alpha(0x18FFFFFF, a));
            if (over) hits.add(new Hit(cx - r - 2, cy - r - 2, cx + r + 2, cy + r + 2, () -> {
                set.accept(col);
                MenuConfig.save();
            }));
        }
        return y + 46;
    }

    // ── zakładki ──

    private float hudTab(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        if (Minecraft.getInstance().level != null) {
            // duży przycisk: edytor układu HUD
            float bh = 42, bx0 = x0 - P, bx1 = x1 + P;
            boolean over = in(mx, my, bx0, y, bx1, y + bh) && my >= top && my < bottom;
            float h = hov("hudEdit", over);
            Draw.rect(g, bx0, y, bx1, y + bh, 14, Draw.alpha(Draw.lerpColor(0x14FFFFFF, Draw.withAlpha(accent(), 0x2C), h), a));
            Draw.stroke(g, bx0, y, bx1, y + bh, 14, Draw.alpha(Draw.lerpColor(0x26FFFFFF, Draw.withAlpha(accent(), 0x90), h), a), Draw.alpha(0x0CFFFFFF, a));
            Ui.iconTile(g, "icon_customize", bx0 + 10, y + 9, 24, 8, 1, a);
            Draw.string(g, Draw.text(Component.translatable("nyx.hudEditor"), Draw.SEMIBOLD), bx0 + 43, y + 11, 0.86f, -1, Draw.alpha(Ui.T1, a));
            Draw.string(g, Ui.clip(Component.translatable("nyx.hudEditor.desc").getString(), Draw.REGULAR, 0.66f, bx1 - bx0 - 70), bx0 + 43, y + 23, 0.66f, -1,
                    Draw.alpha(Ui.T3, a));
            Draw.string(g, Draw.text("›", Draw.SEMIBOLD), bx1 - 16 + h * 2, y + bh / 2 - 7, 1.4f, 0, Draw.alpha(Ui.T2, a));
            if (over) hits.add(new Hit(bx0, y, bx1, y + bh, () -> Minecraft.getInstance().setScreen(new HudEditor(this))));
            y += bh + 9;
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
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "cps", c.cps, v -> c.cps = v);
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
        // pełne ustawienia są w modułach, tu szybkie włączniki
        y = section(g, x0, y + 4, a, "hudPack");
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "keys", c.keys, v -> c.keys = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "effects", c.effects, v -> c.effects = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "counter", c.counter, v -> c.counter = v);
        return y;
    }

    // ── Visuals: moduły ──

    private float visualsTab(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom, String forced) {
        float e = Draw.ease(modAnim), off = (1 - e) * 18 * modDir, ma = a * e;
        if (module == null) return moduleGrid(g, x0 + off, y, x1 + off, ma, mx, my, top, bottom, forced);
        groupX1 += off;
        return modulePage(g, x0 + P + off, y, x1 - P + off, ma, mx, my, top, bottom);
    }

    private void openModule(String id) {
        // powrót z ustawień wraca do miejsca, w którym była siatka
        if (id != null && module == null) gridScroll = scrollTarget;
        module = id;
        modAnim = 0;
        modDir = id == null ? -1 : 1;
        scroll = scrollTarget = id == null ? gridScroll : 0;
        listening = null;
    }

    private static final String[] CATS = {"all", "world", "player", "ui"};

    private float moduleGrid(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom, String forced) {
        if (forced != null) return cosmeticsGrid(g, x0, y, x1, a, mx, my, top, bottom);
        // kategorie: segmenty z przesuwaną pigułką
        int n = CATS.length, sel = Math.max(0, java.util.Arrays.asList(CATS).indexOf(cat));
        float find = Math.max(96, Math.min(150, x1 - x0 - 308)), sh = 22, W = Math.min(x1 - x0 - find - 8, 300), segW = (W - 4) / n;
        searchBox(g, x1 - find, y, x1, y + sh, a, mx, my, top, bottom);
        boolean searching = !search.isBlank();
        Draw.rect(g, x0, y, x0 + W, y + sh, sh / 2, Draw.alpha(0x30000000, a));
        Draw.stroke(g, x0, y, x0 + W, y + sh, sh / 2, Draw.alpha(0x0AFFFFFF, a), Draw.alpha(0x18FFFFFF, a));
        float px = x0 + 2 + segW * spring("cat", sel).update(sel, dt, 340, 25);
        // przy szukaniu kategorie przygasają – wyniki są ze wszystkich
        float pick = spring("catPick", searching ? 0 : 1).update(searching ? 0 : 1, dt, 300, 30);
        Draw.rect(g, px, y + 2, px + segW, y + sh - 2, sh / 2 - 2, Draw.alpha(0x2CFFFFFF, a * pick));
        Draw.stroke(g, px, y + 2, px + segW, y + sh - 2, sh / 2 - 2, Draw.alpha(0x2EFFFFFF, a * pick), Draw.alpha(0x0CFFFFFF, a * pick));
        for (int i = 0; i < n; i++) {
            float sx = x0 + 2 + i * segW;
            boolean over = in(mx, my, sx, y, sx + segW, y + sh) && my >= top && my < bottom;
            float h = hov("cat" + i, over && (i != sel || searching));
            Draw.string(g, Ui.clip(Component.translatable("nyx.module.cat." + CATS[i]).getString(), Draw.SEMIBOLD, 0.7f, segW - 6), sx + segW / 2, y + sh / 2 - 3.2f,
                    0.7f, 0, Draw.alpha(i == sel && !searching ? Ui.T1 : Draw.lerpColor(Ui.T2, 0xE0FFFFFF, h), a));
            final String c = CATS[i];
            if (over && (i != sel || searching)) hits.add(new Hit(sx, y, sx + segW, y + sh, () -> {
                cat = c;
                search = "";
                modAnim = 0.35f;
                modDir = 1;
                scroll = scrollTarget = 0;
            }));
        }
        y += sh + 10;

        if (searching) {
            List<Modules.Module> found = Modules.find(search);
            if (!found.isEmpty()) return cards(g, found, x0, y, x1, a, mx, my, top, bottom) + 6;
            Ui.icon(g, "icon_search", (x0 + x1) / 2, y + 40, 20, Draw.alpha(Ui.T3, a));
            Draw.string(g, Ui.clip(Component.translatable("nyx.panel.search.none", search.strip()).getString(), Draw.SEMIBOLD, 0.82f, x1 - x0), (x0 + x1) / 2, y + 60, 0.82f, 0,
                    Draw.alpha(Ui.T2, a));
            return y + 90;
        }

        // „Wszystkie”: grupy według kategorii; w każdej alfabetycznie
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

    /** Czy pisanie trafia do wyszukiwarki: siatka modułów, bez otwartych ustawień i czekania na klawisz. */
    private boolean canSearch() {
        return TABS[tab][0].equals("mods") && module == null && listening == null && !closing;
    }

    private void setSearch(String s) {
        search = s;
        scroll = scrollTarget = 0;
    }

    /** Pole szukania: pisać można od razu, bez klikania. */
    private void searchBox(GuiGraphics g, float x0, float y0, float x1, float y1, float a, int mx, int my, float top, float bottom) {
        float r = (y1 - y0) / 2, cy = (y0 + y1) / 2, sz = 0.7f;
        boolean filled = !search.isEmpty(), over = in(mx, my, x0, y0, x1, y1) && my >= top && my < bottom;
        float h = hov("find", over || filled);
        Draw.rect(g, x0, y0, x1, y1, r, Draw.alpha(0x30000000, a));
        Draw.stroke(g, x0, y0, x1, y1, r, Draw.alpha(Draw.lerpColor(0x0AFFFFFF, 0x40FFFFFF, h), a), Draw.alpha(Draw.lerpColor(0x18FFFFFF, 0x40FFFFFF, h), a));
        Ui.icon(g, "icon_search", x0 + 12, cy, 9, Draw.alpha(Draw.lerpColor(Ui.T3, Ui.T1, h), a));
        float tx = x0 + 21, max = x1 - (filled ? 20 : 8) - tx;
        // długi tekst: widać końcówkę
        String s = search;
        while (s.length() > 1 && Draw.width(Draw.text(s, Draw.SEMIBOLD), sz) > max - 3) s = s.substring(1);
        if (filled) Draw.string(g, Draw.text(s, Draw.SEMIBOLD), tx, cy - 3.2f, sz, -1, Draw.alpha(Ui.T1, a));
        else Draw.string(g, Ui.clip(Component.translatable("nyx.panel.search").getString(), Draw.REGULAR, sz, max - 3), tx + 3, cy - 3.2f, sz, -1, Draw.alpha(Ui.T3, a));
        if (time % 1.1f < 0.6f) {
            float cx = tx + (filled ? Draw.width(Draw.text(s, Draw.SEMIBOLD), sz) + 0.5f : 0);
            Draw.rect(g, cx, cy - 4.5f, cx + 1, cy + 4.5f, 0.5f, Draw.alpha(accent(), a));
        }
        if (over) hits.add(new Hit(x0, y0, x1, y1, () -> { }));
        if (filled) {
            boolean x = over && mx >= x1 - 20;
            Ui.icon(g, "icon_close", x1 - 11, cy, 7, Draw.alpha(x ? Ui.T1 : Ui.T2, a));
            if (x) hits.add(new Hit(x1 - 20, y0, x1, y1, () -> setSearch("")));
        }
    }

    /** Nagłówek grupy modów: nazwa kategorii, ile włączonych, linia. */
    private float groupHeader(GuiGraphics g, float x0, float y, float x1, float a, String category, List<Modules.Module> list) {
        int on = 0;
        for (Modules.Module m : list) if (m.enabled()) on++;
        Component name = Draw.text(Component.translatable("nyx.module.cat." + category), Draw.SEMIBOLD);
        Draw.string(g, name, x0 + 2, y + 2, 0.76f, -1, Draw.alpha(Ui.T1, a));
        Draw.string(g, Draw.text(on + " / " + list.size(), Draw.REGULAR), x0 + 8 + Draw.width(name, 0.76f), y + 2.5f, 0.7f, -1, Draw.alpha(Ui.T3, a));
        return y + 16;
    }

    // ── przebieralnia: 50 kosmetyków 3D ──

    /** Przełącznik w nagłówku: rzeczy 3D albo noże, skrzydła i peleryny. Zwraca, dokąd sięga podtytuł. */
    private float gearSwitch(GuiGraphics g, float x0, float x1, float cy, float a, int mx, int my) {
        float w = Math.min(196, x1 - x0 - 84), h = 20, sx = x1 - w, seg = (w - 4) / 2;
        Draw.rect(g, sx, cy - h / 2, x1, cy + h / 2, h / 2, Draw.alpha(0x30000000, a));
        Draw.stroke(g, sx, cy - h / 2, x1, cy + h / 2, h / 2, Draw.alpha(0x0AFFFFFF, a), Draw.alpha(0x18FFFFFF, a));
        float px = sx + 2 + seg * spring("gearSw", gearOther ? 1 : 0).update(gearOther ? 1 : 0, dt, 340, 25);
        Draw.rect(g, px, cy - h / 2 + 2, px + seg, cy + h / 2 - 2, h / 2 - 2, Draw.alpha(0x2CFFFFFF, a));
        Draw.stroke(g, px, cy - h / 2 + 2, px + seg, cy + h / 2 - 2, h / 2 - 2, Draw.alpha(0x2EFFFFFF, a), Draw.alpha(0x0CFFFFFF, a));
        for (int i = 0; i < 2; i++) {
            float bx = sx + 2 + i * seg;
            boolean sel = gearOther == (i == 1), over = in(mx, my, bx, cy - h / 2, bx + seg, cy + h / 2);
            Draw.string(g, Ui.clip(Component.translatable(i == 0 ? "nyx.gear.items" : "nyx.gear.other").getString(), Draw.SEMIBOLD, 0.66f, seg - 8), bx + seg / 2, cy - 3, 0.66f, 0,
                    Draw.alpha(sel ? Ui.T1 : Draw.lerpColor(Ui.T2, 0xE0FFFFFF, hov("gearSw" + i, over)), a));
            boolean other = i == 1;
            hits.add(new Hit(bx, cy - h / 2, bx + seg, cy + h / 2, () -> {
                if (gearOther == other) return;
                gearOther = other;
                modAnim = 0.2f;
                scroll = scrollTarget = 0;
            }));
        }
        return sx - 8;
    }

    private float dressing(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        GearStudio.frame();
        float sw = Math.max(126, Math.min(204, (x1 - x0) * 0.36f)), gx0 = x0 + sw + 10;
        stage(g, x0, top + 5, x0 + sw, bottom - 7, a, mx, my);

        // kategorie: pigułki nad siatką, nie przewijają się
        float cx = gx0, cy = top + 5, ph = 18;
        for (int i = -1; i < Gear.CATS.length; i++) {
            String id = i < 0 ? "all" : Gear.CATS[i];
            Component t = Draw.text(Component.translatable("nyx.gear.cat." + id), Draw.SEMIBOLD);
            float w = Draw.width(t, 0.66f) + 15;
            if (cx + w > x1 && cx > gx0) {
                cx = gx0;
                cy += ph + 4;
            }
            boolean on = id.equals(gearCat), over = in(mx, my, cx, cy, cx + w, cy + ph);
            float hv = hov("gcat" + id, over), k = Math.max(0, Math.min(1, spring("gcatk" + id, on ? 1 : 0).update(on ? 1 : 0, dt, 300, 26)));
            Draw.rect(g, cx, cy, cx + w, cy + ph, ph / 2, Draw.alpha(Draw.lerpColor(Draw.lerpColor(Ui.FILL, Ui.FILL_HI, hv), accent(), k), a));
            Draw.string(g, t, cx + w / 2, cy + ph / 2 - 3, 0.66f, 0, Draw.alpha(Draw.lerpColor(Draw.lerpColor(Ui.T2, Ui.T1, hv), Ui.on(accent()), k), a));
            hits.add(new Hit(cx, cy, cx + w, cy + ph, () -> {
                if (id.equals(gearCat)) return;
                gearCat = id;
                modAnim = 0.25f;
                scroll = scrollTarget = 0;
            }));
            cx += w + 4;
        }
        float gt = cy + ph + 5, head = gt - top;
        y += head - 5;

        g.enableScissor(Math.round(gx0 - 3), Math.round(gt), Math.round(x1 + 4), Math.round(bottom));
        y += 3;
        gearTry = null;
        float gap = 6, W = x1 - gx0;
        int cols = Math.max(2, (int) ((W + gap) / (W > 300 ? 84 : 72))), idx = 0;
        for (String c : Gear.CATS) {
            if (!gearCat.equals("all") && !gearCat.equals(c)) continue;
            List<Gear.Piece> list = new ArrayList<>();
            for (Gear.Piece p : Gear.ALL) if (p.cat().equals(c)) list.add(p);
            if (gearCat.equals("all")) {
                Component name = Draw.text(Component.translatable("nyx.gear.cat." + c), Draw.SEMIBOLD);
                Draw.string(g, name, gx0 + 2, y + 1, 0.74f, -1, Draw.alpha(Ui.T1, a));
                Draw.string(g, Draw.text(String.valueOf(list.size()), Draw.REGULAR), gx0 + 7 + Draw.width(name, 0.74f), y + 1.5f, 0.68f, -1, Draw.alpha(Ui.T3, a));
                y += 14;
            }
            float cw = (W - gap * (cols - 1)) / cols, ch = cw + 13;
            for (int i = 0; i < list.size(); i++) {
                float px0 = gx0 + (i % cols) * (cw + gap), py0 = y + (i / cols) * (ch + gap);
                if (py0 + ch < gt - 6 || py0 > bottom + 6) continue;
                gearCard(g, list.get(i), px0, py0, px0 + cw, py0 + ch, a, mx, my, gt, bottom, Math.min(idx + i, 10));
            }
            idx += list.size();
            y += ((list.size() + cols - 1) / cols) * (ch + gap) + 6;
        }
        MenuConfig c = MenuConfig.get();
        y = section(g, gx0 + P, y, a, "gear");
        y = toggle(g, gx0 + P, y, x1 - P, a, mx, my, gt, bottom, "gear", c.gear, v -> {
            c.gear = v;
            GearWorld.changed();
        });
        y = toggle(g, gx0 + P, y, x1 - P, a, mx, my, gt, bottom, "gearHand", c.gearHand, v -> c.gearHand = v);
        y = toggle(g, gx0 + P, y, x1 - P, a, mx, my, gt, bottom, "gearOthers", c.gearOthers, v -> c.gearOthers = v);
        closeGroup(y);
        g.disableScissor();
        return y;
    }

    private void gearCard(GuiGraphics g, Gear.Piece p, float x0, float y0, float x1, float y1, float a, int mx, int my, float top, float bottom, int idx) {
        boolean on = GearWorld.wearing(p), over = in(mx, my, x0, y0, x1, y1) && my >= top && my < bottom;
        if (over) gearTry = p;
        String key = "g_" + p.id();
        float hv = hov(key, over), pa = a * cardBack(g, key, on, x0, y0, x1, y1, 12, idx, hv, a);
        float sh = cardShift(key, idx)[0], w = x1 - x0;
        y0 += sh;
        y1 += sh;
        float z = 1 + 0.07f * hv, s = (w - 8) * z, cx = (x0 + x1) / 2, cy = y0 + 3 + (w - 8) / 2;
        var img = GearStudio.thumb(p, GearWorld.variant(p.id()), Math.round((w - 8) * (float) Minecraft.getInstance().getWindow().getGuiScale()), over, dt);
        if (img != null) {
            float in = Draw.ease(Math.min(1, spring("gin" + p.id(), 0).update(1, dt, 120, 20)));
            Draw.image(g, img, cx - s / 2, cy - s / 2, s, s, GearStudio.thumbSize(), GearStudio.thumbSize(), Draw.alpha(0xFFFFFFFF, pa * in));
        } else {
            // kółko, dopóki miniatura się liczy
            Draw.stroke(g, cx - 5, cy - 5, cx + 5, cy + 5, 5, Draw.alpha(0x40FFFFFF, pa), Draw.alpha(0x10FFFFFF, pa));
        }
        Draw.string(g, Ui.clip(Component.translatable("nyx.gear." + p.id()).getString(), Draw.SEMIBOLD, 0.60f, w - 8), cx, y1 - 12, 0.60f, 0,
                Draw.alpha(on ? Ui.T1 : Draw.lerpColor(Ui.T2, Ui.T1, hv), pa));
        if (on) {
            float r = 5, bx = x1 - 9, by = y0 + 9;
            Draw.rect(g, bx - r, by - r, bx + r, by + r, r, Draw.alpha(accent(), pa));
            Ui.icon(g, "icon_star_fill", bx, by, 6, Draw.alpha(Ui.on(accent()), pa));
        }
        if (over) hits.add(new Hit(x0, y0, x1, y1, () -> {
            GearWorld.toggle(p);
            gearFocus = p;
        }));
    }

    private static final Gear.Slot[] SLOTS = Gear.Slot.values();

    /** Lewa strona: postać w założonych rzeczach (i tej pod kursorem), miejsca, nazwa i kolory. */
    private void stage(GuiGraphics g, float x0, float y0, float x1, float y1, float a, int mx, int my) {
        MenuConfig c = MenuConfig.get();
        float cx = (x0 + x1) / 2, W = x1 - x0, H = y1 - y0;
        Draw.rect(g, x0, y0, x1, y1, 15, Draw.alpha(0x0EFFFFFF, a));
        Draw.shadow(g, cx - 12, y0 + H * 0.36f, cx + 12, y0 + H * 0.52f, 12, W * 0.36f, Draw.alpha(Draw.withAlpha(accent(), 0x34), a));
        Draw.stroke(g, x0, y0, x1, y1, 15, Draw.alpha(0x22FFFFFF, a), Draw.alpha(0x0AFFFFFF, a));

        List<GearScene.Worn> worn = new ArrayList<>();
        for (Gear.Slot s : SLOTS) {
            Gear.Piece p = gearTry != null && gearTry.slot() == s ? gearTry : c.gearWorn == null ? null : Gear.get(c.gearWorn.get(s.name()));
            if (p != null) worn.add(new GearScene.Worn(p, GearWorld.variant(p.id())));
        }
        // kadr: cała postać albo zbliżenie na wybraną kategorię
        float[] cam = switch (gearCat) {
            case "hats", "crowns" -> new float[]{34, 32.5f, 0.42f, 0.10f};
            case "face" -> new float[]{17, 27.4f, 0.36f, 0.05f};
            case "neck" -> new float[]{24, 21.5f, 0.25f, 0.06f};
            case "hands" -> new float[]{29, 15.5f, -0.50f, 0.10f};
            case "feet" -> new float[]{21, 6.5f, -0.55f, 0.26f};
            default -> new float[]{46, 21.2f, 0.42f, 0.08f};
        };
        // dół kadru zajmuje pasek z nazwą i kolorami
        float avail = (H - 42) / H, mid = avail / 2 + 0.01f;
        float span = Math.max(cam[0] / avail, 21 * H / W * (cam[0] > 40 ? 1.12f : cam[0] / 34));
        span = spring("gspan", span).update(span, dt, 130, 21);
        float ccy = spring("gcy", cam[1]).update(cam[1], dt, 130, 21), yaw = spring("gyaw", cam[2]).update(cam[2], dt, 90, 17);
        if (!draggingStage) gearPitch = Draw.approach(gearPitch, 0, 1.2f, dt);
        yaw += gearYaw + 0.30f * (float) Math.sin(time * 0.55f);
        float gs = (float) Minecraft.getInstance().getWindow().getGuiScale();
        // cień na podłodze
        if (gearCat.equals("all") || gearCat.equals("feet")) {
            float unit = H / span, fy = y0 + H * mid + ccy * unit, r = 9.5f * unit;
            if (fy < y1 - 6) Draw.shadow(g, cx - r * 0.7f, fy - 1.5f, cx + r * 0.7f, fy + 1.5f, 1.5f, r * 0.35f, Draw.alpha(0x70000000, a));
        }
        var img = GearStudio.stage(GearStudio.skin(skin.get()), worn, yaw, cam[3] + gearPitch, span, ccy, mid, Math.round(W * gs), Math.round(H * gs), time);
        if (img != null) Draw.image(g, img, x0, y0, W, H, GearStudio.stageW(), GearStudio.stageH(), Draw.alpha(0xFFFFFFFF, a), 15);
        hits.add(new Hit(x0, y0, x1, y1, () -> draggingStage = true));

        // miejsca na rzeczy: kliknięcie zdejmuje
        float t = Math.min(23, (H - 64) / 5 - 4);
        for (int i = 0; i < SLOTS.length; i++) {
            float tx = x0 + 7, ty = y0 + 8 + i * (t + 4);
            Gear.Piece p = c.gearWorn == null ? null : Gear.get(c.gearWorn.get(SLOTS[i].name()));
            boolean over = in(mx, my, tx, ty, tx + t, ty + t);
            float hv = hov("gslot" + i, over && p != null);
            Draw.rect(g, tx, ty, tx + t, ty + t, 7, Draw.alpha(p != null ? 0xA0101015 : 0x40101015, a));
            Draw.stroke(g, tx, ty, tx + t, ty + t, 7, Draw.alpha(p != null ? Draw.lerpColor(0x30FFFFFF, Ui.RED, hv) : 0x14FFFFFF, a), Draw.alpha(0x0CFFFFFF, a));
            if (p == null) continue;
            var th = GearStudio.thumb(p, GearWorld.variant(p.id()), Math.max(64, GearStudio.thumbSize()), false, 0);
            if (th != null) Draw.image(g, th, tx + 1.5f, ty + 1.5f, t - 3, t - 3, GearStudio.thumbSize(), GearStudio.thumbSize(), Draw.alpha(0xFFFFFFFF, a * (1 - 0.6f * hv)));
            if (hv > 0.02f) Ui.icon(g, "icon_close", tx + t / 2, ty + t / 2, 8, Draw.alpha(0xFFFFFFFF, a * hv));
            hits.add(new Hit(tx, ty, tx + t, ty + t, () -> {
                GearWorld.toggle(p);
                if (gearFocus == p) gearFocus = null;
            }));
        }
        if (!worn.isEmpty() && c.gearWorn != null && !c.gearWorn.isEmpty()) {
            roundButton(g, "gearClear", "icon_refresh", x1 - 16, y0 + 17, 9, a, mx, my, () -> {
                c.gearWorn.clear();
                gearFocus = null;
                GearWorld.changed();
            });
        }

        // nazwa i kolory rzeczy, na której stoi wybór
        Gear.Piece f = gearTry != null ? gearTry : gearFocus;
        if (gearTry == null && !gearCat.equals("all") && (f == null || !f.cat().equals(gearCat))) {
            // w kategorii: to, co z niej masz na sobie
            for (GearScene.Worn w : worn) if (w.piece().cat().equals(gearCat)) f = w.piece();
        }
        if (f == null) for (Gear.Slot s : SLOTS) if (f == null && c.gearWorn != null) f = Gear.get(c.gearWorn.get(s.name()));
        float by = y1 - 36;
        if (f == null) {
            Draw.string(g, Ui.clip(Component.translatable("nyx.gear.hint").getString(), Draw.REGULAR, 0.64f, W - 16), cx, y1 - 17, 0.64f, 0, Draw.alpha(Ui.T3, a));
            return;
        }
        Draw.rect(g, x0 + 6, by - 3, x1 - 6, y1 - 6, 11, Draw.alpha(0xC40A0A0E, a));
        Draw.stroke(g, x0 + 6, by - 3, x1 - 6, y1 - 6, 11, Draw.alpha(0x1CFFFFFF, a), Draw.alpha(0x0AFFFFFF, a));
        Draw.string(g, Ui.clip(Component.translatable("nyx.gear." + f.id()).getString(), Draw.SEMIBOLD, 0.76f, W - 24), cx, by + 2, 0.76f, 0, Draw.alpha(Ui.T1, a));
        int n = Gear.COLORS.length, sel = GearWorld.variant(f.id());
        float r = Math.min(5, (W - 28) / n / 2 - 1), step = (W - 28 - 2 * r) / (n - 1), sy = by + 20;
        for (int i = 0; i < n; i++) {
            float sx = x0 + 14 + r + i * step;
            boolean over = in(mx, my, sx - step / 2, sy - 7, sx + step / 2, sy + 7);
            float hv = hov("gcol" + i, over), rr = r + hv * 0.8f - (i == sel ? 1.4f : 0);
            if (i == sel) Draw.stroke(g, sx - r - 0.8f, sy - r - 0.8f, sx + r + 0.8f, sy + r + 0.8f, r + 0.8f, Draw.alpha(0xFFFFFFFF, a), Draw.alpha(0xFFFFFFFF, a), 1);
            Draw.rect(g, sx - rr, sy - rr, sx + rr, sy + rr, rr, Draw.alpha(Gear.color(f, i), a));
            Draw.stroke(g, sx - rr, sy - rr, sx + rr, sy + rr, rr, Draw.alpha(0x40FFFFFF, a), Draw.alpha(0x18FFFFFF, a));
            Gear.Piece p = f;
            int v = i;
            if (over) hits.add(new Hit(sx - step / 2, sy - 7, sx + step / 2, sy + 7, () -> {
                GearWorld.color(p, v);
                gearFocus = p;
            }));
        }
    }

    /** Kosmetyki: duże karty modeli 3D z podglądem, pod nimi peleryny i animacje. */
    private float cosmeticsGrid(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        //#if MC >= 12111
        float gap = 8, cw = (x1 - x0 - gap) / 2, ch = 148;
        previewCard(g, Modules.get("knives"), Knives.preview(160, time), 160, 160, x0, y, x0 + cw, y + ch, a, mx, my, top, bottom, 0, Knives.SOON);
        previewCard(g, Modules.get("wings"), Wings.preview(time), 200, 140, x0 + cw + gap, y, x1, y + ch, a, mx, my, top, bottom, 1, false);
        y += ch + 14;
        //#endif
        Draw.string(g, Draw.text(Component.translatable("nyx.panel.section.capesAnims"), Draw.SEMIBOLD), x0 + 2, y, 0.76f, -1, Draw.alpha(Ui.T1, a));
        y += 14;
        List<Modules.Module> rest = new ArrayList<>();
        for (Modules.Module m : Modules.ALL) {
            if (m.category().equals("cosmetics") && !m.id().equals("knives") && !m.id().equals("wings")) rest.add(m);
        }
        return cards(g, rest, x0, y, x1, a, mx, my, top, bottom);
    }

    private void previewCard(GuiGraphics g, Modules.Module m, net.minecraft.resources.Identifier img, int iw, int ih, float x0, float y0, float x1,
                             float y1, float a, int mx, int my, float top, float bottom, int idx, boolean soon) {
        if (m == null) return;
        String id = m.id();
        boolean on = m.enabled() && !soon;
        boolean over = !soon && in(mx, my, x0, y0, x1, y1) && my >= top && my < bottom;
        float hv = hov("pc" + id, over);
        float pa = a * cardBack(g, id, on, x0, y0, x1, y1, 15, idx, hv, a);
        float[] sh = cardShift(id, idx);
        y0 += sh[0];
        y1 += sh[0];
        // podgląd 3D na miękkiej poświacie
        float ph = y1 - y0 - 42, pw = ph * iw / (float) ih, cx = (x0 + x1) / 2, cy = y0 + 4 + ph / 2;
        if (pw > x1 - x0 - 16) {
            pw = x1 - x0 - 16;
            ph = pw * ih / (float) iw;
        }
        Draw.shadow(g, cx - 14, cy - 18, cx + 14, cy + 10, 14, 26, Draw.alpha(Draw.withAlpha(accent(), 0x30), pa * (0.5f + 0.5f * hv)));
        float z = 1 + 0.05f * hv;
        Draw.image(g, img, cx - pw * z / 2, cy - ph * z / 2, pw * z, ph * z, iw, ih, Draw.alpha(soon ? 0x66FFFFFF : 0xFFFFFFFF, pa));
        float tw = 27, tH = 16, tx = x1 - 12 - tw, ty = y1 - 31;
        if (soon) {
            Component badge = Draw.text(Component.translatable("nyx.panel.soon"), Draw.SEMIBOLD);
            Draw.string(g, badge, x1 - 12, y1 - 28, 0.7f, 1, Draw.alpha(Ui.T2, pa));
        } else {
            drawSwitch(g, tx, ty, tw, tH, on, "msw" + id, pa);
        }
        float max = x1 - x0 - 24 - tw - 8;
        Draw.string(g, Ui.clip(m.name().getString(), Draw.SEMIBOLD, 0.88f, max), x0 + 12, y1 - 31, 0.88f, -1, Draw.alpha(Ui.T1, pa));
        Draw.string(g, Ui.clip(Component.translatable("nyx.module." + id + ".desc").getString(), Draw.REGULAR, 0.64f, max), x0 + 12, y1 - 19, 0.64f, -1,
                Draw.alpha(Ui.T3, pa));
        if (over) {
            hits.add(new Hit(x0, y0, x1, y1, () -> openModule(id)));
            hits.add(new Hit(tx - 4, ty - 4, tx + tw + 4, ty + tH + 4, () -> Modules.toggle(m)));
        }
    }

    /** Przesunięcie karty: wjazd po kolei od dołu i lekkie uniesienie pod kursorem. */
    private float[] cardShift(String id, int idx) {
        float pop = Draw.ease(modAnim * 1.7f - idx * 0.09f);
        return new float[]{(1 - pop) * 10 - 1.5f * Math.max(0, spring("lift" + id, 0).x), pop};
    }

    /** Tło karty modułu; włączona ma tafę i krawędź w kolorze akcentu. Zwraca krycie wejścia (0..1). */
    private float cardBack(GuiGraphics g, String id, boolean on, float x0, float y0, float x1, float y1, float r, int idx, float hv, float a) {
        spring("lift" + id, 0).update(hv > 0.5f ? 1 : 0, dt, 280, 16);
        float k = Math.max(0, Math.min(1, spring("mon" + id, on ? 1 : 0).update(on ? 1 : 0, dt, 260, 24)));
        float[] sh = cardShift(id, idx);
        y0 += sh[0];
        y1 += sh[0];
        a *= sh[1];
        if (hv > 0.02f) Draw.shadow(g, x0, y0, x1, y1, r, 7, Draw.alpha(0x40000000, a * hv));
        int accent = accent();
        Draw.rect(g, x0, y0, x1, y1, r, Draw.alpha(Draw.lerpColor(Draw.lerpColor(0x0EFFFFFF, 0x1AFFFFFF, hv), Draw.withAlpha(accent, 0x1C + (int) (0x0C * hv)), k), a));
        Draw.stroke(g, x0, y0, x1, y1, r, Draw.alpha(Draw.lerpColor(0x1CFFFFFF, Draw.withAlpha(accent, 0x70), k), a),
                Draw.alpha(Draw.lerpColor(0x0AFFFFFF, Draw.withAlpha(accent, 0x1C), k), a));
        return sh[1];
    }

    /** Siatka „pigułek” do wyboru (modele, skórki); opcjonalna kropka koloru przy każdej. */
    private float chips(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom, String key, String[] options,
                        int value, int cols, int[] dots, java.util.function.IntConsumer set) {
        line(g, x0, y, a);
        title(g, key, x0, y + 8, x1 - x0, a);
        y += 21;
        float gap = 5, w = (x1 - x0 - gap * (cols - 1)) / cols, h = 21;
        for (int i = 0; i < options.length; i++) {
            float cx = x0 + (i % cols) * (w + gap), cy = y + (i / cols) * (h + gap);
            boolean over = in(mx, my, cx, cy, cx + w, cy + h) && my >= top && my < bottom;
            float hv = hov("chip" + key + i, over), k = Math.max(0, Math.min(1, spring("chipk" + key + i, i == value ? 1 : 0).update(i == value ? 1 : 0, dt, 300, 26)));
            Draw.rect(g, cx, cy, cx + w, cy + h, h / 2, Draw.alpha(Draw.lerpColor(Draw.lerpColor(Ui.FILL, Ui.FILL_HI, hv), Draw.withAlpha(accent(), 0x38), k), a));
            Draw.stroke(g, cx, cy, cx + w, cy + h, h / 2, Draw.alpha(Draw.lerpColor(0x14FFFFFF, Draw.withAlpha(accent(), 0xB0), k), a),
                    Draw.alpha(Draw.lerpColor(0x08FFFFFF, Draw.withAlpha(accent(), 0x50), k), a));
            float tx = cx + w / 2, max = w - 14;
            if (dots != null) {
                Draw.rect(g, cx + 7, cy + h / 2 - 4, cx + 15, cy + h / 2 + 4, 4, Draw.alpha(dots[i], a));
                tx += 6;
                max -= 14;
            }
            Draw.string(g, Ui.clip(Component.translatable("nyx.panel." + options[i]).getString(), Draw.SEMIBOLD, 0.7f, max), tx, cy + h / 2 - 3.2f, 0.7f, 0,
                    Draw.alpha(Draw.lerpColor(0xB8FFFFFF, Ui.T1, Math.max(k, hv)), a));
            final int v = i;
            if (over) hits.add(new Hit(cx, cy, cx + w, cy + h, () -> {
                set.accept(v);
                MenuConfig.save();
            }));
        }
        return y + ((options.length + cols - 1) / cols) * (h + gap) + 5;
    }

    private float bigPreview(GuiGraphics g, net.minecraft.resources.Identifier img, int iw, int ih, float x0, float y, float x1, float a) {
        float h = 150, w = h * iw / ih, cx = (x0 + x1) / 2, cy = y + 4 + h / 2;
        Draw.shadow(g, cx - 18, cy - 22, cx + 18, cy + 14, 18, 40, Draw.alpha(Draw.withAlpha(accent(), 0x30), a));
        Draw.image(g, img, cx - w / 2, y + 4, w, h, iw, ih, Draw.alpha(0xFFFFFFFF, a));
        return y + h + 8;
    }

    //#if MC >= 12111
    private float knifeSettings(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        y = bigPreview(g, Knives.preview(160, time), 160, 160, x0, y, x1, a);
        float bx = x0;
        float y2 = button(g, bx, y, a, mx, my, top, bottom, "nyx.panel.kn.inspect", Knives::inspect);
        Component t = Draw.text(Component.translatable("nyx.panel.kn.inspect"), Draw.SEMIBOLD);
        Component t2 = Draw.text(Component.translatable("nyx.panel.kn.equip"), Draw.SEMIBOLD);
        float bx2 = bx + Draw.width(t, 0.74f) + 30;
        button(g, bx2, y, a, mx, my, top, bottom, "nyx.panel.kn.equip", Knives::previewEquip);
        button(g, bx2 + Draw.width(t2, 0.74f) + 30, y, a, mx, my, top, bottom, "nyx.panel.kn.spin", Knives::demoSpin);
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
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "knRightSpin", c.knRightSpin, v -> c.knRightSpin = v);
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
        int cols = x1 - x0 >= 500 ? 3 : 2;
        float gap = 8, cw = (x1 - x0 - gap * (cols - 1)) / cols, chh = 70;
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
        float pa = a * cardBack(g, id, on, x0, y0, x1, y1, 14, idx, hv, a);
        float sh = cardShift(id, idx)[0];
        y0 += sh;
        y1 += sh;
        float tile = 24, tw = 27, tH = 16, tx = x1 - 11 - tw, ty = y0 + 11 + (tile - tH) / 2;
        Ui.iconTile(g, m.icon(), x0 + 11, y0 + 11, tile, 8, Math.max(0, Math.min(1, spring("mon" + id, 0).x)), pa);
        drawSwitch(g, tx, ty, tw, tH, on, "msw" + id, pa);
        float max = x1 - x0 - 22;
        Draw.string(g, Ui.clip(m.name().getString(), Draw.SEMIBOLD, 0.86f, max), x0 + 11, y0 + 42, 0.86f, -1, Draw.alpha(Ui.T1, pa));
        Draw.string(g, Ui.clip(Component.translatable("nyx.module." + id + ".desc").getString(), Draw.REGULAR, 0.64f, max), x0 + 11, y0 + 54, 0.64f, -1,
                Draw.alpha(Ui.T3, pa));
        if (over) {
            hits.add(new Hit(x0, y0, x1, y1, () -> openModule(id)));
            hits.add(new Hit(tx - 4, ty - 4, tx + tw + 4, ty + tH + 4, () -> Modules.toggle(m)));
        }
        // skrót: zawsze, gdy jest ustawiony; pusty dopiero po najechaniu
        boolean show = Modules.bind(m) >= 0 || id.equals(listening);
        if (show || hv > 0.02f) bindChip(g, m, tx - 7, y0 + 11 + tile / 2 - 7, tx - 7 - (x0 + 11 + tile + 6), pa * (show ? 1 : hv), mx, my, top, bottom);
    }

    private void drawSwitch(GuiGraphics g, float tx, float ty, float tw, float tH, boolean value, String key, float a) {
        float t = value ? 1 : 0;
        float k = spring(key, t).update(t, dt, 300, 26);
        Draw.Spring knob = spring(key + "k", t);
        knob.update(t, dt, 340, 22);
        Ui.toggle(g, tx, ty, tw, tH, k, knob, a);
    }

    /** Lock items: klawisz blokowania slotu (kliknij i naciśnij nowy). */
    private float lockSettings(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        return keyRow(g, x0, y, x1, a, mx, my, top, bottom, "lockKey", MenuConfig.get().lockKey);
    }

    /** Wiersz z klawiszem funkcji: kliknięcie czeka na nowy klawisz (zapis w keyPressed). */
    private float keyRow(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom, String key, int value) {
        float rh = 34;
        line(g, x0, y, a);
        boolean wait = key.equals(listening);
        boolean over = in(mx, my, x0 - P, Math.max(y, top), x1 + P, Math.min(y + rh, bottom));
        float h = hov("row" + key, over);
        rowHover(g, x0, y, x1, rh, h, a);
        String label = wait ? Component.translatable("nyx.module.press").getString() : Modules.keyName(value);
        float w = keyChip(g, label, x1, y + rh / 2 - 7, 110, wait, true, h, a);
        title(g, key, x0, y + 8, x1 - x0 - w - 10, a);
        Draw.string(g, Ui.clip(Component.translatable("nyx.panel." + key + ".desc").getString(), Draw.REGULAR, 0.66f, x1 - x0 - w - 10), x0, y + 19.5f, 0.66f, -1,
                Draw.alpha(Ui.T3, a));
        if (over) hits.add(new Hit(x0 - P, y, x1 + P, y + rh, () -> listening = wait ? null : key));
        return y + rh;
    }

    private float bubbleSettings(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "buSize", c.buSize, v -> c.buSize = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "buStretch", c.buStretch, v -> c.buStretch = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "buWobble", c.buWobble, v -> c.buWobble = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "buStrength", c.buStrength, v -> c.buStrength = v);
        y = swatches(g, x0, y, x1, a, mx, my, top, bottom, "buColor", c.buColor, v -> c.buColor = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "buFilm", c.buFilm, v -> c.buFilm = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "buMove", c.buMove, v -> c.buMove = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "buOthers", c.buOthers, v -> c.buOthers = v);
        return infoRow(g, x0, y, x1, a, "nyx.bubble.info");
    }

    private float freelookSettings(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        y = keyRow(g, x0, y, x1, a, mx, my, top, bottom, "flKey", c.flKey);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "flToggle", c.flToggle, v -> c.flToggle = v);
        return infoRow(g, x0, y, x1, a, "nyx.freelook.info");
    }

    private float jumpSettings(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        firstRow = false;
        y = jumpTiles(g, x0, y + 8, x1, a, mx, my, top, bottom);
        y = choice(g, x0, y, x1, a, mx, my, top, bottom, "jcWhen", new String[]{"jcWhen.jump", "jcWhen.land", "jcWhen.both"}, c.jcWhen, v -> c.jcWhen = v);
        y = section(g, x0, y + 4, a, "jcColors");
        y = choice(g, x0, y, x1, a, mx, my, top, bottom, "jcColorMode", COLOR_MODES, c.jcColorMode, v -> c.jcColorMode = v);
        if (c.jcColorMode != 2) y = swatches(g, x0, y, x1, a, mx, my, top, bottom, "jcColor", c.jcColor, v -> c.jcColor = v);
        if (c.jcColorMode == 1) y = swatches(g, x0, y, x1, a, mx, my, top, bottom, "jcColor2", c.jcColor2, v -> c.jcColor2 = v);
        y = section(g, x0, y + 4, a, "jcLook");
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "jcSize", c.jcSize, String.format(java.util.Locale.ROOT, "%.1f m", JumpCircles.radius(c) * 2), v -> c.jcSize = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "jcTime", c.jcTime, String.format(java.util.Locale.ROOT, "%.1f s", JumpCircles.life(c)), v -> c.jcTime = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "jcGlow", c.jcGlow, v -> c.jcGlow = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "jcSpin", c.jcSpin, String.format(java.util.Locale.ROOT, "%+d%%", Math.round(c.jcSpin * 200 - 100)),
                v -> c.jcSpin = Math.abs(v - 0.5f) < 0.03f ? 0.5f : v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "jcWall", c.jcWall, v -> c.jcWall = v);
        //#if MC >= 12111
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "jcSparks", c.jcSparks, v -> c.jcSparks = v);
        //#endif
        return toggle(g, x0, y, x1, a, mx, my, top, bottom, "jcOthers", c.jcOthers, v -> c.jcOthers = v);
    }

    /** Style kółek z podglądem wzoru w wybranym kolorze. */
    private float jumpTiles(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        int cols = 4;
        float gap = 6, w = (x1 - x0 - gap * (cols - 1)) / cols, h = 62;
        for (int i = 0; i < JumpCircles.STYLES.length; i++) {
            String s = JumpCircles.STYLES[i];
            float x = x0 + i % cols * (w + gap), ty = y + i / cols * (h + gap);
            boolean on = c.jcStyle == i, over = in(mx, my, x, ty, x + w, ty + h) && my >= top && my < bottom;
            float hv = hov("jct" + s, over);
            Draw.rect(g, x, ty, x + w, ty + h, 10, Draw.alpha(on ? Draw.withAlpha(accent(), 0x34) : Draw.lerpColor(0x12FFFFFF, 0x22FFFFFF, hv), a));
            int edge = Draw.alpha(on ? Draw.withAlpha(accent(), 0xB0) : 0x1AFFFFFF, a);
            Draw.stroke(g, x, ty, x + w, ty + h, 10, edge, edge);
            var tex = ty + h > top && ty < bottom ? JumpCircles.preview(s) : null;
            if (tex != null) {
                int col = 0xFF000000 | JumpCircles.color(c, (i % 6) / 6f, 0);
                G2.push(g);
                G2.translate(g, x + w / 2, ty + 25);
                if (on || over) G2.rotate(g, (System.currentTimeMillis() % 12566) / 2000f);
                G2.scale(g, 42 / 192f, 42 / 192f);
                G2.blit(g, tex, -96, -96, 0, 0, 192, 192, 192, 192, 192, 192, Draw.alpha(col, a));
                G2.pop(g);
            }
            Draw.string(g, Ui.clip(Component.translatable("nyx.panel.jcStyle." + s).getString(), Draw.SEMIBOLD, 0.62f, w - 8), x + w / 2, ty + h - 12, 0.62f, 0,
                    Draw.alpha(on ? Ui.T1 : Ui.T2, a));
            final int idx = i;
            if (over) hits.add(new Hit(x, ty, x + w, ty + h, () -> {
                c.jcStyle = idx;
                MenuConfig.save();
            }));
        }
        return y + (JumpCircles.STYLES.length + cols - 1) / cols * (h + gap) + 4;
    }

    /** Pigułka z nazwą klawisza wyrównana do prawej (xr); przy nasłuchiwaniu pulsuje akcentem. Zwraca szerokość. */
    private float keyChip(GuiGraphics g, String label, float xr, float y, float max, boolean wait, boolean set, float hv, float a) {
        float sz = 0.66f, h = 14;
        Component t = Ui.clip(label, Draw.SEMIBOLD, sz, Math.max(10, max - 23));
        float w = Draw.width(t, sz) + 23, x0 = xr - w;
        int bg = wait ? Draw.withAlpha(accent(), 0x48 + (int) (0x30 * (0.5f + 0.5f * Math.sin(time * 6)))) : Draw.lerpColor(Ui.FILL, 0x2CFFFFFF, hv);
        int fg = Draw.alpha(set || wait ? Ui.T1 : Ui.T2, a);
        Draw.rect(g, x0, y, xr, y + h, h / 2, Draw.alpha(bg, a));
        Draw.stroke(g, x0, y, xr, y + h, h / 2, Draw.alpha(0x1CFFFFFF, a), Draw.alpha(0x0AFFFFFF, a));
        Ui.icon(g, "icon_key", x0 + 9.5f, y + h / 2, 6.5f, fg);
        Draw.string(g, t, x0 + 16, y + h / 2 - 3, sz, -1, fg);
        return w;
    }

    /** Pigułka ze skrótem (wyrównana do prawej krawędzi xr). Zwraca jej szerokość. */
    private float bindChip(GuiGraphics g, Modules.Module m, float xr, float y, float max, float a, int mx, int my, float top, float bottom) {
        boolean wait = m.id().equals(listening);
        int key = Modules.bind(m);
        String label = wait ? Component.translatable("nyx.module.press").getString()
                : key >= 0 ? Modules.keyName(key) : Component.translatable("nyx.module.bind").getString();
        float[] hv = hover.computeIfAbsent("bind" + m.id(), k -> new float[1]);
        float w = keyChip(g, label, xr, y, max, wait, key >= 0, hv[0], a);
        boolean over = in(mx, my, xr - w, y, xr, y + 14) && my >= top && my < bottom;
        hov("bind" + m.id(), over);
        if (over) hits.add(new Hit(xr - w, y, xr, y + 14, () -> listening = wait ? null : m.id()));
        return w;
    }

    /** Nagłówek okna w ustawieniach modułu: wstecz, ikona, nazwa, skrót i przełącznik (nie przewija się). */
    private void moduleHeader(GuiGraphics g, Modules.Module m, float x0, float cy, float xr, float a, int mx, int my) {
        boolean on = m.enabled();
        float k = Math.max(0, Math.min(1, spring("mon" + m.id(), on ? 1 : 0).update(on ? 1 : 0, dt, 260, 24)));
        hits.add(new Hit(x0, cy - 9, x0 + 18, cy + 9, () -> openModule(null)));
        float h = hov("backc", in(mx, my, x0, cy - 9, x0 + 18, cy + 9));
        Draw.rect(g, x0, cy - 9, x0 + 18, cy + 9, 9, Draw.alpha(Draw.lerpColor(Ui.FILL, 0x30FFFFFF, h), a));
        Draw.string(g, Draw.text("‹", Draw.SEMIBOLD), x0 + 8.6f - h, cy - 7.4f, 1.5f, 0, Draw.alpha(Draw.lerpColor(0xB0FFFFFF, 0xFFFFFFFF, h), a));
        Ui.iconTile(g, m.icon(), x0 + 25, cy - 11, 22, 7, k, a);
        float tw = 27, tH = 16, tx = xr - tw, ty = cy - tH / 2;
        drawSwitch(g, tx, ty, tw, tH, on, "msw" + m.id(), a);
        hits.add(new Hit(tx - 4, ty - 4, tx + tw + 4, ty + tH + 4, () -> Modules.toggle(m)));
        float nx = x0 + 54;
        float chip = bindChip(g, m, tx - 7, cy - 7, Math.max(40, (tx - nx) * 0.45f), a, mx, my, 0, height);
        float max = tx - 14 - chip - nx;
        Draw.string(g, Ui.clip(m.name().getString(), Draw.BOLD, 1.02f, max), nx, cy - 9.5f, 1.02f, -1, Draw.alpha(Ui.T1, a));
        Draw.string(g, Ui.clip(Component.translatable("nyx.module." + m.id() + ".desc").getString(), Draw.REGULAR, 0.64f, max), nx, cy + 3, 0.64f, -1,
                Draw.alpha(Ui.T3, a));
    }

    private float modulePage(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        Modules.Module m = Modules.get(module);
        if (m == null) {
            module = null;
            return y;
        }
        MenuConfig c = MenuConfig.get();
        openGroup(g, x0, y, a, "main");
        return switch (m.id()) {
            //#if MC >= 12111
            case "lyrics" -> lyricsSettings(g, x0, y, x1, a, mx, my, top, bottom);
            //#endif
            case "hand" -> handSettings(g, x0, y, x1, a, mx, my, top, bottom);
            //#if MC >= 12111
            case "shaders" -> shaderSettings(g, x0, y, x1, a, mx, my, top, bottom);
            //#endif
            case "sky" -> skySettings(g, x0, y, x1, a, mx, my, top, bottom);
            case "fonts" -> fontSettings(g, x0, y, x1, a, mx, my, top, bottom);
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
            case "hitsounds" -> hitSoundSettings(g, x0, y, x1, a, mx, my, top, bottom);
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
            case "lowhp" -> {
                float yy = slider(g, x0, y, x1, a, mx, my, top, bottom, "lhHealth", c.lhHealth, LowHp.hearts(c) + " \u2764", v -> c.lhHealth = v);
                yy = toggle(g, x0, yy, x1, a, mx, my, top, bottom, "lhVoice", c.lhVoice, v -> c.lhVoice = v);
                yy = toggle(g, x0, yy, x1, a, mx, my, top, bottom, "lhSound", c.lhSound, v -> c.lhSound = v);
                yy = slider(g, x0, yy, x1, a, mx, my, top, bottom, "lhVolume", c.lhVolume, v -> c.lhVolume = v);
                yy = toggle(g, x0, yy, x1, a, mx, my, top, bottom, "lhFood", c.lhFood, v -> c.lhFood = v);
                if (c.lhFood) yy = slider(g, x0, yy, x1, a, mx, my, top, bottom, "lhFoodLevel", c.lhFoodLevel, LowHp.food(c) + " / 10", v -> c.lhFoodLevel = v);
                yield toggle(g, x0, yy, x1, a, mx, my, top, bottom, "lhTest", false, v -> LowHp.test());
            }
            case "bubble" -> bubbleSettings(g, x0, y, x1, a, mx, my, top, bottom);
            case "freelook" -> freelookSettings(g, x0, y, x1, a, mx, my, top, bottom);
            case "jumpcircles" -> jumpSettings(g, x0, y, x1, a, mx, my, top, bottom);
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
            case "keys", "effects", "counter" -> packSettings(g, module, x0, y, x1, a, mx, my, top, bottom);
            case "target" -> targetSettings(g, x0, y, x1, a, mx, my, top, bottom);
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
            case "wet" -> {
                float yy = choice(g, x0, y, x1, a, mx, my, top, bottom, "wetMode", new String[]{"wetMode.rain", "wetMode.always"}, c.wetMode,
                        v -> c.wetMode = v);
                yy = toggle(g, x0, yy, x1, a, mx, my, top, bottom, "wetRain", c.wetRain, v -> c.wetRain = v);
                yy = toggle(g, x0, yy, x1, a, mx, my, top, bottom, "wetStreaks", c.wetStreaks, v -> c.wetStreaks = v);
                yy = slider(g, x0, yy, x1, a, mx, my, top, bottom, "wetReflect", c.wetReflect, v -> c.wetReflect = v);
                yy = slider(g, x0, yy, x1, a, mx, my, top, bottom, "wetPuddles", c.wetPuddles, v -> c.wetPuddles = v);
                yy = slider(g, x0, yy, x1, a, mx, my, top, bottom, "wetRipples", c.wetRipples, v -> c.wetRipples = v);
                yield choice(g, x0, yy, x1, a, mx, my, top, bottom, "wetQuality", new String[]{"mbQuality.low", "mbQuality.mid", "mbQuality.high"},
                        c.wetQuality, v -> c.wetQuality = v);
            }
            case "atmo" -> {
                float yy = choice(g, x0, y, x1, a, mx, my, top, bottom, "atmoMood",
                        new String[]{"atmoMood.auto", "atmoMood.gold", "atmoMood.cold", "atmoMood.pink", "atmoMood.dark"}, c.atmoMood, v -> c.atmoMood = v);
                yy = slider(g, x0, yy, x1, a, mx, my, top, bottom, "atmoHaze", c.atmoHaze, v -> c.atmoHaze = v);
                yy = slider(g, x0, yy, x1, a, mx, my, top, bottom, "atmoGround", c.atmoGround, v -> c.atmoGround = v);
                yy = slider(g, x0, yy, x1, a, mx, my, top, bottom, "atmoRays", c.atmoRays, v -> c.atmoRays = v);
                yy = slider(g, x0, yy, x1, a, mx, my, top, bottom, "atmoMotes", c.atmoMotes, v -> c.atmoMotes = v);
                yield choice(g, x0, yy, x1, a, mx, my, top, bottom, "atmoType",
                        new String[]{"atmoType.auto", "atmoType.dust", "atmoType.fireflies", "atmoType.snow", "atmoType.sparks", "atmoType.petals"}, c.atmoType,
                        v -> c.atmoType = v);
            }
            case "glass" -> {
                float yy = infoRow(g, x0, y, x1, a, "nyx.module.glass.info");
                yield toggle(g, x0, yy, x1, a, mx, my, top, bottom, "glassHand", c.glassHand, v -> c.glassHand = v);
            }
            //#if MC >= 12111
            case "guiblur" -> blurSettings(g, x0, y, x1, a, mx, my, top, bottom);
            //#endif
            default -> infoRow(g, x0, y, x1, a, "nyx.module." + m.id() + ".info");
        };
    }

    private float infoRow(GuiGraphics g, float x0, float y, float x1, float a, String key) {
        firstRow = false;
        float yy = y + 9;
        for (Component l : Ui.wrap(Component.translatable(key).getString(), Draw.REGULAR, 0.7f, x1 - x0)) {
            Draw.string(g, l, x0, yy, 0.7f, -1, Draw.alpha(Ui.T2, a));
            yy += 10;
        }
        return yy + 3;
    }

    //#if MC >= 12111
    private float lyricsSettings(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        y = lyricsPreview(g, x0, y, x1, a);
        y = choice(g, x0, y, x1, a, mx, my, top, bottom, "lyMode", new String[]{"lyMode.line", "lyMode.word", "lyMode.scatter"}, c.lyMode,
                v -> c.lyMode = v);
        y = choice(g, x0, y, x1, a, mx, my, top, bottom, "lyAnchor", new String[]{"lyAnchor.follow", "lyAnchor.fixed", "lyAnchor.sky"}, c.lyAnchor,
                v -> c.lyAnchor = v);
        if (Fonts.lyrics() == null) y = choice(g, x0, y, x1, a, mx, my, top, bottom, "lyFont",
                new String[]{"lyFont.bold", "lyFont.semi", "lyFont.regular", "lyFont.mc", "lyFont.uniform"}, c.lyFont, v -> c.lyFont = v);
        y = section(g, x0, y + 4, a, "lyColors");
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "lyCover", c.lyCover, v -> c.lyCover = v);
        if (!c.lyCover) y = swatches(g, x0, y, x1, a, mx, my, top, bottom, "lyColor", c.lyColor, v -> c.lyColor = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "lyGradient", c.lyGradient, v -> c.lyGradient = v);
        if (c.lyGradient && !c.lyCover) y = swatches(g, x0, y, x1, a, mx, my, top, bottom, "lyColor2", c.lyColor2, v -> c.lyColor2 = v);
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
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "lyNext", c.lyNext, v -> c.lyNext = v);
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

    /** Czego dotyczą suwaki w module „Item w ręce”: "" = wszystko, „@sword” = grupa, „minecraft:mace” = jeden item. */
    private static String handTarget = "";

    private float handSettings(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        String t = handTarget;
        MenuConfig.Hold h = ViewModel.view(t);
        firstRow = false;
        y = handTiles(g, x0, y + 8, x1, a, mx, my, top, bottom);
        if (Minecraft.getInstance().level != null) {
            y = button(g, x0, y, a, mx, my, top, bottom, "nyx.hand.editor", () -> Minecraft.getInstance().setScreen(new MotionEditor(this, t, ViewModel.view(t).swing == ViewModel.CUSTOM)));
        } else {
            y = infoRow(g, x0, y, x1, a, "nyx.hand.world");
        }
        y = section(g, x0, y + 4, a, "handPose");
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "vmScale", (h.scale - 0.3f) / 1.7f, Math.round(h.scale * 100) + "%",
                v -> ViewModel.edit(t).scale = Math.round((0.3f + v * 1.7f) * 20) / 20f);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "vmX", (h.x + 1) / 2, String.format(java.util.Locale.ROOT, "%+.2f", h.x),
                v -> ViewModel.edit(t).x = Math.round((v * 2 - 1) * 50) / 50f);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "vmY", (h.y + 1) / 2, String.format(java.util.Locale.ROOT, "%+.2f", h.y),
                v -> ViewModel.edit(t).y = Math.round((v * 2 - 1) * 50) / 50f);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "vmZ", (h.z + 1) / 2, String.format(java.util.Locale.ROOT, "%+.2f", h.z),
                v -> ViewModel.edit(t).z = Math.round((v * 2 - 1) * 50) / 50f);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "vmRx", (h.rx + 180) / 360, Math.round(h.rx) + "°", v -> ViewModel.edit(t).rx = Math.round((v * 360 - 180) / 5) * 5);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "vmRy", (h.ry + 180) / 360, Math.round(h.ry) + "°", v -> ViewModel.edit(t).ry = Math.round((v * 360 - 180) / 5) * 5);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "vmRz", (h.rz + 180) / 360, Math.round(h.rz) + "°", v -> ViewModel.edit(t).rz = Math.round((v * 360 - 180) / 5) * 5);
        y = section(g, x0, y + 4, a, "handPresets");
        y = handPresets(g, x0, y + 4, x1, a, mx, my, top, bottom);
        y = section(g, x0, y + 4, a, "handSwing");
        y = choice(g, x0, y, x1, a, mx, my, top, bottom, "vmSwing",
                new String[]{"vmSwing.vanilla", "vmSwing.updown", "vmSwing.smooth", "vmSwing.none", "vmSwing.custom"}, h.swing, v -> ViewModel.edit(t).swing = v);
        if (h.swing == ViewModel.CUSTOM) {
            y = slider(g, x0, y, x1, a, mx, my, top, bottom, "vmTime", (h.time - 0.1f) / 1.4f, String.format(java.util.Locale.ROOT, "%.2f s", h.time),
                    v -> ViewModel.edit(t).time = Math.round((0.1f + v * 1.4f) * 20) / 20f);
            if (h.keys.size() < 2) y = infoRow(g, x0, y, x1, a, "nyx.hand.nokeys");
        } else {
            y = slider(g, x0, y, x1, a, mx, my, top, bottom, "vmSwingAmount", h.amount / 2f, Math.round(h.amount * 100) + "%",
                    v -> ViewModel.edit(t).amount = Math.round(v * 40) / 20f);
            y = slider(g, x0, y, x1, a, mx, my, top, bottom, "vmSwingSpeed", h.speed,
                    Math.round(100 / Math.pow(2, (0.5 - h.speed) * 2)) + "%", v -> ViewModel.edit(t).speed = v);
        }
        if (t.isEmpty()) y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "vmToolsOnly", c.vmToolsOnly, v -> c.vmToolsOnly = v);
        else if (c.vmItems.containsKey(t)) {
            y = button(g, x0, y + 4, a, mx, my, top, bottom, "nyx.hand.remove", () -> {
                c.vmItems.remove(t);
                if (!t.startsWith("@")) handTarget = "";
                MenuConfig.save();
            });
        }
        y = section(g, x0, y + 4, a, "handOther");
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "vmNoEquip", c.vmNoEquip, v -> c.vmNoEquip = v);
        y = section(g, x0, y + 4, a, "handReset");
        y = resetButton(g, x0, y + 6, a, mx, my, top, bottom, t.isEmpty() ? "nyx.hand.reset.all" : "nyx.hand.reset.item", () -> ViewModel.edit(t).set(new MenuConfig.Hold()));
        return resetButton(g, x0, y + 4, a, mx, my, top, bottom, "nyx.hand.reset.module", () -> {
            c.vmAll.set(new MenuConfig.Hold());
            c.vmItems.clear();
            c.vmToolsOnly = true;
            c.vmNoEquip = false;
            handTarget = "";
        });
    }

    /** Reset kasuje też własne ruchy, więc dopiero drugie kliknięcie działa. */
    private static String resetArmed = "";
    private static long resetAt;

    private float resetButton(GuiGraphics g, float x0, float y, float a, int mx, int my, float top, float bottom, String key, Runnable run) {
        boolean armed = resetArmed.equals(key) && System.currentTimeMillis() - resetAt < 4000;
        return button(g, x0, y, a, mx, my, top, bottom, armed ? "nyx.hand.reset.sure" : key, () -> {
            if (armed) {
                run.run();
                MenuConfig.save();
            }
            resetArmed = armed ? "" : key;
            resetAt = System.currentTimeMillis();
        });
    }

    /** Gotowe ruchy: jedno kliknięcie ustawia machanie wybranego celu. */
    private float handPresets(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        String t = handTarget;
        MenuConfig.Hold cur = ViewModel.view(t);
        int cols = 4, i = 0;
        float gap = 5, w = (x1 - x0 - gap * (cols - 1)) / cols, h = 20;
        for (ViewModel.Preset p : ViewModel.PRESETS) {
            float x = x0 + i % cols * (w + gap), ty = y + i / cols * (h + gap);
            boolean on = ViewModel.uses(cur, p), over = in(mx, my, x, ty, x + w, ty + h) && my >= top && my < bottom;
            float hv = hov("hnp" + p.id(), over);
            Draw.rect(g, x, ty, x + w, ty + h, 8, Draw.alpha(on ? Draw.withAlpha(accent(), 0x44) : Draw.lerpColor(0x12FFFFFF, 0x22FFFFFF, hv), a));
            int edge = Draw.alpha(on ? Draw.withAlpha(accent(), 0xB0) : 0x1AFFFFFF, a);
            Draw.stroke(g, x, ty, x + w, ty + h, 8, edge, edge);
            Draw.string(g, Ui.clip(Component.translatable("nyx.motion.preset." + p.id()).getString(), Draw.SEMIBOLD, 0.64f, w - 8), x + w / 2, ty + 7.2f, 0.64f, 0, Draw.alpha(on ? Ui.T1 : Ui.T2, a));
            if (over) hits.add(new Hit(x, ty, x + w, ty + h, () -> {
                ViewModel.apply(ViewModel.edit(t), p);
                MenuConfig.save();
            }));
            i++;
        }
        return y + (i + cols - 1) / cols * (h + gap) + 4;
    }

    /** Wybór, co zmieniamy: wszystko, grupy, itemy z własnymi ustawieniami i te z paska gracza. */
    private float handTiles(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        Draw.string(g, Draw.text(Component.translatable("nyx.hand.what"), Draw.SEMIBOLD), x0, y + 2, 0.8f, -1, Draw.alpha(Ui.T1, a));
        y += 16;
        java.util.List<String> l = new java.util.ArrayList<>();
        l.add(ViewModel.ALL);
        for (ViewModel.Group k : ViewModel.groups()) l.add(k.id());
        for (String k : c.vmItems.keySet()) if (!l.contains(k)) l.add(k);
        if (!l.contains(handTarget)) l.add(handTarget);
        y = handRow(g, l, x0, y, x1, a, mx, my, top, bottom);
        var p = Minecraft.getInstance().player;
        if (p == null || p.getInventory() == null) return y;
        java.util.List<String> bar = new java.util.ArrayList<>();
        for (int i = 0; i < 10; i++) {
            var s = i < 9 ? p.getInventory().getItem(i) : p.getOffhandItem();
            if (!s.isEmpty() && !l.contains(ViewModel.id(s)) && !bar.contains(ViewModel.id(s))) bar.add(ViewModel.id(s));
        }
        if (bar.isEmpty()) return y;
        Draw.string(g, Draw.text(Component.translatable("nyx.hand.bar"), Draw.REGULAR), x0, y + 2, 0.7f, -1, Draw.alpha(Ui.T3, a));
        return handRow(g, bar, x0, y + 14, x1, a, mx, my, top, bottom);
    }

    private float handRow(GuiGraphics g, java.util.List<String> l, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        int cols = 4, i = 0;
        float gap = 5, w = (x1 - x0 - gap * (cols - 1)) / cols, h = 24;
        for (String k : l) {
            float x = x0 + i % cols * (w + gap), ty = y + i / cols * (h + gap);
            boolean on = k.equals(handTarget), over = in(mx, my, x, ty, x + w, ty + h) && my >= top && my < bottom;
            float hv = hov("hnd" + k, over);
            Draw.rect(g, x, ty, x + w, ty + h, 8, Draw.alpha(on ? Draw.withAlpha(accent(), 0x44) : Draw.lerpColor(0x12FFFFFF, 0x22FFFFFF, hv), a));
            int edge = Draw.alpha(on ? Draw.withAlpha(accent(), 0xB0) : 0x1AFFFFFF, a);
            Draw.stroke(g, x, ty, x + w, ty + h, 8, edge, edge);
            float tx = x + 9;
            if (!k.isEmpty()) {
                if (a > 0.6f && ty + h > top && ty < bottom) g.renderItem(ViewModel.icon(k), Math.round(x + 5), Math.round(ty + 4));
                tx = x + 24;
            }
            Draw.string(g, Ui.clip(MotionEditor.name(k), Draw.SEMIBOLD, 0.64f, x + w - tx - 8), tx, ty + 9.2f, 0.64f, -1, Draw.alpha(on ? Ui.T1 : Ui.T2, a));
            // kropka: ma własne ustawienia
            if (c.vmItems.containsKey(k)) Draw.rect(g, x + w - 8, ty + 4, x + w - 4, ty + 8, 2, Draw.alpha(accent(), a));
            if (over) hits.add(new Hit(x, ty, x + w, ty + h, () -> handTarget = k));
            i++;
        }
        return y + (i + cols - 1) / cols * (h + gap) + 4;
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
        Draw.string(g, Ui.clip(name, Draw.SEMIBOLD, 0.85f, bx0 - tx - 8), tx, y + 7, 0.85f, -1, Draw.alpha(0xFFFFFFFF, a));
        Draw.string(g, Ui.clip(desc, Draw.REGULAR, 0.64f, bx0 - tx - 8), tx, y + 19, 0.64f, -1, Draw.alpha(0x77FFFFFF, a));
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
        firstRow = false;
        y += 6;
        Component t = Draw.text(Component.translatable(key), Draw.SEMIBOLD);
        float w = Draw.width(t, 0.74f) + 24, bh = 21;
        boolean over = in(mx, my, x0, y, x0 + w, y + bh) && my >= top && my < bottom;
        float h = hov("btn" + key, over), z = (spring("bz" + key, 1).update(over ? 1.03f : 1, dt, 340, 16) - 1) * w / 2;
        Draw.rect(g, x0 - z, y, x0 + w + z, y + bh, bh / 2, Draw.alpha(Draw.lerpColor(Ui.FILL_HI, 0x36FFFFFF, h), a));
        Draw.stroke(g, x0 - z, y, x0 + w + z, y + bh, bh / 2, Draw.alpha(0x30FFFFFF, a), Draw.alpha(0x0EFFFFFF, a));
        Draw.string(g, t, x0 + w / 2, y + bh / 2 - 3.4f, 0.74f, 0, Draw.alpha(Ui.T1, a));
        if (over) hits.add(new Hit(x0, y, x0 + w, y + bh, () -> {
            spring("bz" + key, 1).v -= 1.5f;
            run.run();
        }));
        return y + bh + 9;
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
        addonStop = !Addons.loaded(ad);
        if (!addonStop) {
            if (Addons.pendingRemoval(ad)) y = infoRow(g, x0, y, x1, a, "nyx.addon.removal");
            return y;
        }
        Float p = Addons.progress(ad);
        if (p != null && p >= 0) return infoRow(g, x0, y, x1, a, "nyx.addon.installing");
        if (Addons.pendingRestart(ad)) return infoRow(g, x0, y, x1, a, "nyx.addon.restart");
        y = infoRow(g, x0, y, x1, a, p != null ? "nyx.addon.failed" : on ? "nyx.addon.missing" : "nyx.addon.off");
        return button(g, x0, y + 4, a, mx, my, top, bottom, "nyx.addon.install", () -> Addons.enable(ad));
    }

    private float configButton(GuiGraphics g, float x0, float y, float a, int mx, int my, float top, float bottom, Addons.Addon ad) {
        if (!Addons.hasConfigScreen(ad)) return y;
        return button(g, x0, y + 4, a, mx, my, top, bottom, "nyx.addon.config", () -> Addons.openConfig(ad, Minecraft.getInstance().screen));
    }

    private float waveySettings(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        y = addonStatus(g, x0, y, x1, a, mx, my, top, bottom, Addons.WAVEY, c.wavey);
        if (addonStop) return y;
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
    /** Wybrana kategoria w galerii peleryn (tylko do zamknięcia gry). */
    private static int capeTab;

    private float nyxCapeSettings(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        y = infoRow(g, x0, y, x1, a, "nyx.panel.nyxcape.info");
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "nyxCapeAnim", c.nyxCapeAnim, v -> c.nyxCapeAnim = v);
        String[] tabs = new String[NyxCapes.TABS.length];
        for (int i = 0; i < tabs.length; i++) tabs[i] = "nyxCapeTab." + NyxCapes.TABS[i];
        y = choice(g, x0, y, x1, a, mx, my, top, bottom, "nyxCapeTab", tabs, capeTab, v -> capeTab = v);
        int[] list = NyxCapes.order(capeTab);
        y = section(g, x0, y + 4, a, "nyxCapes") + 11;
        int cols = 3;
        float gap = 8, cw = (x1 - x0 - gap * (cols - 1)) / cols, ph = cw * 0.62f * 1.6f, ch = ph + 30;
        for (int n = 0; n < list.length; n++) {
            int i = list[n];
            int col = n % cols, row = n / cols;
            float cx0 = x0 + col * (cw + gap), cy0 = y + row * (ch + gap), cx1 = cx0 + cw, cy1 = cy0 + ch;
            // poza widokiem: nie rysuj (i nie animuj tekstury)
            if (cy1 < top || cy0 > bottom) continue;
            boolean sel = c.nyxCape && c.nyxCapeId == i;
            boolean over = in(mx, my, cx0, cy0, cx1, cy1) && my >= top && my < bottom;
            float hv = hov("cape" + i, over);
            float sk = Math.max(0, Math.min(1, spring("capesel" + i, sel ? 1 : 0).update(sel ? 1 : 0, dt, 260, 22)));
            Draw.rect(g, cx0, cy0, cx1, cy1, 12, Draw.alpha(Draw.lerpColor(0x0EFFFFFF, Draw.withAlpha(accent(), 0x24), sk), a));
            Draw.stroke(g, cx0, cy0, cx1, cy1, 12, Draw.alpha(Draw.lerpColor(0x1AFFFFFF, Draw.withAlpha(accent(), 0xC0), sk), a), Draw.alpha(Draw.lerpColor(0x0AFFFFFF, Draw.withAlpha(accent(), 0x50), sk), a));
            if (hv > 0.01f) Draw.rect(g, cx0, cy0, cx1, cy1, 12, Draw.alpha(0x0AFFFFFF, a * hv));
            // przód peleryny: 10×16 jednostek od (1, 1)
            float pw = ph / 1.6f, px = (cx0 + cx1) / 2 - pw / 2, py = cy0 + 8 - hv * 2;
            Draw.rect(g, px - 1, py - 1, px + pw + 1, py + ph + 1, 3, Draw.alpha(0x40000000, a));
            // animuje się tylko wybrana i najechana (reszta stoi – inaczej 14 animacji naraz)
            int k = NyxCapes.width(i) / 64;
            var tex = NyxCapes.texture(i, c.nyxCapeAnim && (sel || over));
            // nowy wzór rysuje się w tle – pojawi się za chwilę
            if (tex != null) Draw.region(g, tex, px, py, pw, ph, k, k, 10 * k, 16 * k, NyxCapes.width(i), NyxCapes.height(i),
                    Draw.alpha(0xFFFFFFFF, a));
            Draw.string(g, Draw.text(Component.translatable("nyx.cape." + NyxCapes.IDS[i]), Draw.SEMIBOLD), (cx0 + cx1) / 2, cy1 - 17, 0.78f, 0,
                    Draw.alpha(sel ? 0xFFFFFFFF : 0xAAFFFFFF, a));
            if (NyxCapes.animated(i)) {
                // znaczek „animowana” w rogu karty
                String an = Component.translatable("nyx.cape.animated").getString();
                float bw = Draw.width(Draw.text(an, Draw.BOLD), 0.5f) + 8;
                Draw.rect(g, cx1 - bw - 5, cy0 + 5, cx1 - 5, cy0 + 13, 4, Draw.alpha(Draw.withAlpha(accent(), 0xCC), a));
                Draw.string(g, Draw.text(an, Draw.BOLD), cx1 - 5 - bw / 2, cy0 + 7, 0.5f, 0, Draw.alpha(Ui.on(accent()), a));
            }
            final int idx = i;
            if (over) hits.add(new Hit(cx0, cy0, cx1, cy1, () -> {
                boolean off = c.nyxCape && c.nyxCapeId == idx;
                c.nyxCapeId = idx;
                c.nyxCape = !off;
                MenuConfig.save();
            }));
        }
        int rows = (list.length + cols - 1) / cols;
        return y + rows * (ch + gap) + 4;
    }

    private float inspectSettings(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        y = addonStatus(g, x0, y, x1, a, mx, my, top, bottom, Addons.INSPECT, c.inspect);
        if (addonStop) return y;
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

    /** 50 dźwięków w grupach; kliknięcie wybiera i od razu odtwarza. */
    private float hitSoundSettings(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        y = choice(g, x0, y, x1, a, mx, my, top, bottom, "hsMode", keys("hsMode", HitSounds.MODES), c.hsMode, v -> c.hsMode = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "hsVolume", c.hsVolume, v -> c.hsVolume = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "hsPitch", c.hsPitch, v -> c.hsPitch = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "hsVary", c.hsVary, v -> c.hsVary = v);
        y = button(g, x0, y, a, mx, my, top, bottom, "nyx.panel.hsPreview", HitSounds::previewMode);
        y = section(g, x0, y + 4, a, "hsSounds");
        int cols = x1 - x0 > 330 ? 5 : 3;
        for (int i = 0; i < Asmr.GROUPS.length; i++) {
            Asmr.Group group = Asmr.GROUPS[i];
            int first = HitSounds.first(i);
            y = chips(g, x0, y, x1, a, mx, my, top, bottom, "hsGroup." + group.id(), keys("hsSound", group.sounds()), c.hsSound - first, cols, null, v -> {
                c.hsSound = first + v;
                HitSounds.preview(first + v);
            });
        }
        return y;
    }

    /** Klawisze, efekty mikstur i liczniki: podgląd, rozmiar i opcje. */
    private float packSettings(GuiGraphics g, String id, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        firstRow = false;
        y += 12 + HudPack.preview(g, id, x0, y + 10, x1 - x0, a) + 10;
        float size = NyxHud.pos(id)[2];
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "packSize", (size - 0.5f) / 1.5f, Math.round(size * 100) + "%", v -> {
            float[] p = NyxHud.pos(id).clone();
            p[2] = Math.round((0.5f + v * 1.5f) * 20) / 20f;
            c.hudPos.put(id, p);
        });
        switch (id) {
            case "keys" -> {
                y = choice(g, x0, y, x1, a, mx, my, top, bottom, "keysColor", new String[]{"keysColor.theme", "keysColor.own", "keysColor.rainbow"}, c.keysColor, v -> c.keysColor = v);
                if (c.keysColor == 1) y = swatches(g, x0, y, x1, a, mx, my, top, bottom, "keysOwn", c.keysOwn, v -> c.keysOwn = v);
                y = slider(g, x0, y, x1, a, mx, my, top, bottom, "keysOpacity", c.keysOpacity, v -> c.keysOpacity = v);
                y = slider(g, x0, y, x1, a, mx, my, top, bottom, "keysRound", c.keysRound, v -> c.keysRound = v);
                y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "keysMouse", c.keysMouse, v -> c.keysMouse = v);
                if (c.keysMouse) y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "keysCps", c.keysCps, v -> c.keysCps = v);
                y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "keysSpace", c.keysSpace, v -> c.keysSpace = v);
            }
            case "effects" -> {
                y = choice(g, x0, y, x1, a, mx, my, top, bottom, "fxLayout", new String[]{"armorLayout.vertical", "armorLayout.horizontal"}, c.fxLayout, v -> c.fxLayout = v);
                y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "fxNames", c.fxNames, v -> c.fxNames = v);
                y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "fxBlink", c.fxBlink, v -> c.fxBlink = v);
                y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "fxHide", c.fxHide, v -> c.fxHide = v);
                y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "fxBg", c.fxBg, v -> c.fxBg = v);
            }
            default -> {
                y = choice(g, x0, y, x1, a, mx, my, top, bottom, "countLayout", new String[]{"armorLayout.horizontal", "armorLayout.vertical"}, c.countLayout, v -> c.countLayout = v);
                y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "countZero", c.countZero, v -> c.countZero = v);
                y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "countBg", c.countBg, v -> c.countBg = v);
                y = section(g, x0, y + 4, a, "countItems");
                y = countTiles(g, x0, y + 8, x1, a, mx, my, top, bottom);
            }
        }
        return y;
    }

    /** Kafelki przedmiotów do liczenia: klik włącza i wyłącza. */
    private float countTiles(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        int cols = 3, i = 0;
        float gap = 6, w = (x1 - x0 - gap * (cols - 1)) / cols, h = 28;
        for (HudPack.Kind k : HudPack.kinds()) {
            float x = x0 + i % cols * (w + gap), ty = y + i / cols * (h + gap);
            boolean on = c.countItems.contains(k.id()), over = in(mx, my, x, ty, x + w, ty + h) && my >= top && my < bottom;
            float hv = hov("cnt" + k.id(), over);
            Draw.rect(g, x, ty, x + w, ty + h, 9, Draw.alpha(on ? Draw.withAlpha(accent(), 0x44) : Draw.lerpColor(0x12FFFFFF, 0x22FFFFFF, hv), a));
            int edge = Draw.alpha(on ? Draw.withAlpha(accent(), 0xB0) : 0x1AFFFFFF, a);
            Draw.stroke(g, x, ty, x + w, ty + h, 9, edge, edge);
            // przedmioty rysują się bez przezroczystości, więc tylko w całości widoczne
            if (a > 0.6f && ty + h > top && ty < bottom) g.renderItem(k.icon(), Math.round(x + 7), Math.round(ty + 6));
            Draw.string(g, Ui.clip(Component.translatable("nyx.count." + k.id()).getString(), Draw.SEMIBOLD, 0.7f, w - 34), x + 28, ty + 10.8f, 0.7f, -1,
                    Draw.alpha(on ? Ui.T1 : Ui.T2, a));
            if (over) hits.add(new Hit(x, ty, x + w, ty + h, () -> {
                if (!c.countItems.remove(k.id())) c.countItems.add(k.id());
                MenuConfig.save();
            }));
            i++;
        }
        return y + (i + cols - 1) / cols * (h + gap) + 2;
    }

    /** Karta gracza: żywy podgląd i wszystkie opcje. */
    private float targetSettings(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        firstRow = false;
        y += 12 + TargetCard.preview(g, x0, y + 10, x1 - x0, a) + 10;
        y = section(g, x0, y, a, "tgLook");
        y = choice(g, x0, y, x1, a, mx, my, top, bottom, "tgLayout", new String[]{"tgLayout.card", "tgLayout.wide", "tgLayout.mini"}, c.tgLayout, v -> c.tgLayout = v);
        y = choice(g, x0, y, x1, a, mx, my, top, bottom, "tgPlace", new String[]{"tgPlace.editor", "tgPlace.cross"}, c.tgPlace, v -> c.tgPlace = v);
        float size = NyxHud.pos("target")[2];
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "tgSize", (size - 0.5f) / 1.5f, Math.round(size * 100) + "%", v -> {
            float[] p = NyxHud.pos("target").clone();
            p[2] = Math.round((0.5f + v * 1.5f) * 20) / 20f;
            c.hudPos.put("target", p);
        });
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "tgOpacity", c.tgOpacity, v -> c.tgOpacity = v);
        y = choice(g, x0, y, x1, a, mx, my, top, bottom, "tgColor", new String[]{"tgColor.health", "tgColor.accent", "tgColor.own"}, c.tgColor, v -> c.tgColor = v);
        if (c.tgColor == 2) y = swatches(g, x0, y, x1, a, mx, my, top, bottom, "tgOwn", c.tgOwn, v -> c.tgOwn = v);
        y = section(g, x0, y + 4, a, "tgInfo");
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "tgFace", c.tgFace, v -> c.tgFace = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "tgName", c.tgName, v -> c.tgName = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "tgPing", c.tgPing, v -> c.tgPing = v);
        y = section(g, x0, y + 4, a, "tgLife");
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "tgHearts", c.tgHearts, v -> c.tgHearts = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "tgBar", c.tgBar, v -> c.tgBar = v);
        if (c.tgBar) y = slider(g, x0, y, x1, a, mx, my, top, bottom, "tgBarH", c.tgBarH, v -> c.tgBarH = v);
        y = choice(g, x0, y, x1, a, mx, my, top, bottom, "tgNumber", new String[]{"tgNumber.off", "tgNumber.hearts", "tgNumber.hp", "tgNumber.percent"}, c.tgNumber,
                v -> c.tgNumber = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "tgAbsorb", c.tgAbsorb, v -> c.tgAbsorb = v);
        y = section(g, x0, y + 4, a, "tgSet");
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "tgArmor", c.tgArmor, v -> c.tgArmor = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "tgHands", c.tgHands, v -> c.tgHands = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "tgEmpty", c.tgEmpty, v -> c.tgEmpty = v);
        y = choice(g, x0, y, x1, a, mx, my, top, bottom, "tgDurability",
                new String[]{"armorDurability.percent", "armorDurability.number", "armorDurability.bar", "tgNumber.off"}, c.tgDurability, v -> c.tgDurability = v);
        y = section(g, x0, y + 4, a, "tgAction");
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "tgRange", c.tgRange,
                Component.translatable("nyx.panel.tgRange.value", TargetCard.range(c)).getString(), v -> c.tgRange = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "tgHold", c.tgHold, Math.round(c.tgHold * 50) / 10f + " s", v -> c.tgHold = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "tgAnim", c.tgAnim, v -> c.tgAnim = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "tgHit", c.tgHit, v -> c.tgHit = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "tgLow", c.tgLow, v -> c.tgLow = v);
        return toggle(g, x0, y, x1, a, mx, my, top, bottom, "tgMobs", c.tgMobs, v -> c.tgMobs = v);
    }

    /** Rząd serc (pełne, pół, puste, złote) w obecnym wyglądzie. */
    private float heartPreview(GuiGraphics g, float x0, float y, float x1, float a) {
        MenuConfig c = MenuConfig.get();
        int[] f = Hearts.full(c), e = Hearts.empty(c), h = Hearts.half(f, e), gold = Hearts.gold(f);
        int[][] row = {f, f, f, f, f, h, e, e, gold, gold};
        firstRow = false;
        y += 8;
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
        firstRow = false;
        y += 11;
        int cols = 5;
        float gap = 6, tw = ((x1 - x0) - gap * (cols - 1)) / cols, th = Math.min(tw, 62);
        double s = Minecraft.getInstance().getWindow().getGuiScale();
        for (int i = 0; i < Crosshair.STYLES.length; i++) {
            float tx = x0 + (i % cols) * (tw + gap), ty = y + (i / cols) * (th + 14 + gap);
            boolean sel = c.chStyle == i;
            boolean over = in(mx, my, tx, ty, tx + tw, ty + th) && my >= top && my < bottom;
            float h = hov("cht" + i, over);
            Draw.rect(g, tx, ty, tx + tw, ty + th, 10, Draw.alpha(sel ? Draw.withAlpha(accent(), 0x30) : Draw.lerpColor(Ui.FILL, Ui.FILL_HI, h), a));
            if (sel) {
                Draw.stroke(g, tx, ty, tx + tw, ty + th, 10, Draw.alpha(accent(), a), Draw.alpha(accent(), a * 0.5f));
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

    private static int fontScope, fontCat;

    /** Czcionki: miejsce → czcionka, z podglądem i nazwami pisanymi własnym krojem. */
    private float fontSettings(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        List<Fonts.Entry> all = Fonts.list();
        String scope = Fonts.SCOPES[Math.min(fontScope, Fonts.SCOPES.length - 1)], now = Fonts.chosen(scope);
        y = fontPreview(g, x0, y, x1, a, scope);
        y = chips(g, x0, y, x1, a, mx, my, top, bottom, "fontScope", keys("fontScope", Fonts.SCOPES), fontScope, 3, null, v -> fontScope = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "fontSize", c.fontSize, Math.round(Fonts.scale() * 100) + "%", v -> {
            float was = Fonts.scale();
            c.fontSize = v;
            if (Fonts.scale() != was) Fonts.changed();
        });
        float by = y;
        y = button(g, x0, by, a, mx, my, top, bottom, "nyx.panel.fontAll", () -> Fonts.everywhere(now));
        float next = x0 + Draw.width(Draw.text(Component.translatable("nyx.panel.fontAll"), Draw.SEMIBOLD), 0.74f) + 24 + 7;
        button(g, next, by, a, mx, my, top, bottom, "nyx.panel.fontReset", () -> Fonts.everywhere(""));

        y = section(g, x0, y + 4, a, "fonts");
        y = chips(g, x0, y, x1, a, mx, my, top, bottom, "fontCat", keys("fontCat", Fonts.CATS), fontCat, 4, null, v -> fontCat = v);
        String cat = Fonts.CATS[fontCat];
        int cols = x1 - x0 >= 420 ? 4 : 3, n = 0;
        float gap = 6, w = (x1 - x0 - gap * (cols - 1)) / cols, h = 34;
        if (fontCat == 0) {
            fontTile(g, "", -1, Component.translatable("nyx.panel.font.default").getString(), now, scope, x0, y, w, h, a, mx, my, top, bottom);
            fontTile(g, Fonts.MC, -2, "Minecraft", now, scope, x0 + w + gap, y, w, h, a, mx, my, top, bottom);
            n = 2;
        }
        for (int i = 0; i < all.size(); i++) {
            Fonts.Entry e = all.get(i);
            if (fontCat > 0 && !e.cat().equals(cat)) continue;
            float tx = x0 + (n % cols) * (w + gap), ty = y + (n / cols) * (h + gap);
            n++;
            // niewidoczne kafelki nie wczytują nawet pliku
            if (ty < bottom && ty + h > top) fontTile(g, e.id(), i, e.name(), now, scope, tx, ty, w, h, a, mx, my, top, bottom);
        }
        y += (n + cols - 1) / cols * (h + gap) + 3;
        if (n == 0) y = infoRow(g, x0, y - 6, x1, a, "nyx.panel.font.none");

        y = section(g, x0, y + 4, a, "fontOwn");
        y = infoRow(g, x0, y, x1, a, "nyx.panel.font.own");
        return button(g, x0, y - 3, a, mx, my, top, bottom, "nyx.panel.font.folder", Fonts::openFolder);
    }

    private void fontTile(GuiGraphics g, String id, int i, String name, String now, String scope, float x0, float y0, float w, float h, float a, int mx, int my,
                          float top, float bottom) {
        boolean sel = id.equals(now), over = in(mx, my, x0, y0, x0 + w, y0 + h) && my >= top && my < bottom;
        String key = "font" + id;
        float hv = hov(key, over), k = Math.max(0, Math.min(1, spring(key, sel ? 1 : 0).update(sel ? 1 : 0, dt, 300, 26)));
        Draw.rect(g, x0, y0, x0 + w, y0 + h, 10, Draw.alpha(Draw.lerpColor(Draw.lerpColor(Ui.FILL, Ui.FILL_HI, hv), Draw.withAlpha(accent(), 0x38), k), a));
        Draw.stroke(g, x0, y0, x0 + w, y0 + h, 10, Draw.alpha(Draw.lerpColor(0x14FFFFFF, Draw.withAlpha(accent(), 0xB0), k), a),
                Draw.alpha(Draw.lerpColor(0x08FFFFFF, Draw.withAlpha(accent(), 0x50), k), a));
        Component t = i == -2 ? Fonts.raw(name, Fonts.VANILLA) : i < 0 ? Draw.text(name, Draw.SEMIBOLD) : Fonts.sample(i);
        boolean bad = t == null || Fonts.broken(id);
        if (t == null) t = Draw.text(name, Draw.SEMIBOLD);
        float cx = x0 + w / 2, size = Math.min(1f, (w - 14) / Math.max(1, Draw.width(t, 1)));
        int col = Draw.alpha(bad ? 0x80F87171 : Draw.lerpColor(0xD0FFFFFF, Ui.T1, Math.max(k, hv)), a);
        Draw.string(g, t, cx, y0 + h / 2 - (bad ? 8 : 4.5f * size), size, 0, col);
        if (bad) Draw.string(g, Ui.clip(Component.translatable("nyx.panel.font.bad").getString(), Draw.REGULAR, 0.6f, w - 10), cx, y0 + h / 2 + 4, 0.6f, 0, Draw.alpha(Ui.T3, a));
        if (over && !bad) hits.add(new Hit(x0, y0, x0 + w, y0 + h, () -> Fonts.choose(scope, id)));
    }

    /** Przykładowy tekst z wybranego miejsca, dokładnie tą czcionką, którą widać w grze. */
    private float fontPreview(GuiGraphics g, float x0, float y, float x1, float a, String scope) {
        firstRow = false;
        y += 10;
        float h = 46;
        Draw.rect(g, x0, y, x1, y + h, 11, Draw.alpha(0x38000000, a));
        Draw.stroke(g, x0, y, x1, y + h, 11, Draw.alpha(0x14FFFFFF, a), Draw.alpha(0x0AFFFFFF, a));
        var f = Fonts.shown(scope);
        Component big = Fonts.raw(Component.translatable("nyx.panel.fontSample." + scope).getString(), f), small = Fonts.raw("ąćęłńóśźż 0123456789 !?%", f);
        float s = Math.min(1.5f, (x1 - x0 - 24) / Math.max(1, Draw.width(big, 1)));
        Draw.string(g, big, (x0 + x1) / 2, y + 17 - 4 * s, s, 0, Draw.alpha(Ui.T1, a));
        Draw.string(g, small, (x0 + x1) / 2, y + 30, Math.min(0.9f, (x1 - x0 - 24) / Math.max(1, Draw.width(small, 1))), 0, Draw.alpha(Ui.T3, a));
        return y + h + 4;
    }

    /** Plik czcionki upuszczony na okno gry. */
    @Override
    public void onFilesDrop(List<java.nio.file.Path> files) {
        if (!"fonts".equals(module) || !Fonts.drop(files, Fonts.SCOPES[fontScope])) super.onFilesDrop(files);
    }

    private float skySettings(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        //#if MC >= 12111
        if (Shaders.enabled()) {
            // shadery rysują własne niebo i przykrywają nasze
            y += 9;
            firstRow = false;
            Draw.rect(g, x0, y, x1, y + 30, 10, Draw.alpha(0x24FBBF24, a));
            Draw.string(g, Draw.text(Component.translatable("nyx.sky.shaders"), Draw.SEMIBOLD), x0 + 10, y + 7, 0.72f, -1, Draw.alpha(0xFFFDE68A, a));
            Draw.string(g, Draw.text(Component.translatable("nyx.sky.shaders.desc"), Draw.REGULAR), x0 + 10, y + 18, 0.62f, -1,
                    Draw.alpha(0xAAFFFFFF, a));
            y += 36;
        }
        //#endif
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "noClouds", c.noClouds, v -> c.noClouds = v);
        y = section(g, x0, y + 4, a, "skyDay");
        y = skyGrid(g, x0, y, x1, a, mx, my, top, bottom, CustomSky.DAY_SKIES, c.skyDayId, id -> c.skyDayId = id, "d");
        y = section(g, x0, y + 4, a, "skyNight");
        y = skyGrid(g, x0, y, x1, a, mx, my, top, bottom, CustomSky.SKIES, c.skyId, id -> c.skyId = id, "n");
        y = slider(g, x0, y + 4, x1, a, mx, my, top, bottom, "skyBrightness", c.skyBrightness, v -> c.skyBrightness = v);
        return y;
    }

    /** Siatka miniatur nieba (3 kolumny) z kafelkiem „Zwykłe” na początku. */
    private float skyGrid(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom, List<String> skies, String selected,
                          java.util.function.Consumer<String> set, String key) {
        List<String> ids = new ArrayList<>();
        ids.add("");
        ids.addAll(skies);
        firstRow = false;
        y += 11;
        int cols = x1 - x0 >= 460 ? 4 : 3;
        float gap = 8, cw = (x1 - x0 - gap * (cols - 1)) / cols, ch = cw * 60 / 320 + 8;
        for (int i = 0; i < ids.size(); i++) {
            String id = ids.get(i);
            float sx = x0 + (i % cols) * (cw + gap), sy = y + (i / cols) * (ch + 19);
            if (sy > bottom || sy + ch + 19 < top) continue;
            if (tile(g, "sky" + key + i, id.isEmpty() ? null : Draw.tex("sky_" + id + "_thumb"), 320, 60,
                    Component.translatable(id.isEmpty() ? "nyx.sky.none" : "nyx.sky." + id).getString(), id.equals(selected), sx, sy, cw, ch, a, mx, my, top, bottom)) {
                hits.add(new Hit(sx, sy, sx + cw, sy + ch, () -> {
                    set.accept(id);
                    MenuConfig c = MenuConfig.get();
                    if (!c.sky && !id.isEmpty()) c.sky = true;
                    MenuConfig.save();
                }));
            }
        }
        return y + ((ids.size() + cols - 1) / cols) * (ch + 19);
    }

    //#if MC >= 12111
    /** Podgląd: status tekstu i aktualny wers z podświetleniem jak w grze. */
    private float lyricsPreview(GuiGraphics g, float x0, float y, float x1, float a) {
        MenuConfig c = MenuConfig.get();
        float h = 50;
        firstRow = false;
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
        Draw.rect(g, x0, y + 10, x0 + 5, y + 15, 2.5f, Draw.alpha(dot, a));
        String head = Component.translatable("nyx.panel.ly." + sk).getString();
        if (NowPlaying.active) head += "  ·  " + NowPlaying.title;
        Draw.string(g, Ui.clip(head, Draw.SEMIBOLD, 0.68f, x1 - x0 - 12), x0 + 11, y + 9, 0.68f, -1, Draw.alpha(0x99FFFFFF, a));
        Lyrics.Line ln = Lyrics3D.currentLine();
        if (ln == null && (st == Lyrics.State.SYNCED || st == Lyrics.State.PLAIN)) {
            int i = Lyrics.index(NowPlaying.position() + c.lyOffset / 1000.0);
            List<Lyrics.Line> l = Lyrics.lines();
            if (i >= 0 && i < l.size()) ln = l.get(i);
        }
        if (ln != null && !ln.blank()) {
            net.minecraft.network.chat.FontDescription f = Lyrics3D.font(c);
            double clk = Lyrics3D.clock() >= 0 ? Lyrics3D.clock() : NowPlaying.position();
            float size = 0.95f, space = Draw.width(Lyrics3D.word(" ", f), size);
            float total = 0;
            String[] w = ln.words();
            for (int i = 0; i < w.length; i++) total += Draw.width(Lyrics3D.word(w[i], f), size) + (i > 0 ? space : 0);
            float sc = Math.min(1, (x1 - x0 - 24) / Math.max(1, total));
            float xx = (x0 + x1) / 2 - total * sc / 2;
            int chars = 0, len = Math.max(1, ln.text().length());
            for (int i = 0; i < w.length; i++) {
                int rgb = Lyrics3D.color((chars + w[i].length() / 2f) / len);
                boolean sung = c.lyMode != 1 || clk >= ln.wordT()[i];
                Draw.string(g, Lyrics3D.word(w[i], f), xx, y + 27, size * sc, -1, Draw.alpha(rgb, a * (sung ? 1 : 0.32f)));
                xx += (Draw.width(Lyrics3D.word(w[i], f), size) + space) * sc;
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
        // podsumowanie: FPS na żywo i zasięg
        float h = 54;
        Draw.card(g, x0 - P, y, x1 + P, y + h, 15, a);
        Component fps = Draw.text(String.valueOf(mc.getFps()), Draw.BOLD);
        Draw.string(g, fps, x0 + 2, y + 16, 2.3f, -1, Draw.alpha(0xFFFFFFFF, a));
        Draw.string(g, Draw.text("FPS", Draw.SEMIBOLD), x0 + 8 + Draw.width(fps, 2.3f), y + 29, 0.74f, -1, Draw.alpha(Ui.T3, a));
        Draw.string(g, Draw.text(Component.translatable("nyx.panel.perf.summary", mc.options.renderDistance().get()), Draw.SEMIBOLD), x1, y + 23.5f, 0.74f, 1,
                Draw.alpha(Ui.T2, a));
        y += h + 9;
        y = section(g, x0, y, a, "real");
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "noClouds", c.noClouds, v -> c.noClouds = v);
        y = slider(g, x0, y, x1, a, mx, my, top, bottom, "perf.real", (c.realDistance - 2) / 30f,
                c.realDistance + " " + Component.translatable("nyx.panel.unit.chunks").getString(),
                v -> c.realDistance = 2 + Math.round(v * 30));
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "unlimitedFps", c.unlimitedFps, v -> {
            c.unlimitedFps = v;
            Perf.applyOptions(Minecraft.getInstance());
        });
        y = section(g, x0, y + 4, a, "auto");
        Component tier = Draw.text(Component.translatable("nyx.panel.auto.tier." + AutoOpt.tier()), Draw.SEMIBOLD);
        Draw.string(g, Ui.clip(AutoOpt.summary(), Draw.REGULAR, 0.7f, x1 - x0 - Draw.width(tier, 0.7f) - 10), x0, y + 9, 0.7f, -1, Draw.alpha(Ui.T2, a));
        Draw.string(g, tier, x1, y + 9, 0.7f, 1, Draw.alpha(Ui.T1, a));
        firstRow = false;
        y += 22;
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "autoOpt", c.autoOpt, v -> c.autoOpt = v);
        line(g, x0, y, a);
        button(g, x0, y, a, mx, my, top, bottom, "nyx.panel.auto.apply", () -> AutoOpt.apply(Minecraft.getInstance()));
        float bw = Draw.width(Draw.text(Component.translatable("nyx.panel.auto.apply"), Draw.SEMIBOLD), 0.74f) + 24 + 6;
        float bw2 = Draw.width(Draw.text(Component.translatable("nyx.panel.auto.max"), Draw.SEMIBOLD), 0.74f) + 24;
        boolean oneRow = bw + bw2 <= x1 - x0;
        y = button(g, oneRow ? x0 + bw : x0, oneRow ? y : y + 24, a, mx, my, top, bottom, "nyx.panel.auto.max", () -> AutoOpt.maxFps(Minecraft.getInstance())) + 2;
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "adaptive", c.adaptive, v -> c.adaptive = v);
        if (c.adaptive) y = choice(g, x0, y, x1, a, mx, my, top, bottom, "fpsTarget", new String[]{"fpsTarget.60", "fpsTarget.90", "fpsTarget.144",
                "fpsTarget.240"}, c.fpsTarget, v -> c.fpsTarget = v);
        return toggle(g, x0, y, x1, a, mx, my, top, bottom, "bgFps", c.bgFps, v -> c.bgFps = v);
    }

    private float lookTab(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        y = section(g, x0, y, a, "theme") + 11;
        List<Theme> all = Theme.all();
        int cols = x1 - x0 >= 460 ? 5 : 4;
        float gap = 8, cw = (x1 - x0 - gap * (cols - 1)) / cols, ch = cw * 9 / 16;
        for (int i = 0; i < all.size(); i++) {
            Theme t = all.get(i);
            float tx = x0 + (i % cols) * (cw + gap), ty = y + (i / cols) * (ch + 20);
            if (ty > bottom || ty + ch + 20 < top) continue;
            boolean wall = t.id().startsWith("wall:");
            if (tile(g, "th" + i, wall ? t.blur() : Draw.tex("bg_" + t.id() + "_thumb"), wall ? t.blurW() : 320, wall ? t.blurH() : Math.round(320f * t.bgH() / t.bgW()),
                    t.name().getString(), t.id().equals(Theme.current().id()), tx, ty, cw, ch, a, mx, my, top, bottom)) {
                hits.add(new Hit(tx, ty, tx + cw, ty + ch, () -> Theme.set(t)));
            }
        }
        y += ((all.size() + cols - 1) / cols) * (ch + 20);
        y = section(g, x0, y + 4, a, "effects");
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "petals", c.petals, v -> c.petals = v);
        y = toggle(g, x0, y, x1, a, mx, my, top, bottom, "glitch", c.glitch, v -> c.glitch = v);
        return slider(g, x0, y, x1, a, mx, my, top, bottom, "blur", c.blur, v -> c.blur = v);
    }

    /** Miniatura do wyboru: zaokrąglona, wybrana z pierścieniem akcentu. Zwraca, czy jest pod kursorem. */
    private boolean tile(GuiGraphics g, String key, Identifier img, int tw, int th, String label, boolean sel, float x, float y, float w, float h, float a,
                         int mx, int my, float top, float bottom) {
        boolean over = in(mx, my, x, y, x + w, y + h) && my >= top && my < bottom;
        float hv = hov(key, over), grow = 1.5f * spring("tz" + key, 0).update(over ? 1 : 0, dt, 300, 17);
        float k = Math.max(0, Math.min(1, spring("tk" + key, sel ? 1 : 0).update(sel ? 1 : 0, dt, 280, 24)));
        float x0 = x - grow, y0 = y - grow, x1 = x + w + grow, y1 = y + h + grow;
        if (img != null) {
            Draw.image(g, img, x0, y0, x1 - x0, y1 - y0, tw, th, Draw.alpha(Draw.lerpColor(0xFFB4B4B4, 0xFFFFFFFF, Math.max(k, hv)), a), 8);
        } else {
            Draw.card(g, x0, y0, x1, y1, 8, a);
            Ui.icon(g, "icon_close", (x0 + x1) / 2, (y0 + y1) / 2, 8, Draw.alpha(Ui.T2, a));
        }
        if (k > 0.01f) {
            int c = Draw.alpha(accent(), a * k);
            float e = 2.5f;
            Draw.stroke(g, x0 - e, y0 - e, x1 + e, y1 + e, 10.5f, c, c, 1.2f);
        }
        Draw.string(g, Ui.clip(label, Draw.SEMIBOLD, 0.66f, w), x + w / 2, y + h + 6, 0.66f, 0, Draw.alpha(Draw.lerpColor(Ui.T2, Ui.T1, Math.max(k, hv)), a));
        return over;
    }

    private float musicTab(GuiGraphics g, float x0, float y, float x1, float a, int mx, int my, float top, float bottom) {
        MenuConfig c = MenuConfig.get();
        float h = NowPlaying.active ? 92 : 60, bx0 = x0 - P, bx1 = x1 + P;
        Draw.card(g, bx0, y, bx1, y + h, 16, a);
        if (NowPlaying.active) {
            float as = 68, ax = bx0 + 12, ay = y + 12;
            Identifier art = NowPlaying.art();
            Draw.shadow(g, ax, ay, ax + as, ay + as, 11, 8, Draw.alpha(0x60000000, a));
            if (art != null) {
                Draw.image(g, art, ax, ay, as, as, 256, 256, Draw.alpha(0xFFFFFFFF, a), 11);
            } else {
                Draw.card(g, ax, ay, ax + as, ay + as, 11, a);
                Ui.icon(g, "icon_note", ax + as / 2, ay + as / 2, 24, Draw.alpha(Ui.T2, a));
            }
            float tx = ax + as + 14, right = bx1 - 16;
            Draw.string(g, Ui.clip(NowPlaying.title, Draw.BOLD, 1.05f, right - tx - 22), tx, ay + 3, 1.05f, -1, Draw.alpha(Ui.T1, a));
            Draw.string(g, Ui.clip(NowPlaying.artist, Draw.REGULAR, 0.78f, right - tx), tx, ay + 17, 0.78f, -1, Draw.alpha(Ui.T2, a));
            Ui.equalizer(g, right - 12, ay + 8, 9, Draw.alpha(accent(), a), NowPlaying.playing);
            double pos = NowPlaying.position(), dur = NowPlaying.duration();
            float f = dur > 0 ? (float) Math.min(1, pos / dur) : 0, py = ay + 34;
            Draw.rect(g, tx, py, right, py + 3, 1.5f, Draw.alpha(0x22FFFFFF, a));
            Draw.rect(g, tx, py, tx + Math.max(3, (right - tx) * f), py + 3, 1.5f, Draw.alpha(0xF0FFFFFF, a));
            Draw.string(g, Draw.text(NowPlaying.time(pos), Draw.REGULAR), tx, py + 7, 0.6f, -1, Draw.alpha(Ui.T3, a));
            Draw.string(g, Draw.text(NowPlaying.time(dur), Draw.REGULAR), right, py + 7, 0.6f, 1, Draw.alpha(Ui.T3, a));
            float bcx = (tx + right) / 2, bcy = ay + 58;
            media(g, "prev", bcx - 30, bcy, 5.5f, a, mx, my, () -> NowPlaying.command("prev"));
            media(g, NowPlaying.playing ? "pause" : "play", bcx, bcy, 7.5f, a, mx, my, () -> NowPlaying.command("toggle"));
            media(g, "next", bcx + 30, bcy, 5.5f, a, mx, my, () -> NowPlaying.command("next"));
        } else {
            Ui.icon(g, "icon_note", bx0 + 28, y + h / 2, 16, Draw.alpha(Ui.T3, a));
            Draw.string(g, Draw.text(Component.translatable("nyx.panel.nomusic"), Draw.SEMIBOLD), bx0 + 48, y + h / 2 - 4, 0.85f, -1, Draw.alpha(Ui.T2, a));
        }
        y += h + 10;
        openGroup(g, x0, y, a, "music");
        return toggle(g, x0, y, x1, a, mx, my, top, bottom, "music", c.music, v -> c.music = v);
    }

    private void media(GuiGraphics g, String icon, float cx, float cy, float r, float a, int mx, int my, Runnable action) {
        float p = r + 5;
        boolean over = in(mx, my, cx - p, cy - p, cx + p, cy + p);
        String key = "m" + icon;
        float h = hov(key, over), z = spring(key, 1).update(over ? 1.1f : 1, dt, 340, 15);
        if (h > 0.01f) Draw.rect(g, cx - p, cy - p, cx + p, cy + p, p, Draw.alpha(0x20FFFFFF, a * h));
        Ui.icon(g, "icon_" + icon, cx, cy, r * 2 * z, Draw.alpha(0xF0FFFFFF, a));
        hits.add(new Hit(cx - p, cy - p, cx + p, cy + p, () -> {
            spring(key, 1).v -= 5;
            action.run();
        }));
    }

    private float aboutTab(GuiGraphics g, float x0, float y, float x1, float a) {
        String ver = FabricLoader.getInstance().getModContainer("nyx").map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("?");
        float h = 66;
        Draw.card(g, x0 - P, y, x1 + P, y + h, 16, a);
        Draw.shadow(g, x0 + 12, y + 23, x0 + 32, y + 43, 10, 16, Draw.alpha(Draw.withAlpha(accent(), 0x50), a));
        Ui.iconTile(g, "icon_moon", x0 + 4, y + 15, 36, 12, 1, a);
        Draw.string(g, Draw.text("Nyx Client", Draw.BOLD), x0 + 52, y + 19, 1.5f, -1, Draw.alpha(Ui.T1, a));
        Draw.string(g, Draw.text("v" + ver + "  ·  Minecraft " + C.gameVersion(), Draw.REGULAR), x0 + 52, y + 37, 0.74f, -1, Draw.alpha(Ui.T2, a));
        y += h + 10;
        openGroup(g, x0, y, a, "keys");
        String[][] keys = {{"Right Shift", "nyx.panel.key.menu"}, {"Tab", "nyx.panel.key.tab"}, {"Esc", "nyx.panel.key.close"}};
        for (String[] k : keys) {
            line(g, x0, y, a);
            Draw.string(g, Draw.text(Component.translatable(k[1]), Draw.SEMIBOLD), x0, y + 10.5f, 0.78f, -1, Draw.alpha(Ui.T1, a));
            Component key = Draw.text(k[0], Draw.SEMIBOLD);
            float kw = Draw.width(key, 0.7f) + 14;
            Draw.rect(g, x1 - kw, y + 6, x1, y + 22, 5, Draw.alpha(Ui.FILL_HI, a));
            Draw.stroke(g, x1 - kw, y + 6, x1, y + 22, 5, Draw.alpha(0x2CFFFFFF, a), Draw.alpha(0x10FFFFFF, a));
            Draw.string(g, key, x1 - kw / 2, y + 10.8f, 0.7f, 0, Draw.alpha(Ui.T1, a));
            y += 28;
        }
        return y;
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
        if (draggingStage) {
            gearYaw += (float) dx * 0.018f;
            gearPitch = Math.max(-0.45f, Math.min(0.75f, gearPitch + (float) dy * 0.010f));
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
        draggingWin = draggingStage = false;
        return super.mouseReleased(e);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double sx, double sy) {
        scrollTarget = Math.max(0, Math.min(scrollMax, scrollTarget - (float) sy * 26));
        return true;
    }

    @Override
    protected boolean typed(int codepoint) {
        if (!canSearch() || search.length() >= 24 || (search.isEmpty() && codepoint == ' ')) return false;
        setSearch(search + Character.toString(codepoint));
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if ("lockKey".equals(listening) || "flKey".equals(listening)) {
            if (e.key() != GLFW.GLFW_KEY_ESCAPE && e.key() != GLFW.GLFW_KEY_RIGHT_SHIFT) {
                if (listening.equals("flKey")) MenuConfig.get().flKey = e.key();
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
        if (canSearch() && !search.isEmpty()) {
            if (e.key() == GLFW.GLFW_KEY_ESCAPE) {
                setSearch("");
                return true;
            }
            if (e.key() == GLFW.GLFW_KEY_BACKSPACE) {
                // Ctrl kasuje całość
                setSearch((e.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0 ? "" : search.substring(0, search.offsetByCodePoints(search.length(), -1)));
                return true;
            }
            if (e.key() == GLFW.GLFW_KEY_ENTER || e.key() == GLFW.GLFW_KEY_KP_ENTER) {
                List<Modules.Module> found = Modules.find(search);
                if (!found.isEmpty()) openModule(found.get(0).id());
                return true;
            }
        }
        if (e.key() == GLFW.GLFW_KEY_ESCAPE && module != null) {
            openModule(null);
            return true;
        }
        if (e.key() == GLFW.GLFW_KEY_RIGHT_SHIFT || e.key() == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        if (e.key() == GLFW.GLFW_KEY_TAB) {
            openTab((tab + 1) % TABS.length);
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
