package dev.nyx.client.ui;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Item w ręce: rozmiar, pozycja, obrót i machanie – wspólne albo osobno dla grupy lub konkretnego itemu.
 * Machanie może być własnym ruchem z klatek kluczowych ({@link MotionEditor}). Tylko wygląd: zasięg i ataki bez zmian.
 */
public final class ViewModel {
    private ViewModel() {
    }

    /** Ustawienia wszystkich itemów, które nie mają własnych. */
    static final String ALL = "";
    static final int CUSTOM = 4, MAX_KEYS = 32;

    /** Grupa itemów, np. miecze. */
    record Group(String id, ItemStack icon, Predicate<ItemStack> test) {
    }

    private static List<Group> groups;

    static List<Group> groups() {
        if (groups == null) {
            groups = List.of(new Group("@sword", new ItemStack(Items.DIAMOND_SWORD), s -> s.is(ItemTags.SWORDS)),
                    new Group("@axe", new ItemStack(Items.DIAMOND_AXE), s -> s.is(ItemTags.AXES)),
                    new Group("@pickaxe", new ItemStack(Items.DIAMOND_PICKAXE), s -> s.is(ItemTags.PICKAXES)),
                    new Group("@shovel", new ItemStack(Items.DIAMOND_SHOVEL), s -> s.is(ItemTags.SHOVELS)),
                    new Group("@bow", new ItemStack(Items.BOW), s -> s.getItem() instanceof BowItem || s.getItem() instanceof CrossbowItem),
                    new Group("@shield", new ItemStack(Items.SHIELD), s -> s.is(Items.SHIELD)),
                    new Group("@totem", new ItemStack(Items.TOTEM_OF_UNDYING), s -> s.is(Items.TOTEM_OF_UNDYING)),
                    new Group("@food", new ItemStack(Items.GOLDEN_APPLE), s -> s.has(DataComponents.FOOD)),
                    new Group("@block", new ItemStack(Items.GRASS_BLOCK), s -> s.getItem() instanceof BlockItem));
        }
        return groups;
    }

    static String id(ItemStack s) {
        return BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
    }

    /** Item pokazywany na kafelku i w edytorze dla danego celu. */
    static ItemStack icon(String target) {
        return ICONS.computeIfAbsent(target, ViewModel::find);
    }

    private static final java.util.Map<String, ItemStack> ICONS = new java.util.HashMap<>();

    private static ItemStack find(String target) {
        for (Group g : groups()) if (g.id().equals(target)) return g.icon();
        for (Item i : BuiltInRegistries.ITEM) if (BuiltInRegistries.ITEM.getKey(i).toString().equals(target)) return new ItemStack(i);
        return groups().get(0).icon();
    }

    private static boolean matches(String target, ItemStack s) {
        if (target.isEmpty()) return true;
        for (Group g : groups()) if (g.id().equals(target)) return g.test().test(s);
        return id(s).equals(target);
    }

    /** Ustawienia itemu: najpierw konkretny item, potem grupa, na końcu wspólne. */
    static MenuConfig.Hold of(ItemStack s) {
        MenuConfig c = MenuConfig.get();
        if (c.vmItems.isEmpty() || s == null || s.isEmpty()) return c.vmAll;
        MenuConfig.Hold h = c.vmItems.get(id(s));
        if (h != null) return h;
        for (Group g : groups()) {
            h = c.vmItems.get(g.id());
            if (h != null && g.test().test(s)) return h;
        }
        return c.vmAll;
    }

    /** Ustawienia celu do pokazania (bez zakładania własnych). */
    static MenuConfig.Hold view(String target) {
        MenuConfig c = MenuConfig.get();
        MenuConfig.Hold h = target.isEmpty() ? c.vmAll : c.vmItems.get(target);
        return h != null ? h : target.startsWith("@") ? c.vmAll : of(icon(target));
    }

    /** Ustawienia celu do zmiany: przy pierwszej zmianie dostaje kopię tego, co miał dotąd. */
    static MenuConfig.Hold edit(String target) {
        MenuConfig c = MenuConfig.get();
        if (target.isEmpty()) return c.vmAll;
        MenuConfig.Hold h = c.vmItems.get(target);
        if (h == null) c.vmItems.put(target, h = view(target).copy());
        return h;
    }

    /** Miecze, siekiery, kilofy, łopaty, motyki, trójzęby… */
    public static boolean tool(ItemStack s) {
        //#if MC >= 12111
        return s != null && !s.isEmpty() && (s.has(DataComponents.TOOL) || s.has(DataComponents.WEAPON));
        //#else
        //$$ return s != null && !s.isEmpty() && (s.has(DataComponents.TOOL) || s.is(net.minecraft.tags.ItemTags.SWORDS));
        //#endif
    }

    // ── edytor na żywo: główna ręka pokazuje edytowany cel ──

    private static MotionEditor editor() {
        return Minecraft.getInstance().screen instanceof MotionEditor m ? m : null;
    }

    /** W edytorze główna ręka trzyma item, którego dotyczą ustawienia. */
    public static ItemStack shown(ItemStack s, InteractionHand hand) {
        MotionEditor m = hand == InteractionHand.MAIN_HAND ? editor() : null;
        if (m == null || !s.isEmpty() && matches(m.target, s)) return s;
        return icon(m.target);
    }

    /** Czy machanie tego itemu ma iść po naszemu. */
    public static boolean customSwing(ItemStack s, InteractionHand hand) {
        if (hand == InteractionHand.MAIN_HAND && editor() != null) return true;
        MenuConfig c = MenuConfig.get();
        MenuConfig.Hold h = of(s);
        return c.vm && (h.swing != 0 || Math.abs(h.amount - 1) > 0.01f) && (h != c.vmAll || !c.vmToolsOnly || tool(s));
    }

    /** Rozmiar, przesunięcie i obrót itemu tuż przed narysowaniem. */
    public static void apply(PoseStack ps, InteractionHand hand, ItemStack s) {
        MenuConfig c = MenuConfig.get();
        MotionEditor m = hand == InteractionHand.MAIN_HAND ? editor() : null;
        if (!c.vm && m == null || s == null || s.isEmpty()) return;
        MenuConfig.Hold h = m != null ? view(m.target) : of(s);
        float side = side(hand);
        ps.translate(h.x * side, h.y, h.z);
        rotate(ps, side, h.rx, h.ry, h.rz);
        ps.scale(h.scale, h.scale, h.scale);
    }

    /** Lustrzane odbicie dla lewej ręki (także u leworęcznych). */
    private static float side(InteractionHand hand) {
        var p = Minecraft.getInstance().player;
        boolean right = p == null || p.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT;
        return right == (hand == InteractionHand.MAIN_HAND) ? 1 : -1;
    }

    private static void rotate(PoseStack ps, float side, float rx, float ry, float rz) {
        if (ry != 0) ps.mulPose(Axis.YP.rotationDegrees(ry * side));
        if (rx != 0) ps.mulPose(Axis.XP.rotationDegrees(rx));
        if (rz != 0) ps.mulPose(Axis.ZP.rotationDegrees(rz * side));
    }

    /** Machanie: 0 jak w grze, 1 tylko góra–dół, 2 płynne, 3 brak, 4 własny ruch; k = siła ruchu. */
    public static void swing(float p, PoseStack ps, int side, ItemStack s, InteractionHand hand) {
        MotionEditor m = hand == InteractionHand.MAIN_HAND ? editor() : null;
        MenuConfig.Hold h = m != null ? view(m.target) : of(s);
        int style = h.swing;
        if (m != null) {
            // zakładka „Ustawienie” pokazuje item w spoczynku, „Ruch” – klatki
            p = m.motion ? m.time : 0;
            if (m.motion) style = CUSTOM;
        }
        float k = h.amount;
        switch (style) {
            case 1 -> {
                float g = (float) Math.sin(Math.sqrt(p) * Math.PI);
                ps.translate(0, -0.32f * g * k, -0.04f * g * k);
                ps.mulPose(Axis.YP.rotationDegrees(side * 45f));
                ps.mulPose(Axis.XP.rotationDegrees(-12f * g * k));
                ps.mulPose(Axis.YP.rotationDegrees(side * -45f));
            }
            case 3 -> {
            }
            case CUSTOM -> {
                float[] v = eval(h, p);
                ps.translate(v[0] * side, v[1], v[2]);
                rotate(ps, side, v[3], v[4], v[5]);
            }
            default -> {
                if (style == 2) {
                    p = p * p * (3 - 2 * p);
                    k *= 0.6f;
                }
                float sq = (float) Math.sqrt(p);
                ps.translate(side * -0.4f * (float) Math.sin(sq * Math.PI) * k, 0.2f * (float) Math.sin(sq * Math.PI * 2) * k,
                        -0.2f * (float) Math.sin(p * Math.PI) * k);
                float f = (float) Math.sin(p * p * Math.PI), g = (float) Math.sin(sq * Math.PI);
                ps.mulPose(Axis.YP.rotationDegrees(side * (45f + f * -20f * k)));
                ps.mulPose(Axis.ZP.rotationDegrees(side * g * -20f * k));
                ps.mulPose(Axis.XP.rotationDegrees(g * -80f * k));
                ps.mulPose(Axis.YP.rotationDegrees(side * -45f));
            }
        }
    }

    /** Długość animacji w tickach; własny ruch ma swój czas w sekundach. */
    static int duration(int vanilla) {
        MenuConfig c = MenuConfig.get();
        var p = Minecraft.getInstance().player;
        if (!c.vm || p == null) return vanilla;
        InteractionHand hand = p.swingingArm == InteractionHand.OFF_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack s = p.getItemInHand(hand);
        MenuConfig.Hold h = of(s);
        if (h.swing == CUSTOM && !s.isEmpty() && customSwing(s, hand)) return Math.max(2, Math.round(h.time * 20));
        if (Math.abs(h.speed - 0.5f) < 0.01f) return vanilla;
        return Math.max(1, (int) Math.round(vanilla * Math.pow(2, (0.5 - h.speed) * 2)));
    }

    // ── klatki kluczowe ──

    /**
     * Poza w chwili t (0..1): przesunięcie X/Y/Z i obrót X/Y/Z. Pierwsza klatka to spoczynek i do niej ruch wraca na końcu,
     * więc item nigdy nie przeskakuje.
     */
    static float[] eval(MenuConfig.Hold h, float t) {
        List<MenuConfig.Key> l = h.keys;
        float[] out = new float[6];
        int n = l.size();
        if (n == 0) return out;
        int i = 0;
        while (i + 1 < n && l.get(i + 1).t <= t) i++;
        float[] a = l.get(i).v, b = i + 1 < n ? l.get(i + 1).v : back(l);
        float t0 = l.get(i).t, t1 = i + 1 < n ? l.get(i + 1).t : 1, d = t1 - t0;
        float u = d < 1e-4f ? 0 : Math.max(0, Math.min(1, (t - t0) / d));
        for (int k = 0; k < 6; k++) {
            if (!h.smooth) {
                out[k] = a[k] + (b[k] - a[k]) * u;
                continue;
            }
            float m0 = slope(l, i, k), m1 = i + 1 < n ? slope(l, i + 1, k) : 0, u2 = u * u, u3 = u2 * u;
            out[k] = (2 * u3 - 3 * u2 + 1) * a[k] + (u3 - 2 * u2 + u) * d * m0 + (3 * u2 - 2 * u3) * b[k] + (u3 - u2) * d * m1;
        }
        return out;
    }

    /** Koniec ruchu = pierwsza klatka; po pełnym obrocie domyka się w tę samą stronę, zamiast odkręcać. */
    private static float[] back(List<MenuConfig.Key> l) {
        float[] b = l.get(0).v.clone(), e = l.get(l.size() - 1).v;
        for (int k = 3; k < 6; k++) b[k] += 360 * Math.round((e[k] - b[k]) / 360);
        return b;
    }

    /** Nachylenie w klatce; na szczytach zero, więc ruch nie wybiega poza ustawione wartości. */
    private static float slope(List<MenuConfig.Key> l, int i, int k) {
        if (i == 0) return 0;
        MenuConfig.Key p = l.get(i - 1), c = l.get(i);
        boolean end = i + 1 >= l.size();
        float d0 = c.t - p.t, d1 = (end ? 1 : l.get(i + 1).t) - c.t;
        if (d0 < 1e-4f || d1 < 1e-4f) return 0;
        float s0 = (c.v[k] - p.v[k]) / d0, s1 = ((end ? back(l) : l.get(i + 1).v)[k] - c.v[k]) / d1;
        return s0 * s1 <= 0 ? 0 : 2 * s0 * s1 / (s0 + s1);
    }

    /** Numer klatki w chwili t albo -1. */
    static int keyAt(MenuConfig.Hold h, float t) {
        for (int i = 0; i < h.keys.size(); i++) if (Math.abs(h.keys.get(i).t - t) < 0.012f) return i;
        return -1;
    }

    /** Klatka w chwili t; gdy jej nie ma, powstaje z pozy, którą widać. -1, gdy nie ma już miejsca. */
    static int key(MenuConfig.Hold h, float t) {
        if (h.keys.isEmpty()) h.keys.add(new MenuConfig.Key(0, new float[6]));
        int i = keyAt(h, t);
        if (i >= 0) return i;
        if (t > 0.985f || h.keys.size() >= MAX_KEYS) return -1;
        MenuConfig.Key k = new MenuConfig.Key(t, eval(h, t));
        i = 0;
        while (i < h.keys.size() && h.keys.get(i).t < t) i++;
        h.keys.add(i, k);
        return i;
    }

    /** Gotowy ruch: nazwa, czas w sekundach i klatki (chwila, przesunięcie, obrót); klatka spoczynku dochodzi sama. */
    record Preset(String id, float time, float[][] frames) {
        List<MenuConfig.Key> keys() {
            List<MenuConfig.Key> out = new ArrayList<>();
            out.add(new MenuConfig.Key(0, new float[6]));
            for (float[] f : frames) out.add(new MenuConfig.Key(f[0], java.util.Arrays.copyOfRange(f, 1, 7)));
            return out;
        }
    }

    static final List<Preset> PRESETS = List.of(
            new Preset("forward", 0.3f, new float[][]{{0.35f, 0, 0, 0, -60, 0, 0}}),
            new Preset("soft", 0.3f, new float[][]{{0.35f, 0, 0, 0, -32, 0, 0}}),
            new Preset("deep", 0.35f, new float[][]{{0.4f, 0, 0, 0, -95, 0, 0}}),
            new Preset("spin", 0.4f, new float[][]{{0.25f, 0, 0, 0, -90, 0, 0}, {0.5f, 0, 0, 0, -180, 0, 0}, {0.75f, 0, 0, 0, -270, 0, 0}}),
            new Preset("backspin", 0.4f, new float[][]{{0.25f, 0, 0, 0, 90, 0, 0}, {0.5f, 0, 0, 0, 180, 0, 0}, {0.75f, 0, 0, 0, 270, 0, 0}}),
            new Preset("double", 0.6f, new float[][]{{0.125f, 0, 0, 0, -90, 0, 0}, {0.25f, 0, 0, 0, -180, 0, 0}, {0.375f, 0, 0, 0, -270, 0, 0}, {0.5f, 0, 0, 0, -360, 0, 0}, {0.625f, 0, 0, 0, -450, 0, 0}, {0.75f, 0, 0, 0, -540, 0, 0}, {0.875f, 0, 0, 0, -630, 0, 0}}),
            new Preset("flat", 0.35f, new float[][]{{0.4f, -0.4f, 0, -0.1f, -55, 50, 0}}),
            new Preset("slash", 0.35f, new float[][]{{0.18f, 0.12f, 0.12f, 0.05f, 10, -35, -25}, {0.5f, -0.65f, -0.05f, -0.2f, -45, 55, 40}, {0.7f, -0.5f, -0.15f, -0.1f, -30, 40, 30}}),
            new Preset("backhand", 0.4f, new float[][]{{0.25f, -0.55f, 0.02f, -0.1f, -35, 55, 35}, {0.6f, 0.1f, 0, -0.15f, -50, -30, -25}}),
            new Preset("cross", 0.6f, new float[][]{{0.2f, -0.55f, -0.1f, -0.15f, -50, 45, 35}, {0.45f, -0.5f, 0.15f, -0.1f, -10, 40, 30}, {0.7f, 0.05f, -0.1f, -0.15f, -55, -25, -30}}),
            new Preset("stab", 0.35f, new float[][]{{0.2f, 0.02f, -0.02f, 0.22f, 5, 0, 0}, {0.45f, -0.3f, 0.12f, -0.6f, -65, 8, 0}, {0.6f, -0.28f, 0.1f, -0.5f, -60, 8, 0}}),
            new Preset("lunge", 0.25f, new float[][]{{0.35f, -0.2f, 0, -0.5f, -65, 5, 0}}),
            new Preset("twostab", 0.5f, new float[][]{{0.2f, -0.22f, 0.02f, -0.5f, -65, 5, 0}, {0.42f, -0.1f, 0.02f, -0.05f, -50, 4, 0}, {0.64f, -0.26f, 0.04f, -0.55f, -65, 6, 0}}),
            new Preset("chop", 0.35f, new float[][]{{0.25f, -0.05f, 0.3f, 0.1f, 35, 0, 0}, {0.5f, -0.15f, -0.25f, -0.25f, -75, 0, 0}, {0.65f, -0.13f, -0.2f, -0.2f, -65, 0, 0}}),
            new Preset("uppercut", 0.4f, new float[][]{{0.25f, -0.1f, -0.15f, -0.05f, -70, 0, 0}, {0.55f, -0.15f, 0.22f, -0.15f, 30, 0, 0}}),
            new Preset("toss", 0.7f, new float[][]{{0.25f, -0.05f, 0.25f, -0.05f, -90, 0, 0}, {0.5f, -0.08f, 0.36f, -0.08f, -180, 0, 0}, {0.75f, -0.05f, 0.25f, -0.05f, -270, 0, 0}}),
            new Preset("whirl", 0.45f, new float[][]{{0.25f, -0.1f, 0, -0.05f, 0, 90, 0}, {0.5f, -0.15f, 0, -0.1f, 0, 180, 0}, {0.75f, -0.1f, 0, -0.05f, 0, 270, 0}}),
            new Preset("roll", 0.45f, new float[][]{{0.25f, -0.08f, 0, 0, 0, 0, 90}, {0.5f, -0.12f, 0, 0, 0, 0, 180}, {0.75f, -0.08f, 0, 0, 0, 0, 270}}),
            new Preset("push", 0.3f, new float[][]{{0.35f, -0.08f, 0, -0.35f, 0, 0, 0}}),
            new Preset("shake", 0.3f, new float[][]{{0.15f, 0, 0, 0, -6, 0, 10}, {0.35f, 0, 0, 0, 4, 0, -9}, {0.55f, 0, 0, 0, -4, 0, 7}, {0.75f, 0, 0, 0, 2, 0, -4}}));

    /** Wstaw gotowy ruch; dalej można go przerabiać w edytorze. */
    static void apply(MenuConfig.Hold h, Preset p) {
        h.swing = CUSTOM;
        h.keys = p.keys();
        h.time = p.time();
        h.smooth = true;
    }

    /** Czy item ma dokładnie ten gotowy ruch (bez przeróbek). */
    static boolean uses(MenuConfig.Hold h, Preset p) {
        if (h.swing != CUSTOM || h.keys.size() != p.frames().length + 1) return false;
        for (int i = 0; i < p.frames().length; i++) {
            MenuConfig.Key k = h.keys.get(i + 1);
            float[] f = p.frames()[i];
            if (Math.abs(k.t - f[0]) > 1e-3f) return false;
            for (int j = 0; j < 6; j++) if (Math.abs(k.v[j] - f[j + 1]) > 1e-3f) return false;
        }
        return true;
    }

    /** Gra po każdym ataku opuszcza i podnosi rękę; przy własnym ruchu byłoby to dodatkowe góra–dół. */
    public static boolean steady() {
        var p = Minecraft.getInstance().player;
        if (p == null) return false;
        ItemStack s = p.getMainHandItem();
        return !s.isEmpty() && of(s).swing == CUSTOM && customSwing(s, InteractionHand.MAIN_HAND);
    }

    /** Ten sam item w głównej ręce, zmieniły się tylko jego dane – przy własnym ruchu to nie powód do animacji wyjmowania. */
    public static boolean refreshed(ItemStack visible, ItemStack held) {
        var p = Minecraft.getInstance().player;
        return p != null && !held.isEmpty() && held == p.getMainHandItem() && ItemStack.isSameItem(visible, held) && steady();
    }
}
