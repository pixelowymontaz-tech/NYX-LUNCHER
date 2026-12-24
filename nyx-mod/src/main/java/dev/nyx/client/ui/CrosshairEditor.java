package dev.nyx.client.ui;

import dev.nyx.client.compat.G2;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Edytor własnego celownika: rysowanie pikseli na siatce z podglądem w prawdziwym rozmiarze. */
public class CrosshairEditor extends dev.nyx.client.compat.NyxScreen {
    private static final int G = Crosshair.GRID;
    private static final int[] PALETTE = {0xFFFFFFFF, 0xFF000000, 0xFF9CA3AF, 0xFFF87171, 0xFFFB923C, 0xFFFDE047, 0xFF86EFAC, 0xFF22D3EE,
            0xFF7DD3FC, 0xFF818CF8, 0xFFC084FC, 0xFFF472B6};
    private static final String[] SYM = {"off", "mirror", "quad"};

    private final Screen parent;
    private final int[] grid;
    private final ArrayDeque<int[]> undo = new ArrayDeque<>();
    private int color = 0xFFFFFFFF, sym = 2;
    private boolean eraser;
    private int painting; // 0 nie, 1 rysuj, 2 zmazuj
    private float gx, gy, cell, open;
    private long last = System.nanoTime();
    private final List<float[]> rects = new ArrayList<>();
    private final List<Runnable> actions = new ArrayList<>();
    private final java.util.Map<String, float[]> hov = new java.util.HashMap<>();

    public CrosshairEditor(Screen parent) {
        super(Component.translatable("nyx.chEditor"));
        this.parent = parent;
        this.grid = Crosshair.custom(MenuConfig.get()).clone();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float delta) {
        g.fill(0, 0, width, height, 0xD00B0B0F);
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
        Draw.string(g, Draw.text(Component.translatable("nyx.chEditor." + key), Draw.SEMIBOLD), (x0 + x1) / 2, (y0 + y1) / 2 - 3.5f, 0.72f, 0,
                Draw.alpha(active ? Ui.on(accent) : Ui.T1, a));
        rects.add(new float[]{x0, y0, x1, y1});
        actions.add(run);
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

        // siatka
        cell = (float) Math.floor(Math.min((height - 60) / (float) G, (width * 0.5f) / G));
        float size = cell * G;
        gx = (float) Math.floor(width * 0.06f + (width * 0.5f - size) / 2);
        gy = (float) Math.floor((height - size) / 2);
        Draw.string(g, Draw.text(Component.translatable("nyx.chEditor"), Draw.BOLD), gx, gy - 18, 1f, -1, Draw.alpha(0xFFFFFFFF, a));
        Draw.card(g, gx - 7, gy - 7, gx + size + 7, gy + size + 7, 13, a);
        for (int y = 0; y < G; y++) {
            for (int x = 0; x < G; x++) {
                float x0 = gx + x * cell, y0 = gy + y * cell;
                int base = ((x + y) & 1) == 0 ? 0xFF1A1A22 : 0xFF15151C;
                if (x == G / 2 || y == G / 2) base = Draw.lerpColor(base, 0xFF2A2A36, 0.8f);
                g.fill((int) x0, (int) y0, (int) (x0 + cell), (int) (y0 + cell), Draw.alpha(base, a));
                int v = grid[y * G + x];
                if (v != 0) g.fill((int) x0 + 1, (int) y0 + 1, (int) (x0 + cell) - 1, (int) (y0 + cell) - 1, Draw.alpha(v, a));
            }
        }
        // podświetlenie komórek pod kursorem (z symetrią)
        int hx = (int) Math.floor((mx - gx) / cell), hy = (int) Math.floor((my - gy) / cell);
        if (hx >= 0 && hy >= 0 && hx < G && hy < G) {
            for (int[] p : mirrored(hx, hy)) {
                float x0 = gx + p[0] * cell, y0 = gy + p[1] * cell;
                int c = eraser ? 0x66F87171 : Draw.withAlpha(color, 0x88);
                Draw.rect(g, x0, y0, x0 + cell, y0 + cell, 2, c);
            }
        }

        // prawa kolumna
        float px0 = gx + size + 30, px1 = Math.min(width - 20, px0 + 230), y = gy;
        Draw.string(g, Draw.text(Component.translatable("nyx.chEditor.tool"), Draw.SEMIBOLD), px0, y, 0.8f, -1, Draw.alpha(0xAAFFFFFF, a));
        y += 12;
        float half = (px1 - px0 - 6) / 2;
        button(g, "brush", px0, y, px0 + half, y + 18, !eraser, mx, my, dt, a, () -> eraser = false);
        button(g, "eraser", px0 + half + 6, y, px1, y + 18, eraser, mx, my, dt, a, () -> eraser = true);
        y += 28;
        Draw.string(g, Draw.text(Component.translatable("nyx.chEditor.symmetry"), Draw.SEMIBOLD), px0, y, 0.8f, -1, Draw.alpha(0xAAFFFFFF, a));
        y += 12;
        float third = (px1 - px0 - 12) / 3;
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            button(g, "sym." + SYM[i], px0 + i * (third + 6), y, px0 + i * (third + 6) + third, y + 18, sym == i, mx, my, dt, a, () -> sym = idx);
        }
        y += 28;
        Draw.string(g, Draw.text(Component.translatable("nyx.chEditor.color"), Draw.SEMIBOLD), px0, y, 0.8f, -1, Draw.alpha(0xAAFFFFFF, a));
        y += 13;
        float r = 7, gap = ((px1 - px0) - 6 * r * 2) / 5;
        for (int i = 0; i < PALETTE.length; i++) {
            int col = PALETTE[i];
            float cx = px0 + r + (i % 6) * (r * 2 + gap), cy = y + r + (i / 6) * (r * 2 + 6);
            boolean sel = col == color && !eraser;
            if (sel) Draw.rect(g, cx - r - 2.5f, cy - r - 2.5f, cx + r + 2.5f, cy + r + 2.5f, r + 2.5f, Draw.alpha(0xFFFFFFFF, a));
            Draw.rect(g, cx - r - (sel ? 1 : 0), cy - r - (sel ? 1 : 0), cx + r + (sel ? 1 : 0), cy + r + (sel ? 1 : 0), r + 1,
                    Draw.alpha(sel ? 0xFF0B0B0F : 0x33FFFFFF, a));
            Draw.rect(g, cx - r + 1, cy - r + 1, cx + r - 1, cy + r - 1, r - 1, Draw.alpha(col, a));
            rects.add(new float[]{cx - r, cy - r, cx + r, cy + r});
            actions.add(() -> {
                color = col;
                eraser = false;
            });
        }
        y += r * 4 + 16;
        button(g, "fromShape", px0, y, px0 + half, y + 18, false, mx, my, dt, a, this::fromShape);
        button(g, "clear", px0 + half + 6, y, px1, y + 18, false, mx, my, dt, a, () -> {
            push();
            Arrays.fill(grid, 0);
        });
        y += 24;
        button(g, "undo", px0, y, px0 + half, y + 18, false, mx, my, dt, a, this::undo);
        button(g, "invert", px0 + half + 6, y, px1, y + 18, false, mx, my, dt, a, () -> {
            push();
            for (int i = 0; i < grid.length; i++) grid[i] = grid[i] == 0 ? color : 0;
        });
        y += 30;

        // podgląd w prawdziwym rozmiarze na trzech tłach
        Draw.string(g, Draw.text(Component.translatable("nyx.chEditor.preview"), Draw.SEMIBOLD), px0, y, 0.8f, -1, Draw.alpha(0xAAFFFFFF, a));
        y += 12;
        MenuConfig c = MenuConfig.get();
        int[] saved = c.chCustom;
        c.chCustom = grid;
        Crosshair.Mask m = Crosshair.mask(c, Crosshair.CUSTOM, 0, c.chColor | 0xFF000000);
        c.chCustom = saved;
        int[] bgs = {0xFF7DB2E8, 0xFF5B8A3C, 0xFF2B2B30};
        float pw = (px1 - px0 - 12) / 3, ph = 54;
        double s = Minecraft.getInstance().getWindow().getGuiScale();
        for (int i = 0; i < 3; i++) {
            float bx = px0 + i * (pw + 6);
            Draw.rect(g, bx, y, bx + pw, y + ph, 8, Draw.alpha(bgs[i], a));
            G2.push(g);
            G2.scale(g, (float) (1 / s), (float) (1 / s));
            float cxp = (float) Math.floor((bx + pw / 2) * s) - m.size() / 2f, cyp = (float) Math.floor((y + ph / 2) * s) - m.size() / 2f;
            Crosshair.draw(g, m, Math.round(cxp), Math.round(cyp), 1, c.chOutline, 0xFF000000 | c.chOutlineColor, a * Math.max(0.05f, c.chOpacity));
            G2.pop(g);
        }
        y += ph + 14;
        button(g, "cancel", px0, y, px0 + half, y + 20, false, mx, my, dt, a, () -> Minecraft.getInstance().setScreen(parent));
        button(g, "save", px0 + half + 6, y, px1, y + 20, true, mx, my, dt, a, this::onClose);
        Draw.string(g, Draw.text(Component.translatable("nyx.chEditor.tip"), Draw.REGULAR), gx, gy + size + 12, 0.62f, -1, Draw.alpha(0x77FFFFFF, a));
    }

    private List<int[]> mirrored(int x, int y) {
        List<int[]> out = new ArrayList<>();
        out.add(new int[]{x, y});
        int mx = G - 1 - x, my = G - 1 - y;
        if (sym >= 1) out.add(new int[]{mx, y});
        if (sym == 2) {
            out.add(new int[]{x, my});
            out.add(new int[]{mx, my});
        }
        return out;
    }

    private void paint(double mx, double my) {
        int x = (int) Math.floor((mx - gx) / cell), y = (int) Math.floor((my - gy) / cell);
        if (x < 0 || y < 0 || x >= G || y >= G) return;
        for (int[] p : mirrored(x, y)) grid[p[1] * G + p[0]] = painting == 2 ? 0 : color;
    }

    private void push() {
        undo.push(grid.clone());
        while (undo.size() > 50) undo.removeLast();
    }

    private void undo() {
        if (!undo.isEmpty()) System.arraycopy(undo.pop(), 0, grid, 0, grid.length);
    }

    /** Skopiuj wybrany gotowy kształt na siatkę (przycięty do 15×15). */
    private void fromShape() {
        push();
        MenuConfig c = MenuConfig.get();
        int style = c.chStyle == Crosshair.CUSTOM ? 0 : c.chStyle;
        Crosshair.Mask m = Crosshair.mask(c, style, 0, color);
        Arrays.fill(grid, 0);
        int off = m.size() / 2 - G / 2;
        for (int y = 0; y < G; y++) for (int x = 0; x < G; x++) grid[y * G + x] = m.at(x + off, y + off);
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
        if (e.x() >= gx && e.y() >= gy && e.x() < gx + cell * G && e.y() < gy + cell * G) {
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

    /** Zapisz i wróć: celownik przełącza się na „Własny”. */
    @Override
    public void onClose() {
        MenuConfig c = MenuConfig.get();
        c.chCustom = grid.clone();
        c.chStyle = Crosshair.CUSTOM;
        c.crosshair = true;
        MenuConfig.save();
        Minecraft.getInstance().setScreen(parent);
    }
}
