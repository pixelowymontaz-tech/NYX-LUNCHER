package dev.nyx.client.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * Ekrany ładowania Nyx: wczytywanie świata (singleplayer i serwer) i łączenie z serwerem.
 * Rozmyta tapeta motywu, szklana karta z animowanym pierścieniem, statusem i paskiem postępu.
 */
public final class Loading {
    /** Serwer, z którym się łączymy (ustawiany przy starcie łączenia). */
    public static volatile ServerData server;
    private static long start = System.nanoTime(), lastFrame;
    private static float shown;
    private static final String[] TIPS = {"nyx.loading.tip.menu", "nyx.loading.tip.lyrics", "nyx.loading.tip.bind",
            "nyx.loading.tip.sky", "nyx.loading.tip.fav"};

    private Loading() {
    }

    public static boolean enabled() {
        return MenuConfig.get().loading;
    }

    /** Nowy ekran ładowania – animacje od początku. */
    public static void reset() {
        start = System.nanoTime();
        shown = 0;
    }

    private static float time() {
        long now = System.nanoTime();
        if (now - lastFrame > 2_000_000_000L) start = now; // po przerwie zaczynamy od nowa
        lastFrame = now;
        return (now - start) / 1e9f;
    }

    /**
     * @param progress 0..1 albo &lt; 0, gdy nieznany (pierścień kręci się w kółko)
     */
    public static void render(Screen screen, GuiGraphics g, int mx, int my, Component title, Component status, float progress, boolean serverCard) {
        int w = screen.width, h = screen.height;
        float t = time();
        float a = Math.min(1, t / 0.35f);
        Theme th = Theme.current();
        // tło: tapeta motywu, powolny zoom, mocne rozmycie i przyciemnienie
        float k = Math.max(w / (float) th.bgW(), h / (float) th.bgH()) * (1.08f + 0.02f * (float) Math.sin(t * 0.25f));
        float dw = th.bgW() * k, dh = th.bgH() * k, x = (w - dw) / 2, y = (h - dh) / 2;
        g.fill(0, 0, w, h, 0xFF000000);
        Draw.image(g, th.bg(), x, y, dw, dh, th.bgW(), th.bgH(), 0xFFFFFFFF);
        Draw.image(g, th.blur(), x, y, dw, dh, th.blurW(), th.blurH(), 0xFFFFFFFF);
        g.fill(0, 0, w, h, 0x8C000000);
        g.fillGradient(0, 0, w, h / 3, 0x66000000, 0x00000000);
        g.fillGradient(0, h * 2 / 3, w, h, 0x00000000, 0x99000000);
        Draw.scene(th.blur(), th.blurW(), th.blurH(), x, y, dw, dh);

        // karta
        float cw = Math.min(280, w - 40), ch = 92;
        float lift = (1 - Draw.ease(Math.min(1, t / 0.6f))) * 14;
        float cx0 = w / 2f - cw / 2, cy0 = h / 2f - ch / 2 + lift, cx1 = cx0 + cw, cy1 = cy0 + ch;
        Draw.frost(g, cx0, cy0, cx1, cy1, 20, a);
        int accent = th.accent();

        // pierścień: postęp albo kręcące się kropki
        float rcx = cx0 + 34, rcy = cy0 + ch / 2;
        if (progress >= 0) shown = Draw.approach(shown, progress, 6, 1 / 60f);
        ring(g, rcx, rcy, 17, t, progress >= 0 ? shown : -1, accent, a);
        if (serverCard && server != null) {
            Identifier icon = Favorites.icon(server);
            if (icon != null) Draw.image(g, icon, rcx - 9, rcy - 9, 18, 18, 64, 64, Draw.alpha(0xFFFFFFFF, a), 5);
        } else if (progress >= 0) {
            Component pct = Draw.text(Math.round(shown * 100) + "%", Draw.BOLD);
            Draw.string(g, pct, rcx, rcy - 3.5f, 0.75f, 0, Draw.alpha(0xFFFFFFFF, a));
        }

        float tx = cx0 + 64, tw = cx1 - 14 - tx;
        Draw.string(g, clip(title.getString(), Draw.BOLD, 1.1f, tw), tx, cy0 + 22, 1.1f, -1, Draw.alpha(0xFFFFFFFF, a));
        String st = status == null ? "" : status.getString();
        int dots = (int) (t * 2.5f) % 4;
        Draw.string(g, clip(st + ".".repeat(dots), Draw.REGULAR, 0.78f, tw), tx, cy0 + 38, 0.78f, -1, Draw.alpha(0xAAFFFFFF, a));
        // pasek
        float by = cy0 + 58, bx1 = cx1 - 16;
        Draw.rect(g, tx, by, bx1, by + 3, 1.5f, Draw.alpha(0x26FFFFFF, a));
        if (progress >= 0) {
            Draw.rect(g, tx, by, tx + (bx1 - tx) * Math.max(0.02f, shown), by + 3, 1.5f, Draw.alpha(accent | 0xFF000000, a));
        } else {
            float seg = (bx1 - tx) * 0.3f, p = (t * 0.7f) % 1.3f - 0.3f;
            float s0 = Math.max(tx, tx + (bx1 - tx) * p), s1 = Math.min(bx1, tx + (bx1 - tx) * p + seg);
            if (s1 > s0) Draw.rect(g, s0, by, s1, by + 3, 1.5f, Draw.alpha(accent | 0xFF000000, a));
        }
        if (serverCard && server != null) {
            Draw.string(g, clip(server.ip, Draw.REGULAR, 0.66f, tw), tx, by + 9, 0.66f, -1, Draw.alpha(0x66FFFFFF, a));
        }

        // przycisk „Anuluj”: rysujemy w miejscu przycisku Minecrafta, klik trafia do niego
        for (var child : screen.children()) {
            if (child instanceof Button b && b.visible) {
                float bx = b.getX(), byy = Math.max(b.getY(), cy1 + 14), bw = b.getWidth(), bh = b.getHeight();
                b.setY((int) byy);
                boolean over = mx >= bx && mx < bx + bw && my >= byy && my < byy + bh;
                Draw.frost(g, bx, byy, bx + bw, byy + bh, bh / 2, a, Draw.PILL);
                if (over) Draw.rect(g, bx, byy, bx + bw, byy + bh, bh / 2, Draw.alpha(0x1CFFFFFF, a));
                Draw.string(g, Draw.text(b.getMessage().getString(), Draw.SEMIBOLD), bx + bw / 2, byy + bh / 2 - 3.5f, 0.85f, 0,
                        Draw.alpha(0xFFFFFFFF, a));
            }
        }

        // wskazówka na dole
        int tip = (int) (t / 4.5f) % TIPS.length;
        float tf = Math.min(1, Math.min((t % 4.5f) / 0.4f, (4.5f - t % 4.5f) / 0.4f));
        Draw.string(g, Draw.text(Component.translatable(TIPS[tip]), Draw.REGULAR), w / 2f, h - 22, 0.75f, 0,
                Draw.alpha(0x88FFFFFF, a * tf));
        Draw.string(g, Draw.text("Nyx", Draw.BOLD), 14, h - 20, 0.9f, -1, Draw.alpha(0x55FFFFFF, a));
        Draw.clearScene();
    }

    private static void ring(GuiGraphics g, float cx, float cy, float r, float t, float progress, int accent, float a) {
        int n = 36;
        for (int i = 0; i < n; i++) {
            double ang = -Math.PI / 2 + 2 * Math.PI * i / n;
            float px = cx + (float) Math.cos(ang) * r, py = cy + (float) Math.sin(ang) * r;
            float f;
            int col;
            if (progress >= 0) {
                boolean on = i / (float) n <= progress;
                col = on ? accent | 0xFF000000 : 0x22FFFFFF;
                f = on ? 1 : 1;
            } else {
                // ogon za głową, która obiega pierścień
                float head = (t * 1.1f) % 1f;
                float d = (head - i / (float) n + 1) % 1f;
                f = Math.max(0, 1 - d * 2.2f);
                col = Draw.lerpColor(0x1AFFFFFF, accent | 0xFF000000, f);
            }
            float s = 1.3f + (progress < 0 ? f * 0.6f : 0);
            Draw.rect(g, px - s, py - s, px + s, py + s, s, Draw.alpha(col, a));
        }
    }

    private static Component clip(String s, net.minecraft.network.chat.FontDescription f, float size, float max) {
        if (Draw.width(Draw.text(s, f), size) <= max) return Draw.text(s, f);
        while (s.length() > 1 && Draw.width(Draw.text(s + "…", f), size) > max) s = s.substring(0, s.length() - 1);
        return Draw.text(s + "…", f);
    }

    /** Czy widżet to przycisk (do ukrycia zwykłego wyglądu). */
    static boolean isButton(AbstractWidget w) {
        return w instanceof Button;
    }

    public static Minecraft mc() {
        return Minecraft.getInstance();
    }
}
