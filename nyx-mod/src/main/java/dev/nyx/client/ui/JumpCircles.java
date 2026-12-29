package dev.nyx.client.ui;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.nyx.client.compat.W3;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiConsumer;

/** Kółka skoku: świecący znak na ziemi, który rośnie i gaśnie po wybiciu lub lądowaniu (czysto kosmetyczne). */
public final class JumpCircles {
    public static final String[] STYLES = {"glass", "ring", "wave", "orbit", "nova", "runes", "star", "hex", "swirl", "sakura", "hearts", "snow", "paw"};
    private static final int SIZE = 192, SEG = 32, CAP = 40;
    private static final double TAU = Math.PI * 2;
    private static final Map<String, Identifier> TEX = new HashMap<>();

    /** Jeden znak na ziemi. */
    record Circle(double x, double y, double z, long born, float turn, float scale) {
    }

    private static final class State {
        double x, y, z;
        boolean ground = true;
        int air;
        long seen;
    }

    private static final Deque<Circle> LIVE = new ArrayDeque<>();
    private static final Map<Integer, State> STATES = new HashMap<>();
    private static Object world;
    private static long ticks;

    private JumpCircles() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(JumpCircles::tick);
        W3.afterEntities(JumpCircles::render);
    }

    static float life(MenuConfig c) {
        return 0.4f + c.jcTime * 1.6f;
    }

    static float radius(MenuConfig c) {
        return 0.5f + c.jcSize * 2.5f;
    }

    // ── wykrywanie skoków ──

    private static void tick(Minecraft mc) {
        MenuConfig c = MenuConfig.get();
        if (!c.jumpCircles || mc.level == null || mc.player == null || world != mc.level) {
            world = mc.level;
            LIVE.clear();
            STATES.clear();
            if (!c.jumpCircles || mc.level == null || mc.player == null) return;
        }
        if (mc.isPaused()) return;
        ticks++;
        if (c.jcOthers) for (AbstractClientPlayer p : mc.level.players()) check(mc, c, p);
        else check(mc, c, mc.player);
        if (ticks % 40 == 0) STATES.values().removeIf(s -> ticks - s.seen > 40);
    }

    private static void check(Minecraft mc, MenuConfig c, AbstractClientPlayer p) {
        boolean self = p == mc.player;
        if (!self && p.distanceToSqr(mc.player) > 48 * 48) return;
        State s = STATES.computeIfAbsent(p.getId(), k -> new State());
        boolean fresh = s.seen == 0, ground = p.onGround();
        double dx = p.getX() - s.x, dy = p.getY() - s.y, dz = p.getZ() - s.z;
        boolean ok = !fresh && dx * dx + dy * dy + dz * dz < 9 && !p.isSpectator() && !p.isInvisible() && !p.getAbilities().flying && !p.isInWater()
                && !p.isInLava() && !p.onClimbable() && !p.isPassenger() && !p.isFallFlying();
        // wybicie: przed chwilą na ziemi, teraz w górę; samo odrzucenie po ciosie to nie skok
        if (ok && s.ground && !ground && dy > 0.1 && c.jcWhen != 1 && (p.hurtTime < 8 || self && mc.options.keyJump.isDown())) spawn(c, s.x, s.y, s.z, 1);
        else if (ok && !s.ground && ground && s.air >= 4 && c.jcWhen != 0) spawn(c, p.getX(), p.getY(), p.getZ(), Math.min(1.4f, 0.85f + s.air * 0.015f));
        s.air = ground ? 0 : s.air + 1;
        s.ground = ground;
        s.x = p.getX();
        s.y = p.getY();
        s.z = p.getZ();
        s.seen = ticks;
    }

    private static void spawn(MenuConfig c, double x, double y, double z, float scale) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        if (LIVE.size() >= CAP) LIVE.pollFirst();
        LIVE.add(new Circle(x, y, z, System.nanoTime(), r.nextFloat() * (float) TAU, scale));
        //#if MC >= 12111
        if (c.jcSparks) {
            for (int i = 0; i < 14; i++) {
                double a = TAU * (i + r.nextDouble()) / 14, cs = Math.cos(a), sn = Math.sin(a);
                float v = radius(c) * scale * (0.7f + r.nextFloat() * 0.6f);
                HitFx.emit(x + cs * 0.3, y + 0.08, z + sn * 0.3, (float) cs * v, 0.5f + r.nextFloat() * 0.9f, (float) sn * v, life(c) * (0.5f + r.nextFloat() * 0.4f),
                        0.05f + r.nextFloat() * 0.05f, color(c, (float) (a / TAU), 0), HitFx.SPARKLE, 1.2f);
            }
        }
        //#endif
    }

    // ── rysowanie ──

    private static void render(W3.Frame f) {
        if (LIVE.isEmpty()) return;
        MenuConfig c = MenuConfig.get();
        long now = System.nanoTime();
        float life = life(c);
        boolean glass = glassy(c) && GlassLook.ready();
        Vec3 cam = W3.pos(Minecraft.getInstance().gameRenderer.getMainCamera());
        int n = 0;
        for (Iterator<Circle> it = LIVE.iterator(); it.hasNext(); ) {
            Circle k = it.next();
            float age = (now - k.born()) / 1e9f / life;
            if (age >= 1) {
                it.remove();
                continue;
            }
            if (glass) continue;
            // każdy odrobinę wyżej: nakładające się kółka nie migoczą
            paint(k, c, age, (float) (k.x() - cam.x), (float) (k.y() - cam.y) + 0.02f + n++ % 10 * 0.0015f, (float) (k.z() - cam.z), f::light);
        }
    }

    /** Styl ze szkła rysuje się razem z kałużą, po całym świecie. */
    static boolean glassy(MenuConfig c) {
        return STYLES[Math.floorMod(c.jcStyle, STYLES.length)].equals("glass");
    }

    /** Szklane fale: gruby pierścień i cieńszy goniący go od środka. */
    static void glass(Vec3 cam, long now, java.util.List<Puddle.Shape> out) {
        MenuConfig c = MenuConfig.get();
        for (Circle k : LIVE) {
            float age = (now - k.born()) / 1e9f / life(c), x = (float) (k.x() - cam.x), y = (float) (k.y() - cam.y), z = (float) (k.z() - cam.z);
            for (int i = 1; i >= 0; i--) {
                float p = (age - i * 0.16f) / (1 - i * 0.16f);
                if (p <= 0 || p >= 1) continue;
                int tone = color(c, i * 0.5f, age * life(c));
                float r = radius(c) * k.scale() * grow(p) * (1 - i * 0.12f), t = (i == 0 ? 0.2f : 0.11f) * (0.5f + radius(c) * 0.35f) * (1 - p * 0.75f);
                out.add(new Puddle.Shape(x * x + y * y + z * z, vc -> Puddle.ring(vc, x, y + 0.02f, z, r, Math.min(t, r * 0.8f), tone, fade(p) * (0.6f + c.jcGlow * 0.4f), c.jcColorMode == 2 ? 1 : 0.35f)));
            }
        }
    }

    /** Warstwy jednego kółka w chwili age (0..1); out dostaje teksturę i rysowanie. */
    static void paint(Circle k, MenuConfig c, float age, float x, float y, float z, BiConsumer<Identifier, BiConsumer<PoseStack.Pose, VertexConsumer>> out) {
        String style = STYLES[Math.floorMod(c.jcStyle, STYLES.length)];
        float full = radius(c) * k.scale(), light = 0.55f + c.jcGlow * 0.75f, time = age * life(c);
        float spin = k.turn() + time * (c.jcSpin - 0.5f) * 7;
        int[] cols = new int[SEG + 1];
        for (int i = 0; i <= SEG; i++) cols[i] = color(c, i / (float) SEG, time);
        float r = full * grow(age), a = fade(age);
        out.accept(texture("glow"), (pose, vc) -> disc(vc, pose, x, y - 0.004f, z, r * 1.15f, 0, cols, a * light * 0.4f));
        if (style.equals("wave")) {
            // trzy fale jedna za drugą
            out.accept(texture(style), (pose, vc) -> {
                for (int i = 0; i < 3; i++) {
                    float p = (age - i * 0.14f) / 0.72f;
                    if (p > 0 && p < 1) disc(vc, pose, x, y, z, full * grow(p), 0, cols, fade(p) * light * (1 - i * 0.2f));
                }
            });
        } else out.accept(texture(style), (pose, vc) -> disc(vc, pose, x, y, z, r, spin, cols, a * light));
        if (c.jcWall) {
            float h = 0.95f * k.scale() * (float) Math.pow(1 - age, 1.6) * Math.min(1, age * 9);
            if (h > 0.01f) out.accept(texture("wall"), (pose, vc) -> wall(vc, pose, x, y, z, r * 0.88f, h, cols, a * light * 0.6f));
        }
    }

    private static float grow(float p) {
        float q = 1 - p;
        return 0.12f + 0.88f * (1 - q * q * q * q);
    }

    private static float fade(float p) {
        return Math.min(1, p * 14) * (1 - smooth(0.4f, 1, p));
    }

    /** Kolor na obwodzie (0..1); gradient i tęcza domykają się bez szwu. */
    static int color(MenuConfig c, float around, float time) {
        return switch (c.jcColorMode) {
            case 0 -> c.jcColor & 0xFFFFFF;
            case 2 -> java.awt.Color.HSBtoRGB(around + time * 0.35f, 0.7f, 1f) & 0xFFFFFF;
            default -> mix(c.jcColor, c.jcColor2, 0.5f + 0.5f * (float) Math.sin(around * TAU + time * 2.5f));
        };
    }

    private static int mix(int a, int b, float t) {
        int r = Math.round((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t), g = Math.round((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t),
                l = Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
        return r << 16 | g << 8 | l;
    }

    /** Jasność k: w 1.21.11 światło się dodaje (ciemniejszy kolor), w 1.21.4 decyduje przezroczystość. */
    private static int lit(int rgb, float k) {
        //#if MC >= 12111
        k = Math.max(0, Math.min(1.3f, k));
        return 0xFF000000 | Math.min(255, (int) ((rgb >> 16 & 255) * k)) << 16 | Math.min(255, (int) ((rgb >> 8 & 255) * k)) << 8 | Math.min(255, (int) ((rgb & 255) * k));
        //#else
        //$$ return Math.round(Math.max(0, Math.min(1, k)) * 255) << 24 | rgb;
        //#endif
    }

    /** Płaskie koło z teksturą; kolor zmienia się po obwodzie. */
    private static void disc(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, float r, float turn, int[] cols, float k) {
        if (k <= 0.004f) return;
        // tekstura jest kwadratowa, więc wielokąt musi objąć całe koło
        float e = r / (float) Math.cos(Math.PI / SEG);
        for (int i = 0; i < SEG; i++) {
            double a0 = TAU * i / SEG, a1 = TAU * (i + 1) / SEG;
            float c0 = (float) Math.cos(a0) * e, s0 = (float) Math.sin(a0) * e, c1 = (float) Math.cos(a1) * e, s1 = (float) Math.sin(a1) * e;
            int l0 = lit(cols[i], k), l1 = lit(cols[i + 1], k);
            float[][] q = {{0, 0, 0}, {c1, s1, 1}, {c0, s0, 0}, {0, 0, 0}};
            for (int n = 0; n < 4; n++) flat(vc, pose, x, y, z, q[n], r, turn, q[n][2] > 0 ? l1 : l0);
            //#if MC < 12111
            //$$ // tu strony tylne są pomijane: druga kolejność, żeby było widać też od spodu
            //$$ for (int n = 3; n >= 0; n--) flat(vc, pose, x, y, z, q[n], r, turn, q[n][2] > 0 ? l1 : l0);
            //#endif
        }
    }

    private static void flat(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, float[] p, float r, float turn, int col) {
        float cs = (float) Math.cos(turn), sn = (float) Math.sin(turn);
        vert(vc, pose, x + p[0], y, z + p[1], 0.5f + (p[0] * cs + p[1] * sn) / r * 0.5f, 0.5f + (p[1] * cs - p[0] * sn) / r * 0.5f, col);
    }

    /** Ścianka światła idąca w górę z obwodu. */
    private static void wall(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, float r, float h, int[] cols, float k) {
        for (int i = 0; i < SEG; i++) {
            double a0 = TAU * i / SEG, a1 = TAU * (i + 1) / SEG;
            float x0 = x + (float) Math.cos(a0) * r, z0 = z + (float) Math.sin(a0) * r, x1 = x + (float) Math.cos(a1) * r, z1 = z + (float) Math.sin(a1) * r;
            int l0 = lit(cols[i], k), l1 = lit(cols[i + 1], k);
            vert(vc, pose, x0, y, z0, 0.5f, 1, l0);
            vert(vc, pose, x1, y, z1, 0.5f, 1, l1);
            vert(vc, pose, x1, y + h, z1, 0.5f, 0, l1);
            vert(vc, pose, x0, y + h, z0, 0.5f, 0, l0);
            //#if MC < 12111
            //$$ vert(vc, pose, x0, y + h, z0, 0.5f, 0, l0);
            //$$ vert(vc, pose, x1, y + h, z1, 0.5f, 0, l1);
            //$$ vert(vc, pose, x1, y, z1, 0.5f, 1, l1);
            //$$ vert(vc, pose, x0, y, z0, 0.5f, 1, l0);
            //#endif
        }
    }

    private static void vert(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, float u, float v, int col) {
        vc.addVertex(pose, x, y, z).setColor(col).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
    }

    // ── wzory (liczone raz, przy pierwszym użyciu) ──

    /** Tekstura do kafelka w panelu; najwyżej jedna nowa na klatkę, żeby otwarcie strony nie przycięło. */
    private static long built;

    static Identifier preview(String style) {
        Identifier id = TEX.get(style);
        if (id != null) return id;
        long now = System.nanoTime();
        if (now - built < 12_000_000L) return null;
        id = texture(style);
        built = System.nanoTime();
        return id;
    }

    static Identifier texture(String style) {
        Identifier id = TEX.get(style);
        if (id != null) return id;
        id = Identifier.fromNamespaceAndPath("nyx", "fx_jump_" + style);
        NativeImage img = new NativeImage(SIZE, SIZE, false);
        for (int py = 0; py < SIZE; py++) {
            for (int px = 0; px < SIZE; px++) {
                double x = (px + 0.5) / SIZE * 2 - 1, y = (py + 0.5) / SIZE * 2 - 1, r = Math.sqrt(x * x + y * y);
                double l = switch (style) {
                    case "wall" -> Math.pow((py + 0.5) / SIZE, 2.2);
                    case "glow" -> Math.pow(Math.max(0, 1 - r), 1.3) * 0.7 + ring(r - 0.8, 0.1) * 0.5 * (1 - smooth(0.85f, 1, (float) r));
                    default -> r >= 1 ? 0 : shape(style, x, y, r, Math.atan2(y, x)) * (1 - smooth(0.93f, 1, (float) r));
                };
                int b = (int) Math.round(Math.max(0, Math.min(1, l)) * 255);
                //#if MC >= 12111
                img.setPixel(px, py, b << 24 | b << 16 | b << 8 | b);
                //#else
                //$$ img.setPixel(px, py, b << 24 | 0xFFFFFF);
                //#endif
            }
        }
        Minecraft.getInstance().getTextureManager().register(id, Textures.linear("nyx jump " + style, img));
        TEX.put(style, id);
        return id;
    }

    /** Linia o grubości w z miękką poświatą; d = odległość od niej. */
    private static double ring(double d, double w) {
        double q = d / w, h = d / (w * 4.5);
        return Math.exp(-q * q) + 0.28 * Math.exp(-h * h);
    }

    private static double segment(double x, double y, double ax, double ay, double bx, double by) {
        double dx = bx - ax, dy = by - ay, t = Math.max(0, Math.min(1, ((x - ax) * dx + (y - ay) * dy) / (dx * dx + dy * dy)));
        return Math.hypot(x - ax - dx * t, y - ay - dy * t);
    }

    /** Kąt względem najbliższego z n równych ramion. */
    private static double fold(double a, int n) {
        double s = TAU / n;
        return a - Math.round(a / s) * s;
    }

    /** Odległość od boku wielokąta foremnego (n boków, promień wpisany in). */
    private static double polygon(double r, double a, int n, double in) {
        return r * Math.cos(fold(a, n)) - in;
    }

    private static double fill(double inside, double soft) {
        return smooth(0, 1, (float) (inside / soft));
    }

    private static double shape(String style, double x, double y, double r, double a) {
        switch (style) {
            case "glass":
                return ring(r - 0.8, 0.03) * 0.5 + ring(r - 0.68, 0.012) * 0.6 + ring(r - 0.91, 0.012) + (r > 0.66 && r < 0.92 ? 0.16 : 0) + ring(r - 0.4, 0.012) * 0.5;
            case "wave":
                return ring(r - 0.86, 0.028);
            case "orbit": {
                double dash = smooth(-0.15f, 0.15f, (float) (Math.cos(a * 14) + 0.35)), v = ring(r - 0.88, 0.016) + ring(r - 0.7, 0.024) * dash + ring(r - 0.36, 0.013) * 0.8;
                for (int i = 0; i < 3; i++) v += ring(Math.max(0, Math.hypot(x - Math.cos(TAU * i / 3) * 0.88, y - Math.sin(TAU * i / 3) * 0.88) - 0.035), 0.02);
                for (int i = 0; i < 2; i++) v += ring(Math.max(0, Math.hypot(x - Math.cos(Math.PI * i + 0.6) * 0.36, y - Math.sin(Math.PI * i + 0.6) * 0.36) - 0.03), 0.02);
                return v;
            }
            case "nova": {
                double v = ring(r - 0.5, 0.022) + ring(r - 0.42, 0.01) * 0.6;
                boolean big = Math.floorMod(Math.round(a / (TAU / 24)), 2) == 0;
                double end = big ? 0.94 : 0.76, side = Math.abs(Math.sin(fold(a, 24))) * r;
                if (r > 0.52 && r < end) v += ring(side, 0.02 * (1 - (r - 0.52) / (end - 0.52)) + 0.004) * (1 - Math.pow((r - 0.52) / (end - 0.52), 3));
                return v;
            }
            case "runes": {
                double v = ring(r - 0.9, 0.014) + ring(r - 0.72, 0.012) + ring(r - 0.34, 0.012) * 0.9;
                if (r < 0.74) v += ring(polygon(r, a + Math.PI / 2, 3, 0.355), 0.013) + ring(polygon(r, a - Math.PI / 2, 3, 0.355), 0.013);
                // znaki między pierścieniami
                int cell = Math.floorMod((int) Math.round(a / (TAU / 18)), 18);
                double u = fold(a, 18) * 0.81, w = r - 0.81;
                double[][] g = {{-.03, -.04, -.03, .04, -.03, .04, .03, -.04}, {0, -.045, 0, .045, -.03, 0, .03, .03}, {-.03, .04, 0, -.04, 0, -.04, .03, .04},
                        {-.03, -.04, .03, -.04, 0, -.04, 0, .045}, {-.03, -.04, .03, .04, -.03, .04, .03, -.04}};
                double[] q = g[cell * 7 % 5];
                return v + ring(Math.min(segment(u, w, q[0], q[1], q[2], q[3]), segment(u, w, q[4], q[5], q[6], q[7])), 0.009);
            }
            case "star": {
                double v = ring(r - 0.88, 0.018) + ring(r - 0.8, 0.009) * 0.7, best = 9;
                for (int i = 0; i < 5; i++) {
                    double p = TAU * i / 5 - Math.PI / 2, q = p + TAU * 2 / 5;
                    best = Math.min(best, segment(x, y, Math.cos(p) * 0.8, Math.sin(p) * 0.8, Math.cos(q) * 0.8, Math.sin(q) * 0.8));
                }
                return v + ring(best, 0.016);
            }
            case "hex": {
                double v = ring(polygon(r, a, 6, 0.78), 0.018) + ring(polygon(r, a, 6, 0.6), 0.012) * smooth(-0.1f, 0.2f, (float) Math.cos(a * 18)) + ring(polygon(r, a, 6, 0.26), 0.014);
                double corner = fold(a + Math.PI / 6, 6);
                if (r > 0.3 && r < 0.9) v += ring(Math.abs(Math.sin(corner)) * r, 0.009) * 0.75;
                return v;
            }
            case "swirl": {
                double s = Math.pow(0.5 + 0.5 * Math.cos(a * 4 - r * 9), 5) * smooth(0.08f, 0.35f, (float) r) * (1 - smooth(0.6f, 0.92f, (float) r));
                return s + ring(r - 0.88, 0.016) * 0.8;
            }
            case "sakura": {
                double q = fold(a - Math.PI / 2, 5), t = Math.abs(q) / (Math.PI / 5), edge = 0.84 * Math.pow(Math.max(0, 1 - Math.pow(t, 2.6)), 0.42) - 0.12 * Math.max(0, 1 - t * 7), d = r - edge;
                double v = ring(d * 0.75, 0.018) + (d < 0 ? 0.2 + 0.25 * r : 0);
                // pręciki
                double st = fold(a - Math.PI / 2, 10);
                if (r < 0.3) v += ring(Math.abs(Math.sin(st)) * r, 0.008) * smooth(0.05f, 0.12f, (float) r);
                return v + ring(Math.max(0, Math.hypot(r * Math.cos(st) - 0.31, r * Math.sin(st)) - 0.012), 0.012);
            }
            case "hearts": {
                double q = fold(a, 8), lx = r * Math.sin(q) / 0.165, ly = (r * Math.cos(q) - 0.69) / 0.165, b = lx * lx + ly * ly - 1, h = b * b * b - lx * lx * ly * ly * ly;
                return fill(-h, 0.05) * 0.95 + 0.16 * Math.exp(-Math.pow(Math.max(0, Math.hypot(lx, ly) - 1), 2) * 5) + ring(r - 0.42, 0.014) + ring(r - 0.93, 0.01) * 0.7;
            }
            case "snow": {
                double q = Math.abs(fold(a, 6)), lx = r * Math.cos(q), ly = r * Math.sin(q), d = segment(lx, ly, 0, 0, 0.88, 0);
                for (double[] b : new double[][]{{0.3, 0.13}, {0.5, 0.2}, {0.7, 0.13}}) d = Math.min(d, segment(lx, ly, b[0], 0, b[0] + b[1] * 0.6, b[1]));
                return ring(d, 0.018) + ring(polygon(r, a + Math.PI / 6, 6, 0.17), 0.012);
            }
            case "paw": {
                double v = 0;
                for (double[] p : new double[][]{{-0.5, -0.12, 0.14, 0.2}, {-0.19, -0.47, 0.145, 0.21}, {0.19, -0.47, 0.145, 0.21}, {0.5, -0.12, 0.14, 0.2}})
                    v = Math.max(v, 1 - smooth(0.8f, 1.1f, (float) Math.hypot((x - p[0]) / p[2], (y - p[1]) / p[3])));
                double pad = Math.hypot(x / (0.36 + 0.1 * (y - 0.2)), (y - 0.24 - 0.12 * Math.abs(x)) / 0.27);
                return Math.max(v, 1 - smooth(0.85f, 1.08f, (float) pad)) * 0.9 + ring(r - 0.9, 0.013);
            }
            default:
                return ring(r - 0.86, 0.026) + (r < 0.86 ? smooth(0.25f, 0.86f, (float) r) * 0.3 : 0);
        }
    }

    private static float smooth(float e0, float e1, float x) {
        float t = Math.max(0, Math.min(1, (x - e0) / (e1 - e0)));
        return t * t * (3 - 2 * t);
    }
}
