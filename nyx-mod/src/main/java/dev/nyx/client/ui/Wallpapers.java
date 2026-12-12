package dev.nyx.client.ui;

import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;

/**
 * Tapety ze zdjęć: każdy plik JPG/PNG z folderu {@code config/nyx/wallpapers}
 * staje się motywem. Kolor akcentu jest wyliczany ze zdjęcia.
 * Wczytywanie odbywa się w tle, żeby nie zacinać gry.
 */
public final class Wallpapers {
    public static final Path DIR = FabricLoader.getInstance().getConfigDir().resolve("nyx").resolve("wallpapers");
    private static final List<Theme> LOADED = new CopyOnWriteArrayList<>();
    private static boolean started;

    private Wallpapers() {}

    public static List<Theme> loaded() {
        return LOADED;
    }

    public static void loadAsync() {
        if (started) return;
        started = true;
        Thread t = new Thread(Wallpapers::loadAll, "Nyx wallpapers");
        t.setDaemon(true);
        t.start();
    }

    private static void loadAll() {
        try {
            Files.createDirectories(DIR);
            List<Path> files;
            try (Stream<Path> s = Files.list(DIR)) {
                files = s.filter(p -> {
                    String n = p.getFileName().toString().toLowerCase(Locale.ROOT);
                    return n.endsWith(".png") || n.endsWith(".jpg") || n.endsWith(".jpeg");
                }).sorted().toList();
            }
            int i = 0;
            for (Path p : files) {
                try {
                    load(p, i++);
                } catch (Throwable e) {
                    System.err.println("[Nyx] Nie udało się wczytać tapety " + p + ": " + e);
                }
            }
        } catch (Throwable e) {
            System.err.println("[Nyx] Tapety: " + e);
        }
    }

    private static void load(Path file, int index) throws Exception {
        BufferedImage src = ImageIO.read(file.toFile());
        if (src == null) return;
        // pełny obraz: max 1920×1080 (pokrycie), rozmyty: mały, wygładzany przy powiększaniu
        BufferedImage big = cover(src, 1920, 1080);
        BufferedImage small = cover(src, 160, 90);
        int[] colors = palette(small);
        String name = file.getFileName().toString().replaceFirst("\\.[^.]+$", "");
        String id = "wall:" + file.getFileName();
        Identifier bgId = Identifier.fromNamespaceAndPath("nyx", "wallpaper/" + index);
        Identifier blurId = Identifier.fromNamespaceAndPath("nyx", "wallpaper/" + index + "_blur");
        NativeImage bigN = Textures.toNative(big), smallN = Textures.toNative(small);
        Minecraft.getInstance().execute(() -> {
            register(bgId, bigN);
            register(blurId, smallN);
            LOADED.add(new Theme(id, Component.literal(name), colors[0], colors[1], colors[2],
                    bgId, big.getWidth(), big.getHeight(), blurId, small.getWidth(), small.getHeight()));
        });
    }

    private static void register(Identifier id, NativeImage img) {
        Textures.register(id, img);
    }

    private static BufferedImage cover(BufferedImage src, int w, int h) {
        double k = Math.max(w / (double) src.getWidth(), h / (double) src.getHeight());
        if (k > 1 && w > 200) {
            // nie powiększamy dużych obrazów ponad oryginał
            w = (int) Math.round(w / k);
            h = (int) Math.round(h / k);
            k = 1;
        }
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        int dw = (int) Math.round(src.getWidth() * k), dh = (int) Math.round(src.getHeight() * k);
        g.drawImage(src, (w - dw) / 2, (h - dh) / 2, dw, dh, null);
        g.dispose();
        return out;
    }

    /** Akcent, kolor płatków i panelu z najbardziej nasyconych pikseli zdjęcia. */
    private static int[] palette(BufferedImage img) {
        double sx = 0, sy = 0, wsum = 0;
        float[] hsb = new float[3];
        for (int y = 0; y < img.getHeight(); y += 2) {
            for (int x = 0; x < img.getWidth(); x += 2) {
                int c = img.getRGB(x, y);
                java.awt.Color.RGBtoHSB((c >> 16) & 255, (c >> 8) & 255, c & 255, hsb);
                double w = hsb[1] * hsb[1] * hsb[2];
                sx += Math.cos(hsb[0] * Math.PI * 2) * w;
                sy += Math.sin(hsb[0] * Math.PI * 2) * w;
                wsum += w;
            }
        }
        float hue = wsum < 1e-3 ? 0.9f : (float) ((Math.atan2(sy, sx) / (Math.PI * 2) + 1) % 1);
        int accent = 0xFF000000 | java.awt.Color.HSBtoRGB(hue, 0.55f, 0.97f) & 0xFFFFFF;
        int petal = 0xFF000000 | java.awt.Color.HSBtoRGB(hue, 0.22f, 1f) & 0xFFFFFF;
        int panel = 0xFF000000 | java.awt.Color.HSBtoRGB(hue, 0.4f, 0.14f) & 0xFFFFFF;
        return new int[]{accent, petal, panel};
    }
}
