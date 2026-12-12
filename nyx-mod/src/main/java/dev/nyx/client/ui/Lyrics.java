package dev.nyx.client.ui;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Teksty piosenek z czasami (LRCLIB, bez logowania) dla aktualnie granego utworu.
 * Czasy słów: z rozszerzonego LRC, a gdy ich brak – rozłożone w czasie wersu.
 */
public final class Lyrics {
    public enum State { IDLE, LOADING, SYNCED, PLAIN, NONE }

    /** Wers: początek, koniec, słowa i czas startu każdego słowa (w sekundach). */
    public record Line(double t, double end, String text, String[] words, double[] wordT) {
        public boolean blank() {
            return words.length == 0;
        }
    }

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(6))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Nyx Lyrics");
        t.setDaemon(true);
        return t;
    });
    private static final Gson GSON = new Gson();
    private static final Path CACHE = FabricLoader.getInstance().getConfigDir().resolve("nyx").resolve("lyrics2");
    private static final Pattern TIME = Pattern.compile("\\[(\\d{1,3}):(\\d{1,2}(?:[.:]\\d{1,3})?)]");
    private static final Pattern WORD_TIME = Pattern.compile("<(\\d{1,3}):(\\d{1,2}(?:[.:]\\d{1,3})?)>");
    private static final Set<String> MISSING = Collections.synchronizedSet(new HashSet<>());

    private static volatile List<Line> lines = List.of();
    private static volatile State state = State.IDLE;
    private static volatile String key = "";
    private static volatile double keyDur;

    private Lyrics() {
    }

    public static State state() {
        return state;
    }

    public static List<Line> lines() {
        return lines;
    }

    /** Pilnuje, czy tekst jest dla aktualnego utworu – wołane co tick. */
    public static void update() {
        if (!NowPlaying.active) return;
        String artist = NowPlaying.artist, title = NowPlaying.title;
        String k = artist + "|" + title;
        double d0 = NowPlaying.duration();
        // ta sama piosenka – ale gdy nie znaleziono tekstu, a długość się poprawiła (Windows podaje ją z opóźnieniem), spróbuj ponownie
        if (k.equals(key) && !(state == State.NONE && Math.abs(d0 - keyDur) > 2)) return;
        key = k;
        keyDur = d0;
        lines = List.of();
        state = State.LOADING;
        double dur = NowPlaying.duration();
        EXEC.submit(() -> load(k, artist, title, dur));
    }

    /** Indeks wersu, który trwa w chwili {@code pos} (−1 przed pierwszym). */
    public static int index(double pos) {
        List<Line> l = lines;
        int lo = 0, hi = l.size() - 1, best = -1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (l.get(mid).t() <= pos) {
                best = mid;
                lo = mid + 1;
            } else {
                hi = mid - 1;
            }
        }
        return best;
    }

    private static void load(String k, String artist, String title, double dur) {
        List<Line> result = null;
        State st = State.NONE;
        try {
            JsonObject o = readCache(k);
            String mk = k + "|" + Math.round(dur);
            if (o == null && !MISSING.contains(mk)) {
                o = fetch(artist, title, dur);
                if (o != null) writeCache(k, o);
                else MISSING.add(mk);
            }
            if (o != null) {
                String synced = str(o, "syncedLyrics"), plain = str(o, "plainLyrics");
                double d = dur > 0 ? dur : o.has("duration") && !o.get("duration").isJsonNull() ? o.get("duration").getAsDouble() : 0;
                if (synced != null && !synced.isBlank()) {
                    result = parseLrc(synced, d);
                    st = State.SYNCED;
                } else if (plain != null && !plain.isBlank() && d > 0) {
                    result = spread(plain, d);
                    st = State.PLAIN;
                }
            }
        } catch (Exception e) {
            System.err.println("[Nyx] Lyrics: " + e);
        }
        if (!k.equals(key)) return; // w międzyczasie zmienił się utwór
        if (result == null || result.isEmpty()) {
            lines = List.of();
            state = State.NONE;
        } else {
            lines = result;
            state = st;
        }
    }

    // ── LRCLIB ──

    private static JsonObject fetch(String artist, String title, double dur) throws Exception {
        if (dur > 0) {
            JsonElement e = get("https://lrclib.net/api/get?artist_name=" + enc(artist) + "&track_name=" + enc(title)
                    + "&duration=" + Math.round(dur));
            if (e != null && e.isJsonObject() && hasLyrics(e.getAsJsonObject())) return e.getAsJsonObject();
        }
        JsonObject best = pick(get("https://lrclib.net/api/search?track_name=" + enc(title) + "&artist_name=" + enc(artist)), dur, artist);
        if (best != null) return best;
        // tytuł bez dopisków typu „(feat. …)”, „- Remastered”, „[Official Video]” i pierwszy wykonawca
        String t = cleanTitle(title), a = artist.split(",|&| feat\\.| ft\\.| x ")[0].trim();
        best = pick(get("https://lrclib.net/api/search?q=" + enc(a + " " + t)), dur, artist);
        return best;
    }

    private static boolean hasLyrics(JsonObject o) {
        String s = str(o, "syncedLyrics"), p = str(o, "plainLyrics");
        return (s != null && !s.isBlank()) || (p != null && !p.isBlank());
    }

    /** Najlepszy wynik wyszukiwania: z czasami i o zbliżonej długości. */
    private static String norm(String s) {
        return s == null ? "" : java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    /** Ten sam wykonawca – żeby nie brać tekstu innej piosenki o podobnym tytule. */
    private static boolean sameArtist(JsonObject o, String artist) {
        String got = norm(str(o, "artistName"));
        if (got.isEmpty()) return false;
        for (String part : artist.split(",|&| feat\\.| ft\\.| x ")) {
            String p = norm(part);
            if (!p.isEmpty() && (got.contains(p) || p.contains(got))) return true;
        }
        return false;
    }

    private static JsonObject pick(JsonElement e, double dur, String artist) {
        if (e == null || !e.isJsonArray()) return null;
        JsonArray arr = e.getAsJsonArray();
        JsonObject best = null;
        double bestScore = Double.MAX_VALUE;
        for (JsonElement x : arr) {
            if (!x.isJsonObject()) continue;
            JsonObject o = x.getAsJsonObject();
            if (!hasLyrics(o) || !sameArtist(o, artist)) continue;
            String s = str(o, "syncedLyrics");
            double d = o.has("duration") && !o.get("duration").isJsonNull() ? o.get("duration").getAsDouble() : 0;
            double score = (s != null && !s.isBlank() ? 0 : 1000) + (dur > 0 && d > 0 ? Math.abs(d - dur) : 50);
            if (score < bestScore) {
                bestScore = score;
                best = o;
            }
        }
        // z czasami, ale zupełnie inna długość – raczej inna wersja utworu
        if (best != null && dur > 0 && (bestScore > 15 && bestScore < 1000 || bestScore > 1065)) return null;
        return best;
    }

    static String cleanTitle(String t) {
        String s = t.replaceAll("\\s*[(\\[][^)\\]]*[)\\]]", "");
        int dash = s.indexOf(" - ");
        if (dash > 0) s = s.substring(0, dash);
        return s.trim().isEmpty() ? t : s.trim();
    }

    private static JsonElement get(String url) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(10))
                .header("User-Agent", "NyxClient/1.0")
                .GET().build();
        HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (res.statusCode() != 200) return null;
        return GSON.fromJson(res.body(), JsonElement.class);
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : null;
    }

    // ── pamięć podręczna ──

    private static Path cacheFile(String k) {
        return CACHE.resolve(Integer.toHexString(k.toLowerCase(Locale.ROOT).hashCode()) + ".json");
    }

    private static JsonObject readCache(String k) {
        try {
            Path f = cacheFile(k);
            if (Files.exists(f)) return GSON.fromJson(Files.readString(f), JsonObject.class);
        } catch (Exception ignored) {
        }
        return null;
    }

    private static void writeCache(String k, JsonObject o) {
        try {
            Files.createDirectories(CACHE);
            JsonObject c = new JsonObject();
            for (String f : new String[]{"syncedLyrics", "plainLyrics", "duration"}) {
                if (o.has(f)) c.add(f, o.get(f));
            }
            Files.writeString(cacheFile(k), GSON.toJson(c));
        } catch (Exception ignored) {
        }
    }

    // ── parsowanie ──

    private static double secs(String m, String s) {
        return Integer.parseInt(m) * 60 + Double.parseDouble(s.replace(':', '.'));
    }

    static List<Line> parseLrc(String lrc, double dur) {
        record Raw(double t, String text) {
        }
        List<Raw> raw = new ArrayList<>();
        for (String row : lrc.split("\\r?\\n")) {
            Matcher m = TIME.matcher(row);
            List<Double> times = new ArrayList<>();
            int end = 0;
            while (m.find() && m.start() == end) {
                times.add(secs(m.group(1), m.group(2)));
                end = m.end();
            }
            if (times.isEmpty()) continue;
            String text = row.substring(end).trim();
            for (double t : times) raw.add(new Raw(t, text));
        }
        raw.sort((a, b) -> Double.compare(a.t, b.t));
        List<Line> out = new ArrayList<>();
        for (int i = 0; i < raw.size(); i++) {
            Raw r = raw.get(i);
            double next = i + 1 < raw.size() ? raw.get(i + 1).t : (dur > r.t ? dur : r.t + 6);
            out.add(line(r.t, next, r.text));
        }
        return out;
    }

    /** Wers z czasami słów: z tagów &lt;mm:ss&gt; albo rozłożony według liczby liter. */
    private static Line line(double t, double end, String text) {
        List<String> words = new ArrayList<>();
        List<Double> times = new ArrayList<>();
        Matcher m = WORD_TIME.matcher(text);
        if (m.find()) {
            m.reset();
            double cur = t;
            int last = 0;
            StringBuilder plain = new StringBuilder();
            while (m.find()) {
                addWords(text.substring(last, m.start()), cur, words, times);
                cur = secs(m.group(1), m.group(2));
                last = m.end();
            }
            addWords(text.substring(last), cur, words, times);
            for (String w : words) plain.append(plain.isEmpty() ? "" : " ").append(w);
            double[] wt = times.stream().mapToDouble(Double::doubleValue).toArray();
            return new Line(t, end, plain.toString(), words.toArray(String[]::new), wt);
        }
        String clean = text.replaceAll("\\s+", " ").trim();
        String[] w = clean.isEmpty() ? new String[0] : clean.split(" ");
        double[] wt = new double[w.length];
        int total = 0;
        for (String s : w) total += s.length() + 1;
        // śpiewana część jest zwykle krótsza niż przerwa do następnego wersu
        double sung = Math.max(0.3, Math.min(end - t - 0.1, total * 0.075 + 0.35));
        int acc = 0;
        for (int i = 0; i < w.length; i++) {
            wt[i] = t + sung * acc / Math.max(1, total);
            acc += w[i].length() + 1;
        }
        return new Line(t, end, clean, w, wt);
    }

    private static void addWords(String part, double time, List<String> words, List<Double> times) {
        for (String w : part.trim().split("\\s+")) {
            if (!w.isEmpty()) {
                words.add(w);
                times.add(time);
            }
        }
    }

    /** Tekst bez czasów: wersy rozłożone równo na długość utworu. */
    static List<Line> spread(String plain, double dur) {
        List<String> rows = new ArrayList<>();
        for (String r : plain.split("\\r?\\n")) {
            if (!r.isBlank()) rows.add(r.trim());
        }
        List<Line> out = new ArrayList<>();
        double start = Math.min(10, dur * 0.06), span = dur * 0.92 - start;
        for (int i = 0; i < rows.size(); i++) {
            double t = start + span * i / rows.size(), end = start + span * (i + 1) / rows.size();
            out.add(line(t, end, rows.get(i)));
        }
        return out;
    }
}
