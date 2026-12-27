package dev.nyx.client.ui;

import net.minecraft.client.GuiMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Moduł „Czcionki”: osobna czcionka dla całej gry, nicków, czatu, HUD-u, menu Nyx i lyricsów.
 * 51 gotowych (Google Fonts, licencja OFL – assets/nyx/fonts/LICENSE.txt) i własne pliki TTF/OTF z folderu.
 */
public final class Fonts {
    /** id: nazwa pliku w assets/nyx/fonts albo „file:nazwa.ttf” z folderu gracza. */
    record Entry(String id, String name, String cat) {
    }

    /** "" = domyślna, MC = zwykła czcionka Minecrafta mimo innej czcionki gry. */
    static final String MC = "minecraft";
    static final String[] SCOPES = {
            "game", "nick", "chat", "hud", "menu",
            //#if MC >= 12111
            "lyrics"
            //#endif
    };
    static final String[] CATS = {"all", "clean", "game", "pixel", "hand", "fancy", "own"};
    private static final List<Entry> BUILT_IN = List.of(
            e("poppins", "Poppins", "clean"), e("inter", "Inter", "clean"), e("montserrat", "Montserrat", "clean"), e("montserratblack", "Montserrat Black", "clean"), e("rubik", "Rubik", "clean"),
            e("nunito", "Nunito", "clean"), e("manrope", "Manrope", "clean"), e("outfit", "Outfit", "clean"), e("lexend", "Lexend", "clean"),
            e("spacegrotesk", "Space Grotesk", "clean"), e("kanit", "Kanit", "clean"), e("exo2", "Exo 2", "clean"), e("oswald", "Oswald", "clean"),
            e("baloo2", "Baloo 2", "clean"), e("comfortaa", "Comfortaa", "clean"), e("jetbrainsmono", "JetBrains Mono", "clean"),
            e("firacode", "Fira Code", "clean"),
            e("oxanium", "Oxanium", "game"), e("audiowide", "Audiowide", "game"), e("russoone", "Russo One", "game"), e("bebasneue", "Bebas Neue", "game"),
            e("anton", "Anton", "game"), e("teko", "Teko", "game"), e("rajdhani", "Rajdhani", "game"), e("unbounded", "Unbounded", "game"),
            e("righteous", "Righteous", "game"), e("blackopsone", "Black Ops One", "game"), e("bungee", "Bungee", "game"), e("titanone", "Titan One", "game"),
            e("bangers", "Bangers", "game"), e("michroma", "Michroma", "game"), e("tektur", "Tektur", "game"),
            e("pressstart2p", "Press Start 2P", "pixel"), e("vt323", "VT323", "pixel"), e("pixelifysans", "Pixelify Sans", "pixel"),
            e("tiny5", "Tiny5", "pixel"), e("jersey10", "Jersey 10", "pixel"), e("micro5", "Micro 5", "pixel"), e("handjet", "Handjet", "pixel"),
            e("lobster", "Lobster", "hand"), e("pacifico", "Pacifico", "hand"), e("caveat", "Caveat", "hand"), e("dancingscript", "Dancing Script", "hand"),
            e("indieflower", "Indie Flower", "hand"), e("patrickhand", "Patrick Hand", "hand"), e("amaticsc", "Amatic SC", "hand"),
            e("cinzel", "Cinzel", "fancy"), e("playfairdisplay", "Playfair Display", "fancy"), e("medievalsharp", "MedievalSharp", "fancy"),
            e("pirataone", "Pirata One", "fancy"), e("uncialantiqua", "Uncial Antiqua", "fancy"), e("newrocker", "New Rocker", "fancy"));

    private static final int MAX_FILE = 24 << 20;
    private static final String OWN = "file:";

    /** Wybrane czcionki; null = bez zmian. */
    private static FontDescription game, nick, nickTab, nickCard, chat, lyrics, hudText, hudClock, menuText, menuClock;
    /** Zwykła czcionka gry pod innym obiektem, więc {@link #map} jej nie podmienia. */
    static final FontDescription VANILLA = FontBank.of(net.minecraft.resources.Identifier.withDefaultNamespace("default"));
    private static final FontDescription DEFAULT = Style.EMPTY.getFont();
    /** Wczytane teraz: „id|miejsce|gęstość|rozmiar” → czcionka. */
    private static final Map<String, FontDescription> loaded = new HashMap<>();
    private static final Set<String> broken = new HashSet<>();
    private static boolean dirty = true;
    private static int density;
    /** Rysujemy właśnie HUD (nie menu). */
    static boolean inHud;
    /** Rośnie przy każdej zmianie – kto zapamiętał szerokości, mierzy od nowa. */
    static int version;

    private Fonts() {
    }

    private static Entry e(String id, String name, String cat) {
        return new Entry(id, name, cat);
    }

    // ── podmiana (wołane przy każdej literze i napisie, więc same porównania) ──

    public static FontDescription map(FontDescription f) {
        return f == DEFAULT && game != null ? game : f;
    }

    /** Czcionka menu albo HUD-u zamiast Poppinsa. */
    static FontDescription pick(FontDescription f) {
        return pick(f, inHud);
    }

    static FontDescription pick(FontDescription f, boolean hud) {
        FontDescription text = hud ? hudText : menuText;
        if (text == null) return f;
        return f == Draw.CLOCK ? hud ? hudClock : menuClock : f == Draw.SEMIBOLD || f == Draw.REGULAR || f == Draw.BOLD ? text : f;
    }

    private static Component tag(Component c, FontDescription f) {
        Style s = c.getStyle();
        return s.getFont() != DEFAULT ? c : c.copy().setStyle(s.withFont(f));
    }

    public static Component nick(Component c) {
        return nick == null || c == null ? c : tag(c, nick);
    }

    /** Nick na liście graczy (ekran, nie świat – ostrzejsze litery). */
    public static Component nickTab(Component c) {
        return nickTab == null || c == null ? c : tag(c, nickTab);
    }

    /** Nick na elementach Nyx (karta gracza). */
    static FontDescription nickOr(FontDescription f) {
        return nickCard != null ? nickCard : f;
    }

    public static GuiMessage chat(GuiMessage m) {
        return chat == null ? m : new GuiMessage(m.addedTime(), tag(m.content(), chat), m.signature(), m.tag());
    }

    static FontDescription lyrics() {
        return lyrics;
    }

    /** Napis dokładnie tą czcionką (bez podmiany na czcionkę menu). */
    static Component raw(String s, FontDescription f) {
        return Component.literal(s).withStyle(st -> st.withFont(f));
    }

    /** Czym naprawdę pisane jest dane miejsce (do podglądu w panelu). */
    static FontDescription shown(String scope) {
        FontDescription f = switch (scope) {
            case "game" -> game;
            case "nick" -> nickTab;
            case "chat" -> chat;
            case "hud" -> hudText;
            case "menu" -> menuText;
            default -> lyrics;
        };
        return f != null ? f : scope.equals("hud") || scope.equals("menu") ? Draw.SEMIBOLD : scope.equals("lyrics") ? Draw.BOLD : DEFAULT;
    }

    // ── wybór ──

    static String chosen(String scope) {
        return MenuConfig.get().fontPick.getOrDefault(scope, "");
    }

    static void choose(String scope, String id) {
        MenuConfig c = MenuConfig.get();
        if (id.isEmpty()) c.fontPick.remove(scope);
        else c.fontPick.put(scope, id);
        c.fonts = true;
        changed();
    }

    static void everywhere(String id) {
        for (String s : SCOPES) {
            if (id.isEmpty()) MenuConfig.get().fontPick.remove(s);
            else MenuConfig.get().fontPick.put(s, id);
        }
        if (!id.isEmpty()) MenuConfig.get().fonts = true;
        changed();
    }

    static void changed() {
        MenuConfig.save();
        broken.clear();
        rebuild();
    }

    /** 75–125%, co 5%. */
    static float scale() {
        return 0.75f + Math.round(Math.max(0, Math.min(1, MenuConfig.get().fontSize)) * 10) * 0.05f;
    }

    static boolean broken(String id) {
        return broken.contains(id);
    }

    // ── wczytywanie ──

    /** Miejsca: zwykły tekst gry, tekst w świecie, elementy Nyx (linia niżej, jak Poppins) i duży zegar. */
    private enum Place {
        GAME(7, 7, 0), WORLD(7, 7, 4), NYX(7, 8, 4), CLOCK(30.7f, -5, 3);

        final float cap, base;
        final int density;

        Place(float cap, float base, int density) {
            this.cap = cap;
            this.base = base;
            this.density = density;
        }
    }

    private static FontDescription load(String scope, Place p, Set<String> used) {
        String id = chosen(scope);
        if (id.isEmpty() || broken.contains(id)) return null;
        if (id.equals(MC)) return scope.equals("game") ? null : p == Place.CLOCK ? Draw.CLOCK : VANILLA;
        int os = p.density > 0 ? p.density : density;
        String key = id + "|" + p.cap + "|" + p.base + "|" + os + "|" + scale();
        used.add(key);
        FontDescription f = loaded.get(key);
        if (f != null) return f;
        try {
            f = FontBank.add(read(id), new FontBank.Fit(p.cap, p.base, os), scale());
            loaded.put(key, f);
        } catch (IOException | RuntimeException ex) {
            System.err.println("[Nyx] Czcionka " + id + ": " + ex);
            broken.add(id);
        }
        return f;
    }

    private static void rebuild() {
        if (!FontBank.ready()) {
            dirty = true;
            return;
        }
        dirty = false;
        FontDescription oldGame = game, oldChat = chat;
        Set<String> used = new HashSet<>();
        density = density();
        game = nick = nickTab = nickCard = chat = lyrics = hudText = hudClock = menuText = menuClock = null;
        if (MenuConfig.get().fonts) {
            game = load("game", Place.GAME, used);
            nick = load("nick", Place.WORLD, used);
            nickTab = load("nick", Place.GAME, used);
            nickCard = load("nick", Place.NYX, used);
            chat = load("chat", Place.GAME, used);
            hudText = load("hud", Place.NYX, used);
            hudClock = load("hud", Place.CLOCK, used);
            menuText = load("menu", Place.NYX, used);
            menuClock = load("menu", Place.CLOCK, used);
            //#if MC >= 12111
            lyrics = load("lyrics", Place.NYX, used);
            //#endif
            if (hudClock == null) hudText = null;
            if (menuClock == null) menuText = null;
        }
        loaded.entrySet().removeIf(en -> {
            if (used.contains(en.getKey())) return false;
            FontBank.remove(en.getValue());
            return true;
        });
        version++;
        Ui.forget();
        Draw.forget();
        Minecraft mc = Minecraft.getInstance();
        if ((oldGame != game || oldChat != chat) && mc.gui != null && mc.level != null) mc.gui.getChat().rescaleChat();
    }

    /** Zwykły tekst rysujemy dokładnie w pikselach ekranu – wtedy krawędzie liter są najgładsze. */
    private static int density() {
        return Math.max(2, Math.min(4, (int) Math.round(Minecraft.getInstance().getWindow().getGuiScale())));
    }

    /** Zasoby przeładowane: wszystko trzeba wczytać od nowa. */
    public static void reloaded() {
        FontBank.reloaded();
        loaded.clear();
        samples = null;
        rebuild();
    }

    static void tick() {
        if (dirty || density != density()) {
            dropSamples();
            rebuild();
        }
        if (samples != null && System.currentTimeMillis() - samplesUsed > 4000) dropSamples();
        FontBank.tick();
    }

    private static byte[] read(String id) throws IOException {
        if (id.startsWith(OWN)) {
            Path p = dir().resolve(id.substring(OWN.length())).normalize();
            if (!p.startsWith(dir().normalize()) || Files.size(p) > MAX_FILE) throw new IOException("zły plik: " + p.getFileName());
            return Files.readAllBytes(p);
        }
        String path = id.equals("poppins") ? "/assets/nyx/font/poppins-semibold.ttf" : "/assets/nyx/fonts/" + id + ".ttf";
        try (InputStream in = Fonts.class.getResourceAsStream(path)) {
            if (in == null) throw new IOException("nie ma " + path);
            return in.readAllBytes();
        }
    }

    // ── własne pliki ──

    static Path dir() {
        return MenuConfig.sharedDir("fonts");
    }

    private static List<Entry> all = BUILT_IN;
    private static long scanned;

    /** Gotowe i własne czcionki; folder sprawdzany najwyżej co sekundę. */
    static List<Entry> list() {
        long now = System.currentTimeMillis();
        if (now - scanned < 1000) return all;
        scanned = now;
        List<Entry> out = new ArrayList<>(BUILT_IN);
        if (Files.isDirectory(dir())) {
            try (Stream<Path> s = Files.list(dir())) {
                s.filter(Fonts::isFont).sorted().limit(FontBank.MAX_SAMPLES - BUILT_IN.size()).forEach(p -> {
                    String n = p.getFileName().toString();
                    out.add(new Entry(OWN + n, n.substring(0, n.lastIndexOf('.')), "own"));
                });
            } catch (IOException | RuntimeException ignored) {
            }
        }
        if (!out.equals(all)) {
            all = out;
            dropSamples();
        }
        return all;
    }

    private static boolean isFont(Path p) {
        String n = p.getFileName().toString().toLowerCase(Locale.ROOT);
        return (n.endsWith(".ttf") || n.endsWith(".otf")) && Files.isRegularFile(p);
    }

    static void openFolder() {
        try {
            Files.createDirectories(dir());
            net.minecraft.util.Util.getPlatform().openPath(dir());
        } catch (IOException ignored) {
        }
    }

    /** Pliki przeciągnięte na okno gry: kopiuje do folderu i od razu zakłada pierwszy. */
    static boolean drop(List<Path> files, String scope) {
        String first = null;
        for (Path p : files) {
            if (!isFont(p)) continue;
            try {
                Files.createDirectories(dir());
                Path to = dir().resolve(p.getFileName().toString());
                if (!Files.exists(to)) Files.copy(p, to);
                if (first == null) first = OWN + to.getFileName();
            } catch (IOException ignored) {
            }
        }
        if (first == null) return false;
        scanned = 0;
        choose(scope, first);
        return true;
    }

    // ── nazwy czcionek pisane nimi samymi ──

    private static FontBank.Samples samples;
    private static long samplesUsed;
    private static final Map<Integer, Component> names = new HashMap<>();

    private static void dropSamples() {
        if (samples != null) FontBank.remove(samples.font);
        samples = null;
        names.clear();
    }

    /** Nazwa czcionki napisana tą czcionką; null = pliku nie da się wczytać. */
    static Component sample(int i) {
        if (!FontBank.ready()) return null;
        samplesUsed = System.currentTimeMillis();
        if (samples == null) {
            List<Entry> l = all;
            names.clear();
            samples = new FontBank.Samples(l.size(), density(), k -> {
                try {
                    return read(l.get(k).id());
                } catch (IOException ex) {
                    throw new java.io.UncheckedIOException(ex);
                }
            });
        }
        if (!samples.ok(i)) return null;
        return names.computeIfAbsent(i, k -> raw(FontBank.encode(k, all.get(k).name()), samples.font));
    }
}
