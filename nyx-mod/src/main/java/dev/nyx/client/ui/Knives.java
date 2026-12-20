package dev.nyx.client.ui;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Noże Nyx (kosmetyka, tylko u ciebie): miecz w pierwszej osobie wygląda jak nóż w stylu CS – 6 modeli 3D, skórki,
 * animacja wyjęcia, inspekcja (klawisz), kręcenie (przytrzymanie) i dźwięki.
 */
public final class Knives {
    public static final String[] MODELS = {"karambit", "butterfly", "bayonet", "flip", "bowie", "stiletto", "tanto", "kukri", "gut"};
    public static final String[] SKINS = {"steel", "fade", "doppler", "tiger", "marble", "gold", "crimson", "ocean", "night", "nyx", "custom"};
    public static final int[] KEYS = {GLFW.GLFW_KEY_V, GLFW.GLFW_KEY_G, GLFW.GLFW_KEY_Y, GLFW.GLFW_KEY_R};
    public static final String[] KEY_NAMES = {"V", "G", "Y", "R"};

    /** Model: część stała (rękojeść), ruchoma (głownia – obraca się wokół osi), druga rękojeść motylka. */
    static final class Model {
        final Mesh3D fixed = new Mesh3D(), moving = new Mesh3D(), handleB = new Mesh3D();
        float pivotX, pivotY, spinX = -0.16f, spinY;
        float handleZ;
    }

    private static final Model[] CACHE = new Model[MODELS.length];
    private static final Mesh3D.Tex[] SKIN_TEX = new Mesh3D.Tex[SKINS.length];
    private static int customKey;
    private static Identifier white;

    // stan animacji (sekundy)
    private static float equipT = 9, inspectT = 9, spin, spinVel;
    private static boolean spinning, keySpun;
    /** Po złapaniu noża: krótkie „bujnięcie” (sekundy od złapania). */
    private static float catchT = 9;
    /** Podgląd kręcenia w panelu (do tej chwili, ms). */
    private static long demoUntil;
    private static int spinCount;
    private static long lastNs;
    private static int lastSlot = -1;
    private static ItemStack lastStack = ItemStack.EMPTY;
    private static long keyDownAt = -1;
    private static boolean wasSwinging;
    private static float prevEquip = 9, prevInspect = 9;

    private Knives() {
    }

    static MenuConfig c() {
        return MenuConfig.get();
    }

    /** Noże są jeszcze w przygotowaniu – w panelu karta „Wkrótce”, w grze wyłączone. */
    public static final boolean SOON = false;

    public static boolean isKnife(ItemStack s) {
        return !SOON && c().knives && !s.isEmpty() && s.is(ItemTags.SWORDS);
    }

    // ── modele ──

    static Model model(int i) {
        i = Math.max(0, Math.min(MODELS.length - 1, i));
        if (CACHE[i] == null) CACHE[i] = build(i);
        return CACHE[i];
    }

    private static float pw(float a, float b) {
        return (float) Math.pow(Math.max(0, a), b);
    }

    private static float sm(float t, float a, float b) {
        return Math.max(0, Math.min(1, (t - a) / (b - a)));
    }

    /** Rękojeść wzdłuż -X: od x0 do x1, opcjonalne ugięcie w dół. */
    private static void handle(Mesh3D m, float x0, float x1, float bendY, float h, float bulge, float d, int sides) {
        int n = 8;
        float[] cx = new float[n], cy = new float[n], hh = new float[n], dd = new float[n];
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f);
            cx[i] = x0 + (x1 - x0) * t;
            cy[i] = -bendY * t * t;
            hh[i] = h + bulge * (float) Math.sin(Math.PI * t);
            dd[i] = d + bulge * 0.5f * (float) Math.sin(Math.PI * t);
        }
        m.tube(cx, cy, hh, dd, sides, false, 0.5f, 0.75f, -1);
    }

    private static Model build(int i) {
        Model m = new Model();
        int W = -1;
        switch (i) {
            case 0 -> { // karambit: wygięta „szpona” i pierścień
                m.moving.blade(new B(t -> 0.02f + 0.42f * t, t -> 0.034f * (1 - pw(t, 2.2f)) + 0.004f, t -> -0.046f * pw(1 - t, 0.8f) + 0.004f * t,
                        t -> 0.011f * (1 - 0.75f * t)), 20, 0.5f, 2.9f, 0, 0.5f, W);
                m.fixed.box(-0.016f, 0.022f, -0.004f, 0.05f, 0.021f, 0.75f, 1f, W);
                handle(m.fixed, 0, -0.30f, 0.07f, 0.038f, 0.004f, 0.019f, 8);
                int n = 22;
                float[] cx = new float[n], cy = new float[n], h = new float[n], d = new float[n];
                for (int k = 0; k < n; k++) {
                    double a = k * 2 * Math.PI / n;
                    cx[k] = -0.365f + 0.056f * (float) Math.cos(a);
                    cy[k] = -0.085f + 0.056f * (float) Math.sin(a);
                    h[k] = 0.014f;
                    d[k] = 0.015f;
                }
                m.fixed.tube(cx, cy, h, d, 8, true, 0.75f, 1f, W);
                m.spinX = -0.365f;
                m.spinY = -0.085f;
            }
            case 1 -> { // motylek: głownia na osi i dwie rękojeści
                m.moving.blade(new B(t -> 0.03f + 0.47f * t, t -> (t < 0.72f ? 0.027f : 0.027f * (1 - pw((t - 0.72f) / 0.28f, 1.3f))) + 0.002f,
                        t -> -0.031f * (1 - pw(t, 5)) + 0.002f * pw(t, 5), t -> 0.009f * (1 - 0.6f * t)), 18, 0.45f, 0, 0, 0.5f, W);
                m.moving.box(-0.005f, 0.035f, 0, 0.03f, 0.009f, 0.75f, 1f, W);
                for (Mesh3D hm : new Mesh3D[]{m.fixed, m.handleB}) {
                    hm.tube(new float[]{0.02f, -0.40f}, new float[]{0, 0}, new float[]{0.033f, 0.033f}, new float[]{0.011f, 0.011f}, 4, false,
                            0.5f, 0.75f, W);
                    hm.box(0.0f, 0.03f, 0, 0.02f, 0.013f, 0.75f, 1f, W);
                    hm.box(-0.425f, -0.395f, 0, 0.03f, 0.013f, 0.75f, 1f, W);
                }
                m.pivotX = 0.012f;
                m.handleZ = 0.021f;
                m.spinX = -0.18f;
            }
            case 2 -> { // bagnet M9
                m.moving.blade(new B(t -> 0.035f + 0.5f * t, t -> t < 0.62f ? 0.036f : 0.036f - 0.03f * pw((t - 0.62f) / 0.38f, 1.4f),
                        t -> t < 0.6f ? -0.04f : -0.04f + 0.046f * pw((t - 0.6f) / 0.4f, 1.8f), t -> 0.013f * (1 - 0.5f * t)), 20, 0.4f, 0, 0, 0.5f, W);
                m.fixed.box(0, 0.035f, -0.005f, 0.075f, 0.02f, 0.75f, 1f, W);
                handle(m.fixed, 0, -0.32f, 0, 0.034f, 0.006f, 0.027f, 8);
                m.fixed.box(-0.355f, -0.315f, 0, 0.04f, 0.03f, 0.75f, 1f, W);
            }
            case 3 -> { // nóż składany
                m.moving.blade(new B(t -> 0.02f + 0.4f * t, t -> 0.026f - 0.03f * pw(t, 2.5f), t -> -0.026f * (1 - pw(t, 1.6f)) - 0.004f * pw(t, 1.6f),
                        t -> 0.009f * (1 - 0.5f * t)), 18, 0.5f, 0, 0, 0.5f, W);
                m.fixed.box(-0.016f, 0.016f, 0, 0.025f, 0.015f, 0.75f, 1f, W);
                handle(m.fixed, -0.005f, -0.37f, 0.01f, 0.031f, 0.003f, 0.016f, 8);
            }
            case 4 -> { // bowie
                m.moving.blade(new B(t -> 0.035f + 0.58f * t, t -> t < 0.55f ? 0.046f : 0.046f - 0.044f * pw((t - 0.55f) / 0.45f, 0.8f),
                        t -> -0.05f * (1 - pw(t, 3)) + 0.002f * pw(t, 3), t -> 0.016f * (1 - 0.55f * t)), 22, 0.35f, 0, 0, 0.5f, W);
                m.fixed.box(0, 0.03f, -0.004f, 0.085f, 0.022f, 0.75f, 1f, W);
                handle(m.fixed, 0, -0.33f, 0.012f, 0.04f, 0.005f, 0.026f, 8);
                m.fixed.box(-0.365f, -0.325f, -0.013f, 0.047f, 0.03f, 0.75f, 1f, W);
            }
            case 6 -> { // tanto: prosty grzbiet i ścięty czubek
                m.moving.blade(new B(t -> 0.03f + 0.48f * t, t -> t < 0.84f ? 0.03f : 0.03f - 0.012f * (t - 0.84f) / 0.16f,
                        t -> t < 0.76f ? -0.03f : -0.03f + 0.048f * pw((t - 0.76f) / 0.24f, 0.9f), t -> 0.013f * (1 - 0.45f * t)), 20, 0.45f, 0, 0, 0.5f, W);
                m.fixed.box(0, 0.03f, 0, 0.068f, 0.02f, 0.75f, 1f, W);
                handle(m.fixed, 0, -0.31f, 0, 0.032f, 0.004f, 0.022f, 6);
                m.fixed.box(-0.33f, -0.305f, 0, 0.036f, 0.025f, 0.75f, 1f, W);
            }
            case 7 -> { // kukri: ostrze wygięte do przodu
                m.moving.blade(new B(t -> 0.03f + 0.5f * t, t -> -0.06f * t * t + (0.012f + 0.03f * t) * (1 - pw(t, 6)) + 0.002f,
                        t -> -0.06f * t * t - (0.02f + 0.03f * (float) Math.sin(Math.PI * t * 0.8f)) * (1 - pw(t, 5)) - 0.001f,
                        t -> 0.014f * (1 - 0.55f * t)), 22, 0.35f, 0, 0, 0.5f, W);
                m.fixed.box(0, 0.03f, -0.002f, 0.06f, 0.022f, 0.75f, 1f, W);
                handle(m.fixed, 0, -0.3f, -0.02f, 0.036f, 0.008f, 0.024f, 8);
                m.fixed.box(-0.33f, -0.29f, 0.02f, 0.05f, 0.028f, 0.75f, 1f, W);
            }
            case 8 -> { // nóż z hakiem: szeroki, z wycięciem na grzbiecie
                m.moving.blade(new B(t -> 0.035f + 0.5f * t, t -> {
                    float sp = 0.036f - 0.017f * Math.max(0, 1 - Math.abs(t - 0.55f) / 0.08f);
                    return t > 0.72f ? sp - 0.032f * pw((t - 0.72f) / 0.28f, 1.4f) : sp;
                }, t -> -0.034f * (1 - pw(t, 3)) + 0.004f * pw(t, 3), t -> 0.013f * (1 - 0.5f * t)), 24, 0.4f, 0, 0, 0.5f, W);
                m.fixed.box(0, 0.035f, -0.004f, 0.078f, 0.02f, 0.75f, 1f, W);
                handle(m.fixed, 0, -0.32f, 0.008f, 0.035f, 0.006f, 0.026f, 8);
                m.fixed.box(-0.35f, -0.315f, -0.004f, 0.04f, 0.028f, 0.75f, 1f, W);
            }
            default -> { // stiletto (sprężynowy)
                m.moving.blade(new B(t -> 0.02f + 0.52f * t, t -> 0.021f * (1 - pw(t, 1.6f)), t -> -0.021f * (1 - pw(t, 1.6f)),
                        t -> 0.010f * (1 - 0.7f * t)), 18, 0.5f, 0, 0, 0.5f, W);
                m.fixed.box(-0.02f, 0.02f, 0, 0.026f, 0.016f, 0.75f, 1f, W);
                handle(m.fixed, -0.02f, -0.36f, 0, 0.026f, 0.002f, 0.015f, 8);
                m.fixed.box(-0.385f, -0.355f, 0, 0.027f, 0.016f, 0.75f, 1f, W);
            }
        }
        return m;
    }

    /** Profil głowni z lambd. */
    private record B(F x, F s, F e, F h) implements Mesh3D.Blade {
        interface F {
            float f(float t);
        }

        public float x(float t) {
            return x.f(t);
        }

        public float spine(float t) {
            return s.f(t);
        }

        public float edge(float t) {
            return e.f(t);
        }

        public float half(float t) {
            return h.f(t);
        }
    }

    // ── skórki ──

    static Mesh3D.Tex skin(int i) {
        i = Math.max(0, Math.min(SKINS.length - 1, i));
        MenuConfig c = c();
        if (i == SKINS.length - 1) {
            int key = c.knColor * 31 + c.knColor2;
            if (SKIN_TEX[i] != null && key != customKey) {
                SKIN_TEX[i].release();
                SKIN_TEX[i] = null;
            }
            customKey = key;
        }
        if (SKIN_TEX[i] == null) {
            final int s = i, c1 = c.knColor, c2 = c.knColor2;
            SKIN_TEX[i] = Mesh3D.texture("knife_" + SKINS[i] + (i == SKINS.length - 1 ? "_" + Integer.toHexString(customKey) : ""), 256, 64,
                    (u, v) -> paint(s, u, v, c1, c2));
        }
        return SKIN_TEX[i];
    }

    /** Kolor głowni w punkcie (bu wzdłuż 0..1, bv grzbiet→ostrze 0..1). */
    static int blade(int s, float bu, float bv, int c1, int c2) {
        float n = Mesh3D.fbm(bu * 6, bv * 3, 64, 4);
        return switch (s) {
            case 0 -> Mesh3D.rgb(0.62f + 0.1f * Mesh3D.fbm(bu * 2, bv * 48, 64, 3), 0.65f + 0.1f * Mesh3D.fbm(bu * 2, bv * 48, 64, 3), 0.7f + 0.1f * n);
            case 1 -> {
                float t = Math.min(1, bu * 0.95f + bv * 0.25f);
                yield t < 0.5f ? Mesh3D.lerp(0xFFE27A, 0xFF5FA8, t * 2) : Mesh3D.lerp(0xFF5FA8, 0x7B5CFF, (t - 0.5f) * 2);
            }
            case 2 -> {
                float k = Mesh3D.fbm(bu * 4 + 3, bv * 2, 64, 5);
                int col = k < 0.5f ? Mesh3D.lerp(0x120A35, 0x6D28D9, k * 2) : Mesh3D.lerp(0x6D28D9, 0xEC4899, (k - 0.5f) * 2);
                yield Mesh3D.hash((int) (bu * 256), (int) (bv * 64)) > 0.992f ? 0xFFFFFFFF : col;
            }
            case 3 -> Math.sin(bu * 34 + n * 7 + bv * 3) > 0.45 ? Mesh3D.rgb(0.1f, 0.06f, 0.03f) : Mesh3D.lerp(0xF2A33A, 0xC2410C, n);
            case 4 -> {
                float vein = Math.abs((float) Math.sin(bu * 9 + Mesh3D.fbm(bu * 5, bv * 5, 64, 5) * 7));
                yield vein < 0.07f ? 0xFF4B4B55 : Mesh3D.lerp(0xF1F1F4, 0xC9CAD2, n);
            }
            case 5 -> Mesh3D.lerp(0xFFE08A, 0xB8860B, bv * 0.8f + 0.2f * Mesh3D.fbm(bu * 2, bv * 40, 64, 3));
            case 6 -> {
                float dx = (bu - 0.3f) * 2.4f, dy = bv - 0.5f, r = (float) Math.sqrt(dx * dx + dy * dy), ang = (float) Math.atan2(dy, dx);
                float ring = r * 9 % 1, spoke = (float) ((ang / (2 * Math.PI) * 10 % 1 + 1) % 1);
                yield ring < 0.06f || spoke < 0.035f ? 0xFF0E0506 : Mesh3D.lerp(0xB91C1C, 0x6B0A0F, n);
            }
            case 7 -> Mesh3D.lerp(0x22D3EE, 0x1E3A8A, 0.5f + 0.5f * (float) Math.sin(bu * 18 + bv * 6 + n * 5));
            case 8 -> Mesh3D.lerp(0x2A2D36, 0x16181D, n);
            case 9 -> {
                int col = Mesh3D.lerp(0xC084FC, 0x22D3EE, bu);
                yield Mesh3D.hash((int) (bu * 256) + 7, (int) (bv * 64)) > 0.993f ? 0xFFFFFFFF : col;
            }
            default -> Mesh3D.lerp(c1, c2, bu);
        };
    }

    private static int paint(int s, float u, float v, int c1, int c2) {
        if (u < 0.5f) {
            float bu = u / 0.5f;
            int col = blade(s, bu, v, c1, c2);
            if (v > 0.82f) col = Mesh3D.lerp(col, 0xF4F6FA, (v - 0.82f) / 0.18f * 0.75f); // wypolerowane ostrze
            if (v < 0.04f) col = Mesh3D.shade(col, 0.8f);
            return col;
        }
        if (u < 0.75f) {
            float hu = (u - 0.5f) / 0.25f;
            int base = s == 0 || s == 1 || s == 2 || s == 8 ? 0x1A1B20 : Mesh3D.shade(blade(s, 0.4f, 0.5f, c1, c2), 0.45f) & 0xFFFFFF;
            int col = Mesh3D.lerp(base, 0x000000, (hu * 16 % 1) < 0.18f ? 0.45f : 0);
            return Mesh3D.lerp(col, 0xFFFFFF, 0.05f * Mesh3D.fbm(hu * 8, v * 8, 64, 3));
        }
        boolean gold = s == 5;
        return Mesh3D.lerp(gold ? 0xFFE08A : 0xD5D9E0, gold ? 0x9A6B05 : 0x6B7280, v);
    }

    // ── stan: wyjęcie, klawisz, machnięcie ──

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        MenuConfig c = c();
        if (SOON || !c.knives || mc.player == null) {
            spinning = false;
            return;
        }
        ItemStack held = mc.player.getMainHandItem();
        boolean knife = isKnife(held);
        // machnięcie
        boolean sw = mc.player.swinging;
        if (knife && sw && !wasSwinging) {
            inspectT = 9;
            if (c.knSound) Sfx.play(Sfx.SLASH, c.knVolume * 0.8f);
        }
        wasSwinging = sw;
        // klawisz: krótko = inspekcja, przytrzymanie = kręcenie; prawy przycisk myszy (przytrzymany) = kręcenie
        boolean game = knife && mc.screen == null && mc.getWindow() != null;
        long win = game ? mc.getWindow().handle() : 0;
        boolean down = game && GLFW.glfwGetKey(win, KEYS[Math.max(0, Math.min(KEYS.length - 1, c.knKey))]) == GLFW.GLFW_PRESS;
        boolean rmb = game && c.knRightSpin && GLFW.glfwGetMouseButton(win, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
        long now = System.currentTimeMillis();
        if (down && keyDownAt < 0) keyDownAt = now;
        if (down && now - keyDownAt > 220) keySpun = true;
        if (!down && keyDownAt >= 0) {
            if (!keySpun) inspect();
            keySpun = false;
            keyDownAt = -1;
        }
        boolean was = spinning;
        spinning = (down && keySpun) || rmb;
        if (spinning && !was && c.knSound) Sfx.play(Sfx.TICK, c.knVolume * 0.7f);
    }

    /** Podgląd kręcenia w panelu. */
    public static void demoSpin() {
        demoUntil = System.currentTimeMillis() + 1600;
        inspectT = 9;
    }

    public static void inspect() {
        inspectT = 0;
        prevInspect = 0;
    }

    /** Podgląd w panelu: wyjęcie. */
    public static void previewEquip() {
        equipT = 0;
        prevEquip = 0;
    }

    private static float ease(float t) {
        t = Math.max(0, Math.min(1, t));
        return t < 0.5f ? 4 * t * t * t : 1 - (float) Math.pow(-2 * t + 2, 3) / 2;
    }

    static float equipDur(int model) {
        return model == 1 ? 1.0f : 0.6f;
    }

    static float inspectDur(int model) {
        return model == 1 ? 2.8f : 2.6f;
    }

    /** Dźwięki animacji w chwilach (sekundy). */
    private static void sounds(float prev, float cur, float[] at, int[] ids) {
        MenuConfig c = c();
        if (!c.knSound) return;
        for (int i = 0; i < at.length; i++) if (prev < at[i] && cur >= at[i]) Sfx.play(ids[i], c.knVolume);
    }

    private static void advance(int model) {
        long now = System.nanoTime();
        float dt = lastNs == 0 ? 0 : Math.min(0.1f, (now - lastNs) / 1e9f);
        lastNs = now;
        equipT += dt;
        inspectT += dt;
        catchT += dt;
        MenuConfig c = c();
        boolean spinNow = spinning || System.currentTimeMillis() < demoUntil;
        // kręcenie: rozpędza się, po puszczeniu dokręca do pełnego obrotu i nóż zostaje „złapany”
        float target = 360 * (1.4f + c.knSpin * 2.6f);
        if (spinNow) spinVel = Math.min(target, spinVel + target * dt * 3);
        if (spinVel > 0) {
            float before = spin;
            spin += spinVel * dt;
            float sp = spinVel / target;
            float step = model == 1 ? 180 : 360;
            if ((int) (before / step) != (int) (spin / step) && c.knSound) {
                spinCount++;
                float pitch = 0.82f + 0.36f * sp + (float) Math.random() * 0.06f;
                if (model == 1) Sfx.play(Sfx.CLACK, c.knVolume * (0.45f + 0.3f * sp), pitch);
                else Sfx.play(spinCount % 3 == 0 ? Sfx.WHOOSH : Sfx.SPIN, c.knVolume * (0.35f + 0.35f * sp), pitch);
            }
            if (!spinNow && (int) (before / 360) != (int) (spin / 360)) {
                spin = 0;
                spinVel = 0;
                catchT = 0;
                if (c.knSound) Sfx.play(Sfx.CATCH, c.knVolume * 0.8f);
            }
        }
        if (spinNow) inspectT = 9;
        switch (model) {
            case 1 -> {
                sounds(prevEquip, equipT, new float[]{0, 0.5f, 0.9f}, new int[]{Sfx.TICK, Sfx.CLACK, Sfx.CLACK});
                sounds(prevInspect, inspectT, new float[]{0.6f, 1.0f, 1.9f, 2.3f}, new int[]{Sfx.CLACK, Sfx.CLACK, Sfx.CLACK, Sfx.CLACK});
            }
            case 3, 5 -> {
                sounds(prevEquip, equipT, new float[]{0, 0.22f}, new int[]{Sfx.TICK, Sfx.FLIP});
                sounds(prevInspect, inspectT, new float[]{0.1f, 2.05f, 2.45f}, new int[]{Sfx.TICK, Sfx.WHOOSH, Sfx.FLIP});
            }
            default -> {
                sounds(prevEquip, equipT, new float[]{0}, new int[]{model == 6 || model == 8 ? Sfx.SHING : Sfx.DEPLOY});
                sounds(prevInspect, inspectT, new float[]{0.1f, 0.5f, 2.0f, 2.45f}, new int[]{Sfx.TICK, Sfx.WHOOSH, Sfx.WHOOSH, Sfx.RING});
            }
        }
        prevEquip = equipT;
        prevInspect = inspectT;
    }

    /** Pozy części: [0] cały nóż, [1] głownia względem rękojeści, [2] druga rękojeść (motylek). */
    private static void pose(int model, Model m, Matrix4f all, Matrix4f moving, Matrix4f hb) {
        all.identity();
        moving.identity();
        hb.identity();
        float e = ease(equipT / equipDur(model));
        float it = inspectT, D = inspectDur(model);
        // wyjęcie: nóż wjeżdża od dołu z obrotem
        if (e < 1) {
            all.translate(0, -0.22f * (1 - e), 0.05f * (1 - e));
            all.rotateAround(Axis.ZP.rotationDegrees(-70 * (1 - e)), m.spinX, m.spinY, 0);
        }
        float g = 0, b = 0, fold = 0;
        if (model == 1 && equipT < equipDur(1)) {
            g = 180 * (1 - ease(equipT / 0.5f));
            b = 180 * (1 - ease((equipT - 0.5f) / 0.4f));
        }
        if ((model == 3 || model == 5) && equipT < equipDur(model)) fold = 180 * (1 - ease(equipT / 0.24f));
        if (model == 0 && equipT < equipDur(0)) all.rotateAround(Axis.ZP.rotationDegrees(360 * ease(equipT / 0.6f)), m.spinX, m.spinY, 0);
        // inspekcja
        if (it < D) {
            float show = ease(it / 0.35f) * (1 - ease((it - (D - 0.4f)) / 0.4f));
            all.rotateAround(Axis.YP.rotationDegrees(-38 * show), -0.16f, 0, 0);
            all.rotateAround(Axis.ZP.rotationDegrees(12 * show), -0.16f, 0, 0);
            switch (model) {
                case 0 -> {
                    all.rotateAround(Axis.ZP.rotationDegrees(720 * ease(sm(it, 0.4f, 1.4f))), m.spinX, m.spinY, 0);
                    all.rotateAround(Axis.XP.rotationDegrees(360 * ease(sm(it, 1.5f, 2.3f))), 0, 0, 0);
                }
                case 1 -> {
                    b = 180 * ease(sm(it, 0.3f, 0.6f)) - 180 * ease(sm(it, 1.9f, 2.3f));
                    g = 180 * ease(sm(it, 0.6f, 1.0f)) - 180 * ease(sm(it, 1.5f, 1.9f));
                    all.rotateAround(Axis.ZP.rotationDegrees(360 * ease(sm(it, 1.0f, 1.5f))), m.pivotX, 0, 0);
                }
                default -> {
                    all.rotateAround(Axis.XP.rotationDegrees(180 * ease(sm(it, 0.45f, 1.2f)) + 180 * ease(sm(it, 1.3f, 1.95f))), 0, 0, 0);
                    if (model == 3 || model == 5) fold = 160 * (float) Math.sin(Math.PI * sm(it, 2.05f, 2.45f));
                    else all.rotateAround(Axis.ZP.rotationDegrees(360 * ease(sm(it, 2.0f, 2.4f))), m.spinX, m.spinY, 0);
                }
            }
        }
        if (spin != 0) {
            float ph = (spin % 360) / 360f;
            switch (model) {
                // karambit: obrót na palcu w pierścieniu
                case 0 -> all.rotateAround(Axis.ZP.rotationDegrees(-spin), m.spinX, m.spinY, 0);
                // motylek: rękojeści otwierają się i zamykają w rytmie, a cały nóż obraca się na osi
                case 1 -> {
                    float s1 = (float) Math.sin(Math.PI * ph), s2 = (float) Math.sin(2 * Math.PI * ph);
                    g += 180 * s1 * s1;
                    b += 180 * s2 * s2;
                    all.rotateAround(Axis.ZP.rotationDegrees(-spin), m.pivotX - 0.1f, 0, 0);
                }
                // pozostałe: kręcenie wokół rękojeści, co drugi obrót dodatkowy przewrót w powietrzu
                default -> {
                    all.rotateAround(Axis.ZP.rotationDegrees(-spin), m.spinX, m.spinY, 0);
                    if (((int) (spin / 360)) % 2 == 1) all.rotateAround(Axis.XP.rotationDegrees(360 * ease(ph)), m.spinX, 0, 0);
                    if (model == 3 || model == 5) fold = 150 * (float) Math.pow(Math.sin(Math.PI * ph), 2);
                }
            }
        }
        // złapanie: krótkie, gasnące bujnięcie
        if (catchT < 0.5f) {
            float w = 9 * (float) Math.sin(catchT * 30) * (float) Math.exp(-catchT * 8);
            all.rotateAround(Axis.ZP.rotationDegrees(w), m.spinX, m.spinY, 0);
        }
        if (model == 1) {
            moving.rotateAround(Axis.ZP.rotationDegrees(g), m.pivotX, 0, 0);
            hb.set(moving).rotateAround(Axis.ZP.rotationDegrees(b), m.pivotX, 0, 0).translate(0, 0, -m.handleZ);
        } else if (fold != 0) {
            moving.rotateAround(Axis.ZP.rotationDegrees(fold), m.pivotX, m.pivotY, 0);
        }
    }

    private static final Matrix4f ALL = new Matrix4f(), MOV = new Matrix4f(), HB = new Matrix4f();

    // ── rysowanie w ręce ──

    /** Wywoływane zamiast rysowania miecza w pierwszej osobie. Zwraca true, gdy narysowano nóż. */
    public static boolean render(ItemStack stack, ItemDisplayContext ctx, PoseStack ps, SubmitNodeCollector q, int light) {
        if (!isKnife(stack) || !ctx.firstPerson()) return false;
        MenuConfig c = c();
        Minecraft mc = Minecraft.getInstance();
        boolean left = ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND;
        int model = Math.max(0, Math.min(MODELS.length - 1, c.knModel));
        if (!left && mc.player != null) {
            int slot = mc.player.getInventory().getSelectedSlot();
            if (slot != lastSlot || !ItemStack.isSameItem(stack, lastStack)) {
                if (c.knEquip) previewEquip();
                inspectT = 9;
            }
            lastSlot = slot;
            lastStack = stack;
            advance(model);
        }
        Model m = model(model);
        Mesh3D.Tex tex = skin(c.knSkin);
        ps.pushPose();
        if (left) ps.scale(-1, 1, 1);
        // jak miecz trzymany w ręce (handheld), potem nóż wzdłuż przekątnej sprite'a
        ps.translate(1.13f / 16, 3.2f / 16, 1.13f / 16);
        ps.mulPose(Axis.YP.rotationDegrees(-90));
        ps.mulPose(Axis.ZP.rotationDegrees(25));
        ps.scale(0.68f, 0.68f, 0.68f);
        ps.translate(-0.5f, -0.5f, -0.5f);
        ps.translate(0.3f + (c.knX - 0.5f) * 0.6f, 0.3f + (c.knY - 0.5f) * 0.6f, 0.5f + (c.knZ - 0.5f) * 0.6f);
        ps.mulPose(Axis.ZP.rotationDegrees(45));
        ps.mulPose(Axis.XP.rotationDegrees(c.knRoll * 360));
        float sc = 0.7f + c.knScale * 0.6f;
        ps.scale(sc, sc, sc);
        if (left) {
            pose(model, m, ALL, MOV, HB);
        } else {
            pose(model, m, ALL, MOV, HB);
        }
        ps.mulPose(ALL);
        RenderType type = RenderTypes.entityCutoutNoCull(tex.id);
        RenderType gloss = c.knGloss > 0.01f ? Fx.additive(white()) : null;
        float gs = c.knGloss;
        if (model == 1) {
            ps.pushPose();
            ps.translate(0, 0, m.handleZ);
            submit(q, ps, type, gloss, m.fixed, light, gs);
            ps.popPose();
        } else {
            submit(q, ps, type, gloss, m.fixed, light, gs);
        }
        ps.pushPose();
        ps.mulPose(MOV);
        submit(q, ps, type, gloss, m.moving, light, gs);
        ps.popPose();
        if (model == 1) {
            ps.pushPose();
            ps.mulPose(HB);
            submit(q, ps, type, gloss, m.handleB, light, gs);
            ps.popPose();
        }
        ps.popPose();
        return true;
    }

    private static void submit(SubmitNodeCollector q, PoseStack ps, RenderType type, RenderType gloss, Mesh3D mesh, int light, float gs) {
        q.submitCustomGeometry(ps, type, (pose, vc) -> mesh.draw(pose, vc, light));
        if (gloss != null) q.submitCustomGeometry(ps, gloss, (pose, vc) -> mesh.drawGloss(pose, vc, gs, 0.4f, 0.9f, 0.5f));
    }

    private static Identifier white() {
        if (white == null) white = Fx.texture("knife_white", 4, 4, (x, y) -> 1);
        return white;
    }

    // ── podgląd w panelu ──

    private static Mesh3D.Preview preview;

    public static Identifier preview(int size, float time) {
        if (preview == null) preview = new Mesh3D.Preview("knife", 160, 160);
        if (!preview.due()) return preview.id;
        MenuConfig c = c();
        int model = Math.max(0, Math.min(MODELS.length - 1, c.knModel));
        Model m = model(model);
        advance(model);
        pose(model, m, ALL, MOV, HB);
        Mesh3D.Tex tex = skin(c.knSkin);
        float s = 160 / 1.05f;
        Matrix4f base = new Matrix4f().translate(80, 80, 0).scale(s, -s, s)
                .rotateX(0.35f).rotateY(time * 0.8f).rotateZ((float) Math.toRadians(30)).translate(-0.05f, 0, 0).mul(ALL);
        List<Mesh3D.Part> parts = new ArrayList<>();
        parts.add(new Mesh3D.Part(m.fixed, tex, new Matrix4f(base).translate(0, 0, m.handleZ), -1));
        parts.add(new Mesh3D.Part(m.moving, tex, new Matrix4f(base).mul(MOV), -1));
        if (model == 1) parts.add(new Mesh3D.Part(m.handleB, tex, new Matrix4f(base).mul(HB), -1));
        preview.upload(parts, c.knGloss);
        return preview.id;
    }

    /** Miniatura skórki (próbka koloru głowni). */
    public static int skinColor(int s) {
        MenuConfig c = c();
        return blade(s, 0.45f, 0.4f, c.knColor, c.knColor2);
    }
}
