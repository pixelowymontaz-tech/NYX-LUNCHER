package dev.nyx.client.ui;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.nyx.client.compat.C;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.TargetDataLine;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;
import java.util.Locale;

/**
 * Komendy głosowe do waypointów: „zapisz waypoint pułapka 120 64 minus 300”, „usuń waypoint pułapka”.
 * Mikrofon nasłuchuje stale (albo tylko z wciśniętym klawiszem); wypowiedzi rozpoznaje Google Gemini,
 * a odpowiedź czyta lektor Windows. Klucz API leży tylko lokalnie w config/nyx/gemini.key.
 */
public final class VoiceCmd {
    private static final AudioFormat FMT = new AudioFormat(16000f, 16, 1, true, false);
    /** Ramka 30 ms. */
    private static final int FRAME = 480;
    private static final String[] MODELS = {"gemini-flash-latest", "gemini-2.5-flash"};
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();

    private static Thread thread;
    private static volatile boolean running, pttDown, busy;
    private static volatile String status = "";
    private static volatile long lastSent;
    private static String key;
    private static volatile long micFail;
    private static boolean keyRead;

    private VoiceCmd() {
    }

    // ── klucz API ──

    private static Path keyFile() {
        return FabricLoader.getInstance().getConfigDir().resolve("nyx").resolve("gemini.key");
    }

    public static String key() {
        if (!keyRead) {
            keyRead = true;
            try {
                Path f = keyFile();
                if (Files.exists(f)) key = Files.readString(f, StandardCharsets.UTF_8).trim();
            } catch (Exception e) {
                key = null;
            }
        }
        return key == null || key.isEmpty() ? null : key;
    }

    /** Klucz ze schowka (przycisk w panelu). */
    public static boolean pasteKey() {
        String clip = Minecraft.getInstance().keyboardHandler.getClipboard();
        if (clip == null) return false;
        clip = clip.trim();
        if (clip.length() < 20 || clip.contains(" ") || clip.contains("\n")) return false;
        try {
            Path f = keyFile();
            Files.createDirectories(f.getParent());
            Files.writeString(f, clip, StandardCharsets.UTF_8);
            key = clip;
            keyRead = true;
            status = "";
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static void removeKey() {
        try {
            Files.deleteIfExists(keyFile());
        } catch (Exception ignored) {
        }
        key = null;
        keyRead = true;
    }

    public static String status() {
        return status;
    }

    // ── nasłuch ──

    /** Co tick: start/stop mikrofonu i stan klawisza (GLFW tylko na wątku gry). */
    public static void tick(Minecraft mc) {
        MenuConfig c = MenuConfig.get();
        boolean want = c.voiceCmd && mc.level != null;
        if (want && !running && (thread == null || !thread.isAlive()) && System.currentTimeMillis() - micFail > 10000) start();
        else if (!want && running) running = false;
        pttDown = !c.vcAlways && mc.screen == null && c.vcKey > 0 && mc.getWindow() != null
                && GLFW.glfwGetKey(C.window(mc), c.vcKey) == GLFW.GLFW_PRESS;
    }

    private static void start() {
        running = true;
        thread = new Thread(VoiceCmd::loop, "Nyx voice commands");
        thread.setDaemon(true);
        thread.start();
    }

    private static void loop() {
        TargetDataLine line;
        try {
            line = AudioSystem.getTargetDataLine(FMT);
            line.open(FMT, FRAME * 2 * 8);
            line.start();
        } catch (Exception e) {
            status = "mic";
            micFail = System.currentTimeMillis();
            running = false;
            System.err.println("[Nyx] Mikrofon: " + e);
            return;
        }
        status = "";
        byte[] frame = new byte[FRAME * 2];
        ByteArrayOutputStream seg = new ByteArrayOutputStream();
        // 300 ms przed początkiem mowy (żeby nie uciąć pierwszej sylaby)
        byte[][] pre = new byte[10][];
        int preI = 0, loud = 0, quiet = 0;
        boolean speaking = false;
        double noise = 200;
        try {
            while (running) {
                int n = line.read(frame, 0, frame.length);
                if (n <= 0) continue;
                MenuConfig c = MenuConfig.get();
                double rms = rms(frame, n);
                boolean voice;
                if (c.vcAlways) {
                    double thr = Math.max(250 + (1 - c.vcSensitivity) * 1800, noise * 3);
                    voice = rms > thr;
                    if (!speaking && !voice) noise = noise * 0.97 + rms * 0.03;
                } else {
                    voice = pttDown;
                }
                if (!speaking) {
                    pre[preI] = java.util.Arrays.copyOf(frame, n);
                    preI = (preI + 1) % pre.length;
                    loud = voice ? loud + 1 : 0;
                    if (loud >= (c.vcAlways ? 3 : 1)) {
                        speaking = true;
                        quiet = 0;
                        seg.reset();
                        for (int i = 0; i < pre.length; i++) {
                            byte[] b = pre[(preI + i) % pre.length];
                            if (b != null) seg.write(b, 0, b.length);
                        }
                    }
                    continue;
                }
                seg.write(frame, 0, n);
                quiet = voice ? 0 : quiet + 1;
                int frames = seg.size() / (FRAME * 2);
                // koniec wypowiedzi: 0,7 s ciszy (puszczony klawisz), albo 9 s mowy
                boolean end = c.vcAlways ? quiet >= 23 : !pttDown;
                if (end || frames > 300) {
                    speaking = false;
                    loud = 0;
                    java.util.Arrays.fill(pre, null);
                    byte[] pcm = seg.toByteArray();
                    // za krótkie (stuknięcie, kaszlnięcie) albo poprzednie jeszcze się liczy – pomijamy
                    if (pcm.length >= 16000 * 2 * 0.6 && !busy && System.currentTimeMillis() - lastSent > 1500) send(pcm);
                }
            }
        } finally {
            line.stop();
            line.close();
        }
    }

    private static double rms(byte[] b, int n) {
        long sum = 0;
        int cnt = n / 2;
        for (int i = 0; i + 1 < n; i += 2) {
            int s = (short) ((b[i] & 0xFF) | (b[i + 1] << 8));
            sum += (long) s * s;
        }
        return cnt == 0 ? 0 : Math.sqrt(sum / (double) cnt);
    }

    // ── Gemini ──

    private static void send(byte[] pcm) {
        busy = true;
        lastSent = System.currentTimeMillis();
        Minecraft mc = Minecraft.getInstance();
        boolean pl = !mc.options.languageCode.toLowerCase(Locale.ROOT).startsWith("en");
        String pos = mc.player == null ? "nieznana" : (int) Math.floor(mc.player.getX()) + ", " + (int) Math.floor(mc.player.getY()) + ", "
                + (int) Math.floor(mc.player.getZ());
        String prompt = "Jesteś asystentem głosowym w Minecrafcie. Posłuchaj nagrania gracza. Reaguj TYLKO, gdy gracz wyraźnie wydaje "
                + "komendę o waypoincie (słowa typu: waypoint, łejpoint, punkt, znacznik). Każda inna mowa (rozmowa z kolegami, gra) = action \"none\".\n"
                + "Pozycja gracza: " + pos + ". Istniejące waypointy: " + Waypoints.describe() + ".\n"
                + "Zwróć wyłącznie JSON: {\"action\":\"add\"|\"remove\"|\"clear\"|\"list\"|\"none\",\"name\":string|null,"
                + "\"x\":int|null,\"y\":int|null,\"z\":int|null,\"reply\":string,\"lang\":\"pl\"|\"en\"}.\n"
                + "Gracz może mówić po polsku albo po angielsku (\"save waypoint\", \"remove waypoint\") – niezależnie od języka gry. "
                + "lang = język, w którym mówił gracz.\n"
                + "add: zapisz/dodaj waypoint. Liczby gracz zwykle mówi słownie (\"minus tysiąc czterysta\" = -1400, \"osiemset dwadzieścia\" = 820) "
                + "i rozdziela je słowem \"na\", \"i\" albo przecinkiem. Trzy liczby = x y z, dwie liczby = x z (y null – gracz pomija wysokość). "
                + "Przykład: \"zapisz waypoint minus tysiąc czterysta na osiemset dwadzieścia\" → x -1400, y null, z 820. "
                + "Bez liczb albo \"tutaj\" = pozycja gracza. name = nazwa, jeśli padła (np. \"pułapka\"), inaczej null.\n"
                + "remove: usuń waypoint – name najbardziej pasująca nazwa z listy; bez nazwy name null (usunie najbliższy).\n"
                + "clear: usuń wszystkie waypointy. list: wymień waypointy.\n"
                + "reply: bardzo krótkie potwierdzenie w języku, w którym mówił gracz, np. \"Zapisano waypoint pułapka: 120, 64, -300\" "
                + "albo \"Saved waypoint trap: 120, 64, -300\". "
                + "Dla none reply = \"\".";
        String wavB64 = Base64.getEncoder().encodeToString(wav(pcm));
        // bez własnego klucza: przez serwer Nyx (klucz Google jest tylko tam)
        if (key() == null) {
            proxy(prompt, wavB64, pl);
            return;
        }
        JsonObject body = new JsonObject();
        JsonArray contents = new JsonArray();
        JsonObject content = new JsonObject();
        JsonArray parts = new JsonArray();
        JsonObject text = new JsonObject();
        text.addProperty("text", prompt);
        parts.add(text);
        JsonObject audio = new JsonObject();
        JsonObject inline = new JsonObject();
        inline.addProperty("mime_type", "audio/wav");
        inline.addProperty("data", wavB64);
        audio.add("inline_data", inline);
        parts.add(audio);
        content.add("parts", parts);
        contents.add(content);
        body.add("contents", contents);
        JsonObject gen = new JsonObject();
        gen.addProperty("responseMimeType", "application/json");
        gen.addProperty("temperature", 0);
        body.add("generationConfig", gen);
        request(body.toString(), 0, pl);
    }

    /** Zapytanie przez serwer Nyx, podpisane kluczem gracza z certyfikatem Mojanga (jak kosmetyki). */
    private static void proxy(String prompt, String wavB64, boolean pl) {
        Minecraft mc = Minecraft.getInstance();
        java.util.UUID uuid = mc.getUser().getProfileId();
        Thread t = new Thread(() -> {
            try {
                java.util.Optional<net.minecraft.world.entity.player.ProfileKeyPair> kp = mc.getProfileKeyPairManager().prepareKeyPair()
                        .get(20, java.util.concurrent.TimeUnit.SECONDS);
                if (kp.isEmpty()) {
                    status = "premium";
                    return;
                }
                var pub = kp.get().publicKey().data();
                byte[] nb = new byte[16];
                new java.security.SecureRandom().nextBytes(nb);
                String id = uuid.toString().replace("-", "");
                JsonObject msg = new JsonObject();
                msg.addProperty("uuid", id);
                msg.addProperty("time", System.currentTimeMillis());
                msg.addProperty("nonce", java.util.HexFormat.of().formatHex(nb));
                msg.addProperty("prompt", prompt);
                msg.addProperty("audio", wavB64);
                String payload = msg.toString();
                java.security.Signature sig = java.security.Signature.getInstance("SHA256withRSA");
                sig.initSign(kp.get().privateKey());
                sig.update(payload.getBytes(StandardCharsets.UTF_8));
                Base64.Encoder enc = Base64.getEncoder();
                JsonObject body = new JsonObject();
                body.addProperty("uuid", id);
                body.addProperty("expires", pub.expiresAt().toEpochMilli());
                body.addProperty("key", enc.encodeToString(pub.key().getEncoded()));
                body.addProperty("keySignature", enc.encodeToString(pub.keySignature()));
                body.addProperty("payload", payload);
                body.addProperty("signature", enc.encodeToString(sig.sign()));
                // HTTP/1.1: większe nagrania przez HTTP/2 w Javie potrafią utknąć
                HttpRequest req = HttpRequest.newBuilder(URI.create(Cosmetics.API + "/v1/voice")).version(HttpClient.Version.HTTP_1_1)
                        .timeout(Duration.ofSeconds(40))
                        .header("content-type", "application/json").header("user-agent", "NyxClient")
                        .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8)).build();
                HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                switch (res.statusCode()) {
                    case 200 -> {
                        status = "ok";
                        JsonObject cmd = parse(res.body());
                        if (cmd != null) mc.execute(() -> run(cmd, pl));
                    }
                    case 429 -> status = "limit";
                    case 403 -> status = "premium";
                    case 503 -> status = "server";
                    case 504 -> status = "slow";
                    default -> {
                        status = "error";
                        System.err.println("[Nyx] Komendy głosowe: serwer " + res.statusCode() + " " + res.body());
                    }
                }
            } catch (Exception e) {
                status = "net";
                System.err.println("[Nyx] Komendy głosowe: " + e);
            } finally {
                busy = false;
            }
        }, "Nyx voice request");
        t.setDaemon(true);
        t.start();
    }

    private static void request(String body, int model, boolean pl) {
        HttpRequest req = HttpRequest.newBuilder(URI.create("https://generativelanguage.googleapis.com/v1beta/models/" + MODELS[model] + ":generateContent"))
                .timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/json")
                .header("x-goog-api-key", key() == null ? "" : key())
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8)).build();
        HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)).whenComplete((res, err) -> {
            try {
                if (err != null) {
                    status = "net";
                    return;
                }
                if (res.statusCode() == 404 && model + 1 < MODELS.length) {
                    request(body, model + 1, pl);
                    return;
                }
                if (res.statusCode() == 400 || res.statusCode() == 401 || res.statusCode() == 403) {
                    status = "key";
                    return;
                }
                if (res.statusCode() == 429) {
                    status = "limit";
                    return;
                }
                if (res.statusCode() != 200) {
                    status = "http " + res.statusCode();
                    return;
                }
                status = "ok";
                JsonObject cmd = parse(res.body());
                if (cmd != null) Minecraft.getInstance().execute(() -> run(cmd, pl));
            } catch (Exception e) {
                System.err.println("[Nyx] Komendy głosowe: " + e);
            } finally {
                if (!(err == null && res != null && res.statusCode() == 404 && model + 1 < MODELS.length)) busy = false;
            }
        });
    }

    private static JsonObject parse(String response) {
        JsonObject r = JsonParser.parseString(response).getAsJsonObject();
        JsonArray cands = r.getAsJsonArray("candidates");
        if (cands == null || cands.isEmpty()) return null;
        JsonArray parts = cands.get(0).getAsJsonObject().getAsJsonObject("content").getAsJsonArray("parts");
        StringBuilder sb = new StringBuilder();
        for (JsonElement p : parts) if (p.getAsJsonObject().has("text")) sb.append(p.getAsJsonObject().get("text").getAsString());
        String s = sb.toString().trim();
        if (s.startsWith("```")) s = s.replaceAll("^```(json)?", "").replaceAll("```$", "").trim();
        JsonElement e = JsonParser.parseString(s);
        if (e.isJsonArray() && !e.getAsJsonArray().isEmpty()) e = e.getAsJsonArray().get(0);
        return e.isJsonObject() ? e.getAsJsonObject() : null;
    }

    private static Integer num(JsonObject o, String k) {
        JsonElement e = o.get(k);
        if (e == null || e.isJsonNull()) return null;
        try {
            return (int) Math.floor(e.getAsDouble());
        } catch (Exception ex) {
            return null;
        }
    }

    private static String str(JsonObject o, String k) {
        JsonElement e = o.get(k);
        return e == null || e.isJsonNull() ? null : e.getAsString();
    }

    /** Wykonanie komendy (wątek gry). */
    private static void run(JsonObject o, boolean pl) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        String action = str(o, "action");
        if (action == null || action.equals("none")) return;
        String reply = str(o, "reply");
        String l = str(o, "lang");
        replyLang = "en".equalsIgnoreCase(l) ? "en" : "pl".equalsIgnoreCase(l) ? "pl" : null;
        String name = str(o, "name");
        Component sub;
        switch (action) {
            case "add" -> {
                Integer x = num(o, "x"), y = num(o, "y"), z = num(o, "z");
                if (x == null || z == null) {
                    x = (int) Math.floor(mc.player.getX());
                    z = (int) Math.floor(mc.player.getZ());
                    if (y == null) y = (int) Math.floor(mc.player.getY());
                }
                Waypoints.Wp w = Waypoints.add(name, x, y, z);
                sub = Component.literal(w.name + ": " + w.x + ", " + (w.y == null ? "~" : w.y) + ", " + w.z);
                feedback(Component.translatable("nyx.vc.added"), sub, reply);
            }
            case "remove" -> {
                Waypoints.Wp w = Waypoints.remove(name);
                if (w == null) feedback(Component.translatable("nyx.vc.notFound"), Component.literal(name == null ? "" : name),
                        Component.translatable("nyx.vc.notFound").getString());
                else feedback(Component.translatable("nyx.vc.removed"), Component.literal(w.name), reply);
            }
            case "clear" -> {
                int n = Waypoints.clear();
                feedback(Component.translatable("nyx.vc.cleared"), Component.literal(String.valueOf(n)), reply);
            }
            case "list" -> feedback(Component.translatable("nyx.vc.list"), Component.literal(Waypoints.describe()), reply);
            default -> {
            }
        }
    }

    /** Język odpowiedzi lektora: ten, w którym mówił gracz (z odpowiedzi AI), inaczej język gry. */
    private static String replyLang;

    private static void feedback(Component title, Component sub, String reply) {
        MenuConfig c = MenuConfig.get();
        Minecraft mc = Minecraft.getInstance();
        if (c.island) NyxHud.notify(title, sub, false);
        else mc.gui.setOverlayMessage(title.copy().append(" – ").append(sub), false);
        if (c.vcReply && reply != null && !reply.isBlank()) {
            String lang = replyLang;
            if (lang == null) lang = mc.options.languageCode.toLowerCase(Locale.ROOT).startsWith("en") ? "en" : "pl";
            Voice.say(reply, lang, c.vcVolume);
        }
    }

    private static byte[] wav(byte[] pcm) {
        try (AudioInputStream in = new AudioInputStream(new ByteArrayInputStream(pcm), FMT, pcm.length / 2)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream(pcm.length + 64);
            AudioSystem.write(in, javax.sound.sampled.AudioFileFormat.Type.WAVE, out);
            return out.toByteArray();
        } catch (Exception e) {
            return new byte[0];
        }
    }
}
