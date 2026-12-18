package dev.nyx.client.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Ostrzeżenie o niskim życiu (dźwięk + głos + powiadomienie: zjedz refa / koksa) i przypomnienie o jedzeniu. */
public final class LowHp {
    private static boolean low, hungry;
    private static long hpAt, foodAt;
    private static float lastHp = -1;

    private LowHp() {
    }

    /** Próg życia w sercach (1–10). */
    public static int hearts(MenuConfig c) {
        return 1 + Math.round(Math.max(0, Math.min(1, c.lhHealth)) * 9);
    }

    /** Próg głodu w udkach (1–10). */
    public static int food(MenuConfig c) {
        return 1 + Math.round(Math.max(0, Math.min(1, c.lhFoodLevel)) * 9);
    }

    public static void tick(Minecraft mc) {
        MenuConfig c = MenuConfig.get();
        LocalPlayer p = mc.player;
        if (!c.lowHp || p == null || mc.level == null) {
            low = hungry = false;
            lastHp = -1;
            if (!c.lowHp || !c.lhVoice) Voice.stop();
            return;
        }
        if (c.lhVoice) Voice.warm(lang(mc));
        if (p.isCreative() || p.isSpectator() || !p.isAlive()) {
            low = hungry = false;
            lastHp = -1;
            return;
        }
        long now = System.currentTimeMillis();
        float hp = p.getHealth();
        int limit = hearts(c) * 2;
        if (hp <= limit) {
            boolean dropped = lastHp >= 0 && hp < lastHp - 0.01f;
            // pierwsze zejście pod próg, kolejne obrażenia (najwyżej co 4 s) albo przypomnienie co 12 s
            if (!low || dropped && now - hpAt > 4000 || now - hpAt > 12000) {
                hpAt = now;
                warnHealth(mc, c, p, hp, limit);
            }
            low = true;
        } else if (hp > limit + 1) {
            low = false;
        }
        lastHp = hp;

        int foodLevel = p.getFoodData().getFoodLevel(), foodLimit = food(c) * 2;
        if (c.lhFood && foodLevel <= foodLimit) {
            if (!hungry || now - foodAt > 30000) {
                foodAt = now;
                // gdy jednocześnie brakuje życia – nie zagłuszaj ostrzeżenia o życiu
                if (!(low && now - hpAt < 2000)) {
                    warn(mc, c, Component.translatable("nyx.lowhp.food"), Component.translatable("nyx.lowhp.foodSub", (foodLevel + 1) / 2), 0.8f);
                }
            }
            hungry = true;
        } else if (foodLevel > foodLimit + 1) {
            hungry = false;
        }
    }

    private static void warnHealth(Minecraft mc, MenuConfig c, LocalPlayer p, float hp, int limit) {
        int koks = count(p, Items.ENCHANTED_GOLDEN_APPLE), ref = count(p, Items.GOLDEN_APPLE);
        // bardzo mało życia → koks (jeśli jest), inaczej najpierw ref
        String key;
        int have;
        if (koks > 0 && (hp <= limit / 2f || ref == 0)) {
            key = "nyx.lowhp.koks";
            have = koks;
        } else if (ref > 0) {
            key = "nyx.lowhp.ref";
            have = ref;
        } else {
            key = "nyx.lowhp.run";
            have = 0;
        }
        String hearts = fmt(hp / 2f);
        Component sub = have > 0 ? Component.translatable("nyx.lowhp.subHave", hearts, have) : Component.translatable("nyx.lowhp.sub", hearts);
        warn(mc, c, Component.translatable(key), sub, 1.2f);
    }

    private static void warn(Minecraft mc, MenuConfig c, Component title, Component sub, float pitch) {
        if (c.island) NyxHud.notify(title, sub, false);
        else mc.gui.setOverlayMessage(title.copy().append(Component.literal("  ")).append(sub), false);
        float vol = Math.max(0.05f, Math.min(1, c.lhVolume));
        if (c.lhSound) mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL.value(), pitch, vol));
        if (c.lhVoice) Voice.say(title.getString(), lang(mc), vol);
    }

    private static int count(LocalPlayer p, Item item) {
        int n = 0;
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.is(item)) n += s.getCount();
        }
        return n;
    }

    private static String fmt(float v) {
        float r = Math.round(v * 2) / 2f;
        return r == (int) r ? Integer.toString((int) r) : (int) r + ".5";
    }

    private static String lang(Minecraft mc) {
        String code = mc.options.languageCode;
        return code != null && code.startsWith("pl") ? "pl" : "en";
    }

    /** Podgląd z panelu. */
    public static void test() {
        Minecraft mc = Minecraft.getInstance();
        MenuConfig c = MenuConfig.get();
        warn(mc, c, Component.translatable("nyx.lowhp.ref"), Component.translatable("nyx.lowhp.subHave", "3", 8), 1.2f);
    }
}
