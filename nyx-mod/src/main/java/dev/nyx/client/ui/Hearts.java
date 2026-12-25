package dev.nyx.client.ui;

import dev.nyx.client.compat.C;
import dev.nyx.client.compat.G2;
import dev.nyx.client.compat.W3;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ReadOnlyScoreInfo;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;

import java.util.Arrays;

/** Serca: własne tekstury (edytor), podmiana w pasku życia i serca nad głowami. */
public final class Hearts {
    public static final int S = 9;
    public static final String[] KINDS = {"full", "half", "empty", "gold", "gold_half"};
    /** Wszystkie rodzaje w jednym atlasie (KINDS.length × 9 na 9) – jedna tekstura, jedno wywołanie rysowania. */
    private static final Identifier ATLAS = Identifier.fromNamespaceAndPath("nyx", "heart_atlas");
    private static DynamicTexture atlas;
    private static int builtFor = Integer.MIN_VALUE;
    private static long checkedAt;

    private Hearts() {
    }

    // ── domyślne serca (jak vanilla) ──

    private static int[] parse(String[] rows) {
        int[] px = new int[S * S];
        for (int y = 0; y < S; y++) {
            for (int x = 0; x < S; x++) {
                px[y * S + x] = switch (rows[y].charAt(x)) {
                    case 'K' -> 0xFF1C0707;
                    case 'w' -> 0xFFFFC9C9;
                    case 'r' -> 0xFFFF1F1F;
                    case 'd' -> 0xFFB80E0E;
                    case 'e' -> 0xFF2B2B2B;
                    case 'g' -> 0xFF3D3D3D;
                    default -> 0;
                };
            }
        }
        return px;
    }

    private static final int[] DEF_FULL = buildFull(), DEF_EMPTY = buildEmpty();

    /** Kopia domyślnego pełnego serca (do edycji). */
    public static int[] defaultFull() {
        return DEF_FULL.clone();
    }

    public static int[] defaultEmpty() {
        return DEF_EMPTY.clone();
    }

    private static int[] buildFull() {
        return parse(new String[]{
                ".KK...KK.",
                "KwrK.KrrK",
                "KwrrKrrrK",
                "KrrrrrrrK",
                "KrrrrrrdK",
                ".KrrrrdK.",
                "..KrrdK..",
                "...KdK...",
                "....K...."});
    }

    private static int[] buildEmpty() {
        return parse(new String[]{
                ".KK...KK.",
                "KgeK.KeeK",
                "KgeeKeeeK",
                "KeeeeeeeK",
                "KeeeeeeeK",
                ".KeeeeeK.",
                "..KeeeK..",
                "...KeK...",
                "....K...."});
    }

    public static int[] full(MenuConfig c) {
        if (!c.customHearts) return DEF_FULL;
        if (c.heartFull == null || c.heartFull.length != S * S) c.heartFull = defaultFull();
        return c.heartFull;
    }

    public static int[] empty(MenuConfig c) {
        if (!c.customHearts) return DEF_EMPTY;
        if (c.heartEmpty == null || c.heartEmpty.length != S * S) c.heartEmpty = defaultEmpty();
        return c.heartEmpty;
    }

    /** Pół serca: lewa połowa pełnego na pustym. */
    public static int[] half(int[] full, int[] empty) {
        int[] out = empty.clone();
        for (int y = 0; y < S; y++) for (int x = 0; x < 5; x++) if (full[y * S + x] != 0) out[y * S + x] = full[y * S + x];
        return out;
    }

    /** Złote serce (absorpcja): czerwone odcienie → złote, kontur bez zmian. */
    public static int[] gold(int[] px) {
        int[] out = new int[px.length];
        for (int i = 0; i < px.length; i++) {
            int v = px[i];
            int a = v >>> 24, r = (v >> 16) & 0xFF, g = (v >> 8) & 0xFF, b = v & 0xFF;
            if (a == 0 || r < 60 || r - Math.max(g, b) < 40) {
                out[i] = v;
                continue;
            }
            float lum = (r * 0.6f + g * 0.3f + b * 0.1f) / 255f;
            int nr = Math.min(255, Math.round(255 * Math.min(1, lum * 1.3f)));
            int ng = Math.min(255, Math.round(200 * Math.min(1.1f, lum * 1.25f) + g * 0.2f));
            int nb = Math.min(255, Math.round(30 + b * 0.5f));
            out[i] = (a << 24) | (nr << 16) | (ng << 8) | nb;
        }
        return out;
    }

    /** Wymuś przebudowę tekstur (po zapisie w edytorze). */
    public static void invalidate() {
        checkedAt = 0;
    }

    /** Przebudowuje atlas tylko gdy wygląd się zmienił; sprawdza najwyżej co 250 ms. */
    private static void ensure() {
        long now = System.currentTimeMillis();
        if (atlas != null && now - checkedAt < 250) return;
        checkedAt = now;
        MenuConfig c = MenuConfig.get();
        int[] f = full(c), e = empty(c);
        int key = Arrays.hashCode(f) * 31 + Arrays.hashCode(e);
        if (key == builtFor && atlas != null) return;
        builtFor = key;
        int[] h = half(f, e);
        int[][] all = {f, h, e, gold(f), gold(h)};
        if (atlas == null) {
            atlas = C.texture("nyx hearts", S * KINDS.length, S);
            Minecraft.getInstance().getTextureManager().register(ATLAS, atlas);
        }
        NativeImage img = atlas.getPixels();
        for (int k = 0; k < KINDS.length; k++) {
            for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) img.setPixel(k * S + x, y, all[k][y * S + x]);
        }
        atlas.upload();
    }

    // ── pasek życia ──

    /** Zamiennik sprite'a serca w HUD; false = zostaw vanilla. */
    public static boolean hudHeart(GuiGraphics g, Identifier sprite, int x, int y) {
        MenuConfig c = MenuConfig.get();
        if (!c.customHearts) return false;
        String p = sprite.getPath();
        if (!p.startsWith("hud/heart/")) return false;
        String n = p.substring("hud/heart/".length());
        int kind;
        if (n.startsWith("container")) kind = 2;
        else if (n.startsWith("absorbing_")) kind = n.contains("half") ? 4 : 3;
        else if (n.startsWith("full") || n.startsWith("hardcore_full")) kind = 0;
        else if (n.startsWith("half") || n.startsWith("hardcore_half")) kind = 1;
        else return false;
        // pół serca: vanilla rysuje je na pojemniku – nasza wersja ma już pustą połowę
        ensure();
        G2.blit(g, ATLAS, x, y, kind * S, 0, S, S, S * KINDS.length, S);
        return true;
    }

    /** Serce danego rodzaju (jak w {@link #KINDS}) w dowolnym rozmiarze, np. na karcie gracza. */
    static void icon(GuiGraphics g, int kind, float x, float y, float size, float a) {
        ensure();
        G2.push(g);
        G2.translate(g, x, y);
        G2.scale(g, size / S, size / S);
        G2.blit(g, ATLAS, 0, 0, kind * S, 0, S, S, S, S, S * KINDS.length, S, Draw.alpha(0xFFFFFFFF, a));
        G2.pop(g);
    }

    // ── serca nad głową ──

    public static void register() {
        W3.afterEntities(Hearts::render);
    }

    /** Nazwy celów z tabeli wyników, które serwery dają na życie graczy. */
    private static final java.util.regex.Pattern HP_NAME = java.util.regex.Pattern.compile(
            "(?iu)[\u2764\u2665\u2661]|\\bhp\\b|health|zdrow|zycie|życie|serc|hearts?");

    /** Cel z wynikiem życia: pod nickiem (serca albo nazwa jak „❤”/„HP”) albo w tabie z sercami. */
    private static Objective hpObjective(Scoreboard sb) {
        long now = System.currentTimeMillis();
        if (sb != hpBoard || now - hpAt > 250) {
            hpBoard = sb;
            hpAt = now;
            hpFound = findObjective(sb);
        }
        return hpFound;
    }

    /** Ostatnio znaleziony cel – szukany 4 razy na sekundę, nie co klatkę. */
    private static Scoreboard hpBoard;
    private static Objective hpFound;
    private static long hpAt;

    private static Objective findObjective(Scoreboard sb) {
        Objective below = sb.getDisplayObjective(DisplaySlot.BELOW_NAME);
        if (below != null && (below.getRenderType() == ObjectiveCriteria.RenderType.HEARTS
                || HP_NAME.matcher(below.getDisplayName().getString()).find())) return below;
        Objective list = sb.getDisplayObjective(DisplaySlot.LIST);
        if (list != null && list.getRenderType() == ObjectiveCriteria.RenderType.HEARTS) return list;
        return null;
    }

    /**
     * Faktyczne życie. Dane encji bywają na serwerach fałszowane (stałe pełne albo 1 serce),
     * a wynik z tabeli serwera jest prawdziwy – liczy się, gdy różni się od danych encji.
     * Gdy oba się zgadzają, zostaje dokładniejsza wartość encji (z ułamkiem).
     */
    static float health(Minecraft mc, LivingEntity le) {
        return health(mc, le, hpObjective(mc.level.getScoreboard()));
    }

    private static float health(Minecraft mc, LivingEntity le, Objective obj) {
        float hp = le.getHealth();
        if (!Float.isFinite(hp)) hp = 0;
        if (obj != null && le instanceof Player p && le != mc.player) {
            ReadOnlyScoreInfo info = mc.level.getScoreboard().getPlayerScoreInfo(p, obj);
            if (info != null) {
                int v = info.value();
                if (v >= 0 && v <= 4096 && Math.abs(Math.ceil(hp) - v) > 1) return v;
            }
        }
        return hp;
    }

    static String fmt(float hearts) {
        float r = Math.round(hearts * 2) / 2f;
        return r == (int) r ? Integer.toString((int) r) : (int) r + ".5";
    }

    private record Label(FormattedCharSequence seq, float w) {
    }

    private static final java.util.Map<Long, Label> LABELS = new java.util.HashMap<>();
    private static long labelsAt;

    /** Napis z liczbą serc – te same liczby powtarzają się u wielu graczy, więc trzymamy gotowe. */
    private static Label label(Font font, float hp, float abs, int col) {
        long now = System.currentTimeMillis();
        if (now - labelsAt > 5000) {
            labelsAt = now;
            LABELS.clear();
        }
        long key = (long) Math.round(hp) << 32 ^ (long) (abs >= 0.5f ? Math.round(abs) : 0) << 2 ^ (col == 0x55FF55 ? 0 : col == 0xFFDD33 ? 1 : 2);
        Label l = LABELS.get(key);
        if (l != null) return l;
        net.minecraft.network.chat.MutableComponent t = Component.literal(fmt(hp / 2f) + " \u2764").withStyle(st -> st.withColor(col));
        if (abs >= 0.5f) t.append(Component.literal(" +" + fmt(abs / 2f)).withStyle(st -> st.withColor(0xFFCC33)));
        FormattedCharSequence seq = t.getVisualOrderText();
        LABELS.put(key, l = new Label(seq, font.width(seq)));
        return l;
    }

    private static final float[][] BUF = {new float[64 * 4], new float[64 * 4]};
    private static int frame;

    private static void render(W3.Frame ctx) {
        MenuConfig c = MenuConfig.get();
        Minecraft mc = Minecraft.getInstance();
        if (!c.healthTags || mc.level == null || mc.player == null || mc.options.hideGui) return;
        Camera cam = mc.gameRenderer.getMainCamera();
        Vec3 cp = W3.pos(cam);
        Vector3fc L = W3.left(cam), U = W3.up(cam), F = W3.forward(cam);
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        float size = 0.11f * (0.6f + c.htScale * 1.2f), step = size * 0.9f, h = size / 2;
        Objective obj = hpObjective(mc.level.getScoreboard());
        // dane do jednego wspólnego wywołania: x, y, z (względem kamery), rodzaj
        // dwa bufory na zmianę – rysowanie jest odroczone, więc nie nadpisujemy danych bieżącej klatki
        frame ^= 1;
        float[] buf = BUF[frame];
        int n = 0;
        java.util.List<Object[]> labels = c.htNumber ? new java.util.ArrayList<>() : null;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity le) || e instanceof ArmorStand) continue;
            boolean self = e == mc.player;
            if (self && (!c.htSelf || mc.options.getCameraType().isFirstPerson())) continue;
            if (!(e instanceof Player) && !c.htMobs) continue;
            if (e.isInvisible() || !le.isAlive()) continue;
            Vec3 pos = e.getPosition(pt);
            double ex = pos.x - cp.x, ey = pos.y - cp.y + le.getBbHeight() + 0.25f + c.htHeight * 0.8f + (e instanceof Player ? 0.3f : 0), ez = pos.z - cp.z;
            double d2 = ex * ex + ey * ey + ez * ez;
            // za daleko albo za kamerą – nie licz
            if (d2 > 48 * 48 || ex * F.x() + ey * F.y() + ez * F.z() < -1) continue;
            float maxHp = Math.max(1, Float.isFinite(le.getMaxHealth()) ? le.getMaxHealth() : 20);
            float hpRaw = Math.max(0, health(mc, le, obj));
            maxHp = Math.max(maxHp, hpRaw);
            float absRaw = c.htAbsorb ? Math.max(0, le.getAbsorptionAmount()) : 0;
            if (!Float.isFinite(absRaw)) absRaw = 0;
            // jak w pasku życia: zaokrąglenie w górę do pół serca, więc 0.4 HP to nadal pół serca
            int hp = (int) Math.ceil(hpRaw), abs = (int) Math.ceil(absRaw), maxH = (int) Math.ceil(maxHp / 2f);
            // dużo życia (bossy, podbite atrybuty): 10 serc w proporcji, dokładna liczba w napisie
            if (maxH + (abs + 1) / 2 > 40) {
                float k = 20f / maxHp;
                hp = hpRaw > 0 ? Math.max(1, Math.round(hpRaw * k)) : 0;
                abs = Math.min(20, Math.round(absRaw * k));
                maxH = 10;
            }
            int total = maxH + (abs + 1) / 2, perRow = Math.min(10, total), rows = (total + perRow - 1) / perRow;
            if ((n + total) * 4 > buf.length) buf = BUF[frame] = Arrays.copyOf(buf, Math.max(buf.length * 2, (n + total) * 4));
            for (int i = 0; i < total; i++) {
                int kind;
                if (i < maxH) {
                    int v = hp - i * 2;
                    kind = v >= 2 ? 0 : v == 1 ? 1 : 2;
                } else {
                    kind = abs - (i - maxH) * 2 >= 2 ? 3 : 4;
                }
                int row = i / perRow, col = i % perRow, inRow = Math.min(perRow, total - row * perRow);
                float sx = -(col - (inRow - 1) / 2f) * step, sy = (rows - 1 - row) * step;
                buf[n * 4] = (float) ex + L.x() * sx + U.x() * sy;
                buf[n * 4 + 1] = (float) ey + L.y() * sx + U.y() * sy;
                buf[n * 4 + 2] = (float) ez + L.z() * sx + U.z() * sy;
                buf[n * 4 + 3] = kind;
                n++;
            }
            if (labels != null) {
                float frac = Math.min(1, hpRaw / maxHp);
                int col = frac > 0.6f ? 0x55FF55 : frac > 0.3f ? 0xFFDD33 : 0xFF4444;
                float ty = rows * step + size * 0.35f;
                labels.add(new Object[]{ex + U.x() * ty, ey + U.y() * ty, ez + U.z() * ty, label(mc.font, hpRaw, absRaw, col)});
            }
        }
        if (n == 0) return;
        ensure();
        final float[] data = buf;
        final int count = n;
        final float lx = L.x() * h, ly = L.y() * h, lz = L.z() * h, ux = U.x() * h, uy = U.y() * h, uz = U.z() * h, du = 1f / KINDS.length;
        ctx.quads(ATLAS, (pose, vc) -> {
            for (int i = 0; i < count; i++) {
                float px = data[i * 4], py = data[i * 4 + 1], pz = data[i * 4 + 2], u0 = data[i * 4 + 3] * du, u1 = u0 + du;
                vert(vc, pose, px + lx + ux, py + ly + uy, pz + lz + uz, u0, 0);
                vert(vc, pose, px + lx - ux, py + ly - uy, pz + lz - uz, u0, 1);
                vert(vc, pose, px - lx - ux, py - ly - uy, pz - lz - uz, u1, 1);
                vert(vc, pose, px - lx + ux, py - ly + uy, pz - lz + uz, u1, 0);
            }
        });
        if (labels == null || labels.isEmpty()) return;
        // liczba życia nad sercami
        PoseStack ps = ctx.matrices();
        Font font = mc.font;
        float s = size / 9f;
        for (Object[] l : labels) {
            Label text = (Label) l[3];
            ps.pushPose();
            ps.translate((double) l[0], (double) l[1], (double) l[2]);
            ps.mulPose(cam.rotation());
            ps.scale(s, -s, s);
            ctx.text(ps, font, -text.w() / 2f, 0, text.seq(), true, 0xFFFFFFFF);
            ps.popPose();
        }
    }

    private static void vert(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, float u, float v) {
        vc.addVertex(pose, x, y, z).setColor(0xFFFFFFFF).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose, 0, 1, 0);
    }
}
