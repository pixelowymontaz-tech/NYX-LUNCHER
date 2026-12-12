package dev.nyx.client.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.resources.Identifier;
import net.minecraft.server.network.EventLoopGroupHolder;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Serwery: lista brana automatycznie z listy serwerów Minecrafta (servers.dat),
 * gwiazdka oznacza ulubiony (zapis w MenuConfig). Ping w tle: gracze, opóźnienie, ikona, MOTD.
 */
public final class Favorites {
    private static final ServerStatusPinger PINGER = new ServerStatusPinger();
    private static final Map<String, ServerData> STATUS = new HashMap<>();
    private static final Map<String, Identifier> ICONS = new HashMap<>();
    private static ServerList list;
    private static int iconCounter;

    private Favorites() {}

    /** Wczytuje listę serwerów z gry (wywoływane przy każdym otwarciu menu). */
    public static void reload() {
        Minecraft mc = Minecraft.getInstance();
        list = new ServerList(mc);
        list.load();
        // stare ulubione z poprzedniej wersji menu → do listy gry + gwiazdka
        MenuConfig cfg = MenuConfig.get();
        if (!cfg.servers.isEmpty()) {
            for (MenuConfig.Server s : cfg.servers) {
                if (list.get(s.ip) == null) list.add(new ServerData(s.name, s.ip, ServerData.Type.OTHER), false);
                cfg.favorites.add(s.ip);
            }
            cfg.servers.clear();
            list.save();
            MenuConfig.save();
        }
    }

    public static List<ServerData> all() {
        if (list == null) reload();
        List<ServerData> out = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) out.add(list.get(i));
        return out;
    }

    public static List<ServerData> favorites() {
        List<ServerData> out = new ArrayList<>();
        for (ServerData d : all()) {
            if (isFav(d)) out.add(d);
        }
        return out;
    }

    public static boolean isFav(ServerData d) {
        return MenuConfig.get().favorites.contains(d.ip);
    }

    public static void toggle(ServerData d) {
        var f = MenuConfig.get().favorites;
        if (!f.remove(d.ip)) f.add(d.ip);
        MenuConfig.save();
    }

    /** Stan serwera z pingu (osobna kopia, żeby nie ruszać zapisanej listy). */
    public static ServerData status(ServerData s) {
        return STATUS.computeIfAbsent(s.ip, ip -> {
            ServerData d = new ServerData(s.name, ip, ServerData.Type.OTHER);
            ping(d);
            return d;
        });
    }

    private static void ping(ServerData d) {
        PINGED.put(d.ip, System.currentTimeMillis());
        if (d.state() != ServerData.State.SUCCESSFUL) d.setState(ServerData.State.PINGING);
        Thread t = new Thread(() -> {
            try {
                // wynik ustawia wywołujący (jak lista serwerów w grze)
                PINGER.pingServer(d, () -> {}, () -> d.setState(d.protocol == net.minecraft.SharedConstants.getProtocolVersion()
                        ? ServerData.State.SUCCESSFUL : ServerData.State.INCOMPATIBLE),
                        EventLoopGroupHolder.remote(Minecraft.getInstance().options.useNativeTransport()));
            } catch (Exception e) {
                d.setState(ServerData.State.UNREACHABLE);
            }
        }, "Nyx server ping");
        t.setDaemon(true);
        t.start();
    }

    private static final Map<String, Long> PINGED = new HashMap<>();
    private static long lastCheck;

    public static void tick() {
        PINGER.tick();
        long now = System.currentTimeMillis();
        if (now - lastCheck < 2000) return;
        lastCheck = now;
        // co 30 s ponowny ping (gracze/ping na żywo)
        for (ServerData d : STATUS.values()) {
            long t = PINGED.getOrDefault(d.ip, 0L);
            if (now - t > 30000 && d.state() != ServerData.State.PINGING) ping(d);
        }
    }

    /** Ikona serwera (z pingu albo zapisana w liście) jako tekstura, albo null. */
    public static Identifier icon(ServerData listed) {
        Identifier have = ICONS.get(listed.ip);
        if (have != null) return have;
        byte[] bytes = status(listed).getIconBytes();
        if (bytes == null) bytes = listed.getIconBytes();
        if (bytes == null) return null;
        try {
            var img = ImageIO.read(new ByteArrayInputStream(bytes));
            if (img == null) return null;
            Identifier id = Identifier.fromNamespaceAndPath("nyx", "server/" + (iconCounter++));
            Textures.register(id, Textures.toNative(img));
            ICONS.put(listed.ip, id);
            return id;
        } catch (Exception e) {
            return null;
        }
    }

    /** Dodaje serwer do listy gry i od razu oznacza jako ulubiony. */
    public static void add(String name, String ip) {
        if (list == null) reload();
        ip = ip.trim();
        if (list.get(ip) == null) {
            list.add(new ServerData(name.isBlank() ? ip : name.trim(), ip, ServerData.Type.OTHER), false);
            list.save();
        }
        MenuConfig.get().favorites.add(ip);
        MenuConfig.save();
    }

    public static void refresh() {
        STATUS.clear();
    }

    public static void connect(Screen parent, ServerData d) {
        Minecraft mc = Minecraft.getInstance();
        ConnectScreen.startConnecting(parent, mc, ServerAddress.parseString(d.ip), d, false, null);
    }
}
