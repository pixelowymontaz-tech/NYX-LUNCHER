package dev.nyx.client.ui;

import dev.nyx.client.compat.C;
import dev.nyx.client.compat.G2;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Karta gracza: po najechaniu celownikiem pokazuje jego głowę, nick, życie i zestaw.
 * Tylko to, co i tak widać: promień z oczu zatrzymuje się na blokach, niewidzialni nie mają karty,
 * a gdy cel schowa się za ścianą, karta zostaje z ostatnim widzianym stanem i znika.
 */
public final class TargetCard {
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET,
            EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};
    private static final float P = 8, SLOT = 20, GAP = 3, HEART = 8.5f;

    /** Ostatnio widziany stan celu. */
    static final class View {
        String name = "";
        float hp, max = 20, abs;
        int ping = -1;
        final ItemStack[] items = {ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY};
        /** Czyja głowa; null = domyślna (podgląd), chyba że mob. */
        AbstractClientPlayer face;
        boolean mob;
    }

    private static final View view = new View();
    private static LivingEntity target;
    private static long seenAt, hitAt, last = System.nanoTime();
    private static int lastHurt;
    private static float anim, shownHp, trailHp;
    private static View sample;

    private TargetCard() {
    }

    // ── kogo widać ──

    static void tick(Minecraft mc) {
        MenuConfig c = MenuConfig.get();
        if (!c.target || mc.player == null || mc.level == null) {
            target = null;
            return;
        }
        long now = System.currentTimeMillis();
        LivingEntity e = pick(mc, c);
        if (e != null) {
            if (e != target) {
                shownHp = trailHp = -1;
                lastHurt = e.hurtTime;
                hitAt = 0;
            }
            target = e;
            seenAt = now;
        }
        if (target == null) return;
        // zniknął, zmienił świat albo wypił niewidzialność – bez karty
        if (target.level() != mc.level || target.isInvisible() || now - seenAt > hold(c) + 1000 || (target.isRemoved() && target.isAlive())) {
            target = null;
            return;
        }
        if (e != null || mc.player.hasLineOfSight(target)) read(mc, target);
    }

    private static long hold(MenuConfig c) {
        return Math.round(c.tgHold * 5000);
    }

    /** Zasięg w blokach: 3..48. */
    static int range(MenuConfig c) {
        return 3 + Math.round(c.tgRange * 45);
    }

    private static LivingEntity pick(Minecraft mc, MenuConfig c) {
        Vec3 from = mc.player.getEyePosition(), dir = mc.player.getViewVector(1);
        Vec3 to = from.add(dir.scale(range(c)));
        // ściany zasłaniają: szukamy tylko do pierwszego bloku
        to = mc.level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player)).getLocation();
        var hit = ProjectileUtil.getEntityHitResult(mc.player, from, to, mc.player.getBoundingBox().expandTowards(to.subtract(from)).inflate(1),
                x -> allowed(mc, c, x), from.distanceToSqr(to));
        return hit != null && hit.getEntity() instanceof LivingEntity le ? le : null;
    }

    private static boolean allowed(Minecraft mc, MenuConfig c, Entity e) {
        return e instanceof LivingEntity le && e != mc.player && !(e instanceof ArmorStand) && (e instanceof Player || c.tgMobs)
                && !e.isInvisible() && !e.isSpectator() && le.isAlive();
    }

    private static void read(Minecraft mc, LivingEntity e) {
        view.name = e.getName().getString();
        view.mob = !(e instanceof AbstractClientPlayer);
        view.face = e instanceof AbstractClientPlayer p ? p : null;
        view.hp = Math.max(0, Hearts.health(mc, e));
        view.max = Math.max(view.hp, Math.max(1, Float.isFinite(e.getMaxHealth()) ? e.getMaxHealth() : 20));
        float abs = e.getAbsorptionAmount();
        view.abs = Float.isFinite(abs) ? Math.max(0, abs) : 0;
        for (int i = 0; i < SLOTS.length; i++) view.items[i] = e.getItemBySlot(SLOTS[i]);
        PlayerInfo info = view.mob || mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(e.getUUID());
        view.ping = info == null ? -1 : info.getLatency();
        if (e.hurtTime > lastHurt) hitAt = System.currentTimeMillis();
        lastHurt = e.hurtTime;
    }

    /** Przykładowy gracz do edytora HUD i podglądu w ustawieniach. */
    static View sample(Minecraft mc) {
        if (sample == null) {
            sample = new View();
            sample.name = mc.getUser().getName();
            sample.hp = 13;
            sample.abs = 4;
            sample.ping = 24;
            var it = new net.minecraft.world.item.Item[]{Items.NETHERITE_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.NETHERITE_BOOTS,
                    Items.DIAMOND_SWORD, Items.GOLDEN_APPLE};
            for (int i = 0; i < it.length; i++) {
                ItemStack st = new ItemStack(it[i], i == 5 ? 12 : 1);
                if (st.isDamageableItem()) st.setDamageValue(Math.round(st.getMaxDamage() * new float[]{0.08f, 0.35f, 0.55f, 0.8f, 0.2f}[i]));
                sample.items[i] = st;
            }
        }
        return sample;
    }

    // ── HUD ──

    static void render(GuiGraphics g, Minecraft mc) {
        MenuConfig c = MenuConfig.get();
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        boolean editing = mc.screen instanceof HudEditor;
        boolean on = target != null && System.currentTimeMillis() - seenAt <= hold(c) + 120;
        View v = editing ? sample(mc) : view;
        anim = editing ? 1 : c.tgAnim ? Draw.approach(anim, on ? 1 : 0, on ? 16 : 11, dt) : on ? 1 : 0;
        if (anim < 0.02f) {
            NyxHud.boxes.remove("target");
            return;
        }
        float hp = v.hp, trail = v.hp;
        if (!editing && c.tgAnim) {
            if (shownHp < 0) shownHp = trailHp = v.hp;
            shownHp = Draw.approach(shownHp, v.hp, 16, dt);
            // jasny ślad utraconego życia zjeżdża chwilę później
            trailHp = trailHp < shownHp ? shownHp : Draw.approach(trailHp, shownHp, System.currentTimeMillis() - hitAt < 350 ? 0.6f : 6, dt);
            hp = shownHp;
            trail = trailHp;
        }
        float[] size = layout(null, v, c, 0, 0, 1, 0);
        float w = size[0], h = size[1], x, y, s;
        if (c.tgPlace == 1 && !editing) {
            s = NyxHud.pos("target")[2];
            x = Math.min(g.guiWidth() / 2f + 16, g.guiWidth() - w * s - 5);
            y = g.guiHeight() / 2f - h * s / 2;
            NyxHud.boxes.remove("target");
        } else {
            float[] pl = NyxHud.place("target", w, h, g.guiWidth(), g.guiHeight());
            x = pl[0];
            y = pl[1];
            s = pl[2];
        }
        float hit = !editing && c.tgHit && hitAt > 0 ? Math.max(0, 1 - (System.currentTimeMillis() - hitAt) / 320f) : 0;
        float pop = 0.92f + 0.08f * anim;
        G2.push(g);
        G2.translate(g, x + w * s / 2 * (1 - pop) + (float) Math.sin(hit * 14) * hit * 1.6f, y + h * s / 2 * (1 - pop) + (1 - anim) * 4);
        G2.scale(g, s * pop, s * pop);
        layout(g, v, c, hp, trail, anim, hit);
        G2.pop(g);
    }

    /** Podgląd w ustawieniach, wyśrodkowany w podanej szerokości; zwraca wysokość. */
    static float preview(GuiGraphics g, float x, float y, float width, float a) {
        MenuConfig c = MenuConfig.get();
        View v = sample(Minecraft.getInstance());
        float[] size = layout(null, v, c, 0, 0, 1, 0);
        float s = Math.min(1, width / size[0]);
        G2.push(g);
        G2.translate(g, x + (width - size[0] * s) / 2, y);
        G2.scale(g, s, s);
        layout(g, v, c, v.hp, v.hp + 3, a, 0);
        G2.pop(g);
        return size[1] * s;
    }

    /** Kolor życia: zielony, żółty, czerwony – płynnie. */
    private static int health(float f) {
        return f > 0.5f ? Draw.lerpColor(Ui.YELLOW, Ui.GREEN, Math.min(1, (f - 0.5f) / 0.35f)) : Draw.lerpColor(Ui.RED, Ui.YELLOW, Math.max(0, (f - 0.15f) / 0.35f));
    }

    private static String number(MenuConfig c, View v) {
        return switch (c.tgNumber) {
            case 1 -> Hearts.fmt((float) Math.ceil(v.hp) / 2) + (v.abs >= 0.5f && c.tgAbsorb ? "+" + Hearts.fmt((float) Math.ceil(v.abs) / 2) : "");
            case 2 -> (int) Math.ceil(v.hp) + "/" + Math.round(v.max) + " HP";
            case 3 -> Math.round(v.hp / v.max * 100) + "%";
            default -> "";
        };
    }

    /** Mierzy (g == null) albo rysuje kartę w (0, 0). Zwraca {szerokość, wysokość}. */
    private static float[] layout(GuiGraphics g, View v, MenuConfig c, float hp, float trail, float a, float hit) {
        boolean mini = c.tgLayout == 2, wide = c.tgLayout == 1;
        boolean hearts = c.tgHearts && !mini;
        float face = c.tgFace ? mini ? 18 : 28 : 0, left = P + (face > 0 ? face + 7 : 0);

        // serca: jak pasek życia, najwyżej 20 (więcej = 10 w proporcji)
        int hpI = (int) Math.ceil(v.hp), absI = c.tgAbsorb ? (int) Math.ceil(v.abs) : 0, maxH = (int) Math.ceil(v.max / 2);
        if (maxH + (absI + 1) / 2 > 20) {
            float k = 20f / v.max;
            hpI = v.hp > 0 ? Math.max(1, Math.round(v.hp * k)) : 0;
            absI = Math.min(20, Math.round(absI * k));
            maxH = 10;
        }
        int total = maxH + (absI + 1) / 2, rows = (total + 9) / 10;

        List<ItemStack> items = new ArrayList<>(6);
        if (!mini) {
            for (int i = 0; i < 6; i++) {
                if (i < 4 ? !c.tgArmor : !c.tgHands) continue;
                if (!v.items[i].isEmpty() || c.tgEmpty) items.add(v.items[i]);
            }
        }
        boolean labels = c.tgDurability < 2 && !items.isEmpty();
        float itemsW = items.isEmpty() ? 0 : items.size() * (SLOT + GAP) - GAP, itemsH = items.isEmpty() ? 0 : SLOT + (labels ? 8 : 0);

        Component name = c.tgName ? Ui.clip(v.name, Fonts.nickOr(Draw.SEMIBOLD), 0.9f, 92) : null;
        String num = number(c, v);
        Component number = num.isEmpty() ? null : Draw.label(num, Draw.SEMIBOLD);
        Component ping = c.tgPing && v.ping >= 0 && !v.mob ? Draw.label(v.ping + " ms", Draw.SEMIBOLD) : null;
        float nameW = name == null ? 0 : Draw.width(name, 0.9f), icon = c.tgNumber == 1 ? 9 : 0;
        float numW = number == null ? 0 : Draw.width(number, 0.8f) + icon, pingW = ping == null ? 0 : Draw.width(ping, 0.64f);
        float headW = nameW + (numW > 0 ? (nameW > 0 ? 12 : 0) + numW : 0) + (pingW > 0 ? 6 + pingW : 0);

        // lewy blok: głowa, nick, serca i pasek; zestaw pod spodem albo z boku
        boolean head = name != null || number != null || ping != null, barIn = !hearts;
        float barH = c.tgBar ? 2.5f + c.tgBarH * 5 : 0;
        float textH = (head ? 9 : 0) + (hearts ? (head ? 4 : 0) + rows * HEART + 0.5f : 0) + (barIn && barH > 0 ? (head ? 5 : 0) + barH : 0);
        float topH = Math.max(face, textH);
        float mainW = Math.max(left - P + Math.max(headW, Math.max(hearts ? Math.min(10, total) * HEART : 0, barIn && barH > 0 ? 70 : 0)), mini ? 96 : wide ? 110 : Math.max(120, itemsW));
        float mainH = topH + (!barIn && barH > 0 ? (topH > 0 ? 6 : 0) + barH : 0);
        float w, h;
        if (wide && itemsW > 0) {
            w = P + mainW + 10 + itemsW + P;
            h = Math.max(mainH, itemsH) + 2 * P;
        } else {
            w = P + mainW + P;
            h = mainH + (itemsH > 0 ? (mainH > 0 ? 7 : 0) + itemsH : 0) + 2 * P;
        }
        if (g == null) return new float[]{w, h};

        float f = Math.max(0, Math.min(1, hp / v.max));
        int accent = Ui.accent();
        int col = c.tgColor == 0 ? health(f) : c.tgColor == 1 ? accent : c.tgOwn | 0xFF000000;
        if (c.tgOpacity > 0.01f) {
            Draw.shadow(g, 0, 0, w, h, 11, 6, Draw.alpha(0x50000000, a * c.tgOpacity));
            Draw.rect(g, 0, 0, w, h, 11, Draw.alpha(0xFF08080B, a * c.tgOpacity));
            int edge = Draw.lerpColor(0x24FFFFFF, Draw.withAlpha(Ui.RED, 0xB0), hit);
            // mało życia: krawędź pulsuje na czerwono
            if (c.tgLow && f <= 0.3f && v.hp > 0) edge = Draw.lerpColor(edge, Draw.withAlpha(Ui.RED, 0xC0), 0.55f + 0.45f * (float) Math.sin(System.currentTimeMillis() % 900 / 900.0 * Math.PI * 2));
            Draw.stroke(g, 0, 0, w, h, 11, Draw.alpha(edge, a), Draw.alpha(edge, a));
        }

        float y0 = wide ? (h - mainH) / 2 : P, right = P + mainW;
        if (face > 0) {
            float fy = y0 + (topH - face) / 2;
            G2.push(g);
            G2.translate(g, P, fy);
            G2.scale(g, face / 24f, face / 24f);
            Minecraft mc = Minecraft.getInstance();
            if (v.mob) {
                Draw.rect(g, 0, 0, 24, 24, 6, Draw.alpha(0x18FFFFFF, a));
                Ui.icon(g, "icon_skull", 12, 12, 14, Draw.alpha(Ui.T1, a));
            } else {
                PlayerFaceRenderer.draw(g, v.face != null ? v.face.getSkin() : C.skin(mc).get(), 0, 0, 24, Draw.alpha(0xFFFFFFFF, a));
                if (hit > 0.02f) g.fill(0, 0, 24, 24, Draw.alpha(0x90FF2A2A, a * hit));
            }
            G2.pop(g);
        }
        float y = y0 + (topH - textH) / 2;
        if (head) {
            if (name != null) Draw.string(g, name, left, y + 0.5f, 0.9f, -1, Draw.alpha(Ui.T1, a));
            if (ping != null) Draw.string(g, ping, left + (nameW > 0 ? nameW + 6 : 0), y + 2.3f, 0.64f, -1, Draw.alpha(Ui.T3, a));
            if (number != null) {
                Draw.string(g, number, right - icon, y + 1, 0.8f, 1, Draw.alpha(c.tgColor == 0 ? col : Ui.T1, a));
                if (icon > 0) Hearts.icon(g, 0, right - 7.5f, y + 1, 7.5f, a);
            }
            y += 9 + (hearts ? 4 : 5);
        }
        if (hearts) {
            for (int i = 0; i < total; i++) {
                int kind = i < maxH ? hpI - i * 2 >= 2 ? 0 : hpI - i * 2 == 1 ? 1 : 2 : absI - (i - maxH) * 2 >= 2 ? 3 : 4;
                Hearts.icon(g, kind, left + i % 10 * HEART, y + i / 10 * HEART, 9, a);
            }
        }
        if (barH > 0) {
            float bx = barIn ? left : P, by = barIn ? y : y0 + topH + (topH > 0 ? 6 : 0), bw = right - bx, r = barH / 2;
            // absorpcja jako złoty odcinek za życiem
            float abs = c.tgAbsorb ? v.abs : 0, all = Math.max(v.max, hp + abs);
            float e1 = bw * Math.min(1, hp / all), e2 = bw * Math.min(1, Math.max(hp, trail) / all), e3 = bw * Math.min(1, (hp + abs) / all);
            Draw.rect(g, bx, by, right, by + barH, r, Draw.alpha(0x26FFFFFF, a));
            if (e2 > e1 + 0.3f) Draw.rect(g, bx, by, bx + Math.max(barH, e2), by + barH, r, Draw.alpha(0xB0FFFFFF, a));
            if (abs > 0.2f) Draw.rect(g, bx, by, bx + Math.max(barH, e3), by + barH, r, Draw.alpha(0xFFF5C542, a));
            if (hp > 0.05f) Draw.rect(g, bx, by, bx + Math.max(barH, e1), by + barH, r, Draw.alpha(col, a));
        }

        if (!items.isEmpty()) {
            float ix = wide ? right + 10 : P, iy = wide ? (h - itemsH) / 2 : P + mainH + (mainH > 0 ? 7 : 0);
            // pełny rząd rozkłada się na całą szerokość karty
            float step = !wide && items.size() >= 5 ? (mainW - SLOT) / (items.size() - 1) : SLOT + GAP;
            // przedmioty gry nie mają przezroczystości: wyrastają, gdy karta jest już widoczna
            float k = Math.max(0, Math.min(1, a * 2 - 1));
            for (ItemStack st : items) {
                Draw.rect(g, ix, iy, ix + SLOT, iy + SLOT, 6, Draw.alpha(0x14FFFFFF, a));
                if (!st.isEmpty() && k > 0.05f) {
                    G2.push(g);
                    G2.translate(g, ix + SLOT / 2, iy + SLOT / 2);
                    G2.scale(g, k, k);
                    g.renderItem(st, -8, -8);
                    if (c.tgDurability == 2 || st.getCount() > 1) g.renderItemDecorations(Minecraft.getInstance().font, st, -8, -8);
                    G2.pop(g);
                    if (labels && st.isDamageableItem()) {
                        Draw.string(g, Draw.label(NyxHud.durability(st, c.tgDurability), Draw.SEMIBOLD), ix + SLOT / 2, iy + SLOT + 2, 0.58f, 0,
                                Draw.alpha(NyxHud.durabilityColor(st), a));
                    }
                }
                ix += step;
            }
        }
        return new float[]{w, h};
    }
}
