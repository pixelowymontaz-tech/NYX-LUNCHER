package dev.nyx.client.ui;

import dev.nyx.client.compat.C;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Moduły Visuals: każdy da się włączyć/wyłączyć w panelu albo skrótem klawiszowym. */
public final class Modules {
    /** Moduł: id, ikona, kategoria (world/player), stan i przełącznik. */
    public record Module(String id, String icon, String category, BooleanSupplier on, Consumer<Boolean> set) {
        public boolean enabled() {
            return on.getAsBoolean();
        }

        public Component name() {
            return Component.translatable("nyx.module." + id);
        }
    }

    private static MenuConfig c() {
        return MenuConfig.get();
    }

    public static final List<Module> ALL = List.of(
            //#if MC >= 12111
            new Module("lyrics", "icon_note", "world", () -> c().lyrics, v -> c().lyrics = v),
            //#endif
            //#if MC >= 12111
            new Module("shaders", "icon_sun", "world", Shaders::enabled, Shaders::setEnabled),
            //#endif
            new Module("sky", "icon_moon", "world", () -> c().sky, v -> c().sky = v),
            //#if MC >= 12111
            new Module("blur", "icon_blur", "world", () -> c().motionBlur, v -> c().motionBlur = v),
            //#endif
            new Module("wet", "icon_droplet", "world", () -> c().wet, v -> c().wet = v),
            new Module("atmo", "icon_mist", "world", () -> c().atmo, v -> c().atmo = v),
            new Module("jumpcircles", "icon_jump", "world", () -> c().jumpCircles, v -> c().jumpCircles = v),
            new Module("time", "icon_clock", "world", () -> c().timeChanger, v -> c().timeChanger = v),
            //#if MC >= 12111
            new Module("outline", "icon_cube", "world", () -> c().outline, v -> c().outline = v),
            //#endif
            //#if MC >= 12111
            new Module("aura", "icon_aura", "player", () -> c().aura, v -> c().aura = v),
            //#endif
            //#if MC >= 12111
            new Module("gloss", "icon_shield", "player", () -> c().glossyArmor, v -> c().glossyArmor = v),
            //#endif
            //#if MC >= 12111
            new Module("knives", "icon_knife", "cosmetics", () -> c().knives, v -> c().knives = v),
            //#endif
            //#if MC >= 12111
            new Module("wings", "icon_wings", "cosmetics", () -> c().wings, v -> c().wings = v),
            //#endif
            new Module("glass", "icon_glass", "player", () -> c().glass, v -> c().glass = v),
            new Module("nohurtcam", "icon_hit", "player", () -> c().noHurtCam, v -> c().noHurtCam = v),
            new Module("lockitems", "icon_key", "player", () -> c().lockItems, v -> c().lockItems = v),
            new Module("lowhp", "icon_heart", "player", () -> c().lowHp, v -> c().lowHp = v),
            new Module("nyxcape", "icon_cape_star", "cosmetics", () -> c().nyxCape, v -> c().nyxCape = v),
            new Module("wavey", "icon_cape", "cosmetics", () -> c().wavey, v -> {
                c().wavey = v;
                if (v) Addons.enable(Addons.WAVEY);
                Addons.applyWavey();
            }),
            new Module("inspect", "icon_sword_spin", "cosmetics", () -> c().inspect, v -> {
                c().inspect = v;
                if (v) Addons.enable(Addons.INSPECT);
                else Addons.disable(Addons.INSPECT);
            }),
            //#if MC >= 12111
            new Module("killfx", "icon_skull", "world", () -> c().killFx, v -> c().killFx = v),
            //#endif
            //#if MC >= 12111
            new Module("trail", "icon_trail", "player", () -> c().trail, v -> c().trail = v),
            //#endif
            //#if MC >= 12111
            new Module("hitboxes", "icon_hitbox", "player", () -> c().hitboxes, v -> c().hitboxes = v),
            //#endif
            new Module("hitcolor", "icon_hit", "player", () -> c().hitColor, v -> c().hitColor = v),
            new Module("hitsounds", "icon_sound", "player", () -> c().hitSounds, v -> c().hitSounds = v),
            //#if MC >= 12111
            new Module("hitparticles", "icon_sparkle", "world", () -> c().hitParticles, v -> c().hitParticles = v),
            //#endif
            new Module("lowfire", "icon_fire", "player", () -> c().lowFire, v -> c().lowFire = v),
            new Module("nametags", "icon_tag", "player", () -> c().nametags, v -> c().nametags = v),
            new Module("target", "icon_card", "player", () -> c().target, v -> c().target = v),
            new Module("healthtags", "icon_heart", "player", () -> c().healthTags, v -> c().healthTags = v),
            new Module("bubble", "icon_bubble", "player", () -> c().bubble, v -> c().bubble = v),
            new Module("freelook", "icon_eye", "player", () -> c().freelook, v -> c().freelook = v),
            new Module("hand", "icon_sword", "player", () -> c().vm, v -> c().vm = v),
            new Module("hearts", "icon_heart_edit", "ui", () -> c().customHearts, v -> c().customHearts = v),
            new Module("fonts", "icon_font", "ui", () -> c().fonts, v -> {
                c().fonts = v;
                Fonts.changed();
            }),
            new Module("keys", "icon_keys", "ui", () -> c().keys, v -> c().keys = v),
            new Module("effects", "icon_potion", "ui", () -> c().effects, v -> c().effects = v),
            new Module("counter", "icon_count", "ui", () -> c().counter, v -> c().counter = v),
            new Module("crosshair", "icon_crosshair", "ui", () -> c().crosshair, v -> c().crosshair = v),
            //#if MC >= 12111
            new Module("guiblur", "icon_sparkle", "ui", () -> c().guiBlur, BlurPlus::setEnabled),
            //#endif
            new Module("loading", "icon_refresh", "ui", () -> c().loading, v -> c().loading = v));

    private static final Map<Integer, Boolean> down = new HashMap<>();

    private Modules() {
    }

    public static Module get(String id) {
        return ALL.stream().filter(m -> m.id().equals(id)).findFirst().orElse(null);
    }

    /** Bez wielkości liter i polskich znaków: „mokry swiat” znajdzie „Mokry świat”. */
    private static String plain(String s) {
        return java.text.Normalizer.normalize(s.toLowerCase(java.util.Locale.ROOT).replace('ł', 'l'), java.text.Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
    }

    private static String lastQuery = "", lastLang = "";
    private static List<Module> lastFound = List.of();

    /**
     * Moduły pasujące do szukanego tekstu (każde słowo musi gdzieś pasować): najpierw po nazwie, potem po opisie i słowach kluczowych.
     */
    public static List<Module> find(String query) {
        String lang = Minecraft.getInstance().options.languageCode;
        if (query.equals(lastQuery) && java.util.Objects.equals(lang, lastLang)) return lastFound;
        String q = plain(query.strip());
        Map<String, String> tags = new HashMap<>();
        for (String t : Component.translatable("nyx.search.tags").getString().split(";")) {
            int i = t.indexOf('=');
            if (i > 0) tags.put(t.substring(0, i).strip(), t.substring(i + 1));
        }
        record Found(Module m, int rank, String name) {
        }
        List<Found> out = new java.util.ArrayList<>();
        for (Module m : ALL) {
            String name = plain(m.name().getString());
            String all = name + " " + m.id() + " " + plain(Component.translatable("nyx.module." + m.id() + ".desc").getString() + " " + tags.getOrDefault(m.id(), ""));
            boolean ok = true;
            for (String w : q.split("\\s+")) ok &= all.contains(w);
            if (ok) out.add(new Found(m, name.startsWith(q) ? 0 : (" " + name).contains(" " + q) ? 1 : name.contains(q) ? 2 : (" " + all).contains(" " + q) ? 3 : 4, name));
        }
        out.sort(java.util.Comparator.comparingInt(Found::rank).thenComparing(Found::name));
        lastQuery = query;
        lastLang = lang;
        return lastFound = out.stream().map(Found::m).toList();
    }

    public static void toggle(Module m) {
        boolean v = !m.enabled();
        m.set().accept(v);
        MenuConfig.save();
        NyxHud.notify(m.name(), Component.translatable(v ? "nyx.module.on" : "nyx.module.off"), false);
    }

    public static int bind(Module m) {
        return c().binds.getOrDefault(m.id(), -1);
    }

    public static void setBind(Module m, int key) {
        if (key < 0) c().binds.remove(m.id());
        else c().binds.put(m.id(), key);
        MenuConfig.save();
    }

    public static String keyName(int key) {
        if (key < 0) return "";
        return InputConstants.Type.KEYSYM.getOrCreate(key).getDisplayName().getString().toUpperCase(java.util.Locale.ROOT);
    }

    /** Co tick: skróty działają tylko w grze (bez otwartego ekranu i czatu). */
    public static void tick(Minecraft mc) {
        //#if MC >= 12111
        BlurPlus.tick();
        //#endif
        Visuals.updateOverlay();
        Fonts.tick();
        //#if MC >= 12111
        KillFx.tick();
        //#endif
        Addons.tick();
        //#if MC >= 12111
        Knives.tick();
        //#endif
        AutoOpt.tick(mc);
        if (mc.getWindow() == null) return;
        for (Module m : ALL) {
            int key = bind(m);
            if (key < 0) continue;
            boolean now = GLFW.glfwGetKey(C.window(mc), key) == GLFW.GLFW_PRESS;
            boolean was = down.getOrDefault(key, false);
            if (now && !was && mc.screen == null && mc.player != null) toggle(m);
            down.put(key, now);
        }
    }
}
