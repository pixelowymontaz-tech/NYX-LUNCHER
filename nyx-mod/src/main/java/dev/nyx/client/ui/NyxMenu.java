package dev.nyx.client.ui;

import dev.nyx.client.compat.C;
import dev.nyx.client.compat.G2;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.PlayerSkin;
import org.lwjgl.glfw.GLFW;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.function.Supplier;

/**
 * Menu główne Nyx.
 * Ekran blokady: data, duży zegar z glitchem i karta muzyki – kliknięcie odblokowuje.
 * Ekran główny: ciemne okrągłe przyciski, ulubione serwery, mini odtwarzacz.
 * Panele z matowego, ciemnego szkła (rozmyta tapeta pod spodem).
 */
public class NyxMenu extends dev.nyx.client.compat.NyxScreen {
    private static boolean unlockedOnce;

    //#if MC >= 12111
    private final Petals petals = new Petals();
    //#endif
    private final List<Btn> buttons = new ArrayList<>();
    private final List<Hit> hits = new ArrayList<>();
    private final Map<String, float[]> hover = new HashMap<>();
    private final Map<String, Draw.Spring> springs = new HashMap<>();
    private final Random rnd = new Random(), bandRnd = new Random();
    private Supplier<PlayerSkin> skin;
    private boolean unlocked = unlockedOnce;
    private float unlock = unlockedOnce ? 1 : 0;
    private float intro, dt = 1 / 60f, time;
    private long last = System.nanoTime();
    private float mx, my;
    private Theme prev;
    private float fade = 1;
    private boolean picker, dialog, servers;
    private float pick, dlg, srv, blur;
    private float glitchT, nextGlitch = 1.5f, glitch;
    private long glitchSeed;
    private float scroll, scrollTarget, scrollMax;
    private String shownTime = "", oldTime = "";
    private float clockAnim = 1;
    private float bgX, bgY, bgK;
    private float[] srvRect = new float[4], pickRect = new float[4];
    private EditBox nameBox, ipBox;

    private record Btn(String icon, String label, Runnable action) {}

    /** Klikalny obszar zapamiętany przy rysowaniu. */
    private record Hit(float x0, float y0, float x1, float y1, Runnable action) {
        boolean in(double x, double y) {
            return x >= x0 && x < x1 && y >= y0 && y < y1;
        }
    }

    public NyxMenu() {
        super(Component.literal("Nyx"));
        String open = System.getProperty("nyx.menu", "");
        if (!open.isEmpty() && !open.equals("lock")) {
            unlocked = unlockedOnce = true;
            unlock = 1;
            picker = open.equals("themes");
            dialog = open.equals("add");
            servers = open.equals("servers");
        }
    }

    @Override
    protected void init() {
        Minecraft mc = Minecraft.getInstance();
        skin = C.skin(mc);
        NowPlaying.start();
        Favorites.reload();
        buttons.clear();
        buttons.add(new Btn("single", "nyx.menu.single", () -> mc.setScreen(new SelectWorldScreen(this))));
        buttons.add(new Btn("multi", "nyx.menu.multi", this::openServers));
        if (FabricLoader.getInstance().isModLoaded("flashback")) {
            buttons.add(new Btn("replay", "nyx.menu.replays", this::openReplays));
        }
        if (FabricLoader.getInstance().isModLoaded("modmenu")) {
            buttons.add(new Btn("mods", "nyx.menu.mods", this::openModMenu));
        }
        buttons.add(new Btn("customize", "nyx.menu.customize", () -> {
            picker = !picker;
            servers = dialog = false;
        }));
        buttons.add(new Btn("settings", "nyx.menu.settings", () -> mc.setScreen(new OptionsScreen(this, mc.options))));
        buttons.add(new Btn("quit", "nyx.menu.quit", mc::stop));

        String n = nameBox != null ? nameBox.getValue() : "", ip = ipBox != null ? ipBox.getValue() : "";
        nameBox = new EditBox(font, 0, 0, 150, 14, Component.translatable("nyx.servers.name"));
        ipBox = new EditBox(font, 0, 0, 150, 14, Component.translatable("nyx.servers.ip"));
        for (EditBox b : new EditBox[]{nameBox, ipBox}) {
            b.setBordered(false);
            b.setMaxLength(64);
            b.setTextColor(0xFFFFFFFF);
            addRenderableWidget(b);
        }
        nameBox.setValue(n);
        ipBox.setValue(ip);
        nameBox.setHint(Component.translatable("nyx.servers.name").withColor(0x88FFFFFF));
        ipBox.setHint(Component.literal("play.example.com").withColor(0x88FFFFFF));
    }

    /** Lista powtórek Flashbacka. */
    private void openReplays() {
        try {
            Class<?> c = Class.forName("com.moulberry.flashback.screen.select_replay.SelectReplayScreen");
            Minecraft.getInstance().setScreen((Screen) c.getConstructor(Screen.class).newInstance(this));
        } catch (ReflectiveOperationException | LinkageError e) {
            System.err.println("[Nyx] Flashback: " + e);
        }
    }

    private void openModMenu() {
        try {
            Class<?> c = Class.forName("com.terraformersmc.modmenu.gui.ModsScreen");
            Minecraft.getInstance().setScreen((Screen) c.getConstructor(Screen.class).newInstance(this));
        } catch (ReflectiveOperationException ignored) {
        }
    }

    private static boolean testPanel = System.getProperty("nyx.menu", "").equals("panel");

    @Override
    public void tick() {
        Favorites.tick();
        if (testPanel && Minecraft.getInstance().getOverlay() == null && time > 1.5f) {
            testPanel = false;
            Minecraft.getInstance().setScreen(new NyxPanel(this));
        }
    }

    // ── animacje ──

    private Draw.Spring spring(String key, float init) {
        return springs.computeIfAbsent(key, k -> new Draw.Spring(init));
    }

    private float bounce(String key, boolean over) {
        return spring(key, 1).update(over ? 1.12f : 1f, dt, 300, 15);
    }

    private void press(String key) {
        spring(key, 1).v -= 5f;
    }

    private float hov(String key, boolean over) {
        float[] h = hover.computeIfAbsent(key, k -> new float[1]);
        h[0] = Draw.approach(h[0], over ? 1 : 0, 14, dt);
        return h[0];
    }

    private static boolean in(int mx, int my, float x0, float y0, float x1, float y1) {
        return mx >= x0 && mx < x1 && my >= y0 && my < y1;
    }

    private void burst(float secs) {
        glitchT = Math.max(glitchT, secs);
    }

    private void updateGlitch(float lock) {
        glitchT = Math.max(0, glitchT - dt);
        nextGlitch -= dt;
        if (nextGlitch <= 0) {
            nextGlitch = 2.4f + rnd.nextFloat() * 4.5f;
            if (lock > 0.5f) burst(0.12f + rnd.nextFloat() * 0.22f);
        }
        long seed = (long) (time * 22);
        if (seed != glitchSeed) {
            glitchSeed = seed;
            glitch = glitchT > 0 ? 0.25f + 0.75f * rnd.nextFloat() : 0;
        }
        if (glitchT <= 0 || !MenuConfig.get().glitch) glitch = 0;
    }

    // ── tło ──

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        long now = System.nanoTime();
        dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        time += dt;
        intro = Math.min(1, intro + dt * 1.1f);
        unlock = Draw.approach(unlock, unlocked ? 1 : 0, 5.5f, dt);
        mx = Draw.approach(mx, mouseX / (float) width - 0.5f, 2.5f, dt);
        my = Draw.approach(my, mouseY / (float) height - 0.5f, 2.5f, dt);
        fade = Math.min(1, fade + dt * 1.8f);
        pick = Draw.approach(pick, picker && unlocked ? 1 : 0, 10, dt);
        dlg = Draw.approach(dlg, dialog && unlocked ? 1 : 0, 12, dt);
        srv = Draw.approach(srv, servers && unlocked ? 1 : 0, 10, dt);
        MenuConfig cfg = MenuConfig.get();
        float lock = 1 - unlock;
        float panel = Math.max(pick, Math.max(dlg, srv));
        blur = Draw.approach(blur, Math.max(lock, Math.min(1, cfg.blur + panel * 0.65f)), 6, dt);
        updateGlitch(lock);

        Theme t = Theme.current();
        //#if MC >= 12111
        petals.mode(t.id().startsWith("portal"));
        petals.update(dt, width, height);
        //#endif
        if (prev != null && fade < 1) {
            drawScene(g, prev, 1);
        }
        drawScene(g, t, Draw.ease(fade));

        // przyciemnienie i winieta – wszystko ma być ciemne i czytelne
        g.fill(0, 0, width, height, Draw.alpha(0x26000000, 1) | 0);
        if (lock > 0.01f) g.fill(0, 0, width, height, Draw.alpha(0x5A000000, lock));
        if (panel > 0.01f) g.fill(0, 0, width, height, Draw.alpha(0x40000000, panel));
        g.fillGradient(0, 0, width, height / 3, 0x50000000, 0x00000000);
        g.fillGradient(0, height * 2 / 3, width, height, 0x00000000, 0x70000000);
        if (cfg.petals) {
            //#if MC >= 12111
            petals.render(g, 0.9f - lock * 0.3f, t.petal());
            //#endif
        }
        if (lock > 0.01f) scanlines(g, lock);
        if (glitch > 0) glitchBands(g, t);
        if (intro < 1) {
            g.fill(0, 0, width, height, Draw.alpha(0xFF000000, 1 - Draw.ease(intro)));
        }
    }

    /** Tapeta wypełniająca ekran z paralaksą i powolnym „oddychaniem”; ustawia tło dla szkła. */
    private void drawScene(GuiGraphics g, Theme t, float a) {
        float k = Math.max(width / (float) t.bgW(), height / (float) t.bgH()) * (1.06f + 0.012f * (float) Math.sin(time * 0.17f));
        float dw = t.bgW() * k, dh = t.bgH() * k;
        float x = (width - dw) / 2 - mx * width * 0.025f, y = (height - dh) / 2 - my * height * 0.02f;
        Draw.image(g, t.bg(), x, y, dw, dh, t.bgW(), t.bgH(), Draw.alpha(0xFFFFFFFF, a));
        if (blur > 0.01f) {
            Draw.image(g, t.blur(), x, y, dw, dh, t.blurW(), t.blurH(), Draw.alpha(0xFFFFFFFF, blur * a));
        }
        Draw.scene(t.blur(), t.blurW(), t.blurH(), x, y, dw, dh);
        bgX = x;
        bgY = y;
        bgK = k;
    }

    /** Delikatne linie jak na starym ekranie (w prawdziwych pikselach). */
    private void scanlines(GuiGraphics g, float lock) {
        float s = (float) Minecraft.getInstance().getWindow().getGuiScale();
        int H = Math.round(height * s), W = Math.round(width * s);
        int c = Draw.alpha(0x18000000, lock);
        G2.push(g);
        G2.scale(g, 1 / s, 1 / s);
        for (int y = 0; y < H; y += 3) g.fill(0, y, W, y + 1, c);
        G2.pop(g);
    }

    /** Glitch: przesunięte, zabarwione paski tapety i cienkie linie. */
    private void glitchBands(GuiGraphics g, Theme t) {
        bandRnd.setSeed(glitchSeed * 7919L);
        int n = 3 + bandRnd.nextInt(5);
        for (int i = 0; i < n; i++) {
            float by = bandRnd.nextFloat() * height;
            float bh = 1 + bandRnd.nextFloat() * bandRnd.nextFloat() * height * 0.09f;
            float dx = (bandRnd.nextFloat() - 0.5f) * width * 0.1f * glitch;
            int col = switch (i % 3) {
                case 0 -> 0xFFFF4D6D;
                case 1 -> 0xFF4DE8FF;
                default -> 0xFFFFFFFF;
            };
            float v = (by - bgY) / bgK;
            Draw.region(g, t.bg(), bgX + dx, by, t.bgW() * bgK, bh, 0, v, t.bgW(), Math.max(1, Math.round(bh / bgK)),
                    t.bgW(), t.bgH(), Draw.alpha(col, 0.75f));
            if (bandRnd.nextBoolean()) {
                Draw.rect(g, 0, by + bh, width, by + bh + 0.6f, 0, 0x40FFFFFF);
            }
        }
    }

    // ── interfejs ──

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        hits.clear();
        Draw.mouseX = mouseX;
        Draw.mouseY = mouseY;
        boolean edit = dlg > 0.5f;
        nameBox.visible = ipBox.visible = edit;
        float lock = 1 - unlock;
        if (lock > 0.01f) {
            renderLock(g, lock, mouseX, mouseY);
        }
        if (unlock > 0.01f) {
            renderHome(g, mouseX, mouseY);
        }
        if (srv > 0.01f || pick > 0.01f) {
            C.layer(g);
            if (srv > 0.01f) renderServers(g, mouseX, mouseY);
            if (pick > 0.01f) renderPicker(g, mouseX, mouseY);
        }
        if (dlg > 0.01f) {
            C.layer(g);
            renderDialog(g, mouseX, mouseY);
        }
        if (edit) {
            nameBox.render(g, mouseX, mouseY, delta);
            ipBox.render(g, mouseX, mouseY, delta);
        }
        Draw.clearScene();
    }

    private Locale locale() {
        return Locale.forLanguageTag(Minecraft.getInstance().options.languageCode.replace('_', '-'));
    }

    private float ui() {
        return Math.max(0.75f, Math.min(1.6f, height / 330f));
    }

    // ── ekran blokady ──

    private void renderLock(GuiGraphics g, float a, int mouseX, int mouseY) {
        float lift = (1 - a) * -28;
        float ui = ui();
        LocalDateTime now = LocalDateTime.now();
        String date = now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", locale()));
        date = Character.toUpperCase(date.charAt(0)) + date.substring(1);
        String clock = now.format(NyxHud.HHMM);
        float gj = glitch * a;
        bandRnd.setSeed(glitchSeed);
        float jx = gj > 0 ? (bandRnd.nextFloat() - 0.5f) * 8 * gj : 0;

        float y = height * 0.155f + lift;
        Draw.string(g, Draw.text(date, Draw.SEMIBOLD), width / 2f + jx * 0.5f, y, 1.05f * ui, 0, Draw.alpha(0xCCFFFFFF, a));

        // zegar: przy zmianie minuty stara godzina odjeżdża w górę, nowa wjeżdża od dołu (z mignięciem glitcha)
        if (!clock.equals(shownTime)) {
            oldTime = shownTime;
            shownTime = clock;
            clockAnim = oldTime.isEmpty() ? 1 : 0;
            if (!oldTime.isEmpty()) burst(0.25f);
        }
        clockAnim = Math.min(1, clockAnim + dt * 1.8f);
        float ca = Draw.ease(clockAnim);
        float ch = Math.max(26, Math.min(120, height * 0.105f));
        float cy = y + 15f * ui;
        if (ca < 1) {
            Clock.draw(g, oldTime, width / 2f + jx, cy - ch * 0.35f * ca, ch, a * (1 - ca), gj, glitchSeed);
        }
        Clock.draw(g, clock, width / 2f + jx, cy + ch * 0.35f * (1 - ca), ch, a * ca, gj, glitchSeed);

        float hy = cy + ch + 8 * ui;
        float pulse = 0.5f + 0.5f * (float) Math.sin(time * 2.2f);
        Draw.string(g, Draw.text(Component.translatable("nyx.lock.hint"), Draw.REGULAR), width / 2f, hy, 0.8f * ui, 0,
                Draw.alpha(0x99FFFFFF, a * (0.5f + 0.5f * pulse)));

        float cardY = hy + 16 * ui;
        float cw = Math.max(180, Math.min(270, width * 0.28f));
        float x0 = width / 2f - cw / 2 + jx * 1.5f;
        boolean music = MenuConfig.get().music && NowPlaying.active;
        if (music) {
            musicCard(g, x0, cardY, cw, a, mouseX, mouseY, true);
            userChip(g, 10, height - 30 - lift, a);
        } else {
            userCard(g, x0, cardY, cw, a);
        }
    }

    private void userCard(GuiGraphics g, float x0, float y, float cw, float a) {
        float ch = 44;
        Draw.frost(g, x0, y, x0 + cw, y + ch, 14, a);
        int head = 28;
        PlayerFaceRenderer.draw(g, skin.get(), Math.round(x0 + 8), Math.round(y + 8), head, Draw.alpha(0xFFFFFFFF, a));
        float tx = x0 + 16 + head;
        Draw.string(g, Draw.text(Minecraft.getInstance().getUser().getName(), Draw.SEMIBOLD), tx, y + 12, 0.95f, -1, Draw.alpha(0xFFFFFFFF, a));
        Draw.string(g, Draw.text(Component.translatable("nyx.lock.welcome"), Draw.REGULAR), tx, y + 24, 0.8f, -1, Draw.alpha(0x99FFFFFF, a));
    }

    private void userChip(GuiGraphics g, float x, float y, float a) {
        Component name = Draw.text(Minecraft.getInstance().getUser().getName(), Draw.SEMIBOLD);
        float w = Draw.width(name, 0.8f) + 30;
        Draw.frost(g, x, y, x + w, y + 20, 10, a);
        PlayerFaceRenderer.draw(g, skin.get(), Math.round(x + 5), Math.round(y + 5), 10, Draw.alpha(0xFFFFFFFF, a));
        Draw.string(g, name, x + 20, y + 6.5f, 0.8f, -1, Draw.alpha(0xE0FFFFFF, a));
    }

    /** Karta muzyki: duża (ekran blokady) albo kompaktowa (róg ekranu głównego). */
    private void musicCard(GuiGraphics g, float x0, float y0, float w, float a, int mouseX, int mouseY, boolean big) {
        float h = big ? 86 : 42;
        float x1 = x0 + w, y1 = y0 + h;
        Draw.frost(g, x0, y0, x1, y1, big ? 16 : 13, a);
        float as = big ? 40 : 28, ax = x0 + (big ? 10 : 7), ay = y0 + (big ? 10 : 7);
        Identifier art = NowPlaying.art();
        if (art != null) {
            Draw.image(g, art, ax, ay, as, as, 256, 256, Draw.alpha(0xFFFFFFFF, a));
        } else {
            Draw.rect(g, ax, ay, ax + as, ay + as, 7, Draw.alpha(0x30FFFFFF, a));
            float is = as * 0.45f;
            Draw.image(g, Draw.tex("icon_note"), ax + as / 2 - is / 2, ay + as / 2 - is / 2, is, is, 128, 128, Draw.alpha(0xCCFFFFFF, a));
        }
        float tx = ax + as + 9, right = x1 - (big ? 26 : 30);
        Draw.string(g, clip(NowPlaying.title, Draw.SEMIBOLD, 0.95f, right - tx), tx, ay + (big ? 6 : 3.5f), 0.95f, -1, Draw.alpha(0xFFFFFFFF, a));
        Draw.string(g, clip(NowPlaying.artist, Draw.REGULAR, 0.8f, right - tx), tx, ay + (big ? 18 : 15.5f), 0.8f, -1, Draw.alpha(0x99FFFFFF, a));
        if (big) {
            // korektor w rogu (zielony dla Spotify)
            int eq = NowPlaying.isSpotify() ? 0xFF1ED760 : 0xFFFFFFFF;
            for (int i = 0; i < 3; i++) {
                float bh = NowPlaying.playing ? 2 + 5 * (0.5f + 0.5f * (float) Math.sin(time * (7 + i * 2.3f) + i * 1.9f)) : 2;
                float bx = x1 - 20 + i * 3.6f;
                Draw.rect(g, bx, y0 + 18 - bh, bx + 2.2f, y0 + 18, 1.1f, Draw.alpha(eq, a));
            }
            double pos = NowPlaying.position(), dur = NowPlaying.duration();
            float px0 = x0 + 12, px1 = x1 - 12, py = y0 + 58;
            float f = dur > 0 ? (float) Math.min(1, pos / dur) : 0;
            Draw.rect(g, px0, py, px1, py + 2.5f, 1.25f, Draw.alpha(0x30FFFFFF, a));
            Draw.rect(g, px0, py, px0 + (px1 - px0) * f, py + 2.5f, 1.25f, Draw.alpha(0xF0FFFFFF, a));
            Draw.string(g, Draw.text(NowPlaying.time(pos), Draw.REGULAR), px0, py + 5, 0.6f, -1, Draw.alpha(0x88FFFFFF, a));
            Draw.string(g, Draw.text(NowPlaying.time(dur), Draw.REGULAR), px1, py + 5, 0.6f, 1, Draw.alpha(0x88FFFFFF, a));
            float cy = y1 - 12, cx = x0 + w / 2;
            mediaButton(g, "prev", cx - 26, cy, 6, a, mouseX, mouseY, () -> NowPlaying.command("prev"));
            mediaButton(g, NowPlaying.playing ? "pause" : "play", cx, cy, 8, a, mouseX, mouseY, () -> NowPlaying.command("toggle"));
            mediaButton(g, "next", cx + 26, cy, 6, a, mouseX, mouseY, () -> NowPlaying.command("next"));
        } else {
            mediaButton(g, NowPlaying.playing ? "pause" : "play", x1 - 16, y0 + h / 2, 7, a, mouseX, mouseY, () -> NowPlaying.command("toggle"));
        }
    }

    private void mediaButton(GuiGraphics g, String icon, float cx, float cy, float r, float a, int mouseX, int mouseY, Runnable action) {
        boolean over = in(mouseX, mouseY, cx - r - 4, cy - r - 4, cx + r + 4, cy + r + 4);
        String key = "media_" + icon + (int) cx;
        float h = hov(key, over);
        float sc = bounce(key, over);
        if (h > 0.01f) {
            Draw.rect(g, cx - r - 4, cy - r - 4, cx + r + 4, cy + r + 4, r + 4, Draw.alpha(0x22FFFFFF, a * h));
        }
        float rr = r * sc;
        Draw.image(g, Draw.tex("icon_" + icon), cx - rr, cy - rr, rr * 2, rr * 2, 128, 128, Draw.alpha(0xF0FFFFFF, a));
        hits.add(new Hit(cx - r - 4, cy - r - 4, cx + r + 4, cy + r + 4, () -> {
            press(key);
            action.run();
        }));
    }

    private static Component clip(String s, net.minecraft.network.chat.FontDescription f, float size, float max) {
        if (s == null) s = "";
        Component c = Draw.text(s, f);
        if (Draw.width(c, size) <= max) return c;
        while (s.length() > 1 && Draw.width(Draw.text(s + "…", f), size) > max) {
            s = s.substring(0, s.length() - 1);
        }
        return Draw.text(s + "…", f);
    }

    // ── ekran główny ──

    private void renderHome(GuiGraphics g, int mouseX, int mouseY) {
        boolean live = unlocked && !dialog && !servers;
        float size = Math.max(22, Math.min(36, height * 0.085f)), gap = size * 0.3f;
        float total = buttons.size() * size + (buttons.size() - 1) * gap;
        float rowY = height * 0.54f;
        for (int i = 0; i < buttons.size(); i++) {
            Btn b = buttons.get(i);
            float raw = unlock * 1.7f - i * 0.09f;
            if (raw <= 0) continue;
            float appear = Draw.ease(raw), pop = Draw.back(raw);
            float x0 = width / 2f - total / 2 + i * (size + gap);
            boolean over = live && in(mouseX, mouseY, x0, rowY - size / 2, x0 + size, rowY + size / 2);
            String key = "btn" + i;
            float h = hov(key, over);
            boolean on = (b.icon().equals("customize") && picker) || (b.icon().equals("multi") && servers);
            float sc = bounce(key, over) * (0.5f + 0.5f * pop);
            float cx = x0 + size / 2, cy = rowY + (1 - pop) * 16 - h * 1.5f, r = size / 2 * sc;
            Draw.frost(g, cx - r, cy - r, cx + r, cy + r, r, appear, 0xB81C1C20);
            if (h > 0.01f) Draw.rect(g, cx - r, cy - r, cx + r, cy + r, r, Draw.alpha(0x1CFFFFFF, appear * h));
            if (on) Draw.rect(g, cx - r, cy - r, cx + r, cy + r, r, Draw.alpha(Draw.withAlpha(Theme.current().accent(), 0x44), appear));
            float is = size * 0.42f * sc;
            Draw.image(g, Draw.tex("icon_" + b.icon()), cx - is / 2, cy - is / 2, is, is, 128, 128, Draw.alpha(0xFFFFFFFF, appear));
            if (h > 0.01f) {
                Component label = Draw.text(Component.translatable(b.label()), Draw.SEMIBOLD);
                float lw = Draw.width(label, 0.8f) + 16, ly = rowY + size / 2 + 8 + (1 - h) * -5;
                Draw.frost(g, cx - lw / 2, ly, cx + lw / 2, ly + 15, 7.5f, h, 0xC0141418);
                Draw.string(g, label, cx, ly + 4, 0.8f, 0, Draw.alpha(0xFFFFFFFF, h));
            }
            if (live) hits.add(new Hit(x0, rowY - size / 2, x0 + size, rowY + size / 2, () -> {
                press(key);
                b.action().run();
            }));
        }

        float a = Draw.ease(unlock * 1.4f - 0.3f);
        // nick na dole jak w referencji
        Component name = Draw.text(Minecraft.getInstance().getUser().getName(), Draw.SEMIBOLD);
        float nw = Draw.width(name, 0.9f);
        PlayerFaceRenderer.draw(g, skin.get(), Math.round(width / 2f - nw / 2 - 7), height - 21, 9, Draw.alpha(0xFFFFFFFF, a));
        Draw.string(g, name, width / 2f + 7, height - 20, 0.9f, 0, Draw.alpha(0xD0FFFFFF, a));

        float fa = Draw.ease(unlock * 1.5f - 0.5f) * (1 - Math.max(pick, srv));
        if (fa > 0.01f) {
            renderFavorites(g, mouseX, mouseY, fa, unlock * 1.5f - 0.5f, live && !picker, rowY + size / 2 + 30);
        }
        float mIn = Draw.back(unlock * 1.5f - 0.6f);
        if (MenuConfig.get().music && NowPlaying.active && mIn > 0.01f) {
            float mw = Math.min(190, width * 0.3f);
            musicCard(g, 10, 10 - (1 - mIn) * 60, mw, Draw.ease(unlock * 1.5f - 0.6f), mouseX, mouseY, false);
        }
    }

    /**
     * Ulubione serwery: karty z ikoną, nazwą, liczbą graczy i pingiem; po najechaniu karta się unosi,
     * świeci akcentem, a na ikonie pojawia się „graj”. Na końcu kafelek z całą listą (albo „+N”).
     */
    private void renderFavorites(GuiGraphics g, int mouseX, int mouseY, float a, float t, boolean live, float minY) {
        List<ServerData> favs = Favorites.favorites();
        float y = Math.max(minY, height * 0.66f);
        if (favs.isEmpty()) {
            // zachęta: przycisk otwierający listę serwerów
            Component label = Draw.text(Component.translatable("nyx.servers.hint"), Draw.SEMIBOLD);
            float w = Draw.width(label, 0.75f) + 30, x = width / 2f - w / 2;
            boolean over = live && in(mouseX, mouseY, x, y, x + w, y + 20);
            float h = hov("favhint", over);
            float pop = Draw.back(t);
            float yy = y + (1 - pop) * 10;
            Draw.frost(g, x, yy, x + w, yy + 20, 10, a);
            if (h > 0.01f) Draw.rect(g, x, yy, x + w, yy + 20, 10, Draw.alpha(0x16FFFFFF, a * h));
            Draw.image(g, Draw.tex("icon_star"), x + 9, yy + 6, 8, 8, 128, 128, Draw.alpha(0xFFFACC15, a));
            Draw.string(g, label, x + 21, yy + 6.5f, 0.75f, -1, Draw.alpha(0xD0FFFFFF, a));
            if (live) hits.add(new Hit(x, y, x + w, y + 20, this::openServers));
            return;
        }
        float ch = 36, gap = 8, all = ch;
        float cw = Math.max(110, Math.min(156, (width * 0.9f - all - gap) / Math.max(1, favs.size()) - gap));
        int n = (int) Math.max(1, Math.min(favs.size(), (width * 0.9f - all) / (cw + gap)));
        float total = n * (cw + gap) + all;
        // nagłówek: ★ ULUBIONE · ilu graczy online łącznie
        int online = 0;
        for (ServerData d : favs) {
            ServerData st = Favorites.status(d);
            if (st.state() == ServerData.State.SUCCESSFUL && st.players != null) online += st.players.online();
        }
        Component head = Draw.text(Component.translatable("nyx.servers.title").getString().toUpperCase(locale()), Draw.SEMIBOLD);
        float hx = width / 2f - total / 2;
        Draw.image(g, Draw.tex("icon_star_fill"), hx + 1, y - 12.5f, 6.5f, 6.5f, 128, 128, Draw.alpha(0xFFFACC15, a));
        Draw.string(g, head, hx + 10, y - 12, 0.66f, -1, Draw.alpha(0xB0FFFFFF, a));
        if (online > 0) {
            Draw.string(g, Draw.text(Component.translatable("nyx.servers.online", online), Draw.REGULAR),
                    hx + 14 + Draw.width(head, 0.66f), y - 12, 0.66f, -1, Draw.alpha(0x70FFFFFF, a));
        }
        float x = hx;
        for (int i = 0; i < n; i++) {
            ServerData d = favs.get(i);
            ServerData st = Favorites.status(d);
            float in = Draw.ease(t - i * 0.08f), pop = Draw.back(t - i * 0.08f);
            if (in <= 0) {
                x += cw + gap;
                continue;
            }
            float ca = a * in;
            boolean over = live && in(mouseX, mouseY, x, y, x + cw, y + ch);
            String key = "fav" + d.ip;
            float h = hov(key, over);
            float lift = -3 * spring(key, 0).update(over ? 1 : 0, dt, 260, 14) + (1 - pop) * 12;
            float y0 = y + lift, y1 = y0 + ch;
            if (h > 0.01f) {
                Draw.shadow(g, x, y0, x + cw, y1, 12, 8, Draw.alpha(Draw.withAlpha(Theme.current().accent(), 0x50), ca * h));
                Draw.rect(g, x - 1, y0 - 1, x + cw + 1, y1 + 1, 13, Draw.alpha(Draw.withAlpha(Theme.current().accent(), 0xA0), ca * h));
            }
            Draw.frost(g, x, y0, x + cw, y1, 12, ca);
            if (h > 0.01f) Draw.rect(g, x, y0, x + cw, y1, 12, Draw.alpha(0x12FFFFFF, ca * h));
            float is = 24, ix = x + 6, iy = y0 + 6;
            serverIcon(g, d, ix, iy, is, ca);
            if (h > 0.01f) {
                Draw.rect(g, ix, iy, ix + is, iy + is, 5, Draw.alpha(0x90000000, ca * h));
                float ps = 9 + h * 1.5f;
                Draw.image(g, Draw.tex("icon_play"), ix + is / 2 - ps / 2 + 0.5f, iy + is / 2 - ps / 2, ps, ps, 128, 128, Draw.alpha(0xFFFFFFFF, ca * h));
            }
            float tx = ix + is + 7;
            Draw.string(g, clip(d.name, Draw.SEMIBOLD, 0.82f, x + cw - tx - 20), tx, y0 + 8, 0.82f, -1, Draw.alpha(0xFFFFFFFF, ca));
            String status;
            int col;
            switch (st.state()) {
                case SUCCESSFUL -> {
                    status = st.players != null ? Component.translatable("nyx.servers.players", st.players.online(), st.players.max()).getString() : st.ping + " ms";
                    col = 0xFF4ADE80;
                }
                case PINGING, INITIAL -> {
                    status = Component.translatable("nyx.servers.pinging").getString();
                    col = 0xFFA3A3A3;
                }
                case INCOMPATIBLE -> {
                    status = st.version != null ? st.version.getString() : "?";
                    col = 0xFFFACC15;
                }
                default -> {
                    status = Component.translatable("nyx.servers.offline").getString();
                    col = 0xFFF87171;
                }
            }
            float pulse = st.state() == ServerData.State.PINGING ? 0.4f + 0.6f * (0.5f + 0.5f * (float) Math.sin(time * 6)) : 1;
            Draw.rect(g, tx, y0 + 21.5f, tx + 4, y0 + 25.5f, 2, Draw.alpha(col, ca * pulse));
            Draw.string(g, clip(status, Draw.REGULAR, 0.66f, x + cw - tx - 10), tx + 7, y0 + 21, 0.66f, -1, Draw.alpha(0x99FFFFFF, ca));
            if (st.state() == ServerData.State.SUCCESSFUL) pingBars(g, x + cw - 16, y0 + 8, st.ping, ca);
            if (live) hits.add(new Hit(x, y, x + cw, y + ch, () -> Favorites.connect(this, d)));
            x += cw + gap;
        }
        // kafelek „wszystkie serwery” / „+N”
        float in = Draw.ease(t - n * 0.08f), pop = Draw.back(t - n * 0.08f);
        if (in > 0) {
            boolean over = live && in(mouseX, mouseY, x, y, x + all, y + ch);
            float h = hov("favall", over);
            float sc = bounce("favall", over);
            float y0 = y + (1 - pop) * 12, r = all / 2 * sc, cxx = x + all / 2, cyy = y0 + ch / 2;
            Draw.frost(g, cxx - r, cyy - r, cxx + r, cyy + r, 12 * sc, a * in);
            if (h > 0.01f) Draw.rect(g, cxx - r, cyy - r, cxx + r, cyy + r, 12 * sc, Draw.alpha(0x16FFFFFF, a * in * h));
            int more = favs.size() - n;
            if (more > 0) {
                Draw.string(g, Draw.text("+" + more, Draw.BOLD), cxx, cyy - 4, 0.95f, 0, Draw.alpha(0xFFFFFFFF, a * in));
            } else {
                Draw.image(g, Draw.tex("icon_list"), cxx - 5.5f, cyy - 5.5f, 11, 11, 128, 128, Draw.alpha(0xE0FFFFFF, a * in));
            }
            if (h > 0.01f) {
                Component label = Draw.text(Component.translatable("nyx.servers.all"), Draw.SEMIBOLD);
                float lw = Draw.width(label, 0.75f) + 14, ly = y0 + ch + 6 - (1 - h) * 3;
                Draw.frost(g, cxx - lw / 2, ly, cxx + lw / 2, ly + 14, 7, h, 0xC0141418);
                Draw.string(g, label, cxx, ly + 3.8f, 0.75f, 0, Draw.alpha(0xFFFFFFFF, h));
            }
            if (live) hits.add(new Hit(x, y, x + all, y + ch, () -> {
                press("favall");
                openServers();
            }));
        }
    }

    private void serverIcon(GuiGraphics g, ServerData d, float x, float y, float s, float a) {
        Identifier icon = Favorites.icon(d);
        if (icon != null) {
            Draw.image(g, icon, x, y, s, s, 64, 64, Draw.alpha(0xFFFFFFFF, a));
        } else {
            Draw.rect(g, x, y, x + s, y + s, s * 0.28f, Draw.alpha(0x30FFFFFF, a));
            Draw.image(g, Draw.tex("icon_server"), x + s * 0.22f, y + s * 0.22f, s * 0.56f, s * 0.56f, 128, 128, Draw.alpha(0xDDFFFFFF, a));
        }
    }

    // ── panel serwerów ──

    private void openServers() {
        servers = true;
        picker = dialog = false;
        scroll = scrollTarget = 0;
        Favorites.reload();
        Favorites.refresh();
    }

    private void renderServers(GuiGraphics g, int mouseX, int mouseY) {
        float a = srv, e = Draw.ease(srv);
        boolean live = servers && !dialog;
        float pw = Math.min(380, width * 0.72f), ph = Math.min(height * 0.8f, 300);
        float x0 = width / 2f - pw / 2, y0 = height / 2f - ph / 2 + (1 - e) * 16, x1 = x0 + pw, y1 = y0 + ph;
        srvRect = new float[]{x0, y0, x1, y1};
        Draw.frost(g, x0, y0, x1, y1, 16, a);
        List<ServerData> all = new ArrayList<>(Favorites.favorites());
        int favCount = all.size();
        for (ServerData d : Favorites.all()) if (!Favorites.isFav(d)) all.add(d);
        Draw.string(g, Draw.text(Component.translatable("nyx.servers.all"), Draw.BOLD), x0 + 14, y0 + 12, 1.15f, -1, Draw.alpha(0xFFFFFFFF, a));
        Draw.string(g, Draw.text(Component.translatable("nyx.servers.count", all.size()), Draw.REGULAR), x0 + 14, y0 + 25, 0.72f, -1,
                Draw.alpha(0x88FFFFFF, a));
        float bx = x1 - 18;
        headerButton(g, "close", bx, y0 + 18, a, mouseX, mouseY, live, () -> servers = false);
        headerButton(g, "list", bx - 22, y0 + 18, a, mouseX, mouseY, live, () -> Minecraft.getInstance().setScreen(new JoinMultiplayerScreen(this)));
        headerButton(g, "refresh", bx - 44, y0 + 18, a, mouseX, mouseY, live, () -> {
            Favorites.reload();
            Favorites.refresh();
        });
        headerButton(g, "plus", bx - 66, y0 + 18, a, mouseX, mouseY, live, this::openDialog);
        Draw.rect(g, x0 + 12, y0 + 38, x1 - 12, y0 + 38.5f, 0, Draw.alpha(0x14FFFFFF, a));

        float ly0 = y0 + 42, ly1 = y1 - 8, rh = 32, step = 35, sect = 14;
        int sections = (favCount > 0 ? 1 : 0) + (all.size() > favCount ? 1 : 0);
        scrollMax = Math.max(0, all.size() * step + sections * sect - (ly1 - ly0));
        scrollTarget = Math.max(0, Math.min(scrollMax, scrollTarget));
        scroll = Draw.approach(scroll, scrollTarget, 16, dt);
        if (all.isEmpty()) {
            Draw.string(g, Draw.text(Component.translatable("nyx.servers.empty"), Draw.SEMIBOLD), (x0 + x1) / 2, (ly0 + ly1) / 2 - 4, 0.9f, 0,
                    Draw.alpha(0x99FFFFFF, a));
            return;
        }
        g.enableScissor(Math.round(x0), Math.round(ly0), Math.round(x1), Math.round(ly1));
        for (int i = 0; i < all.size(); i++) {
            int secBefore = (favCount > 0 ? 1 : 0) + (i >= favCount && all.size() > favCount ? 1 : 0);
            float ry = ly0 + 2 + i * step + secBefore * sect - scroll;
            if (i == 0 || i == favCount) {
                String sk = i < favCount ? "nyx.servers.title" : "nyx.servers.others";
                Draw.string(g, Draw.text(Component.translatable(sk).getString().toUpperCase(locale()), Draw.SEMIBOLD), x0 + 12, ry - sect + 3, 0.62f, -1,
                        Draw.alpha(i < favCount ? 0xFFFACC15 : 0x88FFFFFF, a));
            }
            if (ry + rh < ly0 || ry > ly1) continue;
            ServerData d = all.get(i);
            ServerData st = Favorites.status(d);
            float ra = a * Draw.ease(srv * 2.2f - i * 0.1f);
            float rx0 = x0 + 8 + (1 - Draw.ease(srv * 2.2f - i * 0.1f)) * 10, rx1 = x1 - 8;
            boolean inside = mouseY >= ly0 && mouseY < ly1;
            boolean over = live && inside && in(mouseX, mouseY, rx0, ry, rx1, ry + rh);
            String key = "row" + i;
            float h = hov(key, over);
            Draw.rect(g, rx0, ry, rx1, ry + rh, 10, Draw.alpha(0x10FFFFFF + ((int) (h * 0x14) << 24), ra));
            serverIcon(g, d, rx0 + 6, ry + 5, 22, ra);
            if (h > 0.01f) {
                Draw.rect(g, rx0 + 6, ry + 5, rx0 + 28, ry + 27, 5, Draw.alpha(0x90000000, ra * h));
                Draw.image(g, Draw.tex("icon_play"), rx0 + 13, ry + 11.5f, 9, 9, 128, 128, Draw.alpha(0xFFFFFFFF, ra * h));
            }
            float tx = rx0 + 35;
            boolean fav = Favorites.isFav(d);
            float right = rx1 - 30;
            String players = (st.state() == ServerData.State.SUCCESSFUL || st.state() == ServerData.State.INCOMPATIBLE) && st.players != null ? st.players.online() + "/" + st.players.max() : "";
            float pwid = players.isEmpty() ? 0 : Draw.width(Draw.text(players, Draw.SEMIBOLD), 0.72f) + 22;
            Draw.string(g, clip(d.name, Draw.SEMIBOLD, 0.88f, right - pwid - tx), tx, ry + 6, 0.88f, -1, Draw.alpha(0xFFFFFFFF, ra));
            String motd = switch (st.state()) {
                case SUCCESSFUL -> st.motd != null ? st.motd.getString().replace('\n', ' ') : "";
                case PINGING, INITIAL -> Component.translatable("nyx.servers.pinging").getString();
                case INCOMPATIBLE -> st.version != null ? st.version.getString() : "?";
                default -> Component.translatable("nyx.servers.offline").getString();
            };
            Draw.string(g, clip(motd.isBlank() ? d.ip : motd, Draw.REGULAR, 0.7f, right - tx - 4), tx, ry + 18, 0.7f, -1,
                    Draw.alpha(st.state() == ServerData.State.UNREACHABLE ? 0xC0F87171 : st.state() == ServerData.State.INCOMPATIBLE ? 0xC0FACC15 : 0x88FFFFFF, ra));
            if (!players.isEmpty()) {
                Draw.string(g, Draw.text(players, Draw.SEMIBOLD), right - 14, ry + 6, 0.72f, 1, Draw.alpha(0xB0FFFFFF, ra));
                pingBars(g, right - 10, ry + 6, st.ping, ra);
                Draw.string(g, Draw.text(st.ping + " ms", Draw.REGULAR), right + 1, ry + 18, 0.62f, 1, Draw.alpha(0x70FFFFFF, ra));
            }
            // gwiazdka – ulubiony
            String sk = "star" + d.ip;
            float sh = hov(sk, over && in(mouseX, mouseY, rx1 - 26, ry, rx1, ry + rh));
            float ss = 11 * spring(sk, 1).update(1 + sh * 0.15f, dt, 320, 12);
            float sx = rx1 - 15, sy = ry + rh / 2;
            Draw.image(g, Draw.tex(fav ? "icon_star_fill" : "icon_star"), sx - ss / 2, sy - ss / 2, ss, ss, 128, 128,
                    Draw.alpha(fav ? 0xFFFACC15 : 0x80FFFFFF, ra));
            if (live && inside) {
                hits.add(new Hit(rx0, ry, rx1 - 26, ry + rh, () -> Favorites.connect(this, d)));
                hits.add(new Hit(rx1 - 26, ry, rx1, ry + rh, () -> {
                    Favorites.toggle(d);
                    spring(sk, 1).v += 9;
                }));
            }
        }
        g.disableScissor();
    }

    private void pingBars(GuiGraphics g, float x, float y, long ping, float a) {
        int lvl = ping < 0 ? 0 : ping < 80 ? 4 : ping < 150 ? 3 : ping < 300 ? 2 : 1;
        int col = lvl >= 3 ? 0xFF4ADE80 : lvl == 2 ? 0xFFFACC15 : 0xFFF87171;
        for (int i = 0; i < 4; i++) {
            float bh = 2 + i * 1.6f;
            Draw.rect(g, x + i * 2.4f, y + 7 - bh, x + i * 2.4f + 1.6f, y + 7, 0.6f, Draw.alpha(i < lvl ? col : 0x30FFFFFF, a));
        }
    }

    private void headerButton(GuiGraphics g, String icon, float cx, float cy, float a, int mouseX, int mouseY, boolean live, Runnable action) {
        float r = 9;
        boolean over = live && in(mouseX, mouseY, cx - r, cy - r, cx + r, cy + r);
        String key = "hb" + icon;
        float h = hov(key, over), sc = bounce(key, over);
        Draw.rect(g, cx - r * sc, cy - r * sc, cx + r * sc, cy + r * sc, r * sc, Draw.alpha(0x14FFFFFF + ((int) (h * 0x18) << 24), a));
        float is = 8 * sc;
        Draw.image(g, Draw.tex("icon_" + icon), cx - is / 2, cy - is / 2, is, is, 128, 128, Draw.alpha(0xE0FFFFFF, a));
        if (live) hits.add(new Hit(cx - r, cy - r, cx + r, cy + r, () -> {
            press(key);
            action.run();
        }));
    }

    // ── okno „dodaj serwer” ──

    private void openDialog() {
        dialog = true;
        picker = false;
        nameBox.setValue("");
        ipBox.setValue("");
        setFocused(ipBox);
        ipBox.setFocused(true);
    }

    private void closeDialog() {
        dialog = false;
        setFocused(null);
    }

    private void submitDialog() {
        String ip = ipBox.getValue().trim();
        if (ip.isEmpty()) return;
        Favorites.add(nameBox.getValue(), ip);
        Favorites.refresh();
        closeDialog();
    }

    private void renderDialog(GuiGraphics g, int mouseX, int mouseY) {
        float a = dlg, e = Draw.back(dlg);
        g.fill(0, 0, width, height, Draw.alpha(0x50000000, a));
        float w = 220, h = 128, x0 = width / 2f - w / 2, y0 = height / 2f - h / 2 + (1 - e) * 12;
        Draw.frost(g, x0, y0, x0 + w, y0 + h, 18, a, 0xC00C0C10);
        Draw.string(g, Draw.text(Component.translatable("nyx.servers.add"), Draw.BOLD), x0 + 14, y0 + 13, 1.1f, -1, Draw.alpha(0xFFFFFFFF, a));
        float fy = y0 + 33;
        for (EditBox b : new EditBox[]{nameBox, ipBox}) {
            boolean focus = b.isFocused();
            Draw.rect(g, x0 + 12, fy, x0 + w - 12, fy + 22, 8, Draw.alpha(focus ? 0x26FFFFFF : 0x14FFFFFF, a));
            if (focus) Draw.rect(g, x0 + 18, fy + 20.6f, x0 + w - 18, fy + 21.4f, 0.4f, Draw.alpha(Theme.current().accent(), a));
            b.setX(Math.round(x0 + 20));
            b.setY(Math.round(fy + 7));
            b.setWidth(Math.round(w - 40));
            fy += 28;
        }
        float by = y0 + h - 30, bw = (w - 36) / 2;
        dialogButton(g, x0 + 12, by, bw, Component.translatable("nyx.servers.cancel"), false, a, mouseX, mouseY, this::closeDialog);
        dialogButton(g, x0 + 24 + bw, by, bw, Component.translatable("nyx.servers.confirm"), true, a, mouseX, mouseY, this::submitDialog);
    }

    private void dialogButton(GuiGraphics g, float x, float y, float w, Component label, boolean primary, float a,
                              int mouseX, int mouseY, Runnable action) {
        boolean over = in(mouseX, mouseY, x, y, x + w, y + 20);
        float h = hov("dlg" + primary, over);
        int base = primary ? 0xE0FFFFFF : Draw.withAlpha(0xFFFFFF, 0x18 + (int) (0x18 * h));
        Draw.rect(g, x, y, x + w, y + 20, 10, Draw.alpha(base, a * (primary ? 0.85f + 0.15f * h : 1)));
        Draw.string(g, Draw.text(label, Draw.SEMIBOLD), x + w / 2, y + 6, 0.85f, 0, Draw.alpha(primary ? 0xFF0A0A0C : 0xFFFFFFFF, a));
        hits.add(new Hit(x, y, x + w, y + 20, action));
    }

    // ── wybór motywu ──

    private void renderPicker(GuiGraphics g, int mouseX, int mouseY) {
        List<Theme> all = Theme.all();
        int count = all.size() + 1;
        int cols = Math.min(count, 5), rows = (count + cols - 1) / cols;
        float e = Draw.ease(pick);
        float top = height * 0.6f + (1 - e) * 16, avail = height - 10 - top;
        float rowH = Math.min(avail / rows, 90);
        float ch = rowH - 20, cw = Math.min(ch * 16 / 9, (width * 0.8f - (cols - 1) * 8) / cols);
        ch = cw * 9 / 16;
        float total = cols * cw + (cols - 1) * 8;
        float px0 = width / 2f - total / 2 - 10, px1 = width / 2f + total / 2 + 10, py1 = top + 10 + rows * (ch + 18) + 2;
        pickRect = new float[]{px0, top, px1, py1};
        Draw.frost(g, px0, top, px1, py1, 16, pick);
        for (int i = 0; i < count; i++) {
            float x0 = width / 2f - total / 2 + (i % cols) * (cw + 8);
            float y0 = top + 10 + (i / cols) * (ch + 18);
            float pc = Draw.back(pick * 1.8f - i * 0.05f);
            y0 += (1 - pc) * 8;
            boolean over = in(mouseX, mouseY, x0, y0, x0 + cw, y0 + ch);
            float h = hov("th" + i, over);
            if (i == all.size()) {
                Draw.rect(g, x0, y0, x0 + cw, y0 + ch, 7, Draw.alpha(0x14FFFFFF + ((int) (h * 0x14) << 24), pick));
                Draw.image(g, Draw.tex("icon_plus"), x0 + cw / 2 - 6, y0 + ch / 2 - 6, 12, 12, 128, 128, Draw.alpha(0xDDFFFFFF, pick));
                Draw.string(g, Draw.text(Component.translatable("nyx.theme.add"), Draw.SEMIBOLD), x0 + cw / 2, y0 + ch + 5, 0.7f, 0,
                        Draw.alpha(0xA0FFFFFF, pick));
                if (picker) hits.add(new Hit(x0, y0, x0 + cw, y0 + ch, () -> Util.getPlatform().openPath(Wallpapers.DIR)));
                continue;
            }
            Theme t = all.get(i);
            boolean sel = t.id().equals(Theme.current().id());
            float grow = h * 2;
            if (sel) Draw.rect(g, x0 - 2 - grow, y0 - 2 - grow, x0 + cw + 2 + grow, y0 + ch + 2 + grow, 9, Draw.alpha(0xFFFFFFFF, pick));
            int tint = Draw.alpha(sel || over ? 0xFFFFFFFF : 0xFFA0A0A0, pick);
            if (t.id().startsWith("wall:")) {
                Draw.image(g, t.blur(), x0 - grow, y0 - grow, cw + grow * 2, ch + grow * 2, t.blurW(), t.blurH(), tint);
            } else {
                Draw.image(g, Draw.tex("bg_" + t.id() + "_thumb"), x0 - grow, y0 - grow, cw + grow * 2, ch + grow * 2, 320,
                        Math.round(320f * t.bgH() / t.bgW()), tint);
            }
            Draw.string(g, clip(t.name().getString(), Draw.SEMIBOLD, 0.7f, cw), x0 + cw / 2, y0 + ch + 5, 0.7f, 0,
                    Draw.alpha(sel ? 0xFFFFFFFF : 0x99FFFFFF, pick));
            if (picker) hits.add(new Hit(x0, y0, x0 + cw, y0 + ch, () -> {
                if (!t.id().equals(Theme.current().id())) {
                    prev = Theme.current();
                    fade = 0;
                    Theme.set(t);
                    burst(0.15f);
                }
            }));
        }
    }

    // ── sterowanie ──

    private void doUnlock() {
        unlocked = unlockedOnce = true;
        burst(0.3f);
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.6f, 0.35f));
    }

    private static boolean inside(float[] r, double x, double y) {
        return x >= r[0] && x < r[2] && y >= r[1] && y < r[3];
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        if (!unlocked) {
            for (int i = hits.size() - 1; i >= 0; i--) {
                if (hits.get(i).in(e.x(), e.y())) {
                    hits.get(i).action().run();
                    return true;
                }
            }
            doUnlock();
            return true;
        }
        if (dialog && super.mouseClicked(e, dbl)) {
            return true;
        }
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (h.in(e.x(), e.y())) {
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.0f, 0.5f));
                h.action().run();
                return true;
            }
        }
        // klik poza panelem go zamyka
        if (dialog) {
            closeDialog();
            return true;
        }
        if (servers && !inside(srvRect, e.x(), e.y())) {
            servers = false;
            return true;
        }
        if (picker && !inside(pickRect, e.x(), e.y())) {
            picker = false;
            return true;
        }
        return super.mouseClicked(e, dbl);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double sx, double sy) {
        if (servers) {
            scrollTarget = Math.max(0, Math.min(scrollMax, scrollTarget - (float) sy * 28));
            return true;
        }
        return super.mouseScrolled(x, y, sx, sy);
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (e.key() == GLFW.GLFW_KEY_RIGHT_SHIFT && !dialog) {
            Minecraft.getInstance().setScreen(new NyxPanel(this));
            return true;
        }
        if (!unlocked) {
            doUnlock();
            return true;
        }
        if (dialog) {
            if (e.key() == GLFW.GLFW_KEY_ESCAPE) {
                closeDialog();
                return true;
            }
            if (e.key() == GLFW.GLFW_KEY_ENTER || e.key() == GLFW.GLFW_KEY_KP_ENTER) {
                submitDialog();
                return true;
            }
            if (e.key() == GLFW.GLFW_KEY_TAB) {
                EditBox next = getFocused() == nameBox ? ipBox : nameBox;
                nameBox.setFocused(false);
                ipBox.setFocused(false);
                setFocused(next);
                next.setFocused(true);
                return true;
            }
            return super.keyPressed(e);
        }
        if (e.key() == GLFW.GLFW_KEY_ESCAPE) {
            if (servers) {
                servers = false;
            } else if (picker) {
                picker = false;
            } else {
                unlocked = false;
                burst(0.3f);
            }
            return true;
        }
        return super.keyPressed(e);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
