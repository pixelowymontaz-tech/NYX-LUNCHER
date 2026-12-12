package dev.nyx.client.ui;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.nyx.client.compat.C;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Kosmetyki widoczne dla innych graczy z Nyxem: publikujemy swoje (peleryna, skrzydła) na serwerze kosmetyków Nyx
 * i pobieramy kosmetyki graczy z listy taba. Tożsamość potwierdza sessionserver Mojang (jak przy wejściu na serwer).
 */
public final class Cosmetics {
    /** Serwer kosmetyków (Cloudflare Worker z folderu server/ w repozytorium). */
    public static final String API = "https://nyx-cosmetics.nyx-cosmetics.workers.dev";

    /** Kosmetyki innego gracza. */
    public record Remote(String cape, boolean wings, int wgModel, int wgColor, int wgColor2, float wgSize, boolean wgGlow) {
    }

    private static final Remote NONE = new Remote("", false, 0, 0, 0, 0, false);
    /** Jak długo trzymamy pobrane kosmetyki gracza, zanim zapytamy znowu. */
    private static final long REFRESH_MS = 10 * 60 * 1000;
    private static final Map<UUID, Remote> REMOTE = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> ASKED = new ConcurrentHashMap<>();
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private static volatile boolean busy;
    private static String published, pending;
    private static long pendingSince, lastLookup;
    private static int ticks;

    private Cosmetics() {
    }

    /** Kosmetyki gracza o danym id encji (null = brak / gracz bez Nyxa). */
    public static Remote forEntity(int entityId) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return null;
        Entity e = mc.level.getEntity(entityId);
        return e instanceof Player p ? forPlayer(p.getUUID()) : null;
    }

    public static Remote forPlayer(UUID id) {
        Remote r = REMOTE.get(id);
        return r == null || r == NONE ? null : r;
    }

    // ── co tick ──

    public static void tick(Minecraft mc) {
        if (++ticks % 20 != 0 || mc.player == null || mc.getConnection() == null || busy) return;
        long now = System.currentTimeMillis();
        // swoje kosmetyki: wysyłamy po zmianie, gdy przez 3 s nic się nie zmienia (suwaki w panelu)
        String mine = mine().toString();
        if (!mine.equals(published)) {
            if (!mine.equals(pending)) {
                pending = mine;
                pendingSince = now;
            } else if (now - pendingSince > 3000) {
                publish(mc, mine);
                return;
            }
        }
        // cudze: gracze z taba, o których nic nie wiemy albo dawno nie pytaliśmy
        if (now - lastLookup < 5000) return;
        List<UUID> ask = new ArrayList<>();
        UUID self = mc.player.getUUID();
        for (PlayerInfo info : mc.getConnection().getOnlinePlayers()) {
            //#if MC >= 12109
            UUID id = info.getProfile().id();
            //#else
            //$$ UUID id = info.getProfile().getId();
            //#endif
            if (id == null || id.equals(self) || id.version() != 4) continue;
            Long at = ASKED.get(id);
            if (at == null || now - at > REFRESH_MS) ask.add(id);
            if (ask.size() >= 100) break;
        }
        if (ask.isEmpty()) return;
        lastLookup = now;
        for (UUID id : ask) ASKED.put(id, now);
        lookup(ask);
    }

    private static JsonObject mine() {
        MenuConfig c = MenuConfig.get();
        JsonObject o = new JsonObject();
        o.addProperty("cape", c.nyxCape ? NyxCapes.IDS[Math.max(0, Math.min(NyxCapes.IDS.length - 1, c.nyxCapeId))] : "");
        o.addProperty("wings", c.wings);
        o.addProperty("wgModel", c.wgModel);
        o.addProperty("wgColor", c.wgColor);
        o.addProperty("wgColor2", c.wgColor2);
        o.addProperty("wgSize", c.wgSize);
        o.addProperty("wgGlow", c.wgGlow);
        return o;
    }

    private static void publish(Minecraft mc, String data) {
        busy = true;
        String name = mc.getUser().getName();
        Thread t = new Thread(() -> {
            try {
                byte[] b = new byte[16];
                new SecureRandom().nextBytes(b);
                String serverId = HexFormat.of().formatHex(b);
                C.joinServer(mc, serverId);
                JsonObject body = new JsonObject();
                body.addProperty("name", name);
                body.addProperty("serverId", serverId);
                body.add("data", JsonParser.parseString(data));
                HttpResponse<String> r = post("/v1/publish", body.toString());
                // 403: konto bez Mojanga (tryb offline) – nie próbuj w kółko
                if (r.statusCode() == 200 || r.statusCode() == 403) published = data;
            } catch (Exception e) {
                // bez internetu / bez logowania: spróbujemy znowu za 2 minuty
                pendingSince = System.currentTimeMillis() + 120_000;
                System.out.println("[Nyx] Kosmetyki: nie udało się wysłać (" + e.getMessage() + ")");
            } finally {
                busy = false;
            }
        }, "Nyx cosmetics publish");
        t.setDaemon(true);
        t.start();
    }

    private static void lookup(List<UUID> ids) {
        busy = true;
        Thread t = new Thread(() -> {
            try {
                JsonArray arr = new JsonArray();
                for (UUID id : ids) arr.add(id.toString().replace("-", ""));
                JsonObject body = new JsonObject();
                body.add("uuids", arr);
                HttpResponse<String> r = post("/v1/lookup", body.toString());
                if (r.statusCode() != 200) return;
                JsonObject res = JsonParser.parseString(r.body()).getAsJsonObject();
                for (UUID id : ids) {
                    JsonElement e = res.get(id.toString().replace("-", ""));
                    REMOTE.put(id, e != null && e.isJsonObject() ? parse(e.getAsJsonObject()) : NONE);
                }
            } catch (Exception e) {
                // spróbujemy przy następnym odświeżeniu
                for (UUID id : ids) ASKED.remove(id);
            } finally {
                busy = false;
            }
        }, "Nyx cosmetics lookup");
        t.setDaemon(true);
        t.start();
    }

    private static Remote parse(JsonObject o) {
        return new Remote(str(o, "cape"), bool(o, "wings"), (int) num(o, "wgModel"), (int) num(o, "wgColor"), (int) num(o, "wgColor2"),
                (float) num(o, "wgSize"), bool(o, "wgGlow"));
    }

    private static String str(JsonObject o, String k) {
        JsonElement e = o.get(k);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : "";
    }

    private static boolean bool(JsonObject o, String k) {
        JsonElement e = o.get(k);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isBoolean() && e.getAsBoolean();
    }

    private static double num(JsonObject o, String k) {
        JsonElement e = o.get(k);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? e.getAsDouble() : 0;
    }

    private static HttpResponse<String> post(String path, String json) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(API + path)).timeout(Duration.ofSeconds(10))
                .header("content-type", "application/json").header("user-agent", "NyxClient")
                .POST(HttpRequest.BodyPublishers.ofString(json)).build();
        return HTTP.send(req, HttpResponse.BodyHandlers.ofString());
    }
}
