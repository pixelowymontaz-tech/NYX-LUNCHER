package dev.nyx.client.ui;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;

import java.io.InputStream;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Shadery przez Iris (refleksja – Iris jest opcjonalny): włącz/wyłącz, wybór paczki
 * i pobieranie popularnych paczek z Modrinth jednym kliknięciem.
 */
public final class Shaders {
    /** Paczka: id projektu w Modrinth, nazwa, opis (klucz), „waga” (1 lekka … 3 ciężka). */
    public record Pack(String project, String name, String desc, int weight) {
    }

    public static final List<Pack> PACKS = List.of(
            new Pack("HVnmMxH1", "Complementary Reimagined", "nyx.shader.desc.comp", 2),
            new Pack("R6NEzAwj", "Complementary Unbound", "nyx.shader.desc.unbound", 3),
            new Pack("Q1vvjJYV", "BSL Shaders", "nyx.shader.desc.bsl", 2),
            new Pack("lLqFfGNs", "Photon", "nyx.shader.desc.photon", 3),
            new Pack("EpQFjzrQ", "Solas", "nyx.shader.desc.solas", 3),
            new Pack("izsIPI7a", "MakeUp Ultra Fast", "nyx.shader.desc.makeup", 1),
            new Pack("UaS8ROxa", "Miniature", "nyx.shader.desc.mini", 1));

    /** Postęp pobierania 0..1 (−1 błąd) dla id projektu. */
    public static final Map<String, Float> progress = new ConcurrentHashMap<>();
    /** Nazwa pliku paczki dla id projektu (po pobraniu). */
    private static final Map<String, String> files = new ConcurrentHashMap<>();
    private static final HttpClient HTTP = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(8)).build();

    private Shaders() {
    }

    public static boolean available() {
        return FabricLoader.getInstance().isModLoaded("iris");
    }

    public static Path dir() {
        return FabricLoader.getInstance().getGameDir().resolve("shaderpacks");
    }

    private static Object irisConfig() throws Exception {
        return Class.forName("net.irisshaders.iris.Iris").getMethod("getIrisConfig").invoke(null);
    }

    private static boolean enabledCache;
    private static long enabledAt;

    /** Stan Iris – odczyt przez refleksję najwyżej co 500 ms. */
    public static boolean enabled() {
        long now = System.currentTimeMillis();
        if (now - enabledAt < 500) return enabledCache;
        enabledAt = now;
        enabledCache = readEnabled();
        return enabledCache;
    }

    private static boolean readEnabled() {
        if (!available()) return false;
        try {
            Object cfg = irisConfig();
            boolean on = (boolean) cfg.getClass().getMethod("areShadersEnabled").invoke(cfg);
            return on && !current().isEmpty();
        } catch (Exception e) {
            return false;
        }
    }

    /** Aktualnie wybrana paczka (nazwa pliku) albo "". */
    public static String current() {
        try {
            Object cfg = irisConfig();
            @SuppressWarnings("unchecked")
            java.util.Optional<String> n = (java.util.Optional<String>) cfg.getClass().getMethod("getShaderPackName").invoke(cfg);
            return n.orElse("");
        } catch (Exception e) {
            return "";
        }
    }

    public static void setEnabled(boolean v) {
        if (!available()) return;
        if (v && current().isEmpty()) {
            // nic nie wybrane – weź pierwszą zainstalowaną albo pobierz lekką paczkę
            List<String> inst = installed();
            if (!inst.isEmpty()) select(inst.get(0));
            else download(PACKS.get(0));
            return;
        }
        Minecraft.getInstance().execute(() -> {
            try {
                Object cfg = irisConfig();
                cfg.getClass().getMethod("setShadersEnabled", boolean.class).invoke(cfg, v);
                cfg.getClass().getMethod("save").invoke(cfg);
                enabledAt = 0;
                installedAt = 0;
                Class.forName("net.irisshaders.iris.Iris").getMethod("reload").invoke(null);
            } catch (Exception e) {
                System.err.println("[Nyx] Iris: " + e);
            }
        });
    }

    /** Wybierz paczkę (nazwa pliku w shaderpacks) i włącz shadery. */
    public static void select(String file) {
        Minecraft.getInstance().execute(() -> {
            try {
                Object cfg = irisConfig();
                cfg.getClass().getMethod("setShaderPackName", String.class).invoke(cfg, file);
                cfg.getClass().getMethod("setShadersEnabled", boolean.class).invoke(cfg, true);
                cfg.getClass().getMethod("save").invoke(cfg);
                enabledAt = 0;
                installedAt = 0;
                Class.forName("net.irisshaders.iris.Iris").getMethod("reload").invoke(null);
            } catch (Exception e) {
                System.err.println("[Nyx] Iris: " + e);
            }
        });
    }

    private static List<String> installedCache;
    private static long installedAt;

    /** Lista paczek – folder czytany najwyżej raz na sekundę (panel pyta co klatkę). */
    public static List<String> installed() {
        long now = System.currentTimeMillis();
        if (installedCache != null && now - installedAt < 1000) return installedCache;
        installedAt = now;
        installedCache = scan();
        return installedCache;
    }

    private static List<String> scan() {
        List<String> out = new ArrayList<>();
        try (var s = Files.list(dir())) {
            s.forEach(p -> {
                String n = p.getFileName().toString();
                if (n.endsWith(".zip") || Files.isDirectory(p)) out.add(n);
            });
        } catch (Exception ignored) {
        }
        out.sort(String::compareToIgnoreCase);
        return out;
    }

    /** Plik paczki w shaderpacks (jeśli już jest). */
    public static String fileOf(Pack p) {
        String f = files.get(p.project());
        if (f != null && Files.exists(dir().resolve(f))) return f;
        String key = p.name().toLowerCase().replaceAll("[^a-z]", "");
        for (String n : installed()) {
            String k = n.toLowerCase().replaceAll("[^a-z]", "");
            if (k.startsWith(key) || k.contains(key)) return n;
        }
        return null;
    }

    /** Pobierz paczkę z Modrinth (w tle) i od razu ją włącz. */
    public static void download(Pack p) {
        if (progress.containsKey(p.project()) && progress.get(p.project()) >= 0) return;
        progress.put(p.project(), 0f);
        Thread t = new Thread(() -> {
            try {
                String mc = SharedConstants.getCurrentVersion().name();
                String url = "https://api.modrinth.com/v2/project/" + p.project() + "/version?loaders="
                        + URLEncoder.encode("[\"iris\"]", StandardCharsets.UTF_8) + "&game_versions="
                        + URLEncoder.encode("[\"" + mc + "\"]", StandardCharsets.UTF_8);
                HttpResponse<String> list = HTTP.send(HttpRequest.newBuilder(URI.create(url)).header("User-Agent", "NyxClient/1.0").build(),
                        HttpResponse.BodyHandlers.ofString());
                JsonArray arr = new Gson().fromJson(list.body(), JsonArray.class);
                if (arr == null || arr.isEmpty()) throw new IllegalStateException("brak wersji");
                JsonArray filesArr = arr.get(0).getAsJsonObject().getAsJsonArray("files");
                JsonObject file = filesArr.get(0).getAsJsonObject();
                for (var e : filesArr) if (e.getAsJsonObject().get("primary").getAsBoolean()) file = e.getAsJsonObject();
                String name = file.get("filename").getAsString();
                long size = file.get("size").getAsLong();
                Files.createDirectories(dir());
                Path tmp = dir().resolve(name + ".part");
                HttpResponse<InputStream> res = HTTP.send(HttpRequest.newBuilder(URI.create(file.get("url").getAsString()))
                        .header("User-Agent", "NyxClient/1.0").build(), HttpResponse.BodyHandlers.ofInputStream());
                try (InputStream in = res.body(); var out = Files.newOutputStream(tmp)) {
                    byte[] buf = new byte[65536];
                    long got = 0;
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                        got += n;
                        progress.put(p.project(), Math.min(0.99f, got / (float) Math.max(1, size)));
                    }
                }
                Files.move(tmp, dir().resolve(name), StandardCopyOption.REPLACE_EXISTING);
                installedAt = 0;
                files.put(p.project(), name);
                progress.remove(p.project());
                select(name);
            } catch (Exception e) {
                System.err.println("[Nyx] Shader " + p.name() + ": " + e);
                progress.put(p.project(), -1f);
            }
        }, "Nyx shader download");
        t.setDaemon(true);
        t.start();
    }

    /** Ekran ustawień Irisa (opcje paczki). */
    public static void openIrisScreen(net.minecraft.client.gui.screens.Screen parent) {
        try {
            Object api = Class.forName("net.irisshaders.iris.api.v0.IrisApi").getMethod("getInstance").invoke(null);
            Object scr = api.getClass().getMethod("openMainIrisScreenObj", Object.class).invoke(api, parent);
            if (scr instanceof net.minecraft.client.gui.screens.Screen s) Minecraft.getInstance().setScreen(s);
        } catch (Exception e) {
            System.err.println("[Nyx] Iris screen: " + e);
        }
    }
}
