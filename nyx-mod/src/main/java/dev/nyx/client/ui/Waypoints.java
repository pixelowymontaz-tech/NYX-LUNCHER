package dev.nyx.client.ui;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Waypointy (np. pułapki): zapisywane osobno dla każdego serwera / świata i wymiaru,
 * pokazywane na ekranie jako znacznik z nazwą i odległością – także przez ściany.
 */
public final class Waypoints {
    public static final class Wp {
        public String name;
        public int x, z;
        /** null = gracz nie podał wysokości (znacznik na wysokości oczu). */
        public Integer y;
        public String dim;
        public int color;
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final int[] COLORS = {0xFFFF5C5C, 0xFF5CC8FF, 0xFFFFC94D, 0xFF7CFF7C, 0xFFD27CFF, 0xFFFF9A3C};
    private static Map<String, List<Wp>> all;

    // macierze bieżącej klatki (z LevelRenderer) – do rzutowania znaczników na ekran
    private static final Matrix4f viewProj = new Matrix4f();
    private static final Vector4f tmp = new Vector4f();
    private static Vec3 cam = Vec3.ZERO;
    private static boolean captured;

    private Waypoints() {
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("nyx").resolve("waypoints.json");
    }

    private static Map<String, List<Wp>> data() {
        if (all != null) return all;
        try {
            Path f = file();
            if (Files.exists(f)) all = GSON.fromJson(Files.readString(f, StandardCharsets.UTF_8), new TypeToken<Map<String, List<Wp>>>() {
            }.getType());
        } catch (Exception e) {
            System.err.println("[Nyx] Waypointy: " + e);
        }
        if (all == null) all = new HashMap<>();
        return all;
    }

    private static void save() {
        try {
            Path f = file();
            Files.createDirectories(f.getParent());
            Files.writeString(f, GSON.toJson(data()), StandardCharsets.UTF_8);
        } catch (Exception e) {
            System.err.println("[Nyx] Waypointy zapis: " + e);
        }
    }

    /** Serwer albo świat jednoosobowy. */
    private static String world(Minecraft mc) {
        if (mc.getSingleplayerServer() != null) return "sp:" + mc.getSingleplayerServer().getWorldData().getLevelName();
        var s = mc.getCurrentServer();
        return s != null ? "mp:" + s.ip.toLowerCase(java.util.Locale.ROOT) : "?";
    }

    private static String dim(Minecraft mc) {
        return mc.level == null ? "?" : mc.level.dimension().toString();
    }

    /** Waypointy z bieżącego serwera / świata (wszystkie wymiary). */
    public static List<Wp> here() {
        return data().computeIfAbsent(world(Minecraft.getInstance()), k -> new ArrayList<>());
    }

    public static Wp add(String name, int x, Integer y, int z) {
        Minecraft mc = Minecraft.getInstance();
        List<Wp> list = here();
        Wp w = new Wp();
        w.name = name == null || name.isBlank() ? "Waypoint " + (list.size() + 1) : name.trim();
        w.x = x;
        w.y = y;
        w.z = z;
        w.dim = dim(mc);
        w.color = COLORS[list.size() % COLORS.length];
        list.removeIf(o -> o.name.equalsIgnoreCase(w.name) && o.dim.equals(w.dim));
        list.add(w);
        save();
        return w;
    }

    /** Usuń po nazwie (bez wielkości liter, dopuszcza fragment); bez nazwy – najbliższy w tym wymiarze. */
    public static Wp remove(String name) {
        Minecraft mc = Minecraft.getInstance();
        List<Wp> list = here();
        Wp hit = null;
        if (name != null && !name.isBlank()) {
            String n = name.trim().toLowerCase(java.util.Locale.ROOT);
            for (Wp w : list) if (w.name.toLowerCase(java.util.Locale.ROOT).equals(n)) hit = w;
            if (hit == null) for (Wp w : list) if (w.name.toLowerCase(java.util.Locale.ROOT).contains(n)) hit = w;
        }
        if (hit == null && (name == null || name.isBlank()) && mc.player != null) {
            double best = Double.MAX_VALUE;
            String d = dim(mc);
            for (Wp w : list) {
                if (!w.dim.equals(d)) continue;
                double dx = w.x + 0.5 - mc.player.getX(), dz = w.z + 0.5 - mc.player.getZ(), dd = dx * dx + dz * dz;
                if (dd < best) {
                    best = dd;
                    hit = w;
                }
            }
        }
        if (hit != null) {
            list.remove(hit);
            save();
        }
        return hit;
    }

    public static int clear() {
        List<Wp> list = here();
        int n = list.size();
        list.clear();
        save();
        return n;
    }

    /** Krótki opis dla AI: nazwy i kordy waypointów z tego świata. */
    public static String describe() {
        StringBuilder sb = new StringBuilder();
        for (Wp w : here()) {
            if (sb.length() > 0) sb.append("; ");
            sb.append(w.name).append(" (").append(w.x).append(", ").append(w.y == null ? "?" : w.y).append(", ").append(w.z).append(")");
        }
        return sb.length() == 0 ? "brak" : sb.toString();
    }

    /** Macierze kamery z tej klatki (wołane na początku rysowania świata). */
    public static void capture(Matrix4f view, Matrix4f proj, Vec3 camPos) {
        if (!MenuConfig.get().waypoints) return;
        viewProj.set(proj).mul(view);
        cam = camPos;
        captured = true;
    }

    /** Znaczniki na HUD-zie: kropka, nazwa i odległość. */
    public static void render(GuiGraphics g, Minecraft mc) {
        MenuConfig c = MenuConfig.get();
        if (!c.waypoints || !captured || mc.player == null || mc.level == null) return;
        List<Wp> list = data().get(world(mc));
        if (list == null || list.isEmpty()) return;
        String d = dim(mc);
        float sw = g.guiWidth(), sh = g.guiHeight();
        for (Wp w : list) {
            if (!w.dim.equals(d)) continue;
            double wy = w.y == null ? cam.y : w.y + 0.5;
            double rx = w.x + 0.5 - cam.x, ry = wy - cam.y, rz = w.z + 0.5 - cam.z;
            tmp.set((float) rx, (float) ry, (float) rz, 1f);
            viewProj.transform(tmp);
            if (tmp.w < 0.05f) continue;
            float sx = (tmp.x / tmp.w * 0.5f + 0.5f) * sw, sy = (1 - (tmp.y / tmp.w * 0.5f + 0.5f)) * sh;
            if (sx < -50 || sx > sw + 50 || sy < -30 || sy > sh + 30) continue;
            int dist = (int) Math.round(Math.sqrt(rx * rx + ry * ry + rz * rz));
            int col = w.color == 0 ? 0xFFFF5C5C : w.color;
            Draw.rect(g, sx - 3, sy - 3, sx + 3, sy + 3, 3, 0xC0000000);
            Draw.rect(g, sx - 2, sy - 2, sx + 2, sy + 2, 2, col);
            var label = Draw.text(w.name, Draw.SEMIBOLD);
            var sub = Draw.text(dist + " m", Draw.REGULAR);
            float lw = Math.max(Draw.width(label, 0.8f), Draw.width(sub, 0.65f)) + 10;
            Draw.rect(g, sx - lw / 2, sy - 25, sx + lw / 2, sy - 6, 5, 0x90000000);
            Draw.string(g, label, sx, sy - 23, 0.8f, 0, 0xFFFFFFFF);
            Draw.string(g, sub, sx, sy - 14, 0.65f, 0, (col & 0xFFFFFF) | 0xDD000000);
        }
    }
}
