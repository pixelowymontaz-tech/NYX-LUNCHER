package dev.nyx.client.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Edytor układu HUD: przeciągnij element, kółko myszy zmienia rozmiar, PPM przywraca domyślne.
 * Przyciąga do środka i krawędzi ekranu (z liniami pomocniczymi).
 */
public class HudEditor extends dev.nyx.client.compat.NyxScreen {
    private final Screen parent;
    private String drag, hover;
    private double grabX, grabY;
    private float snapX = -1, snapY = -1, time, open;
    private long last = System.nanoTime();
    private final List<Runnable> clicks = new ArrayList<>();
    private final List<float[]> clickRects = new ArrayList<>();
    private final java.util.Map<String, float[]> hov = new java.util.HashMap<>();

    public HudEditor(Screen parent) {
        super(Component.translatable("nyx.hudEditor"));
        this.parent = parent;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float delta) {
        // świat i HUD widać normalnie, tylko lekko przyciemnione
        g.fill(0, 0, width, height, 0x33000000);
    }

    private float hv(String key, boolean over, float dt) {
        float[] h = hov.computeIfAbsent(key, k -> new float[1]);
        h[0] = Draw.approach(h[0], over ? 1 : 0, 14, dt);
        return h[0];
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        super.render(g, mx, my, delta);
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        time += dt;
        open = Draw.approach(open, 1, 6, dt);
        float a = Draw.ease(open);
        int accent = Theme.current().accent() | 0xFF000000;
        clicks.clear();
        clickRects.clear();

        // siatka pomocnicza
        int grid = 0x0CFFFFFF;
        for (int x = 0; x < width; x += 20) g.fill(x, 0, x + 1, height, Draw.alpha(grid, a));
        for (int y = 0; y < height; y += 20) g.fill(0, y, width, y + 1, Draw.alpha(grid, a));
        // linie przyciągania
        if (drag != null && snapX >= 0) g.fill((int) snapX, 0, (int) snapX + 1, height, accent);
        if (drag != null && snapY >= 0) g.fill(0, (int) snapY, width, (int) snapY + 1, accent);

        hover = null;
        for (String id : NyxHud.ELEMENTS) {
            NyxHud.Box b = NyxHud.boxes.get(id);
            if (b == null || !NyxHud.visible(id)) continue;
            boolean over = drag == null ? b.in(mx, my) : id.equals(drag);
            if (over) hover = id;
            float h = hv(id, over, dt);
            float pad = 3;
            int fill = Draw.alpha(Draw.lerpColor(0x14FFFFFF, Draw.withAlpha(accent, 0x30), h), a);
            Draw.rect(g, b.x() - pad, b.y() - pad, b.x() + b.w() + pad, b.y() + b.h() + pad, 11, fill);
            int edge = Draw.alpha(Draw.lerpColor(0x55FFFFFF, accent, h), a);
            Draw.stroke(g, b.x() - pad, b.y() - pad, b.x() + b.w() + pad, b.y() + b.h() + pad, 11, edge, edge);
            // etykieta: nazwa + skala
            float s = NyxHud.pos(id)[2];
            String label = Component.translatable("nyx.hud." + id).getString() + "  " + Math.round(s * 100) + "%";
            Component lc = Draw.text(label, Draw.SEMIBOLD);
            float lw = Draw.width(lc, 0.66f) + 12;
            float ly = b.y() + b.h() + pad + 3;
            if (ly + 12 > height - 64) ly = b.y() - pad - 15;
            float lx = Math.max(4, Math.min(width - lw - 4, b.x() + b.w() / 2 - lw / 2));
            Draw.rect(g, lx, ly, lx + lw, ly + 12, 6, Draw.alpha(Draw.lerpColor(0xD00C0C10, accent, h), a));
            Draw.string(g, lc, lx + lw / 2, ly + 3.2f, 0.66f, 0, Draw.alpha(Draw.lerpColor(0xFFFFFFFF, Ui.on(accent), h), a));
        }

        // podpowiedź u góry
        Component tip = Draw.text(Component.translatable("nyx.hudEditor.tip"), Draw.REGULAR);
        float tw = Draw.width(tip, 0.72f) + 20, ty = height * 0.28f;
        if (drag == null) {
            Draw.frost(g, width / 2f - tw / 2, ty, width / 2f + tw / 2, ty + 18, 9, a, Draw.PILL);
            Draw.string(g, tip, width / 2f, ty + 5.7f, 0.72f, 0, Draw.alpha(0xCCFFFFFF, a));
        }

        // pasek narzędzi na dole
        List<String[]> items = new ArrayList<>();
        for (String id : NyxHud.ELEMENTS) items.add(new String[]{"el", id});
        items.add(new String[]{"reset", ""});
        items.add(new String[]{"done", ""});
        float bh = 20, gap = 5, total = -gap;
        float[] ws = new float[items.size()];
        for (int i = 0; i < items.size(); i++) {
            ws[i] = Draw.width(Draw.text(itemLabel(items.get(i)), Draw.SEMIBOLD), 0.75f) + (items.get(i)[0].equals("el") ? 30 : 20);
            total += ws[i] + gap;
        }
        // wąski ekran (duża skala GUI): dwa rzędy, a jak i to za mało – proporcjonalnie mniejsze
        int split = ws.length;
        float[] rowW = {total, 0};
        if (total > width - 32) {
            float half = 0;
            for (split = 0; split < ws.length && half + ws[split] / 2 < total / 2; split++) half += ws[split] + gap;
            rowW[0] = half - gap;
            rowW[1] = total - half;
        }
        boolean two = rowW[1] > 0;
        total = Math.max(rowW[0], rowW[1]);
        float fit = Math.min(1, (width - 32) / total);
        if (fit < 1) {
            total *= fit;
            gap *= fit;
            for (int i = 0; i < ws.length; i++) ws[i] *= fit;
        }
        float barH = two ? bh * 2 + 17 : bh + 12;
        float bx = width / 2f - total / 2 - 6, by = height - 2 - barH + (1 - a) * 20;
        Draw.frost(g, bx, by, bx + total + 12, by + barH, 16, a);
        float x = width / 2f - rowW[0] * fit / 2;
        for (int i = 0; i < items.size(); i++) {
            String[] it = items.get(i);
            if (i == split) x = width / 2f - rowW[1] * fit / 2;
            float x0 = x, y0 = by + 6 + (i >= split ? bh + 5 : 0), x1 = x + ws[i], y1 = y0 + bh;
            boolean over = mx >= x0 && mx < x1 && my >= y0 && my < y1 && drag == null;
            float h = hv("tb" + i, over, dt);
            boolean primary = it[0].equals("done");
            int bg = primary ? accent : Ui.FILL;
            Draw.rect(g, x0, y0, x1, y1, bh / 2, Draw.alpha(bg, a));
            if (h > 0.01f) Draw.rect(g, x0, y0, x1, y1, bh / 2, Draw.alpha(primary ? 0x22000000 : 0x14FFFFFF, a * h));
            float tx = x0 + 10 * fit;
            if (it[0].equals("el")) {
                boolean on = NyxHud.visible(it[1]);
                Draw.rect(g, x0 + 8 * fit, y0 + bh / 2 - 3.5f * fit, x0 + 15 * fit, y0 + bh / 2 + 3.5f * fit, 3.5f * fit, Draw.alpha(on ? Ui.GREEN : 0x44FFFFFF, a));
                tx = x0 + 20 * fit;
            }
            Draw.string(g, Draw.text(itemLabel(it), Draw.SEMIBOLD), tx, y0 + bh / 2 - 3.3f * fit, 0.75f * fit, -1,
                    Draw.alpha(primary ? Ui.on(accent) : Ui.T1, a));
            clickRects.add(new float[]{x0, y0, x1, y1});
            clicks.add(() -> click(it));
            x += ws[i] + gap;
        }
    }

    private String itemLabel(String[] it) {
        return switch (it[0]) {
            case "el" -> Component.translatable("nyx.hud." + it[1]).getString();
            case "reset" -> Component.translatable("nyx.hudEditor.reset").getString();
            default -> Component.translatable("nyx.hudEditor.done").getString();
        };
    }

    private void click(String[] it) {
        MenuConfig c = MenuConfig.get();
        switch (it[0]) {
            case "el" -> {
                NyxHud.toggle(it[1]);
            }
            case "reset" -> {
                c.hudPos.clear();
                MenuConfig.save();
            }
            default -> onClose();
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        for (int i = 0; i < clickRects.size(); i++) {
            float[] r = clickRects.get(i);
            if (e.x() >= r[0] && e.x() < r[2] && e.y() >= r[1] && e.y() < r[3]) {
                clicks.get(i).run();
                return true;
            }
        }
        if (hover != null) {
            if (e.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                MenuConfig.get().hudPos.remove(hover);
                MenuConfig.save();
                return true;
            }
            NyxHud.Box b = NyxHud.boxes.get(hover);
            drag = hover;
            grabX = e.x() - b.x();
            grabY = e.y() - b.y();
        }
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (drag == null) return true;
        NyxHud.Box b = NyxHud.boxes.get(drag);
        if (b == null) return true;
        float m = 5, snap = 6;
        float x = (float) (e.x() - grabX), y = (float) (e.y() - grabY);
        snapX = snapY = -1;
        // przyciąganie: środek ekranu i krawędzie
        float cx = x + b.w() / 2, cy = y + b.h() / 2;
        if (Math.abs(cx - width / 2f) < snap) {
            x = width / 2f - b.w() / 2;
            snapX = width / 2f;
        } else if (Math.abs(x - m) < snap) {
            x = m;
            snapX = m;
        } else if (Math.abs(x + b.w() - (width - m)) < snap) {
            x = width - m - b.w();
            snapX = width - m;
        }
        if (Math.abs(cy - height / 2f) < snap) {
            y = height / 2f - b.h() / 2;
            snapY = height / 2f;
        } else if (Math.abs(y - m) < snap) {
            y = m;
            snapY = m;
        } else if (Math.abs(y + b.h() - (height - m)) < snap) {
            y = height - m - b.h();
            snapY = height - m;
        }
        float fx = (width - 2 * m - b.w()) <= 0 ? 0 : (x - m) / (width - 2 * m - b.w());
        float fy = (height - 2 * m - b.h()) <= 0 ? 0 : (y - m) / (height - 2 * m - b.h());
        float[] p = NyxHud.pos(drag).clone();
        p[0] = Math.max(0, Math.min(1, fx));
        p[1] = Math.max(0, Math.min(1, fy));
        MenuConfig.get().hudPos.put(drag, p);
        // przesunięta ręcznie karta gracza trzyma się tego miejsca
        if (drag.equals("target")) MenuConfig.get().tgPlace = 0;
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        if (drag != null) MenuConfig.save();
        drag = null;
        snapX = snapY = -1;
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double sx, double sy) {
        String id = drag != null ? drag : hover;
        if (id == null) return true;
        float[] p = NyxHud.pos(id).clone();
        p[2] = Math.round(Math.max(0.5f, Math.min(2f, p[2] + (float) sy * 0.05f)) * 20) / 20f;
        MenuConfig.get().hudPos.put(id, p);
        MenuConfig.save();
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (e.key() == GLFW.GLFW_KEY_ESCAPE || e.key() == GLFW.GLFW_KEY_ENTER) {
            onClose();
            return true;
        }
        return super.keyPressed(e);
    }

    @Override
    public void onClose() {
        MenuConfig.save();
        Minecraft.getInstance().setScreen(parent);
    }
}
