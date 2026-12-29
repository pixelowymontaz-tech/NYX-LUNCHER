package dev.nyx.client.ui;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Edytor itemu w ręce na żywo: widać prawdziwą rękę w grze. „Ustawienie” – rozmiar, miejsce i obrót,
 * „Ruch” – własne machanie z klatek kluczowych na osi czasu. Item można łapać i obracać myszką.
 */
public class MotionEditor extends dev.nyx.client.compat.NyxScreen {
    private static final float PANEL = 148, ROW = 17.5f, BAR = 58;
    private static final String[] AXES = {"x", "y", "z", "rx", "ry", "rz"};
    /** Skopiowany ruch: klatki, czas i płynność. */
    private static MenuConfig.Hold clipboard;

    private record Hit(float x0, float y0, float x1, float y1, Runnable run) {
    }

    private final Screen parent;
    final String target;
    /** Zakładka „Ruch” i chwila 0..1 widoczna na ekranie. */
    boolean motion;
    float time;
    private boolean playing;
    private float pause, open;
    /** W panelu zamiast suwaków lista gotowych ruchów. */
    private boolean gallery;
    /** Przeciągane teraz: „s0…s7” suwak, „bar” oś czasu, „key” klatka, „item” item. */
    private String drag;
    private int dragKey, dragButton;
    private boolean changed;
    private long last = System.nanoTime();
    private CameraType camera;
    private final List<Hit> hits = new ArrayList<>();
    private final Map<String, float[]> hov = new HashMap<>();
    private final Deque<MenuConfig.Hold> undo = new ArrayDeque<>();
    private float barX0, barX1, barY, rowX0, rowX1;

    public MotionEditor(Screen parent, String target, boolean motion) {
        super(Component.translatable("nyx.motion"));
        this.parent = parent;
        this.target = target;
        this.motion = motion;
    }

    @Override
    protected void init() {
        var o = Minecraft.getInstance().options;
        // rękę widać tylko w pierwszej osobie
        if (camera == null && o.getCameraType() != CameraType.FIRST_PERSON) {
            camera = o.getCameraType();
            o.setCameraType(CameraType.FIRST_PERSON);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float delta) {
    }

    private MenuConfig.Hold hold() {
        return ViewModel.view(target);
    }

    /** Przed zmianą: zapamiętaj stan do cofnięcia. */
    private void snapshot() {
        undo.push(hold().copy());
        if (undo.size() > 60) undo.removeLast();
    }

    private void undo() {
        if (undo.isEmpty()) return;
        ViewModel.edit(target).set(undo.pop());
        MenuConfig.save();
    }

    private MenuConfig.Hold edit() {
        changed = true;
        return ViewModel.edit(target);
    }

    /** Zmiana własnego ruchu włącza go dla tego itemu. */
    private MenuConfig.Hold editMotion() {
        MenuConfig.Hold h = edit();
        h.swing = ViewModel.CUSTOM;
        return h;
    }

    // ── wartości suwaków ──

    private float value(int i) {
        MenuConfig.Hold h = hold();
        if (motion) return i < 6 ? ViewModel.eval(h, time)[i] : h.time;
        return switch (i) {
            case 0 -> h.x;
            case 1 -> h.y;
            case 2 -> h.z;
            case 3 -> h.rx;
            case 4 -> h.ry;
            case 5 -> h.rz;
            default -> h.scale;
        };
    }

    private float min(int i) {
        return i < 3 ? -1 : i < 6 ? motion ? -360 : -180 : motion ? 0.1f : 0.3f;
    }

    private float max(int i) {
        return i < 3 ? 1 : i < 6 ? motion ? 360 : 180 : motion ? 1.5f : 2;
    }

    private void set(int i, float v) {
        v = Math.max(min(i), Math.min(max(i), v));
        v = i < 3 ? Math.round(v * 100) / 100f : i < 6 ? Math.round(v) : Math.round(v * 20) / 20f;
        if (motion) {
            MenuConfig.Hold h = editMotion();
            if (i == 6) {
                h.time = v;
                return;
            }
            playing = false;
            // koniec osi to ta sama poza co początek
            if (time > 0.985f) time = 0;
            int k = ViewModel.key(h, time);
            if (k < 0) return;
            h.keys.get(k).v[i] = v;
            return;
        }
        MenuConfig.Hold h = edit();
        switch (i) {
            case 0 -> h.x = v;
            case 1 -> h.y = v;
            case 2 -> h.z = v;
            case 3 -> h.rx = v;
            case 4 -> h.ry = v;
            case 5 -> h.rz = v;
            default -> h.scale = v;
        }
    }

    private String shown(int i, float v) {
        return i < 3 ? String.format(Locale.ROOT, "%+.2f", v) : i < 6 ? Math.round(v) + "°" : motion ? String.format(Locale.ROOT, "%.2f s", v) : Math.round(v * 100) + "%";
    }

    // ── rysowanie ──

    private float hv(String key, boolean over, float dt) {
        float[] h = hov.computeIfAbsent(key, k -> new float[1]);
        h[0] = Draw.approach(h[0], over ? 1 : 0, 14, dt);
        return h[0];
    }

    private static boolean in(double mx, double my, float x0, float y0, float x1, float y1) {
        return mx >= x0 && mx < x1 && my >= y0 && my < y1;
    }

    private static String tr(String key) {
        return Component.translatable(key).getString();
    }

    /** Pigułka z napisem (szerokość w albo dopasowana, gdy 0); zwraca prawą krawędź. */
    private float pill(GuiGraphics g, String id, String label, float x, float y, float w, float h, boolean on, int mx, int my, float dt, float a, Runnable run) {
        Component t = Draw.text(label, Draw.SEMIBOLD);
        if (w <= 0) w = Draw.width(t, 0.7f) + 16;
        boolean over = drag == null && in(mx, my, x, y, x + w, y + h);
        float k = hv(id, over, dt);
        int accent = Ui.accent() | 0xFF000000;
        Draw.rect(g, x, y, x + w, y + h, h / 2, Draw.alpha(on ? accent : Draw.lerpColor(Ui.FILL_HI, 0x3CFFFFFF, k), a));
        Draw.string(g, t, x + w / 2, y + h / 2 - 3.1f, 0.7f, 0, Draw.alpha(on ? Ui.on(accent) : Ui.T1, a));
        hits.add(new Hit(x, y, x + w, y + h, run));
        return x + w;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        super.render(g, mx, my, delta);
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        open = Draw.approach(open, 1, 7, dt);
        float a = Draw.ease(open);
        hits.clear();
        MenuConfig.Hold h = hold();
        if (motion && playing) {
            // krótka przerwa między powtórzeniami, żeby było widać początek
            if (pause > 0) pause -= dt;
            else if ((time += dt / Math.max(0.1f, h.time)) >= 1) {
                time = 0;
                pause = 0.3f;
            }
        }
        int accent = Ui.accent() | 0xFF000000;

        // ── panel z suwakami ──
        int rows = 7;
        float x0 = 8 - (1 - a) * 16, y0 = 8, x1 = x0 + PANEL, ph = 49 + rows * ROW + 24;
        Draw.frost(g, x0, y0, x1, y0 + ph, 14, a);
        Draw.string(g, Ui.clip(name(target), Draw.SEMIBOLD, 0.9f, PANEL - 20), x0 + 10, y0 + 8, 0.9f, -1, Draw.alpha(Ui.T1, a));
        float half = (PANEL - 24) / 2;
        pill(g, "tab0", tr("nyx.motion.pose"), x0 + 10, y0 + 23, half, 17, !motion, mx, my, dt, a, () -> tab(false));
        pill(g, "tab1", tr("nyx.motion.move"), x0 + 14 + half, y0 + 23, half, 17, motion, mx, my, dt, a, () -> tab(true));
        float y = y0 + 46;
        rowX0 = x0 + 10;
        rowX1 = x1 - 10;
        if (gallery) gallery(g, h, rowX0 - 4, y, rowX1 + 4, mx, my, dt, a, accent);
        for (int i = 0; i < rows && !gallery; i++) {
            float v = value(i), f = (v - min(i)) / (max(i) - min(i));
            String id = "s" + i;
            boolean over = drag == null ? in(mx, my, x0 + 4, y, x1 - 4, y + ROW) : drag.equals(id);
            float k = hv(id, over, dt);
            Draw.string(g, Draw.text(tr(i < 6 ? "nyx.motion." + AXES[i] : motion ? "nyx.motion.time" : "nyx.motion.scale"), Draw.REGULAR), rowX0, y + 2, 0.66f, -1, Draw.alpha(Ui.T2, a));
            Draw.string(g, Draw.text(shown(i, v), Draw.SEMIBOLD), rowX1, y + 2, 0.66f, 1, Draw.alpha(Ui.T1, a));
            float by = y + 13, mid = i < 6 ? (rowX0 + rowX1) / 2 : rowX0, px = rowX0 + (rowX1 - rowX0) * Math.max(0, Math.min(1, f));
            Draw.rect(g, rowX0, by - 1, rowX1, by + 1, 1, Draw.alpha(0x2CFFFFFF, a));
            // wypełnienie od zera, nie od lewej: od razu widać kierunek
            if (Math.abs(px - mid) > 1) Draw.rect(g, Math.min(px, mid), by - 1, Math.max(px, mid), by + 1, 1, Draw.alpha(accent, a));
            float r = 2.6f + k * 0.8f;
            Draw.rect(g, px - r, by - r, px + r, by + r, r, Draw.alpha(0xFFFFFFFF, a));
            y += ROW;
        }
        y = y0 + 49 + rows * ROW;
        if (!gallery) buttons(g, y, mx, my, dt, a);

        // ── podpowiedź ──
        Component tip = Draw.text(tr(gallery ? "nyx.motion.tip.gallery" : motion ? "nyx.motion.tip.move" : "nyx.motion.tip.pose"), Draw.REGULAR);
        float tw = Draw.width(tip, 0.64f), room = width - x1 - 24, ts = tw > room ? 0.64f * room / tw : 0.64f;
        tw = Math.min(tw, room);
        Draw.rect(g, width - tw - 24, 8, width - 8, 23, 7.5f, Draw.alpha(0x960C0C10, a));
        Draw.string(g, tip, width - 16, 15.5f - 4.4f * ts, ts, 1, Draw.alpha(0xD0FFFFFF, a));

        if (motion) timeline(g, h, mx, my, dt, a, accent);
        else {
            float w = 74;
            pill(g, "done", tr("nyx.hudEditor.done"), width - w - 10, height - 30 + (1 - a) * 16, w, 20, true, mx, my, dt, a, this::onClose);
        }
    }

    private void buttons(GuiGraphics g, float y, int mx, int my, float dt, float a) {
        float bx = pill(g, "undo", tr("nyx.motion.undo"), rowX0, y, 0, 16, false, mx, my, dt, a, this::undo) + 4;
        bx = pill(g, "zero", tr("nyx.motion.zero"), bx, y, 0, 16, false, mx, my, dt, a, this::zero) + 4;
        if (motion) pill(g, "reset", tr("nyx.motion.reset"), bx, y, 0, 16, false, mx, my, dt, a, this::reset);
    }

    /** Gotowe ruchy w dwóch kolumnach: kliknięcie od razu je odtwarza na ręce. */
    private void gallery(GuiGraphics g, MenuConfig.Hold h, float x0, float y, float x1, int mx, int my, float dt, float a, int accent) {
        float gap = 3, w = (x1 - x0 - gap) / 2, th = 12;
        int i = 0;
        for (ViewModel.Preset p : ViewModel.PRESETS) {
            float x = x0 + i % 2 * (w + gap), ty = y + i / 2 * (th + 2.4f);
            boolean on = ViewModel.uses(h, p);
            float k = hv("g" + i, drag == null && in(mx, my, x, ty, x + w, ty + th), dt);
            Draw.rect(g, x, ty, x + w, ty + th, 5, Draw.alpha(on ? accent : Draw.lerpColor(0x16FFFFFF, 0x34FFFFFF, k), a));
            Draw.string(g, Ui.clip(tr("nyx.motion.preset." + p.id()), Draw.SEMIBOLD, 0.58f, w - 6), x + w / 2, ty + th / 2 - 2.6f, 0.58f, 0, Draw.alpha(on ? Ui.on(accent) : Ui.T1, a));
            hits.add(new Hit(x, ty, x + w, ty + th, () -> choose(p)));
            i++;
        }
    }

    private void timeline(GuiGraphics g, MenuConfig.Hold h, int mx, int my, float dt, float a, int accent) {
        float x0 = 8, x1 = width - 8, y0 = height - BAR - 6 + (1 - a) * 18;
        Draw.frost(g, x0, y0, x1, y0 + BAR, 14, a);
        float x = x0 + 8, y = y0 + 7, bh = 17, gap = 4;
        x = pill(g, "play", tr(playing ? "nyx.motion.stop" : "nyx.motion.play"), x, y, 46, bh, true, mx, my, dt, a, this::play) + gap;
        x = pill(g, "add", tr("nyx.motion.add"), x, y, 0, bh, false, mx, my, dt, a, this::add) + gap;
        x = pill(g, "del", tr("nyx.motion.del"), x, y, 0, bh, false, mx, my, dt, a, this::delete) + gap;
        x = pill(g, "preset", tr("nyx.motion.preset"), x, y, 0, bh, gallery, mx, my, dt, a, () -> gallery = !gallery) + gap;
        x = pill(g, "smooth", tr(h.smooth ? "nyx.motion.smooth" : "nyx.motion.linear"), x, y, 0, bh, false, mx, my, dt, a, () -> {
            snapshot();
            MenuConfig.Hold e = editMotion();
            e.smooth = !e.smooth;
            MenuConfig.save();
        }) + gap;
        x = pill(g, "copy", tr("nyx.motion.copy"), x, y, 0, bh, false, mx, my, dt, a, () -> clipboard = hold().copy()) + gap;
        if (clipboard != null) pill(g, "paste", tr("nyx.motion.paste"), x, y, 0, bh, false, mx, my, dt, a, this::paste);
        pill(g, "done", tr("nyx.hudEditor.done"), x1 - 60, y, 52, bh, true, mx, my, dt, a, this::onClose);

        // oś czasu
        barX0 = x0 + 16;
        barX1 = x1 - 16;
        barY = y0 + 39;
        float w = barX1 - barX0;
        Draw.rect(g, barX0 - 6, barY - 7, barX1 + 6, barY + 7, 7, Draw.alpha(0x1CFFFFFF, a));
        for (int i = 0; i <= 20; i++) {
            float tx = barX0 + w * i / 20;
            g.fill(Math.round(tx), Math.round(barY - (i % 5 == 0 ? 4 : 2)), Math.round(tx) + 1, Math.round(barY + (i % 5 == 0 ? 4 : 2)), Draw.alpha(0x30FFFFFF, a));
        }
        int near = drag == null ? keyUnder(mx, my) : drag.equals("key") ? dragKey : -1, at = ViewModel.keyAt(h, time);
        for (int i = 0; i < Math.max(1, h.keys.size()); i++) {
            float kx = barX0 + w * (h.keys.isEmpty() ? 0 : h.keys.get(i).t), r = 4 + hv("k" + i, near == i, dt) * 1.2f;
            boolean on = at == i || h.keys.isEmpty() && time == 0;
            Draw.rect(g, kx - r, barY - r, kx + r, barY + r, i == 0 ? 1.5f : r, Draw.alpha(on ? accent : 0xFFE4E4E7, a));
            if (on) Draw.stroke(g, kx - r - 1.5f, barY - r - 1.5f, kx + r + 1.5f, barY + r + 1.5f, i == 0 ? 2.5f : r + 1.5f, Draw.alpha(0xFFFFFFFF, a), Draw.alpha(0xFFFFFFFF, a));
        }
        // koniec: powrót do pierwszej klatki
        Draw.stroke(g, barX1 - 3.5f, barY - 3.5f, barX1 + 3.5f, barY + 3.5f, 1.5f, Draw.alpha(0x90FFFFFF, a), Draw.alpha(0x90FFFFFF, a));
        float px = barX0 + w * time;
        g.fill(Math.round(px), Math.round(barY - 9), Math.round(px) + 1, Math.round(barY + 9), Draw.alpha(accent, a));
        Draw.string(g, Draw.text(String.format(Locale.ROOT, "%.2f s", time * h.time), Draw.SEMIBOLD), Math.max(barX0 + 12, Math.min(barX1 - 12, px)), barY + 10, 0.56f, 0, Draw.alpha(Ui.T1, a));
    }

    static String name(String target) {
        return target.isEmpty() ? tr("nyx.hand.all") : target.startsWith("@") ? tr("nyx.hand." + target.substring(1)) : ViewModel.icon(target).getHoverName().getString();
    }

    // ── czynności ──

    private void tab(boolean m) {
        gallery = false;
        motion = m;
        playing = false;
        time = 0;
    }

    private void play() {
        playing = !playing;
        if (playing) {
            time = 0;
            pause = 0;
        }
    }

    private void add() {
        // na zajętym miejscu nowa klatka trafia w połowę drogi do następnej
        MenuConfig.Hold h = hold();
        int at = ViewModel.keyAt(h, time);
        if (at >= 0) time = (h.keys.get(at).t + (at + 1 < h.keys.size() ? h.keys.get(at + 1).t : 1)) / 2;
        if (ViewModel.keyAt(h, time) >= 0) return;
        snapshot();
        playing = false;
        ViewModel.key(editMotion(), time);
        MenuConfig.save();
    }

    private void delete() {
        int at = ViewModel.keyAt(hold(), time);
        // pierwsza klatka to spoczynek, zostaje
        if (at <= 0) return;
        snapshot();
        editMotion().keys.remove(at);
        MenuConfig.save();
    }

    private void choose(ViewModel.Preset p) {
        snapshot();
        ViewModel.apply(edit(), p);
        changed = false;
        MenuConfig.save();
        time = 0;
        pause = 0;
        playing = true;
    }

    /** Wyczyść cały ruch: item znów się nie rusza i można zacząć od nowa. */
    private void reset() {
        snapshot();
        MenuConfig.Hold h = editMotion();
        h.keys = new ArrayList<>();
        h.time = 0.35f;
        h.smooth = true;
        playing = false;
        time = 0;
        MenuConfig.save();
    }

    private void paste() {
        if (clipboard == null) return;
        snapshot();
        MenuConfig.Hold h = editMotion(), c = clipboard.copy();
        h.keys = c.keys;
        h.time = c.time;
        h.smooth = c.smooth;
        time = 0;
        MenuConfig.save();
    }

    /** Wyzeruj ustawienie albo klatkę, na której stoimy. */
    private void zero() {
        snapshot();
        for (int i = 0; i < 6; i++) set(i, 0);
        if (!motion) set(6, 1);
        MenuConfig.save();
    }

    // ── mysz i klawiatura ──

    private int keyUnder(double mx, double my) {
        List<MenuConfig.Key> l = hold().keys;
        for (int i = l.size() - 1; i >= 0; i--) {
            float kx = barX0 + (barX1 - barX0) * l.get(i).t;
            if (Math.abs(mx - kx) < 6 && Math.abs(my - barY) < 8) return i;
        }
        return -1;
    }

    private float timeAt(double mx) {
        return Math.max(0, Math.min(1, (float) (mx - barX0) / Math.max(1, barX1 - barX0)));
    }

    private boolean overPanel(double mx, double my) {
        return in(mx, my, 8, 8, 8 + PANEL, 81 + 7 * ROW) || motion && my >= height - BAR - 6;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        if (drag != null) return true;
        double mx = e.x(), my = e.y();
        boolean right = e.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT;
        if (!right) for (Hit h : hits) {
            if (in(mx, my, h.x0(), h.y0(), h.x1(), h.y1())) {
                h.run().run();
                return true;
            }
        }
        float y = 54;
        if (!gallery && mx >= 12 && mx < 4 + PANEL && my >= y && my < y + 7 * ROW) {
            int i = (int) ((my - y) / ROW);
            snapshot();
            // PPM na suwaku: wartość domyślna
            if (right) {
                set(i, i < 6 ? 0 : motion ? 0.35f : 1);
                MenuConfig.save();
            } else {
                drag = "s" + i;
                slide(mx);
            }
            return true;
        }
        if (motion && Math.abs(my - barY) < 11 && mx >= barX0 - 8 && mx <= barX1 + 8) {
            playing = false;
            int k = keyUnder(mx, my);
            if (k >= 0) {
                time = hold().keys.get(k).t;
                if (k > 0) {
                    if (right) {
                        delete();
                        return true;
                    }
                    snapshot();
                    drag = "key";
                    dragKey = k;
                }
            } else {
                drag = "bar";
                time = timeAt(mx);
            }
            return true;
        }
        if (!overPanel(mx, my)) {
            playing = false;
            snapshot();
            drag = "item";
            dragButton = e.button();
        }
        return true;
    }

    private void slide(double mx) {
        int i = drag.charAt(1) - '0';
        float f = (float) (mx - rowX0) / (rowX1 - rowX0);
        // lekkie przyciąganie do zera
        if (i < 6 && Math.abs(f - 0.5f) < 0.02f) f = 0.5f;
        set(i, min(i) + (max(i) - min(i)) * Math.max(0, Math.min(1, f)));
    }

    /** Dokładne wartości podczas ciągnięcia itemu (na suwakach są zaokrąglone). */
    private final float[] carry = new float[6];

    private void nudge(int i, double d) {
        float step = i < 3 ? 0.01f : 1;
        carry[i] += (float) d;
        int n = (int) (carry[i] / step);
        if (n == 0) return;
        carry[i] -= n * step;
        set(i, value(i) + n * step);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (drag == null) return true;
        switch (drag) {
            case "bar" -> time = timeAt(e.x());
            case "key" -> {
                MenuConfig.Hold h = editMotion();
                if (dragKey >= h.keys.size()) return true;
                // klatka nie wyprzedza sąsiadów
                float lo = h.keys.get(dragKey - 1).t + 0.025f, hi = (dragKey + 1 < h.keys.size() ? h.keys.get(dragKey + 1).t : 1.005f) - 0.025f;
                if (hi >= lo) h.keys.get(dragKey).t = Math.max(lo, Math.min(hi, timeAt(e.x())));
                time = h.keys.get(dragKey).t;
            }
            case "item" -> {
                // LPM obraca, PPM przesuwa, środkowy przechyla
                if (dragButton == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                    nudge(0, dx * 0.004);
                    nudge(1, -dy * 0.004);
                } else if (dragButton == GLFW.GLFW_MOUSE_BUTTON_MIDDLE) nudge(5, -dx * 0.6);
                else {
                    nudge(4, dx * 0.6);
                    nudge(3, dy * 0.6);
                }
            }
            default -> slide(e.x());
        }
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        if (drag == null) return true;
        // samo kliknięcie bez zmiany nie zaśmieca cofania
        if (!changed && !drag.equals("bar") && !undo.isEmpty()) undo.pop();
        if (changed) MenuConfig.save();
        changed = false;
        drag = null;
        java.util.Arrays.fill(carry, 0);
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double sx, double sy) {
        if (drag != null || overPanel(x, y)) return true;
        // kółko: w „Ustawieniu” rozmiar, w „Ruchu” bliżej i dalej
        snapshot();
        if (motion) set(2, value(2) + (float) sy * 0.02f);
        else set(6, value(6) + (float) sy * 0.05f);
        changed = false;
        MenuConfig.save();
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        int k = e.key();
        if (k == GLFW.GLFW_KEY_ESCAPE && gallery) {
            gallery = false;
        } else if (k == GLFW.GLFW_KEY_ESCAPE || k == GLFW.GLFW_KEY_ENTER) {
            onClose();
        } else if (k == GLFW.GLFW_KEY_Z && (e.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0) {
            undo();
        } else if (motion && k == GLFW.GLFW_KEY_SPACE) {
            play();
        } else if (motion && (k == GLFW.GLFW_KEY_DELETE || k == GLFW.GLFW_KEY_BACKSPACE)) {
            delete();
        } else if (motion && k == GLFW.GLFW_KEY_K) {
            add();
        } else if (motion && (k == GLFW.GLFW_KEY_LEFT || k == GLFW.GLFW_KEY_RIGHT)) {
            playing = false;
            time = Math.max(0, Math.min(1, Math.round((time + (k == GLFW.GLFW_KEY_LEFT ? -0.05f : 0.05f)) * 20) / 20f));
        } else {
            return super.keyPressed(e);
        }
        return true;
    }

    @Override
    public void removed() {
        if (camera != null) Minecraft.getInstance().options.setCameraType(camera);
        camera = null;
        MenuConfig.save();
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }
}
