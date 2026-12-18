package dev.nyx.client.ui;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Lyrics 3D: tekst aktualnie granej piosenki w świecie gry, zsynchronizowany z muzyką.
 * Tryby: cały wers, słowo po słowie (karaoke) i rozsypane słowa w przestrzeni.
 * Tekst podąża za kamerą (z miękkim opóźnieniem), zostaje w miejscu (i płynnie przelatuje przed ciebie) albo wisi na niebie.
 * W walce przygasa i ucieka nad celownik.
 */
public final class Lyrics3D {
    public static final FontDescription[] FONTS = {
            Draw.BOLD, Draw.SEMIBOLD, Draw.REGULAR, FontDescription.DEFAULT,
            new FontDescription.Resource(Identifier.withDefaultNamespace("uniform"))};

    private static final class Shown {
        final Lyrics.Line line;
        float born;
        final long seed;
        float died = -1;
        int slot;
        final Draw.Spring slotAnim = new Draw.Spring(0);

        Shown(Lyrics.Line line, float born, long seed) {
            this.line = line;
            this.born = born;
            this.seed = seed;
        }
    }

    /** Kometa: x, y, vx, vy, narodziny, życie. */
    private static final List<float[]> comets = new ArrayList<>();
    private static final List<Shown> shown = new ArrayList<>();
    private static final Random RND = new Random();

    /** Stały pseudolosowy skrót (zamiast new Random w każdej klatce). */
    private static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    private static float unit(long bits) {
        return (bits & 0x1FFFFF) / (float) 0x200000;
    }
    private static int cur = Integer.MIN_VALUE;
    private static String trackArtist, trackTitle;
    private static double clock = -1;
    private static float time, dt = 1 / 60f, vis, nextComet = 1, away;
    private static long lastNs;
    /** Docelowy punkt tekstu (tryb „w powietrzu”) i punkt, w którym tekst jest teraz (płynnie dogania cel). */
    private static Vec3 center, pos;
    private static Vector3f dir, skyDir;
    /** Walka: 0..1 (płynnie), do kiedy trwa; przenosiny: przezroczystość przy dalekim skoku. */
    private static float combat, combatUntil, tpAlpha = 1;
    private static boolean tpSnap;

    private Lyrics3D() {
    }

    public static void register() {
        WorldRenderEvents.AFTER_ENTITIES.register(Lyrics3D::render);
        String demo = System.getProperty("nyx.lyricsDemo");
        if (demo != null) NowPlaying.demo(demo);
    }

    /** Aktualny czas utworu użyty przez tekst (z korektą synchronizacji). */
    public static double clock() {
        return clock;
    }

    public static Lyrics.Line currentLine() {
        List<Lyrics.Line> l = Lyrics.lines();
        return cur >= 0 && cur < l.size() ? l.get(cur) : null;
    }

    private static void render(WorldRenderContext ctx) {
        Minecraft mc = Minecraft.getInstance();
        MenuConfig c = MenuConfig.get();
        long now = System.nanoTime();
        dt = lastNs == 0 ? 1 / 60f : Math.min(0.1f, (now - lastNs) / 1e9f);
        lastNs = now;
        time += dt;
        if (mc.level == null || mc.player == null) return;

        Lyrics.update();
        Lyrics.State st = Lyrics.state();
        boolean have = c.lyrics && NowPlaying.active && (st == Lyrics.State.SYNCED || st == Lyrics.State.PLAIN);
        // zmiana utworu – porównanie pól zamiast sklejania napisu w każdej klatce
        String ar = NowPlaying.artist, ti = NowPlaying.title;
        if (!java.util.Objects.equals(ar, trackArtist) || !java.util.Objects.equals(ti, trackTitle)) {
            trackArtist = ar;
            trackTitle = ti;
            shown.forEach(Lyrics3D::die);
            cur = Integer.MIN_VALUE;
            clock = -1;
        }
        vis = Draw.approach(vis, have && NowPlaying.playing && !mc.options.hideGui ? 1 : 0, 4, dt);

        // zegar utworu wygładzony (odczyt z Windows przychodzi co ~0,5 s)
        double target = NowPlaying.position() + c.lyOffset / 1000.0;
        // nigdy nie cofa się przez szum odczytu – tylko zwalnia; skacze wyłącznie przy przewinięciu (> 1,5 s)
        boolean seek = false;
        if (clock < 0 || Math.abs(target - clock) > 1.5) {
            seek = clock >= 0;
            clock = target;
        } else if (NowPlaying.playing) {
            double corr = (target - clock) * Math.min(1, dt * 0.8);
            clock += dt + Math.max(-dt * 0.5, corr);
        }
        if (have) {
            int idx = Lyrics.index(clock);
            if (idx > cur || (seek && idx != cur) || cur == Integer.MIN_VALUE) {
                advance(idx, c, mc, idx < cur);
                cur = idx;
            }
        } else if (!c.lyrics) {
            shown.forEach(Lyrics3D::die);
        }
        shown.removeIf(s -> s.died >= 0 && time - s.died > 0.5f);
        comets.removeIf(k -> time - k[4] > k[5]);
        if (shown.isEmpty() && comets.isEmpty()) return;

        Camera cam = mc.gameRenderer.getMainCamera();
        Vec3 cp = cam.position();
        Vector3f fwd = new Vector3f(cam.forwardVector());
        boolean sky = c.lyAnchor == 2;

        // walka: oberwałeś albo uderzyłeś kogoś – tekst przygasa i ucieka wyżej, żeby nie zasłaniać celownika
        var pl = mc.player;
        if (pl.hurtTime > 0 || (pl.getLastHurtMob() != null && pl.tickCount - pl.getLastHurtMobTimestamp() < 10)) combatUntil = time + 4;
        combat = Draw.approach(combat, time < combatUntil ? 1 : 0, time < combatUntil ? 4 : 1.2f, dt);

        Vec3 base;
        float dist;
        if (sky) {
            // na niebie: jak niebo – stoi nad horyzontem, idzie tylko za obrotem głowy (z opóźnieniem), nie za ruchem
            dist = 24;
            float hl = (float) Math.sqrt(fwd.x * fwd.x + fwd.z * fwd.z);
            Vector3f h = hl > 0.01f ? new Vector3f(fwd.x / hl, 0, fwd.z / hl) : new Vector3f(0, 0, 1);
            if (skyDir == null) skyDir = new Vector3f(h);
            skyDir.lerp(h, 1 - (float) Math.exp(-dt * (2.2f - combat))).normalize();
            double elev = Math.toRadians(18 + c.lyHeight * 50 + combat * 8);
            base = cp.add(skyDir.x * Math.cos(elev) * dist, Math.sin(elev) * dist, skyDir.z * Math.cos(elev) * dist);
            center = pos = null;
            dir = null;
            tpAlpha = 1;
        } else {
            dist = 2 + c.lyDistance * 28;
            float hOff = (c.lyHeight - 0.5f) * 3 + combat * (1.2f + dist * 0.12f);
            skyDir = null;
            if (c.lyAnchor == 0) {
                // za kamerą: kierunek dogania wzrok z lekkim opóźnieniem – tekst „pływa” w przestrzeni; w walce wolniej i bez patrzenia w dół
                Vector3f want = new Vector3f(fwd);
                if (combat > 0) want.y = Math.max(want.y, -0.15f * combat);
                want.normalize();
                if (dir == null) dir = new Vector3f(want);
                dir.lerp(want, 1 - (float) Math.exp(-dt * (6 - 3.5f * combat))).normalize();
                base = cp.add(dir.x * dist, dir.y * dist + hOff, dir.z * dist);
                center = pos = null;
                tpAlpha = 1;
            } else {
                // w miejscu: gdy odejdziesz albo odwrócisz się na dłużej – tekst płynnie przelatuje przed ciebie
                if (center != null) {
                    Vec3 v = center.subtract(cp);
                    double len = v.length(), dot = len > 0 ? (v.x * fwd.x + v.y * fwd.y + v.z * fwd.z) / len : -1;
                    // w walce kręcisz się – nie przenoś tekstu za każdym obrotem, tylko gdy naprawdę odejdziesz
                    boolean lost = len > dist * 3 || dot < 0.3;
                    away = lost ? away + dt * (1 - 0.6f * combat) : 0;
                    if (away > 1.2f || len > dist * 5) {
                        center = null;
                        away = 0;
                    }
                }
                if (center == null) {
                    Vector3f f = new Vector3f(fwd);
                    f.y = Math.max(-0.35f, Math.min(0.6f, f.y));
                    f.normalize();
                    center = cp.add(f.x * dist, f.y * dist + hOff, f.z * dist);
                    // daleki skok (teleport, perła, inny wymiar) – zgaś, przeskocz, rozjaśnij; bliski – przeleć
                    if (pos != null && pos.distanceTo(center) > dist * 4) tpSnap = true;
                }
                if (pos == null) pos = center;
                if (tpSnap) {
                    tpAlpha = Draw.approach(tpAlpha, 0, 9, dt);
                    if (tpAlpha < 0.03f) {
                        pos = center;
                        tpSnap = false;
                    }
                } else {
                    tpAlpha = Draw.approach(tpAlpha, 1, 5, dt);
                    double k = 1 - Math.exp(-dt * 5.5);
                    pos = pos.add(center.subtract(pos).scale(k));
                }
                base = pos;
                dir = null;
            }
        }
        float alphaMul = tpAlpha * (1 - 0.5f * combat);

        PoseStack ps = ctx.matrices();
        SubmitNodeCollector q = ctx.commandQueue();
        float s = 0.06f * (0.5f + c.lySize * 1.5f) * dist / 4f * (sky ? 2.4f : 1);
        ps.pushPose();
        ps.translate(base.x - cp.x, base.y - cp.y, base.z - cp.z);
        ps.mulPose(cam.rotation());
        ps.scale(s, -s, s);
        Font font = mc.font;
        float v0 = vis;
        vis *= alphaMul;
        for (Shown sh : shown) drawLine(ps, q, font, sh, c, sky);
        comets(ps, q, font, c, sky);
        vis = v0;
        ps.popPose();
    }

    private static void die(Shown s) {
        if (s.died < 0) s.died = time;
    }

    /** Nowy wers: poprzednie idą w górę (historia), nadmiarowe znikają. */
    private static void advance(int idx, MenuConfig c, Minecraft mc, boolean back) {
        List<Lyrics.Line> lines = Lyrics.lines();
        Lyrics.Line ln = idx >= 0 && idx < lines.size() ? lines.get(idx) : null;
        boolean blank = ln == null || ln.blank();
        for (Shown s : shown) {
            if (s.died >= 0) continue;
            s.slot++;
            if (back || blank || s.slot > c.lyHistory) die(s);
        }
        if (blank) return;
        if (c.lyAnchor == 1 && center != null) {
            // w miejscu: nowy wers pojawia się tam, gdzie patrzysz, jeśli stary punkt zniknął z widoku
            Camera cam = mc.gameRenderer.getMainCamera();
            Vec3 v = center.subtract(cam.position());
            Vector3f f = new Vector3f(cam.forwardVector());
            double len = v.length();
            double dot = len > 0 ? (v.x * f.x + v.y * f.y + v.z * f.z) / len : -1;
            float dist = 2 + c.lyDistance * 28;
            if (combat < 0.5f && (dot < 0.6 || len > dist * 3 || len < dist * 0.4)) {
                center = null;
                pos = null;
                shown.forEach(Lyrics3D::die);
            }
        }
        shown.add(new Shown(ln, time, idx * 7919L + java.util.Objects.hash(trackArtist, trackTitle)));
    }

    // ── rysowanie ──

    private static Component word(String w, FontDescription f) {
        return Component.literal(w).withStyle(st -> st.withFont(f));
    }

    private static int lerpColor(int a, int b, float t) {
        int r = (int) (((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * t);
        int g = (int) (((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * t);
        int bl = (int) ((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
        return (r << 16) | (g << 8) | bl;
    }

    private static int argb(int rgb, float a) {
        return (Math.round(Math.max(0, Math.min(1, a)) * 255) << 24) | (rgb & 0xFFFFFF);
    }

    private static void drawLine(PoseStack ps, SubmitNodeCollector q, Font font, Shown sh, MenuConfig c, boolean sky) {
        float slot = sh.slotAnim.update(sh.slot, dt, 170, 20);
        float a = vis * (float) Math.pow(0.45, Math.max(0, slot));
        float scale = (float) Math.pow(0.78, Math.max(0, slot));
        float yOff = -Math.max(0, slot) * 15;
        float age = time - sh.born, enter = Math.min(1, age / 0.45f), e = Draw.ease(enter);
        float exit = sh.died < 0 ? 0 : Math.min(1, (time - sh.died) / 0.45f), glitch = 0;
        switch (c.lyEnter) {
            case 1 -> {
                a *= e;
                yOff += (1 - e) * 12;
            }
            case 2 -> {
                a *= e;
                scale *= 0.55f + 0.45f * Draw.back(enter);
            }
            case 3 -> {
            }
            default -> a *= e;
        }
        switch (c.lyExit) {
            case 1 -> yOff -= exit * 14;
            case 2 -> scale *= 1 - 0.45f * exit;
            case 3 -> glitch = exit;
            default -> {
            }
        }
        a *= 1 - Draw.ease(exit);
        if (a < 0.02f) return;

        FontDescription f = FONTS[Math.max(0, Math.min(FONTS.length - 1, c.lyFont))];
        String[] words = sh.line.words();
        float[] ww = new float[words.length];
        float space = font.width(word(" ", f));
        for (int i = 0; i < words.length; i++) ww[i] = font.width(word(words[i], f));
        // zawijanie długich wersów
        List<int[]> rows = new ArrayList<>();
        float maxW = 150, rw = 0;
        int start = 0;
        for (int i = 0; i < words.length; i++) {
            float add = (i > start ? space : 0) + ww[i];
            if (i > start && rw + add > maxW) {
                rows.add(new int[]{start, i});
                start = i;
                rw = ww[i];
            } else {
                rw += add;
            }
        }
        rows.add(new int[]{start, words.length});

        int total = Math.max(1, sh.line.text().length()), chars = 0;
        int typed = c.lyEnter == 3 ? Math.round(enter * total) : Integer.MAX_VALUE;
        boolean current = sh.slot == 0 && sh.died < 0;
        Font.DisplayMode mode = c.lyThrough || sky ? Font.DisplayMode.SEE_THROUGH : Font.DisplayMode.NORMAL;
        float lineH = 12;

        ps.pushPose();
        ps.translate(0, yOff, 0);
        ps.scale(scale, scale, scale);
        for (int r = 0; r < rows.size(); r++) {
            int[] row = rows.get(r);
            float w = 0;
            for (int i = row[0]; i < row[1]; i++) w += ww[i] + (i > row[0] ? space : 0);
            float x = -w / 2, y = (r - (rows.size() - 1) / 2f) * lineH;
            for (int i = row[0]; i < row[1]; i++) {
                String txt = words[i];
                if (chars >= typed) break;
                if (chars + txt.length() > typed) txt = txt.substring(0, typed - chars);
                float t = c.lyGradient ? (chars + txt.length() / 2f) / total : 0;
                int rgb = c.lyGradient ? lerpColor(c.lyColor, c.lyColor2, t) : c.lyColor & 0xFFFFFF;
                float wa = a, wsc = 1, wx = 0, wy = 0, wz = 0;
                double since = clock - sh.line.wordT()[i];
                if (c.lyMode == 1 && current) {
                    // karaoke: zaśpiewane słowa świecą, aktualne podskakuje
                    if (since < 0) wa *= 0.32f;
                    float bump = since >= 0 && since < 0.35 ? (float) Math.sin(Math.PI * since / 0.35) : 0;
                    wsc = 1 + 0.16f * bump;
                    wy = -2.5f * bump;
                } else if (c.lyMode == 2) {
                    // rozsypane: każde słowo w innym miejscu przestrzeni, lekko unosi się
                    long hs = mix(sh.seed * 31 + i);
                    wx = (unit(hs) * 2 - 1) * 40 - (x + ww[i] / 2) * 0.35f;
                    wy = (unit(hs >>> 21) * 2 - 1) * 20;
                    wz = (unit(hs >>> 42) * 2 - 1) * 50;
                    wx += (float) Math.sin(time * 0.7 + i * 1.3) * 2.5f;
                    wy += (float) Math.cos(time * 0.9 + i * 1.7) * 2f;
                    if (current) {
                        if (since < 0) wa = 0;
                        float p = (float) Math.min(1, Math.max(0, since / 0.4));
                        wa *= Draw.ease(p);
                        wsc = 0.3f + 0.7f * Draw.back(p);
                    }
                }
                if (glitch > 0) wx += (RND.nextFloat() - 0.5f) * 14 * glitch;
                if (wa > 0.02f) {
                    drawWord(ps, q, font, word(txt, f), x + wx, y + wy, wz, ww[i], wsc, rgb, wa, glitch, mode, c);
                }
                x += ww[i] + space;
                chars += words[i].length() + 1;
            }
        }
        ps.popPose();
    }

    private static void drawWord(PoseStack ps, SubmitNodeCollector q, Font font, Component comp, float x, float y, float z, float w,
                                 float sc, int rgb, float a, float glitch, Font.DisplayMode mode, MenuConfig c) {
        FormattedCharSequence seq = comp.getVisualOrderText();
        int light = LightTexture.FULL_BRIGHT;
        ps.pushPose();
        ps.translate(x + w / 2, y, z);
        ps.scale(sc, sc, sc);
        float tx = -w / 2, ty = -4.5f;
        if (c.lyGlow) {
            // poświata: kilka przesuniętych, prawie przezroczystych kopii
            for (int k = 0; k < 8; k++) {
                double ang = k * Math.PI / 4;
                for (float rad : new float[]{0.9f, 1.8f}) {
                    int col = argb(rgb, a * (rad < 1 ? 0.13f : 0.06f));
                    if ((col >>> 24) < 4) continue;
                    q.submitText(ps, tx + (float) Math.cos(ang) * rad, ty + (float) Math.sin(ang) * rad, seq, false, mode, light, col, 0, 0);
                }
            }
        }
        if (glitch > 0) {
            float sp = 1.5f + glitch * 4;
            q.submitText(ps, tx - sp, ty, seq, false, mode, light, argb(0xFF2D55, a * 0.6f), 0, 0);
            q.submitText(ps, tx + sp, ty, seq, false, mode, light, argb(0x2DE2FF, a * 0.6f), 0, 0);
        }
        int col = argb(rgb, a);
        if ((col >>> 24) >= 4) {
            int outline = c.lyOutline ? argb(0x000000, a) : 0;
            Font.DisplayMode m = mode == Font.DisplayMode.NORMAL && c.lyGlow ? Font.DisplayMode.POLYGON_OFFSET : mode;
            q.submitText(ps, tx, ty, seq, c.lyShadow && !c.lyOutline, m, light, col, 0, outline);
        }
        ps.popPose();
    }

    /** Komety: świecące kropki z ogonem przelatujące za tekstem. */
    private static void comets(PoseStack ps, SubmitNodeCollector q, Font font, MenuConfig c, boolean sky) {
        boolean any = shown.stream().anyMatch(s -> s.died < 0);
        if (c.lyComets && any && vis > 0.5f && time > nextComet) {
            float side = RND.nextBoolean() ? 1 : -1;
            comets.add(new float[]{side * (130 + RND.nextFloat() * 50), -45 + RND.nextFloat() * 25,
                    -side * (150 + RND.nextFloat() * 90), 25 + RND.nextFloat() * 25, time, 1.3f + RND.nextFloat() * 0.5f});
            nextComet = time + 0.9f + RND.nextFloat() * 1.6f;
        }
        Font.DisplayMode mode = c.lyThrough || sky ? Font.DisplayMode.SEE_THROUGH : Font.DisplayMode.NORMAL;
        FormattedCharSequence dot = word("•", Draw.REGULAR).getVisualOrderText();
        float dw = font.width(word("•", Draw.REGULAR));
        int rgb = c.lyColor & 0xFFFFFF;
        for (float[] k : comets) {
            float age = time - k[4], life = k[5];
            float fade = Math.min(1, age / 0.2f) * Math.min(1, (life - age) / 0.4f) * vis;
            for (int j = 0; j < 9; j++) {
                float tt = Math.max(0, age - j * 0.022f);
                float px = k[0] + k[2] * tt, py = k[1] + k[3] * tt;
                float size = (1 - j / 9f) * (j == 0 ? 1.25f : 0.9f);
                int col = argb(rgb, fade * (1 - j / 9f) * (j == 0 ? 1 : 0.6f));
                if ((col >>> 24) < 4) continue;
                ps.pushPose();
                ps.translate(px, py, 0);
                ps.scale(size, size, size);
                q.submitText(ps, -dw / 2, -4.5f, dot, false, mode, LightTexture.FULL_BRIGHT, col, 0, 0);
                ps.popPose();
            }
        }
    }
}
