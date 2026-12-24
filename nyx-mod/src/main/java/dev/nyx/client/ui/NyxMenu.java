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
 * Ekran blokady: data, duży zegar i karta muzyki – kliknięcie odblokowuje.
 * Ekran główny: mała wyspa z godziną i muzyką, a na dole ulubione serwery i dok.
 * Wszystko z matowego, ciemnego szkła (rozmyta tapeta pod spodem).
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
        Ui.forget();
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
        return bounce(key, over, 1.12f);
    }

    private float bounce(String key, boolean over, float to) {
        return spring(key, 1).update(over ? to : 1f, dt, 300, 16);
    }

    private void press(String key) {
        spring(key, 1).v -= key.equals("btnsingle") || key.equals("btnmulti") ? 1.2f : 5f;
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
        if (lock > 0.01f && cfg.glitch) scanlines(g, lock);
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
        float cw = Math.max(224, Math.min(270, width * 0.28f));
        float x0 = width / 2f - cw / 2 + jx * 1.5f;
        boolean music = MenuConfig.get().music && NowPlaying.active;
        if (music) {
            Draw.frost(g, x0, cardY, x0 + cw, cardY + MUSIC_H, 20, a, Draw.PILL);
            player(g, x0, cardY, cw, 1, a, mouseX, mouseY, !unlocked);
            userChip(g, 10, height - 30 - lift, a);
        } else {
            userCard(g, x0, cardY, cw, a);
        }
    }

    private void userCard(GuiGraphics g, float x0, float y, float cw, float a) {
        float ch = 48;
        Draw.frost(g, x0, y, x0 + cw, y + ch, 16, a, Draw.PILL);
        PlayerFaceRenderer.draw(g, skin.get(), Math.round(x0 + 11), Math.round(y + 11), 26, Draw.alpha(0xFFFFFFFF, a));
        Draw.string(g, Ui.clip(Minecraft.getInstance().getUser().getName(), Draw.SEMIBOLD, 0.95f, cw - 60), x0 + 47, y + 14, 0.95f, -1, Draw.alpha(Ui.T1, a));
        Draw.string(g, Draw.text(Component.translatable("nyx.lock.welcome"), Draw.REGULAR), x0 + 47, y + 26.5f, 0.76f, -1, Draw.alpha(Ui.T2, a));
    }

    private void userChip(GuiGraphics g, float x, float y, float a) {
        Component name = Draw.text(Minecraft.getInstance().getUser().getName(), Draw.SEMIBOLD);
        float w = Draw.width(name, 0.78f) + 32;
        Draw.frost(g, x, y, x + w, y + 20, 10, a, Draw.PILL);
        PlayerFaceRenderer.draw(g, skin.get(), Math.round(x + 6), Math.round(y + 5), 10, Draw.alpha(0xFFFFFFFF, a));
        Draw.string(g, name, x + 21, y + 6.4f, 0.78f, -1, Draw.alpha(0xE0FFFFFF, a));
    }

    private static final float MUSIC_H = 92;

    /** Odtwarzacz: okładka, tytuł, postęp i sterowanie – ta sama treść na ekranie blokady i w rozwiniętej wyspie. */
    private void player(GuiGraphics g, float x0, float y0, float w, float s, float a, int mouseX, int mouseY, boolean live) {
        float x1 = x0 + w, as = 38 * s, ax = x0 + 12 * s, ay = y0 + 12 * s;
        art(g, ax, ay, as, 9 * s, a);
        float tx = ax + as + 10 * s, right = x1 - 14 * s;
        Draw.string(g, Ui.clip(NowPlaying.title, Draw.SEMIBOLD, 0.94f * s, right - tx - 20 * s), tx, ay + 7 * s, 0.94f * s, -1, Draw.alpha(Ui.T1, a));
        Draw.string(g, Ui.clip(NowPlaying.artist, Draw.REGULAR, 0.76f * s, right - tx - 20 * s), tx, ay + 20 * s, 0.76f * s, -1, Draw.alpha(Ui.T2, a));
        Ui.equalizer(g, right - 12, ay + 12 * s, 9 * s, Draw.alpha(NowPlaying.isSpotify() ? 0xFF1ED760 : Ui.accent(), a), NowPlaying.playing);
        double pos = NowPlaying.position(), dur = NowPlaying.duration();
        float px0 = x0 + 14 * s, py = y0 + 58 * s, f = dur > 0 ? (float) Math.min(1, pos / dur) : 0, small = Math.max(0.52f, 0.6f * s);
        Draw.rect(g, px0, py, right, py + 3 * s, 1.5f * s, Draw.alpha(0x26FFFFFF, a));
        Draw.rect(g, px0, py, px0 + Math.max(3, (right - px0) * f), py + 3 * s, 1.5f * s, Draw.alpha(0xF0FFFFFF, a));
        Draw.string(g, Draw.text(NowPlaying.time(pos), Draw.REGULAR), px0, py + 9 * s, small, -1, Draw.alpha(Ui.T3, a));
        Draw.string(g, Draw.text(NowPlaying.time(dur), Draw.REGULAR), right, py + 9 * s, small, 1, Draw.alpha(Ui.T3, a));
        float cy = y0 + 77 * s, cx = x0 + w / 2;
        mediaButton(g, "prev", cx - 28 * s, cy, 5.5f * s, a, mouseX, mouseY, live, () -> NowPlaying.command("prev"));
        mediaButton(g, NowPlaying.playing ? "pause" : "play", cx, cy, 7 * s, a, mouseX, mouseY, live, () -> NowPlaying.command("toggle"));
        mediaButton(g, "next", cx + 28 * s, cy, 5.5f * s, a, mouseX, mouseY, live, () -> NowPlaying.command("next"));
    }

    private void art(GuiGraphics g, float x, float y, float s, float r, float a) {
        Identifier art = NowPlaying.art();
        if (art != null) {
            Draw.image(g, art, x, y, s, s, 256, 256, Draw.alpha(0xFFFFFFFF, a), r);
        } else {
            Draw.card(g, x, y, x + s, y + s, r, a);
            Ui.icon(g, "icon_note", x + s / 2, y + s / 2, s * 0.5f, Draw.alpha(0xCCFFFFFF, a));
        }
    }

    private void mediaButton(GuiGraphics g, String icon, float cx, float cy, float r, float a, int mouseX, int mouseY, boolean live, Runnable action) {
        float p = r + 4.5f;
        boolean over = live && in(mouseX, mouseY, cx - p, cy - p, cx + p, cy + p);
        String key = "media_" + icon;
        float h = hov(key, over), rr = r * bounce(key, over);
        if (h > 0.01f) Draw.rect(g, cx - p, cy - p, cx + p, cy + p, p, Draw.alpha(0x20FFFFFF, a * h));
        Ui.icon(g, "icon_" + icon, cx, cy, rr * 2, Draw.alpha(0xF0FFFFFF, a));
        if (live) hits.add(new Hit(cx - p, cy - p, cx + p, cy + p, () -> {
            press(key);
            action.run();
        }));
    }

    // ── wyspa ──

    /**
     * Wyspa u góry ekranu głównego: godzina, a gdy coś gra – okładka, tytuł i korektor.
     * Pod kursorem rozwija się na sprężynie w odtwarzacz.
     */
    private void renderIsland(GuiGraphics g, int mouseX, int mouseY, float a, boolean live) {
        boolean music = MenuConfig.get().music && NowPlaying.active;
        Component clock = Draw.text(LocalDateTime.now().format(NyxHud.HHMM), Draw.SEMIBOLD);
        Component label = music ? Ui.clip(NowPlaying.title, Draw.SEMIBOLD, 0.62f, 88) : Draw.text(shortDate(), Draw.REGULAR);
        float cw = Draw.width(clock, 0.66f), lw = Draw.width(label, 0.62f);
        float small = 10 + cw + 7 + (music ? 13 + lw + 7 + 12 : lw) + 10, smallH = 16;
        Draw.Spring sw = spring("islandW", small), sh = spring("islandH", smallH), sk = spring("islandK", 0);
        float x0 = width / 2f - sw.x / 2, y0 = 7 - (1 - a) * 40;
        boolean open = live && music && in(mouseX, mouseY, x0 - 4, 0, x0 + sw.x + 4, y0 + sh.x + 4);
        sw.update(open ? 180 : small, dt, 260, open ? 21 : 26);
        sh.update(open ? 72 : smallH, dt, 260, open ? 22 : 27);
        float k = Math.max(0, Math.min(1, sk.update(open ? 1 : 0, dt, 200, 26)));
        x0 = width / 2f - sw.x / 2;
        float x1 = x0 + sw.x, y1 = y0 + sh.x, r = Math.min(sh.x / 2, 8 + 8 * k);
        Draw.frost(g, x0, y0, x1, y1, r, a, 0xD8060608);
        g.enableScissor(Math.round(x0 + 2), Math.round(Math.max(0, y0)), Math.round(x1 - 2), Math.round(Math.max(1, y1)));
        float s = Math.max(0, 1 - k * 2.2f), b = Math.max(0, k * 2 - 1);
        if (s > 0.01f) {
            float cy = y0 + smallH / 2, x = x0 + 10;
            Draw.string(g, clock, x, cy - 3, 0.66f, -1, Draw.alpha(Ui.T1, a * s));
            x += cw + 7;
            if (music) {
                art(g, x, cy - 5, 10, 3, a * s);
                Draw.string(g, label, x + 13, cy - 2.8f, 0.62f, -1, Draw.alpha(0xD8FFFFFF, a * s));
                Ui.equalizer(g, x1 - 22, cy, 6.5f, Draw.alpha(Ui.accent(), a * s), NowPlaying.playing);
            } else {
                Draw.string(g, label, x, cy - 2.8f, 0.62f, -1, Draw.alpha(Ui.T2, a * s));
            }
        }
        if (b > 0.01f) player(g, width / 2f - 90, y0 + (1 - b) * -5, 180, 0.78f, a * b, mouseX, mouseY, live && open);
        g.disableScissor();
    }

    private String shortDate() {
        String d = LocalDateTime.now().format(DateTimeFormatter.ofPattern("EEE, d MMM", locale()));
        return Character.toUpperCase(d.charAt(0)) + d.substring(1);
    }

    // ── ekran główny ──

    private static final float DOCK_H = 38, DOCK_Y = 14;

    /** Tapeta zostaje odsłonięta: u góry mała wyspa i nick, na dole jeden dok, a nad nim ulubione serwery. */
    private void renderHome(GuiGraphics g, int mouseX, int mouseY) {
        boolean live = unlocked && !dialog && !servers && !picker;
        float ft = unlock * 1.6f - 0.5f, fa = Draw.ease(ft) * (1 - Math.max(pick, srv));
        renderDock(g, mouseX, mouseY);
        if (fa > 0.01f) renderFavorites(g, mouseX, mouseY, fa, ft, live, height - DOCK_Y - DOCK_H - 9 - 22);
        float ia = Draw.ease(unlock * 1.6f - 0.4f);
        if (ia > 0.01f) {
            userChip(g, 10, 9 - (1 - ia) * 30, ia);
            C.layer(g);
            renderIsland(g, mouseX, mouseY, ia, live);
        }
    }

    /** Dok: gra (jeden gracz, serwery) jako pigułki z nazwą, dalej okrągłe ikony, na końcu „Wyjdź”. */
    private void renderDock(GuiGraphics g, int mouseX, int mouseY) {
        float raw = unlock * 1.6f - 0.25f, a = Draw.ease(raw) * (1 - srv);
        if (raw <= 0 || a <= 0.01f) return;
        float pad = 5, size = DOCK_H - 2 * pad, gap = 4, sep = 9;
        int n = buttons.size();
        float[] ws = new float[n];
        float w = 2 * pad + (n - 1) * gap + 2 * sep;
        for (int i = 0; i < n; i++) {
            ws[i] = i < 2 ? 30 + Draw.width(Draw.text(Component.translatable(buttons.get(i).label()), Draw.SEMIBOLD), 0.84f) + 13 : size;
            w += ws[i];
        }
        float x0 = width / 2f - w / 2, y0 = height - DOCK_Y - DOCK_H + (1 - Draw.back(raw)) * 30, cy = y0 + DOCK_H / 2, x = x0 + pad;
        Draw.frost(g, x0, y0, x0 + w, y0 + DOCK_H, DOCK_H / 2, a, Draw.PILL);
        boolean live = unlocked && !dialog && !servers;
        for (int i = 0; i < n; i++) {
            Btn b = buttons.get(i);
            if (i == 2 || i == n - 1) {
                float lx = x + (sep - gap) / 2;
                Draw.rect(g, lx - 0.25f, cy - 8, lx + 0.25f, cy + 8, 0, Draw.alpha(0x26FFFFFF, a));
                x += sep;
            }
            String key = "btn" + b.icon();
            boolean text = i < 2, over = live && in(mouseX, mouseY, x - gap / 2, y0, x + ws[i] + gap / 2, y0 + DOCK_H);
            boolean on = b.icon().equals("customize") && picker;
            float h = hov(key, over), z = bounce(key, over, text ? 1.03f : 1.1f), hw = ws[i] / 2 * z, hh = size / 2 * (text ? 1 + (z - 1) * 0.6f : z), cx = x + ws[i] / 2;
            float k = Math.max(0, Math.min(1, spring("on" + key, 0).update(on ? 1 : 0, dt, 280, 24)));
            int bg = text ? Draw.lerpColor(0x16FFFFFF, 0x2EFFFFFF, h) : Draw.lerpColor(Draw.lerpColor(0x00FFFFFF, 0x26FFFFFF, h), Ui.accent(), k);
            Draw.rect(g, cx - hw, cy - hh, cx + hw, cy + hh, hh, Draw.alpha(bg, a));
            if (text) {
                int top = Draw.lerpColor(0x24FFFFFF, Draw.withAlpha(Ui.accent(), 0xA0), h);
                Draw.stroke(g, cx - hw, cy - hh, cx + hw, cy + hh, hh, Draw.alpha(top, a), Draw.alpha(0x0CFFFFFF, a));
                Ui.icon(g, "icon_" + b.icon(), cx - hw + 17, cy, 11, Draw.alpha(Draw.lerpColor(0xF0FFFFFF, Ui.accent(), h), a));
                Draw.string(g, Draw.text(Component.translatable(b.label()), Draw.SEMIBOLD), cx - hw + 28, cy - 3.9f, 0.84f, -1, Draw.alpha(Ui.T1, a));
            } else {
                Ui.icon(g, "icon_" + b.icon(), cx, cy, 11 * z, Draw.alpha(Draw.lerpColor(Draw.lerpColor(0xCCFFFFFF, 0xFFFFFFFF, h), Ui.on(Ui.accent()), k), a));
                if (h > 0.02f) tooltip(g, Component.translatable(b.label()), cx, y0 - 5, h * a);
            }
            if (live) hits.add(new Hit(x - gap / 2, y0, x + ws[i] + gap / 2, y0 + DOCK_H, () -> {
                press(key);
                b.action().run();
            }));
            x += ws[i] + gap;
        }
    }

    /** Dymek z nazwą nad punktem (cx, bottom). */
    private void tooltip(GuiGraphics g, Component text, float cx, float bottom, float a) {
        Component label = Draw.text(text, Draw.SEMIBOLD);
        float lw = Draw.width(label, 0.74f) + 18, y = bottom - 17 + (1 - a) * 4;
        Draw.frost(g, cx - lw / 2, y, cx + lw / 2, y + 17, 8.5f, a, 0xD00C0C10);
        Draw.string(g, label, cx, y + 5.2f, 0.74f, 0, Draw.alpha(Ui.T1, a));
    }

    /**
     * Ulubione serwery: małe szklane pigułki nad dokiem (ikona, nazwa, liczba graczy).
     * Szczegóły (gracze, ping) są w dymku. Na końcu kółko z całą listą albo „+N”.
     */
    private void renderFavorites(GuiGraphics g, int mouseX, int mouseY, float a, float t, boolean live, float y) {
        List<ServerData> favs = Favorites.favorites();
        float ch = 22, gap = 6;
        if (favs.isEmpty()) {
            // zachęta: przycisk otwierający listę serwerów
            Component label = Draw.text(Component.translatable("nyx.servers.hint"), Draw.SEMIBOLD);
            float w = Draw.width(label, 0.72f) + 30, x = width / 2f - w / 2, yy = y + (1 - Draw.back(t)) * 10;
            boolean over = live && in(mouseX, mouseY, x, y, x + w, y + ch);
            float h = hov("favhint", over);
            Draw.frost(g, x, yy, x + w, yy + ch, ch / 2, a, Draw.PILL);
            if (h > 0.01f) Draw.rect(g, x, yy, x + w, yy + ch, ch / 2, Draw.alpha(0x16FFFFFF, a * h));
            Ui.icon(g, "icon_star", x + 13, yy + ch / 2, 8, Draw.alpha(0xFFFACC15, a));
            Draw.string(g, label, x + 21, yy + ch / 2 - 3.3f, 0.72f, -1, Draw.alpha(0xD0FFFFFF, a));
            if (live) hits.add(new Hit(x, y, x + w, y + ch, this::openServers));
            return;
        }
        // ile pigułek się mieści
        float max = width * 0.92f - ch, total = 0;
        int n = 0;
        float[] ws = new float[favs.size()];
        for (; n < favs.size(); n++) {
            ServerData st = Favorites.status(favs.get(n));
            String on = onlineLabel(st);
            ws[n] = 26 + Draw.width(Ui.clip(favs.get(n).name, Draw.SEMIBOLD, 0.74f, 96), 0.74f) + 12 + (on.isEmpty() ? 0 : 3 + Draw.width(Draw.text(on, Draw.REGULAR), 0.66f)) + 9;
            if (n > 0 && total + ws[n] + gap > max) break;
            total += ws[n] + gap;
        }
        float x = width / 2f - (total + ch) / 2;
        for (int i = 0; i < n; i++) {
            ServerData d = favs.get(i), st = Favorites.status(d);
            float in = Draw.ease(t - i * 0.07f), ca = a * in, w = ws[i];
            if (in > 0) {
                boolean over = live && in(mouseX, mouseY, x, y, x + w, y + ch);
                String key = "fav" + d.ip;
                float h = hov(key, over), y0 = y - 1.5f * spring(key, 0).update(over ? 1 : 0, dt, 260, 14) + (1 - Draw.back(t - i * 0.07f)) * 10, cy = y0 + ch / 2;
                Draw.frost(g, x, y0, x + w, y0 + ch, ch / 2, ca, Draw.PILL);
                if (h > 0.01f) Draw.rect(g, x, y0, x + w, y0 + ch, ch / 2, Draw.alpha(0x18FFFFFF, ca * h));
                serverIcon(g, d, x + 6, cy - 7, 14, ca * (1 - h));
                if (h > 0.01f) Ui.icon(g, "icon_play", x + 13.5f, cy, 9, Draw.alpha(0xFFFFFFFF, ca * h));
                Component name = Ui.clip(d.name, Draw.SEMIBOLD, 0.74f, 96);
                Draw.string(g, name, x + 26, cy - 3.4f, 0.74f, -1, Draw.alpha(Ui.T1, ca));
                float dx = x + 26 + Draw.width(name, 0.74f) + 7;
                int col = switch (st.state()) {
                    case SUCCESSFUL -> Ui.GREEN;
                    case PINGING, INITIAL -> 0xFFA3A3A3;
                    case INCOMPATIBLE -> Ui.YELLOW;
                    default -> Ui.RED;
                };
                float pulse = st.state() == ServerData.State.PINGING ? 0.4f + 0.6f * (0.5f + 0.5f * (float) Math.sin(time * 6)) : 1;
                Draw.rect(g, dx, cy - 1.75f, dx + 3.5f, cy + 1.75f, 1.75f, Draw.alpha(col, ca * pulse));
                Draw.string(g, Draw.text(onlineLabel(st), Draw.REGULAR), dx + 7, cy - 3, 0.66f, -1, Draw.alpha(Ui.T2, ca));
                if (h > 0.02f) tooltip(g, Component.literal(serverInfo(st)), x + w / 2, y0 - 5, h * a);
                if (live) hits.add(new Hit(x, y, x + w, y + ch, () -> Favorites.connect(this, d)));
            }
            x += w + gap;
        }
        // kółko „wszystkie serwery” / „+N”
        float in = Draw.ease(t - n * 0.07f);
        if (in <= 0) return;
        boolean over = live && in(mouseX, mouseY, x, y, x + ch, y + ch);
        float h = hov("favall", over), r = ch / 2 * bounce("favall", over), cx = x + ch / 2, cy = y + ch / 2 + (1 - Draw.back(t - n * 0.07f)) * 10;
        Draw.frost(g, cx - r, cy - r, cx + r, cy + r, r, a * in, Draw.PILL);
        if (h > 0.01f) Draw.rect(g, cx - r, cy - r, cx + r, cy + r, r, Draw.alpha(0x18FFFFFF, a * in * h));
        int more = favs.size() - n;
        if (more > 0) Draw.string(g, Draw.text("+" + more, Draw.SEMIBOLD), cx, cy - 3.3f, 0.7f, 0, Draw.alpha(Ui.T1, a * in));
        else Ui.icon(g, "icon_list", cx, cy, 9, Draw.alpha(0xE0FFFFFF, a * in));
        if (h > 0.02f) tooltip(g, Component.translatable("nyx.servers.all"), cx, y - 5, h * a);
        if (live) hits.add(new Hit(x, y, x + ch, y + ch, () -> {
            press("favall");
            openServers();
        }));
    }

    private static String onlineLabel(ServerData st) {
        return st.state() == ServerData.State.SUCCESSFUL && st.players != null ? String.valueOf(st.players.online()) : "";
    }

    private static String serverInfo(ServerData st) {
        return switch (st.state()) {
            case SUCCESSFUL -> (st.players != null ? Component.translatable("nyx.servers.players", st.players.online(), st.players.max()).getString() + "  ·  " : "") + st.ping + " ms";
            case PINGING, INITIAL -> Component.translatable("nyx.servers.pinging").getString();
            case INCOMPATIBLE -> st.version != null ? st.version.getString() : "?";
            default -> Component.translatable("nyx.servers.offline").getString();
        };
    }

    private void serverIcon(GuiGraphics g, ServerData d, float x, float y, float s, float a) {
        Identifier icon = Favorites.icon(d);
        if (icon != null) {
            Draw.image(g, icon, x, y, s, s, 64, 64, Draw.alpha(0xFFFFFFFF, a), s * 0.28f);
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
        Draw.frost(g, x0, y0, x1, y1, 20, a);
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

        float ly0 = y0 + 42, ly1 = y1 - 8, rh = 34, step = 38, sect = 16;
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
                Draw.string(g, Draw.text(Component.translatable(sk), Draw.SEMIBOLD), x0 + 14, ry - sect + 3, 0.7f, -1,
                        Draw.alpha(Ui.T2, a));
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
            Draw.card(g, rx0, ry, rx1, ry + rh, 11, ra);
            if (h > 0.01f) Draw.rect(g, rx0, ry, rx1, ry + rh, 11, Draw.alpha(0x14FFFFFF, ra * h));
            serverIcon(g, d, rx0 + 6, ry + 6, 22, ra);
            if (h > 0.01f) {
                Draw.rect(g, rx0 + 6, ry + 6, rx0 + 28, ry + 28, 6, Draw.alpha(0x90000000, ra * h));
                Draw.image(g, Draw.tex("icon_play"), rx0 + 13, ry + 12.5f, 9, 9, 128, 128, Draw.alpha(0xFFFFFFFF, ra * h));
            }
            float tx = rx0 + 35;
            boolean fav = Favorites.isFav(d);
            float right = rx1 - 30;
            String players = (st.state() == ServerData.State.SUCCESSFUL || st.state() == ServerData.State.INCOMPATIBLE) && st.players != null ? st.players.online() + "/" + st.players.max() : "";
            float pwid = players.isEmpty() ? 0 : Draw.width(Draw.text(players, Draw.SEMIBOLD), 0.72f) + 22;
            Draw.string(g, Ui.clip(d.name, Draw.SEMIBOLD, 0.88f, right - pwid - tx), tx, ry + 7, 0.88f, -1, Draw.alpha(0xFFFFFFFF, ra));
            String motd = switch (st.state()) {
                case SUCCESSFUL -> st.motd != null ? st.motd.getString().replace('\n', ' ') : "";
                case PINGING, INITIAL -> Component.translatable("nyx.servers.pinging").getString();
                case INCOMPATIBLE -> st.version != null ? st.version.getString() : "?";
                default -> Component.translatable("nyx.servers.offline").getString();
            };
            Draw.string(g, Ui.clip(motd.isBlank() ? d.ip : motd, Draw.REGULAR, 0.7f, right - tx - 4), tx, ry + 19, 0.7f, -1,
                    Draw.alpha(st.state() == ServerData.State.UNREACHABLE ? 0xC0F87171 : st.state() == ServerData.State.INCOMPATIBLE ? 0xC0FACC15 : 0x88FFFFFF, ra));
            if (!players.isEmpty()) {
                Draw.string(g, Draw.text(players, Draw.SEMIBOLD), right - 14, ry + 7, 0.72f, 1, Draw.alpha(0xB0FFFFFF, ra));
                pingBars(g, right - 10, ry + 7, st.ping, ra);
                Draw.string(g, Draw.text(st.ping + " ms", Draw.REGULAR), right + 1, ry + 19, 0.62f, 1, Draw.alpha(0x70FFFFFF, ra));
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
        Draw.frost(g, x0, y0, x0 + w, y0 + h, 18, a, 0xD00A0A0D);
        Draw.string(g, Draw.text(Component.translatable("nyx.servers.add"), Draw.BOLD), x0 + 14, y0 + 13, 1.1f, -1, Draw.alpha(0xFFFFFFFF, a));
        float fy = y0 + 33;
        for (EditBox b : new EditBox[]{nameBox, ipBox}) {
            boolean focus = b.isFocused();
            Draw.rect(g, x0 + 12, fy, x0 + w - 12, fy + 22, 9, Draw.alpha(0x38000000, a));
            int edge = Draw.alpha(focus ? Ui.accent() : 0x1CFFFFFF, a);
            Draw.stroke(g, x0 + 12, fy, x0 + w - 12, fy + 22, 9, edge, edge);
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
        int base = primary ? Ui.accent() : Draw.withAlpha(0xFFFFFF, 0x18 + (int) (0x18 * h));
        Draw.rect(g, x, y, x + w, y + 20, 10, Draw.alpha(base, a * (primary ? 0.85f + 0.15f * h : 1)));
        Draw.string(g, Draw.text(label, Draw.SEMIBOLD), x + w / 2, y + 6, 0.85f, 0, Draw.alpha(primary ? 0xFF0A0A0C : 0xFFFFFFFF, a));
        hits.add(new Hit(x, y, x + w, y + 20, action));
    }

    // ── wybór motywu ──

    private void renderPicker(GuiGraphics g, int mouseX, int mouseY) {
        List<Theme> all = Theme.all();
        int count = all.size() + 1;
        int cols = Math.min(count, 5), rows = (count + cols - 1) / cols;
        float e = Draw.ease(pick), pad = 14, step = 8, label = 20;
        float base = height - DOCK_Y - DOCK_H - 10;
        float cw = Math.min(104, (width * 0.86f - 2 * pad - (cols - 1) * step) / cols);
        // niski ekran: mniejsze miniatury, żeby panel zmieścił się pod wyspą
        cw = Math.min(cw, ((base - 40 - 2 * pad) / rows - label) * 16 / 9);
        float ch = cw * 9 / 16, total = cols * cw + (cols - 1) * step;
        float ph = 2 * pad + rows * (ch + label) - 4, top = base - ph + (1 - e) * 18;
        float px0 = width / 2f - total / 2 - pad, px1 = width / 2f + total / 2 + pad, py1 = top + ph;
        pickRect = new float[]{px0, top, px1, py1};
        Draw.frost(g, px0, top, px1, py1, 20, pick);
        for (int i = 0; i < count; i++) {
            float x0 = width / 2f - total / 2 + (i % cols) * (cw + step);
            float y0 = top + pad + (i / cols) * (ch + label);
            float pc = Draw.back(pick * 1.8f - i * 0.05f);
            y0 += (1 - pc) * 8;
            boolean over = in(mouseX, mouseY, x0, y0, x0 + cw, y0 + ch);
            float h = hov("th" + i, over);
            if (i == all.size()) {
                Draw.card(g, x0, y0, x0 + cw, y0 + ch, 8, pick);
                if (h > 0.01f) Draw.rect(g, x0, y0, x0 + cw, y0 + ch, 8, Draw.alpha(0x14FFFFFF, pick * h));
                Draw.image(g, Draw.tex("icon_plus"), x0 + cw / 2 - 6, y0 + ch / 2 - 6, 12, 12, 128, 128, Draw.alpha(0xDDFFFFFF, pick));
                Draw.string(g, Draw.text(Component.translatable("nyx.theme.add"), Draw.SEMIBOLD), x0 + cw / 2, y0 + ch + 6, 0.68f, 0,
                        Draw.alpha(0xA0FFFFFF, pick));
                if (picker) hits.add(new Hit(x0, y0, x0 + cw, y0 + ch, () -> Util.getPlatform().openPath(Wallpapers.DIR)));
                continue;
            }
            Theme t = all.get(i);
            boolean sel = t.id().equals(Theme.current().id());
            float grow = h * 2;
            if (sel) {
                int c = Draw.alpha(Ui.accent(), pick);
                Draw.stroke(g, x0 - 2.5f - grow, y0 - 2.5f - grow, x0 + cw + 2.5f + grow, y0 + ch + 2.5f + grow, 10.5f, c, c, 1.2f);
            }
            int tint = Draw.alpha(sel || over ? 0xFFFFFFFF : 0xFFA0A0A0, pick);
            if (t.id().startsWith("wall:")) {
                Draw.image(g, t.blur(), x0 - grow, y0 - grow, cw + grow * 2, ch + grow * 2, t.blurW(), t.blurH(), tint, 8);
            } else {
                Draw.image(g, Draw.tex("bg_" + t.id() + "_thumb"), x0 - grow, y0 - grow, cw + grow * 2, ch + grow * 2, 320,
                        Math.round(320f * t.bgH() / t.bgW()), tint, 8);
            }
            Draw.string(g, Ui.clip(t.name().getString(), Draw.SEMIBOLD, 0.7f, cw), x0 + cw / 2, y0 + ch + 6, 0.68f, 0,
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
