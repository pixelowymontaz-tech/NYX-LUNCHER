package dev.nyx.client.ui;

import com.mojang.blaze3d.platform.NativeImage;
import dev.nyx.client.compat.C;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * Wbudowane peleryny Nyx: gotowe wzory rysowane w kodzie (wysoka rozdzielczość), podmieniane w skórce gracza.
 * Część wzorów jest animowana – ich tekstury odświeżamy co tick, ale tylko gdy ktoś je akurat nosi albo widać je w panelu.
 */
public final class NyxCapes {
    /** Kolejność = numer zapisany w ustawieniach (nowe tylko na końcu!). */
    public static final String[] IDS = {"nyx", "galaxy", "flame", "ocean", "aurora", "sunset", "carbon", "rainbow", "ice",
            "nyxgold", "blackhole", "lava", "storm", "matrix", "synthwave", "plasma", "sakura"};
    /** Kolejność w galerii. */
    public static final int[] ORDER = {0, 9, 1, 10, 4, 2, 11, 3, 12, 13, 14, 15, 16, 5, 7, 8, 6};
    /** Wzory animowane (reszta jest statyczna). */
    private static final java.util.Set<String> ANIMATED = java.util.Set.of("nyx", "nyxgold", "galaxy", "blackhole", "aurora", "flame", "lava",
            "ocean", "storm", "matrix", "synthwave", "plasma", "sakura", "rainbow");
    /** Rozdzielczość: statyczne 8× zwykła peleryna 64×32, animowane 4× (przeliczane co klatkę – musi być tanio). */
    private static final int K_STATIC = 8, K_ANIM = 4;
    /** Ile animowanych peleryn odświeżamy na raz (reszta w kolejnych tickach). */
    private static final int PER_UPDATE = 3;
    private static int rr;
    /** Klatki animacji liczone w tle (gra nie czeka); na wątku gry tylko kopiujemy gotowe piksele. */
    private static final java.util.concurrent.ExecutorService WORKER = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread th = new Thread(r, "Nyx capes");
        th.setDaemon(true);
        th.setPriority(Thread.MIN_PRIORITY);
        return th;
    });
    private static final int[][] READY = new int[64][];
    private static final boolean[] PENDING = new boolean[64];
    /** Wolne bufory klatek do ponownego użycia (bez śmieci co klatkę). */
    private static final int[][] SPARE = new int[64][];
    private static final Identifier[] TEX = new Identifier[IDS.length];
    private static final DynamicTexture[] DYN = new DynamicTexture[IDS.length];
    /** Kiedy (tick) tekstura była ostatnio potrzebna – animujemy tylko używane. */
    private static final int[] USED = new int[IDS.length];
    private static int ticks;
    private static boolean built;

    private NyxCapes() {
    }

    /** Tekstura wybranej peleryny albo null (wyłączone / jeszcze nie gotowe). */
    public static Identifier current() {
        MenuConfig c = MenuConfig.get();
        if (!c.nyxCape || !built) return null;
        int i = Math.max(0, Math.min(IDS.length - 1, c.nyxCapeId));
        // w pierwszej osobie własnej peleryny nie widać – nie animujemy jej (chyba że otwarty jest ekwipunek / panel)
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null || !mc.options.getCameraType().isFirstPerson()) USED[i] = ticks;
        return TEX[i];
    }

    /** Tekstura peleryny po nazwie (od innych graczy) albo null. */
    public static Identifier byId(String id) {
        if (!built || id == null || id.isEmpty()) return null;
        for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(id)) return use(i);
        return null;
    }

    public static Identifier texture(int i) {
        return texture(i, true);
    }

    /** Tekstura do podglądu; animate = false – pokaż ostatnią klatkę bez animowania (galeria). */
    public static Identifier texture(int i, boolean animate) {
        ensure();
        i = Math.max(0, Math.min(IDS.length - 1, i));
        return animate ? use(i) : TEX[i];
    }

    private static int k(int i) {
        // Nyx: tani wzór, a napis NYX CLIENT potrzebuje pełnej rozdzielczości
        return ANIMATED.contains(IDS[i]) && !IDS[i].startsWith("nyx") ? K_ANIM : K_STATIC;
    }

    public static boolean animated(int i) {
        return ANIMATED.contains(IDS[Math.max(0, Math.min(IDS.length - 1, i))]);
    }

    private static Identifier use(int i) {
        USED[i] = ticks;
        return TEX[i];
    }

    /** Co tick (wątek renderowania): nowa klatka dla animowanych peleryn, które ktoś nosi albo widać w panelu. */
    public static void tick() {
        ticks++;
        // 10 klatek/s, najwyżej PER_UPDATE peleryn na raz (po kolei), tylko używane
        if (!built || ticks % 2 != 0 || !MenuConfig.get().nyxCapeAnim) return;
        float t = ticks / 20f;
        int done = 0;
        for (int n = 0; n < IDS.length && done < PER_UPDATE; n++) {
            int i = (rr + n) % IDS.length;
            if (!ANIMATED.contains(IDS[i]) || ticks - USED[i] > 40) continue;
            done++;
            rr = i + 1;
            // gotowa klatka z tła → do tekstury (tanie)
            int[] buf;
            synchronized (READY) {
                buf = READY[i];
                READY[i] = null;
            }
            if (buf != null) {
                NativeImage img = DYN[i].getPixels();
                int k = k(i), w = 46 * k;
                for (int y = 0, o = 0; y < 22 * k; y++) for (int x = 0; x < w; x++, o++) if (buf[o] != 0) img.setPixel(x, y, buf[o]);
                DYN[i].upload();
                synchronized (READY) {
                    SPARE[i] = buf;
                }
            }
            // następna klatka – liczona w tle
            synchronized (READY) {
                if (PENDING[i]) continue;
                PENDING[i] = true;
            }
            final int idx = i;
            WORKER.execute(() -> {
                int[] spare;
                synchronized (READY) {
                    spare = SPARE[idx];
                    SPARE[idx] = null;
                }
                int[] out = frame(idx, t, spare);
                synchronized (READY) {
                    READY[idx] = out;
                    PENDING[idx] = false;
                }
            });
        }
    }

    public static int width(int i) {
        return 64 * k(Math.max(0, Math.min(IDS.length - 1, i)));
    }

    public static int height(int i) {
        return 32 * k(Math.max(0, Math.min(IDS.length - 1, i)));
    }

    /** Buduje wszystkie tekstury – tylko na wątku renderowania (start gry, panel). */
    public static void ensure() {
        if (built) return;
        built = true;
        for (int i = 0; i < IDS.length; i++) {
            int w = 64 * k(i), h = 32 * k(i);
            DynamicTexture t = C.texture("nyx cape " + IDS[i], w, h);
            DYN[i] = t;
            NativeImage img = t.getPixels();
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) img.setPixel(x, y, 0);
            paint(i, 0);
            t.upload();
            TEX[i] = Identifier.fromNamespaceAndPath("nyx", "cape/" + IDS[i]);
            Minecraft.getInstance().getTextureManager().register(TEX[i], t);
        }
    }

    /** Klatka jako tablica pikseli obszaru peleryny i elytry (46k × 22k), 0 = puste. */
    private static int[] frame(int i, float t, int[] reuse) {
        time = t;
        int k = k(i), w = 46 * k;
        int[] out = reuse != null && reuse.length == w * 22 * k ? reuse : new int[w * 22 * k];
        for (int y = 0, o = 0; y < 22 * k; y++) for (int x = 0; x < w; x++, o++) out[o] = pixel(i, x / (float) k, y / (float) k);
        return out;
    }

    /** Rysuje tylko obszary używane przez pelerynę i elytrę (jednostki: x 0–46, y 0–22). */
    private static void paint(int i, float t) {
        NativeImage img = DYN[i].getPixels();
        time = t;
        int k = k(i);
        for (int y = 0; y < 22 * k; y++) {
            for (int x = 0; x < 46 * k; x++) {
                int p = pixel(i, x / (float) k, y / (float) k);
                if (p != 0) img.setPixel(x, y, p);
            }
        }
    }

    /** Czas animacji (s) dla aktualnie rysowanej klatki. */
    private static volatile float time;

    // ── układ tekstury peleryny (jednostki 64×32) ──

    private static int pixel(int design, float u, float v) {
        // przód (widoczny od tyłu gracza): x 1–11, y 1–17
        if (u >= 1 && u < 11 && v >= 1 && v < 17) return face(design, (u - 1) / 10f, (v - 1) / 16f, 1f);
        // spód peleryny od strony pleców: x 12–22, y 1–17 (lustrzane, ciemniejsze)
        if (u >= 12 && u < 22 && v >= 1 && v < 17) return face(design, 1 - (u - 12) / 10f, (v - 1) / 16f, 0.55f);
        // boki i góra/dół: kolor brzegu
        if (u < 22 && v < 17) return face(design, 0.5f, v < 1 ? 0 : (v - 1) / 16f, 0.4f);
        // elytra: x 22–46, y 0–22
        if (u >= 22 && u < 46 && v < 22) return face(design, (u - 22) / 24f, v / 22f, 0.9f);
        return 0;
    }

    /** Kolor wzoru w punkcie (fx, fy ∈ 0..1, fy = 0 u góry), przyciemniony o `light`, z delikatną ramką. */
    private static int face(int design, float fx, float fy, float light) {
        int rgb = design(design, fx, fy);
        float edge = Math.min(Math.min(fx, 1 - fx) * 10, Math.min(fy, 1 - fy) * 16);
        float frame = edge < 0.35f ? 0.7f : 1f;
        return argb(mul(rgb, light * frame));
    }

    private static int design(int d, float x, float y) {
        float t = time;
        return switch (IDS[d]) {
            case "nyx" -> nyx(x, y, t, false);
            case "nyxgold" -> nyx(x, y, t, true);
            case "galaxy" -> galaxy(x, y, t);
            case "blackhole" -> blackhole(x, y, t);
            case "aurora" -> aurora(x, y, t);
            case "flame" -> flame(x, y, t);
            case "lava" -> lava(x, y, t);
            case "ocean" -> ocean(x, y, t);
            case "storm" -> storm(x, y, t);
            case "matrix" -> matrix(x, y, t);
            case "synthwave" -> synthwave(x, y, t);
            case "plasma" -> plasma(x, y, t);
            case "sakura" -> sakura(x, y, t);
            case "sunset" -> sunset(x, y);
            case "rainbow" -> rainbow(x, y, t);
            case "carbon" -> carbon(x, y);
            default -> ice(x, y);
        };
    }

    // ── wzory ──

    private static int nyx(float x, float y, float t, boolean gold) {
        int c = gold ? lerp(0x2A2418, 0x0E0B06, y) : lerp(0x2A2A30, 0x101012, y);
        // księżyc: koło minus przesunięte koło, z pulsującą poświatą
        float ax = (x - 0.5f) * 10, ay = (y - 0.36f) * 16;
        float d2 = ax * ax + ay * ay;
        boolean moon = d2 < 9 && (ax - 1.4f) * (ax - 1.4f) + (ay + 0.8f) * (ay + 0.8f) > 7.3f;
        int hi = gold ? 0xFFE7A0 : 0xE4E5EA, lo = gold ? 0xD9A441 : 0xB9BBC2;
        if (moon) return lerp(hi, lo, y * 2);
        float glow = (float) Math.exp(-Math.max(0, Math.sqrt(d2) - 3) * 0.9f) * (0.22f + 0.1f * (float) Math.sin(t * 1.6f));
        c = lerp(c, gold ? 0xB88A2E : 0x6E7080, glow);
        // napis pod księżycem: duże „NYX”, mniejsze „CLIENT”; błysk przesuwa się po literach
        float ux = x * 10, uy = y * 16;
        float shine = band(ux - ((t * 3.2f) % 16 - 3), 0.9f);
        if (text("NYX", ux, uy, 10f, 0.5f)) return lerp(lerp(hi, lo, (uy - 10f) / 3.5f), 0xFFFFFF, shine * 0.8f);
        if (text("CLIENT", ux, uy, 13.75f, 0.25f)) return lerp(gold ? 0xB8954C : 0x9A9CA3, 0xFFFFFF, shine * 0.6f);
        return twinkle(c, x, y, uy > 9.6f && uy < 15.8f ? 0 : 0.014f, t);
    }

    // ── napisy: czcionka 5×7 ──

    private static final String[] GLYPHS = {
            "N10001110011010110011100011000110001",
            "Y10001100010101000100001000010000100",
            "X10001100010101000100010101000110001",
            "C01111100001000010000100001000001111",
            "L10000100001000010000100001000011111",
            "I11111001000010000100001000010011111",
            "E11111100001000011110100001000011111",
            "T11111001000010000100001000010000100"};

    /** Czy punkt (ux, uy) w jednostkach peleryny 10×16 trafia w napis wyśrodkowany w poziomie, z górą na `top`. */
    private static boolean text(String s, float ux, float uy, float top, float cell) {
        float w = (s.length() * 6 - 1) * cell, left = 5 - w / 2;
        int cx = (int) Math.floor((ux - left) / cell), cy = (int) Math.floor((uy - top) / cell);
        if (ux < left || uy < top || cy >= 7 || cx >= s.length() * 6) return false;
        int ch = cx / 6, col = cx % 6;
        if (col == 5) return false;
        for (String gl : GLYPHS) {
            if (gl.charAt(0) == s.charAt(ch)) return gl.charAt(1 + cy * 5 + col) == '1';
        }
        return false;
    }

    private static int galaxy(float x, float y, float t) {
        // wolno wirujący pył wokół środka
        float dx = x - 0.5f, dy = (y - 0.5f) * 1.6f, r = (float) Math.sqrt(dx * dx + dy * dy), an = (float) Math.atan2(dy, dx) + t * 0.25f - r * 3;
        float sx = 0.5f + (float) Math.cos(an) * r, sy = 0.5f + (float) Math.sin(an) * r;
        float n = noise(sx * 4, sy * 4) * 0.6f + noise(sx * 9 + 3, sy * 9 + 1) * 0.4f;
        int c = n < 0.5f ? lerp(0x0B0620, 0x3B1C7A, n * 2) : lerp(0x3B1C7A, 0x1E6FD9, (n - 0.5f) * 2);
        c = lerp(c, 0xE8D4FF, (float) Math.exp(-r * r * 40) * 0.7f);
        return twinkle(c, x, y, 0.03f, t);
    }

    private static int blackhole(float x, float y, float t) {
        float dx = x - 0.5f, dy = (y - 0.45f) * 1.6f, r = (float) Math.sqrt(dx * dx + dy * dy);
        if (r < 0.11f) return 0x000000;
        float an = (float) Math.atan2(dy, dx);
        // dysk akrecyjny: spirala wciągana do środka
        float spiral = (float) Math.sin(an * 2 + 1 / Math.max(0.05f, r) * 1.3f - t * 2.5f) * 0.5f + 0.5f;
        float ring = band(r - 0.15f, 0.05f) + band(r - 0.24f, 0.09f) * spiral * 0.8f;
        int c = lerp(0x05020C, 0x1A0B33, Math.min(1, r * 1.6f));
        c = lerp(c, lerp(0xFF7A2E, 0xC85CFF, Math.min(1, r * 3)), Math.min(1, ring));
        c = lerp(c, 0xFFF0D0, band(r - 0.12f, 0.012f));
        return twinkle(c, x, y, r > 0.35f ? 0.02f : 0, t);
    }

    private static int aurora(float x, float y, float t) {
        int c = lerp(0x061218, 0x0B2A33, y);
        float b1 = band(y - 0.3f - 0.1f * (float) Math.sin(x * 6 + t * 0.9f), 0.09f);
        float b2 = band(y - 0.5f - 0.12f * (float) Math.sin(x * 5 + 1.5f - t * 0.7f), 0.07f);
        float b3 = band(y - 0.68f - 0.08f * (float) Math.sin(x * 8 + 3 + t * 1.2f), 0.06f);
        float sh = 0.75f + 0.25f * (float) Math.sin(x * 20 + t * 2);
        c = lerp(c, 0x3CFF9E, b1 * 0.85f * sh);
        c = lerp(c, 0x2BD5FF, b2 * 0.75f * sh);
        c = lerp(c, 0xB15CFF, b3 * 0.7f * sh);
        return twinkle(c, x, y, 0.008f, t);
    }

    private static int flame(float x, float y, float t) {
        // płomienie unoszą się w górę
        float tt = 1 - y + 0.12f * (float) Math.sin(x * 14 + y * 9 - t * 5) * y + 0.3f * (noise(x * 5, y * 3 + t * 1.8f) - 0.5f);
        if (tt < 0.25f) return lerp(0x1A0500, 0x6B0F00, tt * 4);
        if (tt < 0.55f) return lerp(0x6B0F00, 0xE0401A, (tt - 0.25f) / 0.3f);
        if (tt < 0.8f) return lerp(0xE0401A, 0xFF9A1F, (tt - 0.55f) / 0.25f);
        return lerp(0xFF9A1F, 0xFFE37A, Math.min(1, (tt - 0.8f) / 0.2f));
    }

    private static int lava(float x, float y, float t) {
        // ciemna skała z płynącymi, pulsującymi szczelinami
        float n = noise(x * 5 + t * 0.15f, y * 7 - t * 0.35f) * 0.65f + noise(x * 11, y * 13 - t * 0.6f) * 0.35f;
        float crack = band(n - 0.5f, 0.05f) * (0.75f + 0.25f * (float) Math.sin(t * 3 + x * 6));
        int c = lerp(0x1A0F0C, 0x2E1A14, noise(x * 20, y * 30));
        c = lerp(c, 0xFF4A12, Math.min(1, crack * 1.3f));
        return lerp(c, 0xFFD25A, Math.max(0, crack - 0.7f) * 2.5f);
    }

    private static int ocean(float x, float y, float t) {
        int c = lerp(0x1FA2D6, 0x06204F, y);
        float w = (float) Math.sin(x * 18 + (float) Math.sin(y * 10 + t * 1.5f) * 2 + y * 30 - t * 3);
        if (w > 0.9f) c = lerp(c, 0xBFEFFF, (w - 0.9f) * 6);
        // migoczące odblaski światła
        float caust = noise(x * 12 + t * 0.6f, y * 16 - t * 0.4f);
        return lerp(c, 0x8FE3FF, Math.max(0, caust - 0.72f) * 1.6f * (1 - y));
    }

    private static int storm(float x, float y, float t) {
        float n = noise(x * 4 + t * 0.4f, y * 5) * 0.6f + noise(x * 9 - t * 0.3f, y * 11) * 0.4f;
        int c = lerp(0x0D1018, 0x3A4252, n);
        // błyskawica co kilka sekund: rozjaśnienie + zygzak
        float cyc = t % 3.7f, flash = cyc < 0.12f ? 1 - cyc / 0.12f : cyc > 0.25f && cyc < 0.33f ? 0.6f : 0;
        if (flash > 0) {
            int seed = (int) (t / 3.7f);
            float bx = 0.3f + hash(seed, 7) * 0.4f + 0.12f * (float) Math.sin(y * 23 + seed) + 0.05f * (float) Math.sin(y * 61);
            float bolt = band(x - bx, 0.012f) * (y < 0.85f ? 1 : 0);
            c = lerp(c, 0x9FB4FF, flash * 0.35f);
            c = lerp(c, 0xF4F7FF, bolt * flash);
        }
        // krople
        int col = (int) (x * 30);
        float drop = (y * 3 + t * 2.2f + hash(col, 3) * 5) % 1f;
        if (hash(col, 1) < 0.5f && drop < 0.05f) c = lerp(c, 0x8FA3C7, 0.5f);
        return c;
    }

    private static int matrix(float x, float y, float t) {
        // spadające kolumny zielonych znaków
        int col = (int) (x * 20), row = (int) (y * 48);
        float speed = 0.35f + hash(col, 11) * 0.6f, head = (t * speed + hash(col, 5)) % 1.4f - 0.2f;
        float d = head - y;
        int c = 0x020804;
        if (d >= 0 && d < 0.45f) {
            boolean glyph = hash(col * 31 + row, (int) (t * 8) + row) > 0.35f;
            if (glyph) c = d < 0.025f ? 0xD8FFE0 : lerp(0x18FF5A, 0x04310F, d / 0.45f);
        }
        return c;
    }

    private static int synthwave(float x, float y, float t) {
        // niebo z zachodem, słońce w paski, siatka jadąca na ciebie
        if (y < 0.55f) {
            int c = lerp(0x150B33, 0xC2185B, y / 0.55f);
            float dx = (x - 0.5f) * 10, dy = (y - 0.42f) * 16, r = (float) Math.sqrt(dx * dx + dy * dy);
            if (r < 3.2f && !(y > 0.42f && ((int) (y * 70 + t * 4)) % 4 == 0)) c = lerp(0xFFE45E, 0xFF3D7F, (y - 0.2f) * 3);
            return twinkle(c, x, y, y < 0.3f ? 0.02f : 0, t);
        }
        float gy = (y - 0.55f) / 0.45f, depth = 1 / (gy + 0.08f);
        float lineZ = Math.abs(((depth + t * 2) % 1f) - 0.5f), lineX = Math.abs((((x - 0.5f) * depth * 1.4f) % 1f + 1) % 1f - 0.5f);
        float grid = Math.max(band(lineZ - 0.5f, 0.05f * gy + 0.01f), band(lineX - 0.5f, 0.03f * gy + 0.008f));
        return lerp(0x12052A, 0xFF2BD6, Math.min(1, grid) * (0.4f + 0.6f * gy));
    }

    private static int plasma(float x, float y, float t) {
        float v = (float) (Math.sin(x * 10 + t) + Math.sin((y * 10 + t) * 0.7f) + Math.sin((x * 10 + y * 10 + t) * 0.5f)
                + Math.sin(Math.sqrt(Math.pow(x * 10 - 5 + 3 * Math.sin(t / 3), 2) + Math.pow(y * 16 - 8 + 3 * Math.cos(t / 2), 2)) + t));
        float h = (v / 4 + 1) * 0.5f;
        return java.awt.Color.HSBtoRGB(0.72f + h * 0.45f, 0.8f, 0.55f + 0.45f * h) & 0xFFFFFF;
    }

    private static int sakura(float x, float y, float t) {
        int c = lerp(0xFFD6E7, 0xC2457A, y);
        // gałąź po skosie
        float br = band(y - (0.18f + x * 0.35f + 0.03f * (float) Math.sin(x * 20)), 0.018f);
        c = lerp(c, 0x3A1B24, Math.min(1, br * 1.5f));
        // opadające płatki
        for (int k = 0; k < 9; k++) {
            float px = (hash(k, 21) + 0.08f * (float) Math.sin(t * 1.3f + k)) % 1f, py = (hash(k, 22) + t * (0.06f + hash(k, 23) * 0.05f)) % 1.1f - 0.05f;
            float dx = (x - px) * 10, dy = (y - py) * 16;
            if (dx * dx + dy * dy * 1.8f < 0.18f) return lerp(0xFFF2F7, 0xFF9CC2, dx + 0.5f);
        }
        return c;
    }

    private static int sunset(float x, float y) {
        int c = y < 0.5f ? lerp(0x5B2A86, 0xFF5E7E, y * 2) : lerp(0xFF5E7E, 0xFFB15C, (y - 0.5f) * 2);
        float dx = (x - 0.5f) * 10, dy = (y - 0.62f) * 16;
        float r = (float) Math.sqrt(dx * dx + dy * dy);
        if (r < 3.2f) {
            // słońce z poziomymi przerwami
            boolean gap = y > 0.62f && ((int) (y * 60)) % 4 == 0;
            if (!gap) c = lerp(0xFFF1A8, 0xFFB15C, Math.max(0, (y - 0.45f) * 3));
        }
        return c;
    }

    private static int carbon(float x, float y) {
        int gx = (int) (x * 40), gy = (int) (y * 64);
        boolean weave = ((gx / 2) + (gy / 2)) % 2 == 0;
        float shade = weave ? (gx % 2 == 0 ? 0.9f : 0.7f) : (gy % 2 == 0 ? 0.6f : 0.45f);
        int c = mul(0x2C2C30, shade);
        // połysk po skosie
        float gloss = band(x + y * 0.6f - 0.7f, 0.12f);
        return lerp(c, 0x6A6A72, gloss * 0.35f);
    }

    private static int rainbow(float x, float y, float t) {
        float h = (y * 0.85f + x * 0.1f - t * 0.12f) % 1f;
        if (h < 0) h += 1;
        return java.awt.Color.HSBtoRGB(h, 0.75f, 0.95f) & 0xFFFFFF;
    }

    private static int ice(float x, float y) {
        int c = lerp(0xEAF8FF, 0x6CC6EE, y);
        // kryształki: ostre linie pod kątem
        float a = Math.abs((float) Math.sin((x * 7 + y * 4) * 3.1f)), b = Math.abs((float) Math.sin((x * 6 - y * 5) * 2.7f));
        if (a > 0.985f || b > 0.985f) c = lerp(c, 0xFFFFFF, 0.7f);
        return c;
    }

    // ── narzędzia ──

    private static float band(float d, float w) {
        return (float) Math.exp(-(d * d) / (w * w));
    }

    /** Gwiazdy, które migoczą (każda w swoim rytmie). */
    private static int twinkle(int c, float x, float y, float density, float t) {
        int sx = (int) (x * 60), sy = (int) (y * 96);
        float h = hash(sx, sy);
        if (h >= density) return c;
        float tw = 0.55f + 0.45f * (float) Math.sin(t * (1.5f + h * 60) + h * 900);
        return lerp(c, 0xFFFFFF, 0.85f * tw);
    }

    private static float hash(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFFFF) / (float) 0xFFFFFF;
    }

    /** Gładki szum wartości (0..1). */
    private static float noise(float x, float y) {
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y);
        float fx = x - ix, fy = y - iy;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        float a = hash(ix, iy), b = hash(ix + 1, iy), c = hash(ix, iy + 1), d = hash(ix + 1, iy + 1);
        return a + (b - a) * fx + (c - a) * fy + (a - b - c + d) * fx * fy;
    }

    private static int lerp(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int r = (int) (((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * t);
        int g = (int) (((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * t);
        int bl = (int) ((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
        return (r << 16) | (g << 8) | bl;
    }

    private static int mul(int rgb, float k) {
        int r = Math.min(255, Math.round(((rgb >> 16) & 0xFF) * k)), g = Math.min(255, Math.round(((rgb >> 8) & 0xFF) * k));
        int b = Math.min(255, Math.round((rgb & 0xFF) * k));
        return (r << 16) | (g << 8) | b;
    }

    /** setPixel przyjmuje ARGB (jak serca w Hearts). */
    private static int argb(int rgb) {
        return 0xFF000000 | (rgb & 0xFFFFFF);
    }
}
