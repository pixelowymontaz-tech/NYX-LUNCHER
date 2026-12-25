package dev.nyx.client.ui;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Locale;

/**
 * Aktualnie grana muzyka (Spotify i inne odtwarzacze) z Windows Media Session.
 * Mały skrypt PowerShell w tle wypisuje stan, a polecenia (play/pauza/dalej/wstecz)
 * dostaje przez plik. Okładka jest wyszukiwana po tytule w katalogu iTunes.
 */
public final class NowPlaying {
    public static volatile boolean active, playing;
    public static volatile String title = "", artist = "", app = "";
    private static volatile double pos, dur;
    private static volatile long stamp;
    private static volatile Identifier art;
    private static String artKey = "";
    /** Dwa żywe kolory z okładki (RGB), 0 = brak okładki. */
    public static volatile int coverA, coverB;
    private static int artCounter;
    private static Path cmdFile;
    private static Process process;

    private NowPlaying() {}

    /** Tryb testowy: stały utwór zamiast odczytu z Windows (-Dnyx.lyricsDemo=wykonawca|tytuł|długość|pozycja). */
    private static boolean demo;

    public static void demo(String spec) {
        String[] p = spec.split("\\|");
        demo = true;
        artist = p[0].replace('_', ' ');
        title = p[1].replace('_', ' ');
        app = "Spotify.exe";
        dur = Double.parseDouble(p[2]);
        pos = p.length > 3 ? Double.parseDouble(p[3]) : 0;
        stamp = System.currentTimeMillis();
        playing = true;
        active = true;
    }

    public static void start() {
        if (process != null || !System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) return;
        try {
            Path dir = Files.createTempDirectory("nyx-media");
            Path script = dir.resolve("media.ps1");
            try (InputStream in = NowPlaying.class.getResourceAsStream("/nyx/media.ps1")) {
                if (in == null) return;
                Files.copy(in, script, StandardCopyOption.REPLACE_EXISTING);
            }
            cmdFile = dir.resolve("cmd.txt");
            process = new ProcessBuilder("powershell", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass",
                    "-File", script.toString(), "-CmdFile", cmdFile.toString()).redirectErrorStream(true).start();
            Runtime.getRuntime().addShutdownHook(new Thread(() -> process.destroyForcibly()));
            Thread t = new Thread(NowPlaying::read, "Nyx now playing");
            t.setDaemon(true);
            t.start();
        } catch (Exception e) {
            System.err.println("[Nyx] Muzyka: " + e);
        }
    }

    private static void read() {
        Gson gson = new Gson();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                if (!line.startsWith("{")) continue;
                try {
                    if (demo) continue;
                    JsonObject o = gson.fromJson(line, JsonObject.class);
                    boolean act = o.get("active").getAsBoolean() && o.has("title") && !o.get("title").getAsString().isEmpty();
                    if (act) {
                        title = o.get("title").getAsString();
                        artist = o.has("artist") ? o.get("artist").getAsString() : "";
                        app = o.has("app") ? o.get("app").getAsString() : "";
                        playing = o.get("playing").getAsBoolean();
                        pos = o.get("pos").getAsDouble();
                        dur = o.get("dur").getAsDouble();
                        stamp = System.currentTimeMillis();
                        String key = artist + "|" + title;
                        if (!key.equals(artKey)) {
                            artKey = key;
                            art = null;
                            coverA = coverB = 0;
                            fetchArt(key, artist, title);
                        }
                    }
                    active = act;
                } catch (Exception ignored) {
                }
            }
        } catch (Exception ignored) {
        }
        if (!demo) active = false;
    }

    /** Okładka z katalogu iTunes (bez logowania) – w tle. */
    private static void fetchArt(String key, String artist, String title) {
        Thread t = new Thread(() -> {
            try {
                HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).followRedirects(HttpClient.Redirect.NORMAL).build();
                String q = URLEncoder.encode(artist + " " + title, StandardCharsets.UTF_8);
                String body = http.send(HttpRequest.newBuilder(URI.create("https://itunes.apple.com/search?entity=song&limit=1&term=" + q))
                        .timeout(Duration.ofSeconds(8)).build(), HttpResponse.BodyHandlers.ofString()).body();
                JsonObject o = new Gson().fromJson(body, JsonObject.class);
                if (o.getAsJsonArray("results").isEmpty()) return;
                String url = o.getAsJsonArray("results").get(0).getAsJsonObject().get("artworkUrl100").getAsString()
                        .replace("100x100bb", "300x300bb");
                byte[] bytes = http.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(8)).build(),
                        HttpResponse.BodyHandlers.ofByteArray()).body();
                BufferedImage src = ImageIO.read(new ByteArrayInputStream(bytes));
                if (src == null || !key.equals(artKey)) return;
                BufferedImage img = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);
                Graphics2D g = img.createGraphics();
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                g.drawImage(src, 0, 0, 256, 256, null);
                g.dispose();
                cover(img);
                var nat = Textures.toNative(img);
                Identifier id = Identifier.fromNamespaceAndPath("nyx", "art/" + (artCounter++));
                Minecraft.getInstance().execute(() -> {
                    if (!key.equals(artKey)) {
                        nat.close();
                        return;
                    }
                    Textures.register(id, nat);
                    // zwolnij poprzednią okładkę z pamięci GPU/RAM
                    Identifier old = art;
                    art = id;
                    if (old != null) Minecraft.getInstance().getTextureManager().release(old);
                });
            } catch (Exception ignored) {
            }
        }, "Nyx album art");
        t.setDaemon(true);
        t.start();
    }

    /** Najżywszy kolor okładki i drugi, wyraźnie inny; rozjaśnione, żeby tekst był czytelny w świecie. */
    static void cover(BufferedImage img) {
        final int n = 24;
        double[] w = new double[n], r = new double[n], g = new double[n], b = new double[n];
        float[] hsb = new float[3];
        for (int y = 0; y < img.getHeight(); y += 4) {
            for (int x = 0; x < img.getWidth(); x += 4) {
                int p = img.getRGB(x, y), pr = p >> 16 & 255, pg = p >> 8 & 255, pb = p & 255;
                java.awt.Color.RGBtoHSB(pr, pg, pb, hsb);
                if (hsb[1] < 0.18f || hsb[2] < 0.16f) continue;
                double k = hsb[1] * hsb[1] * hsb[2];
                int i = Math.min(n - 1, (int) (hsb[0] * n));
                w[i] += k;
                r[i] += pr * k;
                g[i] += pg * k;
                b[i] += pb * k;
            }
        }
        int a = 0, c = -1;
        for (int i = 1; i < n; i++) if (w[i] > w[a]) a = i;
        if (w[a] < 8) {
            // czarno-biała okładka
            coverA = 0xFFFFFF;
            coverB = 0xB8BEC9;
            return;
        }
        for (int i = 0; i < n; i++) {
            int d = Math.abs(i - a);
            if (Math.min(d, n - d) >= 3 && w[i] > w[a] * 0.08 && (c < 0 || w[i] > w[c])) c = i;
        }
        int ca = bright(r[a] / w[a], g[a] / w[a], b[a] / w[a]);
        coverB = c >= 0 ? bright(r[c] / w[c], g[c] / w[c], b[c] / w[c]) : Draw.lerpColor(ca, 0xFFFFFF, 0.55f) & 0xFFFFFF;
        coverA = ca;
    }

    private static int bright(double r, double g, double b) {
        float[] h = java.awt.Color.RGBtoHSB((int) r, (int) g, (int) b, null);
        int c = java.awt.Color.HSBtoRGB(h[0], Math.min(0.62f, h[1]), 1) & 0xFFFFFF;
        // ciemne barwy (granat, fiolet) dodatkowo w stronę bieli
        double l = (0.299 * (c >> 16 & 255) + 0.587 * (c >> 8 & 255) + 0.114 * (c & 255)) / 255;
        return l < 0.62 ? Draw.lerpColor(c, 0xFFFFFF, (float) (0.62 - l) * 1.2f) & 0xFFFFFF : c;
    }

    public static Identifier art() {
        return art;
    }

    public static double position() {
        double p = pos + (playing ? (System.currentTimeMillis() - stamp) / 1000.0 : 0);
        return dur > 0 ? Math.min(p, dur) : p;
    }

    public static double duration() {
        return dur;
    }

    public static boolean isSpotify() {
        return app.toLowerCase(Locale.ROOT).contains("spotify");
    }

    public static void command(String c) {
        if (cmdFile == null) return;
        try {
            Files.writeString(cmdFile, c);
            if (c.equals("toggle")) {
                playing = !playing;
                pos = position();
                stamp = System.currentTimeMillis();
            }
        } catch (Exception ignored) {
        }
    }

    public static String time(double s) {
        int t = (int) Math.max(0, s);
        return (t / 60) + ":" + String.format("%02d", t % 60);
    }
}
