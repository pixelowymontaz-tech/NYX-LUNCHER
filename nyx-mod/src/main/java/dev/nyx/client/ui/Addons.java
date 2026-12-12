package dev.nyx.client.ui;

import dev.nyx.client.compat.C;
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
import java.lang.reflect.Method;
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
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Dodatki z Modrinth sterowane z panelu Nyx (jak Blur+): włączenie modułu pobiera mod (i jego zależności),
 * wyłączenie – na żywo, jeśli mod na to pozwala, albo przy następnym starcie (launcher odłącza jar).
 */
public final class Addons {
    /** Zależność / mod: identyfikatory Fabric, projekt Modrinth, fragment nazwy jara. */
    public record Mod(String[] ids, String project, String jar) {
    }

    public record Addon(String key, Mod mod, Mod[] deps) {
    }

    private static final Mod FABRIC_KOTLIN = new Mod(new String[]{"fabric-language-kotlin"}, "Ha28R6CL", "fabric-language-kotlin");
    private static final Mod YACL = new Mod(new String[]{"yet_another_config_lib_v3", "yet-another-config-lib"}, "1eAoo2KR", "yet");
    private static final Mod MODMENU = new Mod(new String[]{"modmenu"}, "mOgUt4GM", "modmenu-");

    public static final Addon WAVEY = new Addon("wavey", new Mod(new String[]{"waveycapes"}, "kYuIpRLv", "waveycapes"), new Mod[0]);
    public static final Addon CAPES = new Addon("capes", new Mod(new String[]{"capes"}, "89Wsn8GD", "capes-"), new Mod[]{FABRIC_KOTLIN});
    public static final Addon INSPECT = new Addon("inspect",
            new Mod(new String[]{"inspectanimations", "inspect_animations", "inspect-animations"}, "fRpkaLG9", "inspectanimations"), new Mod[]{YACL, MODMENU});

    private static final HttpClient HTTP = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(8)).build();
    /** Postęp instalacji: 0..1, −1 błąd. */
    private static final Map<String, Float> PROGRESS = new ConcurrentHashMap<>();
    private static final Map<String, Object[]> JAR = new ConcurrentHashMap<>();

    private Addons() {
    }

    // ── stan ──

    public static boolean loaded(Mod m) {
        for (String id : m.ids()) if (FabricLoader.getInstance().isModLoaded(id)) return true;
        return false;
    }

    public static boolean loaded(Addon a) {
        return loaded(a.mod());
    }

    private static Path mods() {
        return FabricLoader.getInstance().getGameDir().resolve("mods");
    }

    /** Czy w mods jest jar (z końcówką .jar albo .jar.disabled); folder czytany najwyżej co 2 s. */
    private static boolean hasJar(String part, boolean disabled) {
        String key = part + disabled;
        Object[] e = JAR.get(key);
        long now = System.currentTimeMillis();
        if (e != null && now - (long) e[0] < 2000) return (boolean) e[1];
        boolean v = false;
        try (var s = Files.list(mods())) {
            v = s.anyMatch(p -> {
                String n = p.getFileName().toString().toLowerCase(Locale.ROOT);
                return n.startsWith(part) && n.endsWith(disabled ? ".jar.disabled" : ".jar");
            });
        } catch (Exception ignored) {
        }
        JAR.put(key, new Object[]{now, v});
        return v;
    }

    /** Pobrany / przywrócony, ale gra jeszcze nie była restartowana. */
    public static boolean pendingRestart(Addon a) {
        return !loaded(a) && hasJar(a.mod().jar(), false);
    }

    /** Wyłączony moduł, ale mod jeszcze działa (zniknie po restarcie). */
    public static boolean pendingRemoval(Addon a) {
        return loaded(a) && MenuConfig.get().disabledAddons.contains(a.mod().jar());
    }

    public static Float progress(Addon a) {
        return PROGRESS.get(a.key());
    }

    // ── włącz / wyłącz ──

    /** Włączenie modułu: odblokuj (launcher nie odłączy jara), a gdy moda nie ma – pobierz. */
    public static void enable(Addon a) {
        MenuConfig c = MenuConfig.get();
        c.disabledAddons.remove(a.mod().jar());
        MenuConfig.save();
        if (loaded(a)) return;
        // jar odłączony przez launcher – przywróć
        try (var s = Files.list(mods())) {
            for (Path p : s.toList()) {
                String n = p.getFileName().toString();
                if (n.toLowerCase(Locale.ROOT).startsWith(a.mod().jar()) && n.endsWith(".jar.disabled")) {
                    Files.move(p, p.resolveSibling(n.substring(0, n.length() - ".disabled".length())), StandardCopyOption.REPLACE_EXISTING);
                }
            }
        } catch (Exception ignored) {
        }
        JAR.clear();
        if (!hasJar(a.mod().jar(), false)) install(a);
        else restartNote(a);
    }

    /** Wyłączenie modułu, którego nie da się wyłączyć na żywo: launcher odłączy jar przy następnym starcie. */
    public static void disable(Addon a) {
        MenuConfig c = MenuConfig.get();
        if (!c.disabledAddons.contains(a.mod().jar())) c.disabledAddons.add(a.mod().jar());
        MenuConfig.save();
    }

    private static void restartNote(Addon a) {
        Minecraft.getInstance().execute(() -> NyxHud.notify(Component.translatable("nyx.module." + a.key()),
                Component.translatable("nyx.addon.restart"), false));
    }

    // ── instalacja ──

    public static void install(Addon a) {
        Float p = PROGRESS.get(a.key());
        if (p != null && p >= 0) return;
        PROGRESS.put(a.key(), 0f);
        Thread t = new Thread(() -> {
            try {
                int total = a.deps().length + 1, i = 0;
                for (Mod d : a.deps()) {
                    if (!loaded(d) && !hasJar(d.jar(), false)) download(a, d, i / (float) total, (i + 1) / (float) total);
                    i++;
                }
                download(a, a.mod(), i / (float) total, 1f);
                PROGRESS.remove(a.key());
                JAR.clear();
                restartNote(a);
            } catch (Exception e) {
                System.err.println("[Nyx] " + a.key() + " instalacja: " + e);
                PROGRESS.put(a.key(), -1f);
            }
        }, "Nyx addon " + a.key());
        t.setDaemon(true);
        t.start();
    }

    private static void download(Addon a, Mod m, float from, float to) throws Exception {
        String mc = C.gameVersion();
        String url = "https://api.modrinth.com/v2/project/" + m.project() + "/version?loaders="
                + URLEncoder.encode("[\"fabric\"]", StandardCharsets.UTF_8) + "&game_versions="
                + URLEncoder.encode("[\"" + mc + "\"]", StandardCharsets.UTF_8);
        HttpResponse<String> list = HTTP.send(HttpRequest.newBuilder(URI.create(url)).header("User-Agent", "NyxClient/1.0").build(),
                HttpResponse.BodyHandlers.ofString());
        JsonArray arr = new Gson().fromJson(list.body(), JsonArray.class);
        if (arr == null || arr.isEmpty()) throw new IllegalStateException("brak wersji " + m.project() + " dla " + mc);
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
                PROGRESS.put(a.key(), from + (to - from) * Math.min(0.99f, got / (float) Math.max(1, size)));
            }
        }
        Files.move(tmp, mods().resolve(name), StandardCopyOption.REPLACE_EXISTING);
    }

    // ── ekran ustawień moda (przez Mod Menu API, jeśli mod go udostępnia) ──

    public static boolean hasConfigScreen(Addon a) {
        return factory(a) != null;
    }

    private static Object factory(Addon a) {
        try {
            for (var ec : FabricLoader.getInstance().getEntrypointContainers("modmenu", Object.class)) {
                String id = ec.getProvider().getMetadata().getId();
                for (String want : a.mod().ids()) {
                    if (want.equals(id)) {
                        Object api = ec.getEntrypoint();
                        return api.getClass().getMethod("getModConfigScreenFactory").invoke(api);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static void openConfig(Addon a, Screen parent) {
        try {
            Object f = factory(a);
            if (f == null) return;
            Method create = null;
            for (Method m : f.getClass().getMethods()) if (m.getName().equals("create") && m.getParameterCount() == 1) create = m;
            if (create == null) return;
            create.setAccessible(true);
            Object s = create.invoke(f, parent);
            if (s instanceof Screen screen) Minecraft.getInstance().setScreen(screen);
        } catch (Throwable e) {
            System.err.println("[Nyx] " + a.key() + " ustawienia: " + e);
        }
    }

    // ── Wavey Capes (refleksja, na żywo) ──

    public static final String[] WAVEY_MOVEMENT = {"BASIC_SIMULATION", "BASIC_SIMULATION_3D", "DUNGEONS"};
    public static final String[] WAVEY_STYLE = {"SMOOTH", "BLOCKY"};

    private static Object waveyConfig() {
        try {
            return Class.forName("dev.tr7zw.waveycapes.versionless.ModBase").getField("config").get(null);
        } catch (Throwable t) {
            return null;
        }
    }

    private static void waveySave() {
        try {
            Object inst = Class.forName("dev.tr7zw.waveycapes.versionless.ModBase").getField("INSTANCE").get(null);
            if (inst != null) inst.getClass().getMethod("writeConfig").invoke(inst);
        } catch (Throwable t) {
            System.err.println("[Nyx] Wavey Capes zapis: " + t);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void setEnum(Object cfg, String field, String value) throws Exception {
        Field f = cfg.getClass().getField(field);
        f.set(cfg, Enum.valueOf((Class) f.getType(), value));
    }

    /** Przepisz ustawienia Nyx do Wavey Capes (wyłączony moduł = zwykła, sztywna peleryna). */
    public static void applyWavey() {
        if (!loaded(WAVEY)) return;
        MenuConfig c = MenuConfig.get();
        Object cfg = waveyConfig();
        if (cfg == null) return;
        try {
            setEnum(cfg, "capeMovement", c.wavey ? WAVEY_MOVEMENT[Math.max(0, Math.min(2, c.wcMovement))] : "VANILLA");
            setEnum(cfg, "capeStyle", WAVEY_STYLE[Math.max(0, Math.min(1, c.wcStyle))]);
            setEnum(cfg, "windMode", c.wcWind ? "WAVES" : "NONE");
            cfg.getClass().getField("gravity").setInt(cfg, 5 + Math.round(c.wcGravity * 45));
            cfg.getClass().getField("heightMultiplier").setInt(cfg, 2 + Math.round(c.wcHeight * 10));
            cfg.getClass().getField("straveMultiplier").setInt(cfg, Math.round(c.wcStrafe * 5));
            waveySave();
        } catch (Throwable t) {
            System.err.println("[Nyx] Wavey Capes: " + t);
        }
    }

    // ── Capes (źródła peleryn) ──

    public static final String[] CAPE_SOURCES = {"enableOptifine", "enableLabyMod", "enableMinecraftCapesMod", "enableCosmetica", "enableCloaksPlus"};
    public static final String[] CAPE_TYPES = {"MINECRAFT", "OPTIFINE", "LABYMOD", "MINECRAFTCAPES", "COSMETICA", "CLOAKSPLUS"};

    private static Object capesConfig() {
        try {
            Class<?> k = Class.forName("me.cael.capes.Capes");
            Object inst = k.getField("INSTANCE").get(null);
            return k.getMethod("getCONFIG").invoke(inst);
        } catch (Throwable t) {
            return null;
        }
    }

    private static String setter(String field) {
        return "set" + Character.toUpperCase(field.charAt(0)) + field.substring(1);
    }

    public static boolean capeSource(String field) {
        Object cfg = capesConfig();
        if (cfg == null) return false;
        try {
            return (boolean) cfg.getClass().getMethod("get" + setter(field).substring(3)).invoke(cfg);
        } catch (Throwable t) {
            return false;
        }
    }

    public static void setCapeSource(String field, boolean v) {
        Object cfg = capesConfig();
        if (cfg == null) return;
        try {
            cfg.getClass().getMethod(setter(field), boolean.class).invoke(cfg, v);
            cfg.getClass().getMethod("save").invoke(cfg);
        } catch (Throwable t) {
            System.err.println("[Nyx] Capes: " + t);
        }
    }

    /** Skąd brać twoją własną pelerynę (indeks w CAPE_TYPES). */
    public static int capeType() {
        Object cfg = capesConfig();
        if (cfg == null) return 0;
        try {
            Object t = cfg.getClass().getMethod("getClientCapeType").invoke(cfg);
            return Math.max(0, java.util.Arrays.asList(CAPE_TYPES).indexOf(((Enum<?>) t).name()));
        } catch (Throwable t) {
            return 0;
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void setCapeType(int i) {
        Object cfg = capesConfig();
        if (cfg == null) return;
        try {
            Class type = Class.forName("me.cael.capes.CapeType");
            cfg.getClass().getMethod("setClientCapeType", type).invoke(cfg, Enum.valueOf(type, CAPE_TYPES[i]));
            cfg.getClass().getMethod("save").invoke(cfg);
        } catch (Throwable t) {
            System.err.println("[Nyx] Capes: " + t);
        }
    }

    /** Pierwszy tick: zastosuj stan modułów do załadowanych dodatków. */
    private static boolean applied;

    public static void tick() {
        if (applied) return;
        applied = true;
        applyWavey();
    }
}
