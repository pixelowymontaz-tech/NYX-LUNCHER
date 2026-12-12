package dev.nyx.client.ui;

import com.mojang.blaze3d.platform.NativeImage;
import dev.nyx.client.compat.C;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * Wbudowane peleryny Nyx: gotowe wzory rysowane w kodzie (wysoka rozdzielczość), podmieniane w skórce
 * twojego gracza. Widzisz je ty (w F5, w ekwipunku i na elytrze); inni gracze widzą swoje.
 */
public final class NyxCapes {
    public static final String[] IDS = {"nyx", "galaxy", "flame", "ocean", "aurora", "sunset", "carbon", "rainbow", "ice"};
    /** Rozdzielczość: 8× zwykła peleryna 64×32 (gładkie wzory, ten sam układ UV). */
    private static final int K = 8, W = 64 * K, H = 32 * K;
    private static final Identifier[] TEX = new Identifier[IDS.length];
    private static boolean built;

    private NyxCapes() {
    }

    /** Tekstura wybranej peleryny albo null (wyłączone / jeszcze nie gotowe). */
    public static Identifier current() {
        MenuConfig c = MenuConfig.get();
        if (!c.nyxCape || !built) return null;
        return TEX[Math.max(0, Math.min(IDS.length - 1, c.nyxCapeId))];
    }

    /** Tekstura peleryny po nazwie (od innych graczy) albo null. */
    public static Identifier byId(String id) {
        if (!built || id == null || id.isEmpty()) return null;
        for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(id)) return TEX[i];
        return null;
    }

    public static Identifier texture(int i) {
        ensure();
        return TEX[Math.max(0, Math.min(IDS.length - 1, i))];
    }

    public static int width() {
        return W;
    }

    public static int height() {
        return H;
    }

    /** Buduje wszystkie tekstury – tylko na wątku renderowania (start gry, panel). */
    public static void ensure() {
        if (built) return;
        built = true;
        for (int i = 0; i < IDS.length; i++) {
            DynamicTexture t = C.texture("nyx cape " + IDS[i], W, H);
            NativeImage img = t.getPixels();
            for (int y = 0; y < H; y++) {
                for (int x = 0; x < W; x++) img.setPixel(x, y, pixel(i, x / (float) K, y / (float) K));
            }
            t.upload();
            TEX[i] = Identifier.fromNamespaceAndPath("nyx", "cape/" + IDS[i]);
            Minecraft.getInstance().getTextureManager().register(TEX[i], t);
        }
    }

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
        return switch (IDS[d]) {
            case "nyx" -> nyx(x, y);
            case "galaxy" -> galaxy(x, y);
            case "flame" -> flame(x, y);
            case "ocean" -> ocean(x, y);
            case "aurora" -> aurora(x, y);
            case "sunset" -> sunset(x, y);
            case "carbon" -> carbon(x, y);
            case "rainbow" -> rainbow(x, y);
            default -> ice(x, y);
        };
    }

    // ── wzory ──

    private static int nyx(float x, float y) {
        int c = lerp(0x2A2A30, 0x101012, y);
        // księżyc: koło minus przesunięte koło
        float ax = (x - 0.5f) * 10, ay = (y - 0.36f) * 16;
        boolean moon = ax * ax + ay * ay < 9 && (ax - 1.4f) * (ax - 1.4f) + (ay + 0.8f) * (ay + 0.8f) > 7.3f;
        if (moon) return lerp(0xE4E5EA, 0xB9BBC2, y * 2);
        // napis pod księżycem: duże „NYX”, mniejsze „CLIENT”
        float ux = x * 10, uy = y * 16;
        if (text("NYX", ux, uy, 10f, 0.5f)) return lerp(0xE4E5EA, 0xC9CBD1, (uy - 10f) / 3.5f);
        if (text("CLIENT", ux, uy, 13.75f, 0.25f)) return 0x9A9CA3;
        return star(c, x, y, uy > 9.6f && uy < 15.8f ? 0 : 0.012f);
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

    private static int galaxy(float x, float y) {
        float n = noise(x * 3, y * 4.5f) * 0.6f + noise(x * 7 + 3, y * 9 + 1) * 0.4f;
        int c = n < 0.5f ? lerp(0x0B0620, 0x3B1C7A, n * 2) : lerp(0x3B1C7A, 0x1E6FD9, (n - 0.5f) * 2);
        // jasne pasmo przez środek
        float band = (float) Math.exp(-Math.pow((y - 0.55f + (x - 0.5f) * 0.6f) * 5, 2));
        c = lerp(c, 0xC9A6FF, band * 0.35f);
        return star(c, x, y, 0.03f);
    }

    private static int flame(float x, float y) {
        float t = 1 - y + 0.12f * (float) Math.sin(x * 14 + y * 9) * y + 0.25f * (noise(x * 4, y * 3) - 0.5f);
        if (t < 0.25f) return lerp(0x1A0500, 0x6B0F00, t * 4);
        if (t < 0.55f) return lerp(0x6B0F00, 0xE0401A, (t - 0.25f) / 0.3f);
        if (t < 0.8f) return lerp(0xE0401A, 0xFF9A1F, (t - 0.55f) / 0.25f);
        return lerp(0xFF9A1F, 0xFFE37A, Math.min(1, (t - 0.8f) / 0.2f));
    }

    private static int ocean(float x, float y) {
        int c = lerp(0x1FA2D6, 0x06204F, y);
        float w = (float) Math.sin(x * 18 + (float) Math.sin(y * 10) * 2 + y * 30);
        if (w > 0.92f) c = lerp(c, 0xBFEFFF, 0.55f);
        return c;
    }

    private static int aurora(float x, float y) {
        int c = lerp(0x061218, 0x0B2A33, y);
        float b1 = band(y - 0.3f - 0.1f * (float) Math.sin(x * 6), 0.09f);
        float b2 = band(y - 0.5f - 0.12f * (float) Math.sin(x * 5 + 1.5f), 0.07f);
        float b3 = band(y - 0.68f - 0.08f * (float) Math.sin(x * 8 + 3), 0.06f);
        c = lerp(c, 0x3CFF9E, b1 * 0.85f);
        c = lerp(c, 0x2BD5FF, b2 * 0.75f);
        c = lerp(c, 0xB15CFF, b3 * 0.7f);
        return star(c, x, y, 0.008f);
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

    private static int rainbow(float x, float y) {
        float h = (y * 0.85f + x * 0.1f) % 1f;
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

    private static int star(int c, float x, float y, float density) {
        int sx = (int) (x * 60), sy = (int) (y * 96);
        if (hash(sx, sy) < density) return lerp(c, 0xFFFFFF, 0.85f);
        return c;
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
