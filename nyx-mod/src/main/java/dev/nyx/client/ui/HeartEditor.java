package dev.nyx.client.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** Edytor tekstur serc: pełne i puste serce 9×9, pół i złote (absorpcja) liczą się same. */
public class HeartEditor extends dev.nyx.client.compat.NyxScreen {
    private static final int S = Hearts.S;
    private static final int[] PALETTE = {0xFF1C0707, 0xFF000000, 0xFFFFFFFF, 0xFFFFC9C9, 0xFFFF1F1F, 0xFFB80E0E, 0xFF7F0A0A,
            0xFFF472B6, 0xFFDB2777, 0xFFC084FC, 0xFF7C3AED, 0xFF60A5FA, 0xFF1D4ED8, 0xFF5EEAD4, 0xFF22C55E, 0xFF15803D,
            0xFFFDE047, 0xFFF59E0B, 0xFFFB923C, 0xFF9CA3AF, 0xFF3D3D3D, 0xFF2B2B2B};
    /** Przebarwienia gotowe: odcień (0..1) albo −1 = biel. */
    private static final float[] HUES = {0.6f, 0.33f, 0.78f, 0.13f, -1f};
    private static final String[] HUE_KEYS = {"blue", "green", "purple", "gold", "white"};

    private final Screen parent;
    private final int[] full, empty;
    private int tab, color = 0xFFFF1F1F, painting;
    private boolean eraser, mirror = true;
    private final ArrayDeque<int[][]> undo = new ArrayDeque<>();
    private float gx, gy, cell, open;
    private long last = System.nanoTime();
    private final List<float[]> rects = new ArrayList<>();
    private final List<Runnable> actions = new ArrayList<>();
    private final java.util.Map<String, float[]> hov = new java.util.HashMap<>();

    public HeartEditor(Screen parent) {
        super(Component.translatable("nyx.heartEditor"));
        this.parent = parent;
        MenuConfig c = MenuConfig.get();
        boolean was = c.customHearts;
        c.customHearts = true;
        this.full = Hearts.full(c).clone();
        this.empty = Hearts.empty(c).clone();
        c.customHearts = was;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float delta) {
        g.fill(0, 0, width, height, 0xD00B0B0F);
    }

    private int[] cur() {
        return tab == 0 ? full : empty;
    }

    private float hv(String k, boolean over, float dt) {
        float[] h = hov.computeIfAbsent(k, x -> new float[1]);
        h[0] = Draw.approach(h[0], over ? 1 : 0, 14, dt);
        return h[0];
    }

    private void button(GuiGraphics g, String key, float x0, float y0, float x1, float y1, boolean active, int mx, int my, float dt, float a,
                        Runnable run) {
        boolean over = mx >= x0 && mx < x1 && my >= y0 && my < y1;
        float h = hv(key, over, dt);
        int accent = Theme.current().accent() | 0xFF000000;
        Draw.rect(g, x0, y0, x1, y1, (y1 - y0) / 2, Draw.alpha(active ? accent : Draw.lerpColor(Ui.FILL_HI, 0x36FFFFFF, h), a));
        if (!active) Draw.stroke(g, x0, y0, x1, y1, (y1 - y0) / 2, Draw.alpha(0x2CFFFFFF, a), Draw.alpha(0x0EFFFFFF, a));
        Draw.string(g, Draw.text(Component.translatable("nyx.heartEditor." + key), Draw.SEMIBOLD), (x0 + x1) / 2, (y0 + y1) / 2 - 3.5f, 0.72f, 0,
                Draw.alpha(active ? Ui.on(accent) : Ui.T1, a));
        rects.add(new float[]{x0, y0, x1, y1});
        actions.add(run);
    }

    /** Narysuj obrazek 9×9 pikselami. */
    private static void pixels(GuiGraphics g, int[] px, float x, float y, float p, float a) {
        for (int j = 0; j < S; j++) {
            for (int i = 0; i < S; i++) {
                int v = px[j * S + i];
                if (v == 0) continue;
                g.fill(Math.round(x + i * p), Math.round(y + j * p), Math.round(x + (i + 1) * p), Math.round(y + (j + 1) * p), Draw.alpha(v, a));
            }
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        super.render(g, mx, my, delta);
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        open = Draw.approach(open, 1, 6, dt);
        float a = Draw.ease(open);
        rects.clear();
        actions.clear();

        cell = (float) Math.floor(Math.min((height - 90) / (float) S, (width * 0.45f) / S));
        float size = cell * S;
        gx = (float) Math.floor(width * 0.06f + (width * 0.45f - size) / 2);
        gy = (float) Math.floor((height - size) / 2 + 10);
        Draw.string(g, Draw.text(Component.translatable("nyx.heartEditor"), Draw.BOLD), gx, gy - 40, 1f, -1, Draw.alpha(0xFFFFFFFF, a));
        float tw = size / 2 - 3;
        button(g, "full", gx, gy - 26, gx + tw, gy - 10, tab == 0, mx, my, dt, a, () -> tab = 0);
        button(g, "empty", gx + tw + 6, gy - 26, gx + size, gy - 10, tab == 1, mx, my, dt, a, () -> tab = 1);
        Draw.card(g, gx - 7, gy - 7, gx + size + 7, gy + size + 7, 13, a);
        int[] px = cur();
        for (int y = 0; y < S; y++) {
            for (int x = 0; x < S; x++) {
                float x0 = gx + x * cell, y0 = gy + y * cell;
                int base = ((x + y) & 1) == 0 ? 0xFF1A1A22 : 0xFF15151C;
                if (mirror && x == S / 2) base = Draw.lerpColor(base, 0xFF2A2A36, 0.8f);
                g.fill((int) x0, (int) y0, (int) (x0 + cell), (int) (y0 + cell), Draw.alpha(base, a));
                int v = px[y * S + x];
                if (v != 0) g.fill((int) x0 + 1, (int) y0 + 1, (int) (x0 + cell) - 1, (int) (y0 + cell) - 1, Draw.alpha(v, a));
            }
        }
        int hx = (int) Math.floor((mx - gx) / cell), hy = (int) Math.floor((my - gy) / cell);
        if (hx >= 0 && hy >= 0 && hx < S && hy < S) {
            for (int xx : mirror ? new int[]{hx, S - 1 - hx} : new int[]{hx}) {
                float x0 = gx + xx * cell, y0 = gy + hy * cell;
                Draw.rect(g, x0, y0, x0 + cell, y0 + cell, 2, eraser ? 0x66F87171 : Draw.withAlpha(color, 0x88));
            }
        }

        float px0 = gx + size + 30, px1 = Math.min(width - 20, px0 + 240), y = gy - 26;
        float half = (px1 - px0 - 6) / 2;
        button(g, "brush", px0, y, px0 + half, y + 18, !eraser, mx, my, dt, a, () -> eraser = false);
        button(g, "eraser", px0 + half + 6, y, px1, y + 18, eraser, mx, my, dt, a, () -> eraser = true);
        y += 24;
        button(g, mirror ? "mirrorOn" : "mirrorOff", px0, y, px0 + half, y + 18, mirror, mx, my, dt, a, () -> mirror = !mirror);
        button(g, "undo", px0 + half + 6, y, px1, y + 18, false, mx, my, dt, a, this::undo);
        y += 28;
        Draw.string(g, Draw.text(Component.translatable("nyx.heartEditor.color"), Draw.SEMIBOLD), px0, y, 0.8f, -1, Draw.alpha(0xAAFFFFFF, a));
        y += 12;
        int perRow = 11;
        float r = 6.5f, gap = ((px1 - px0) - perRow * r * 2) / (perRow - 1);
        for (int i = 0; i < PALETTE.length; i++) {
            int col = PALETTE[i];
            float cx = px0 + r + (i % perRow) * (r * 2 + gap), cy = y + r + (i / perRow) * (r * 2 + 5);
            boolean sel = col == color && !eraser;
            if (sel) Draw.rect(g, cx - r - 2, cy - r - 2, cx + r + 2, cy + r + 2, r + 2, Draw.alpha(0xFFFFFFFF, a));
            Draw.rect(g, cx - r, cy - r, cx + r, cy + r, r, Draw.alpha(0x33FFFFFF, a));
            Draw.rect(g, cx - r + 1, cy - r + 1, cx + r - 1, cy + r - 1, r - 1, Draw.alpha(col, a));
            rects.add(new float[]{cx - r, cy - r, cx + r, cy + r});
            actions.add(() -> {
                color = col;
                eraser = false;
            });
        }
        y += (r * 2 + 5) * 2 + 8;
        Draw.string(g, Draw.text(Component.translatable("nyx.heartEditor.recolor"), Draw.SEMIBOLD), px0, y, 0.8f, -1, Draw.alpha(0xAAFFFFFF, a));
        y += 12;
        float fifth = (px1 - px0 - 4 * 4) / 5;
        for (int i = 0; i < HUES.length; i++) {
            final float hue = HUES[i];
            button(g, "hue." + HUE_KEYS[i], px0 + i * (fifth + 4), y, px0 + i * (fifth + 4) + fifth, y + 18, false, mx, my, dt, a, () -> recolor(hue));
        }
        y += 24;
        button(g, "vanilla", px0, y, px0 + half, y + 18, false, mx, my, dt, a, () -> {
            push();
            System.arraycopy(Hearts.defaultFull(), 0, full, 0, full.length);
            System.arraycopy(Hearts.defaultEmpty(), 0, empty, 0, empty.length);
        });
        button(g, "clear", px0 + half + 6, y, px1, y + 18, false, mx, my, dt, a, () -> {
            push();
            java.util.Arrays.fill(cur(), 0);
        });
        y += 30;

        // podgląd paska życia: 2× i 1× (pełne, pół, puste, złote)
        Draw.string(g, Draw.text(Component.translatable("nyx.heartEditor.preview"), Draw.SEMIBOLD), px0, y, 0.8f, -1, Draw.alpha(0xAAFFFFFF, a));
        y += 12;
        int[] h = Hearts.half(full, empty), gold = Hearts.gold(full);
        int[][] row = {full, full, full, full, full, full, h, empty, empty, empty, gold, gold};
        Draw.rect(g, px0, y, px1, y + 48, 8, Draw.alpha(0xFF5B8A3C, a));
        float p2 = 2, x2 = px0 + 8;
        for (int[] img : row) {
            pixels(g, img, x2, y + 6, p2, a);
            x2 += 8 * p2;
        }
        float x1 = px0 + 8;
        for (int[] img : row) {
            pixels(g, img, x1, y + 32, 1, a);
            x1 += 8;
        }
        y += 58;
        button(g, "cancel", px0, y, px0 + half, y + 20, false, mx, my, dt, a, () -> Minecraft.getInstance().setScreen(parent));
        button(g, "save", px0 + half + 6, y, px1, y + 20, true, mx, my, dt, a, this::onClose);
        Draw.string(g, Draw.text(Component.translatable("nyx.heartEditor.tip"), Draw.REGULAR), gx, gy + size + 12, 0.62f, -1, Draw.alpha(0x77FFFFFF, a));
    }

    /** Przebarw czerwone piksele obu serc na wybrany odcień (zachowując jasność). */
    private void recolor(float hue) {
        push();
        for (int[] px : new int[][]{full, empty}) {
            for (int i = 0; i < px.length; i++) {
                int v = px[i];
                int al = v >>> 24, r = (v >> 16) & 0xFF, g = (v >> 8) & 0xFF, b = v & 0xFF;
                if (al == 0 || r - Math.max(g, b) < 40 || r < 60) continue;
                float[] hsb = java.awt.Color.RGBtoHSB(r, g, b, null);
                int rgb = hue < 0 ? java.awt.Color.HSBtoRGB(0, hsb[1] * 0.08f, Math.min(1, hsb[2] * 1.05f))
                        : java.awt.Color.HSBtoRGB(hue, hsb[1], hsb[2]);
                px[i] = (al << 24) | (rgb & 0xFFFFFF);
            }
        }
    }

    private void paint(double mx, double my) {
        int x = (int) Math.floor((mx - gx) / cell), y = (int) Math.floor((my - gy) / cell);
        if (x < 0 || y < 0 || x >= S || y >= S) return;
        int v = painting == 2 ? 0 : color;
        cur()[y * S + x] = v;
        if (mirror) cur()[y * S + (S - 1 - x)] = v;
    }

    private void push() {
        undo.push(new int[][]{full.clone(), empty.clone()});
        while (undo.size() > 50) undo.removeLast();
    }

    private void undo() {
        if (undo.isEmpty()) return;
        int[][] s = undo.pop();
        System.arraycopy(s[0], 0, full, 0, full.length);
        System.arraycopy(s[1], 0, empty, 0, empty.length);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        for (int i = 0; i < rects.size(); i++) {
            float[] r = rects.get(i);
            if (e.x() >= r[0] && e.x() < r[2] && e.y() >= r[1] && e.y() < r[3]) {
                actions.get(i).run();
                return true;
            }
        }
        if (e.x() >= gx && e.y() >= gy && e.x() < gx + cell * S && e.y() < gy + cell * S) {
            push();
            painting = e.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT || eraser ? 2 : 1;
            paint(e.x(), e.y());
        }
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (painting != 0) paint(e.x(), e.y());
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        painting = 0;
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (e.key() == GLFW.GLFW_KEY_Z && (e.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0) {
            undo();
            return true;
        }
        if (e.key() == GLFW.GLFW_KEY_E) {
            eraser = !eraser;
            return true;
        }
        if (e.key() == GLFW.GLFW_KEY_TAB) {
            tab = 1 - tab;
            return true;
        }
        if (e.key() == GLFW.GLFW_KEY_ENTER) {
            onClose();
            return true;
        }
        if (e.key() == GLFW.GLFW_KEY_ESCAPE) {
            Minecraft.getInstance().setScreen(parent);
            return true;
        }
        return super.keyPressed(e);
    }

    /** Zapisz i włącz własne serca. */
    @Override
    public void onClose() {
        MenuConfig c = MenuConfig.get();
        c.heartFull = full.clone();
        c.heartEmpty = empty.clone();
        c.customHearts = true;
        MenuConfig.save();
        Hearts.invalidate();
        Minecraft.getInstance().setScreen(parent);
    }
}
