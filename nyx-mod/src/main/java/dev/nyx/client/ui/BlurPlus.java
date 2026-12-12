package dev.nyx.client.ui;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.io.InputStream;
import java.lang.reflect.Field;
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

/**
 * Moduł „Rozmyte tło GUI” steruje modem Blur+ (Motschen): instaluje go, włącza/wyłącza rozmycie
 * i pokazuje jego ustawienia w panelu Nyx. Pola konfiguracji czytamy przez refleksję – bez zależności przy kompilacji.
 */
public final class BlurPlus {
    public static final String PROJECT = "NK39zBp2";
    private static final String MIDNIGHTLIB = "codAaoxh";
    /** Rodzaje ekranów, które moduł włącza/wyłącza razem. */
    public static final String[] SCREENS = {"blurContainers", "blurBooks", "blurSigns", "blurCommandBlocks", "blurDeathScreen", "blurTitleScreen"};
    private static final HttpClient HTTP = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(8)).build();

    /** Postęp instalacji 0..1, −1 błąd, null = nic się nie dzieje. */
    public static volatile Float progress;
    private static boolean applied;

    private BlurPlus() {
    }

    public static boolean loaded() {
        return FabricLoader.getInstance().isModLoaded("blur");
    }

    private static Path mods() {
        return FabricLoader.getInstance().getGameDir().resolve("mods");
    }

    private static final java.util.Map<String, Object[]> JAR_CACHE = new java.util.concurrent.ConcurrentHashMap<>();

    /** Czy jest jar – folder mods czytany najwyżej raz na 2 s (panel pyta co klatkę). */
    private static boolean hasJar(String prefix) {
        Object[] e = JAR_CACHE.get(prefix);
        long now = System.currentTimeMillis();
        if (e != null && now - (long) e[0] < 2000) return (boolean) e[1];
        boolean v = scanJar(prefix);
        JAR_CACHE.put(prefix, new Object[]{now, v});
        return v;
    }

    private static boolean scanJar(String prefix) {
        try (var s = Files.list(mods())) {
            return s.anyMatch(p -> {
                String n = p.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
                return n.startsWith(prefix) && n.endsWith(".jar");
            });
        } catch (Exception e) {
            return false;
        }
    }

    /** Pobrany, ale gra jeszcze nie została uruchomiona ponownie. */
    public static boolean pendingRestart() {
        return !loaded() && hasJar("blur-");
    }

    // ── konfiguracja Blur+ ──

    private static Class<?> cfg() throws ClassNotFoundException {
        return Class.forName("eu.midnightdust.blur.config.BlurConfig");
    }

    private static final java.util.Map<String, java.util.Optional<Field>> FIELDS = new java.util.concurrent.ConcurrentHashMap<>();

    /** Pole konfiguracji Blur+ (wyszukane raz). */
    private static Field field(String name) {
        if (!loaded()) return null;
        return FIELDS.computeIfAbsent(name, n -> {
            try {
                return java.util.Optional.of(cfg().getField(n));
            } catch (Exception e) {
                return java.util.Optional.empty();
            }
        }).orElse(null);
    }

    public static boolean bool(String name) {
        Field f = field(name);
        try {
            return f != null && f.getBoolean(null);
        } catch (Exception e) {
            return false;
        }
    }

    public static int integer(String name) {
        Field f = field(name);
        try {
            return f == null ? 0 : f.getInt(null);
        } catch (Exception e) {
            return 0;
        }
    }

    public static String string(String name) {
        Field f = field(name);
        try {
            return f == null ? "" : String.valueOf(f.get(null));
        } catch (Exception e) {
            return "";
        }
    }

    public static void set(String name, Object value) {
        Field f = field(name);
        if (f == null) return;
        try {
            f.set(null, value);
            write();
        } catch (Exception e) {
            System.err.println("[Nyx] Blur+ " + name + ": " + e);
        }
    }

    private static void write() {
        try {
            Class.forName("eu.midnightdust.lib.config.MidnightConfig").getMethod("write", String.class).invoke(null, "blur");
        } catch (Exception e) {
            System.err.println("[Nyx] Blur+ zapis: " + e);
        }
    }

    /** Kolor „#RRGGBB” ↔ ARGB. */
    public static int color(String name) {
        try {
            return 0xFF000000 | Integer.parseInt(string(name).replace("#", ""), 16);
        } catch (Exception e) {
            return 0xFF000000;
        }
    }

    public static void setColor(String name, int argb) {
        set(name, String.format("#%06X", argb & 0xFFFFFF));
    }

    // ── włącz/wyłącz ──

    /** Ustawienie ekranu zapamiętane przez Nyx (żeby wyłączenie modułu ich nie gubiło). */
    public static boolean screen(String name) {
        MenuConfig c = MenuConfig.get();
        return c.blurScreens.getOrDefault(name, !name.equals("blurDeathScreen") && !name.equals("blurTitleScreen"));
    }

    public static void setScreen(String name, boolean on) {
        MenuConfig.get().blurScreens.put(name, on);
        MenuConfig.save();
        apply();
    }

    /** Przepisz stan modułu do Blur+: wyłączony moduł = żadnego rozmycia. */
    public static void apply() {
        if (!loaded()) return;
        boolean on = MenuConfig.get().guiBlur;
        try {
            for (String s : SCREENS) {
                Field f = field(s);
                if (f != null) f.setBoolean(null, on && screen(s));
            }
            write();
        } catch (Exception e) {
            System.err.println("[Nyx] Blur+ apply: " + e);
        }
    }

    /** Przy pierwszym ticku: przejmij obecne ustawienia Blur+ i zastosuj stan modułu. */
    public static void tick() {
        if (applied || !loaded()) return;
        applied = true;
        MenuConfig c = MenuConfig.get();
        if (c.blurScreens.isEmpty() && c.guiBlur) {
            for (String s : SCREENS) c.blurScreens.put(s, bool(s));
            MenuConfig.save();
        }
        apply();
    }

    /** Przełączenie modułu. */
    public static void setEnabled(boolean on) {
        MenuConfig.get().guiBlur = on;
        if (loaded()) apply();
        else if (on && !pendingRestart()) install();
    }

    public static void openScreen(Screen parent) {
        try {
            Object s = Class.forName("eu.midnightdust.lib.config.MidnightConfig").getMethod("getScreen", Screen.class, String.class)
                    .invoke(null, parent, "blur");
            if (s instanceof Screen screen) Minecraft.getInstance().setScreen(screen);
        } catch (Exception e) {
            System.err.println("[Nyx] Blur+ ekran: " + e);
        }
    }

    // ── instalacja ──

    public static void install() {
        if (progress != null && progress >= 0) return;
        progress = 0f;
        Thread t = new Thread(() -> {
            try {
                if (!FabricLoader.getInstance().isModLoaded("midnightlib") && !hasJar("midnightlib")) download(MIDNIGHTLIB, 0f, 0.3f);
                download(PROJECT, 0.3f, 1f);
                progress = null;
                Minecraft.getInstance().execute(() -> NyxHud.notify(Component.literal("Blur+"),
                        Component.translatable("nyx.blurplus.restart"), false));
            } catch (Exception e) {
                System.err.println("[Nyx] Blur+ instalacja: " + e);
                progress = -1f;
            }
        }, "Nyx Blur+ install");
        t.setDaemon(true);
        t.start();
    }

    private static void download(String project, float from, float to) throws Exception {
        String mc = SharedConstants.getCurrentVersion().name();
        String url = "https://api.modrinth.com/v2/project/" + project + "/version?loaders="
                + URLEncoder.encode("[\"fabric\"]", StandardCharsets.UTF_8) + "&game_versions="
                + URLEncoder.encode("[\"" + mc + "\"]", StandardCharsets.UTF_8);
        HttpResponse<String> list = HTTP.send(HttpRequest.newBuilder(URI.create(url)).header("User-Agent", "NyxClient/1.0").build(),
                HttpResponse.BodyHandlers.ofString());
        JsonArray arr = new Gson().fromJson(list.body(), JsonArray.class);
        if (arr == null || arr.isEmpty()) throw new IllegalStateException("brak wersji dla " + mc);
        JsonArray files = arr.get(0).getAsJsonObject().getAsJsonArray("files");
        JsonObject file = files.get(0).getAsJsonObject();
        for (var e : files) if (e.getAsJsonObject().get("primary").getAsBoolean()) file = e.getAsJsonObject();
        String name = file.get("filename").getAsString();
        long size = file.get("size").getAsLong();
        Files.createDirectories(mods());
        Path tmp = mods().resolve(name + ".part");
        HttpResponse<InputStream> res = HTTP.send(HttpRequest.newBuilder(URI.create(file.get("url").getAsString()))
                .header("User-Agent", "NyxClient/1.0").build(), HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream in = res.body(); var out = Files.newOutputStream(tmp)) {
            byte[] buf = new byte[65536];
            long got = 0;
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                got += n;
                progress = from + (to - from) * Math.min(0.99f, got / (float) Math.max(1, size));
            }
        }
        Files.move(tmp, mods().resolve(name), StandardCopyOption.REPLACE_EXISTING);
        JAR_CACHE.clear();
    }
}
