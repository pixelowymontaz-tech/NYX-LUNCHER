package dev.nyx.client.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;

import java.util.concurrent.ThreadLocalRandom;

/** Efekty zabójstwa: gdy cel, którego niedawno uderzyłeś, ginie – tylko u ciebie. */
public final class KillFx {
    public static final String[] STYLES = {"burst", "lightning", "soul", "stars", "hearts", "firework"};
    private static LivingEntity target;
    private static long hitAt;
    private static int boltId = -1_000_000;

    private KillFx() {
    }

    public static void onAttack(Entity e) {
        if (e instanceof LivingEntity le) {
            target = le;
            hitAt = System.currentTimeMillis();
        }
    }

    public static void tick() {
        if (target == null) return;
        MenuConfig c = MenuConfig.get();
        if (!c.killFx || System.currentTimeMillis() - hitAt > 4000 || Minecraft.getInstance().level == null) {
            target = null;
            return;
        }
        if (target.isDeadOrDying()) {
            play(target, c);
            target = null;
        } else if (target.isRemoved()) {
            target = null;
        }
    }

    private static int color(MenuConfig c, float t) {
        return switch (c.kfColorMode) {
            case 0 -> c.kfColor & 0xFFFFFF;
            case 2 -> java.awt.Color.HSBtoRGB(t, 0.75f, 1f) & 0xFFFFFF;
            default -> HitFx.mix(c.kfColor, c.kfColor2, t);
        };
    }

    /** Odtwórz efekt (też podgląd z panelu). */
    public static void play(Entity e, MenuConfig c) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        ThreadLocalRandom r = ThreadLocalRandom.current();
        double x = e.getX(), y = e.getY() + e.getBbHeight() * 0.5, z = e.getZ();
        float size = 0.6f + c.kfSize * 1.2f, amount = 0.4f + c.kfAmount * 1.6f;
        SoundEvent sound = null;
        float pitch = 1f;
        switch (c.kfStyle) {
            case 1 -> {
                // piorun tylko u ciebie (wizualny, ujemne id – nie koliduje z bytami z serwera)
                LightningBolt b = EntityType.LIGHTNING_BOLT.create(mc.level, EntitySpawnReason.TRIGGERED);
                if (b != null) {
                    b.setVisualOnly(true);
                    b.setId(boltId--);
                    b.setPos(x, e.getY(), z);
                    mc.level.addEntity(b);
                }
                HitFx.emit(x, y, z, 0, 0, 0, 0.25f, 1.6f * size, 0xCFE8FF, HitFx.GLOW, 0);
                burst(x, y, z, Math.round(24 * amount), 7 * size, 0x9EC9FF, 0xFFFFFF, HitFx.STREAK, 6f, r);
            }
            case 2 -> {
                // dusza: kule unoszące się spiralą w górę
                int n = Math.round(26 * amount);
                for (int i = 0; i < n; i++) {
                    float a = r.nextFloat() * 6.283f, rad = 0.2f + r.nextFloat() * 0.4f;
                    HitFx.emit(x + Math.cos(a) * rad, e.getY() + r.nextFloat() * e.getBbHeight(), z + Math.sin(a) * rad,
                            (float) -Math.sin(a) * 0.6f, 1.2f + r.nextFloat() * 1.6f, (float) Math.cos(a) * 0.6f,
                            1.2f + r.nextFloat() * 0.8f, (0.08f + r.nextFloat() * 0.1f) * size, color(c, r.nextFloat()), HitFx.GLOW, -0.6f);
                }
                HitFx.emit(x, e.getY() + 0.05, z, 0, 0, 0, 0.6f, 1.4f * size, color(c, 0.5f), HitFx.RING, 0);
                sound = SoundEvents.AMETHYST_BLOCK_CHIME;
                pitch = 0.6f;
            }
            case 3 -> {
                // fontanna gwiazdek
                int n = Math.round(30 * amount);
                for (int i = 0; i < n; i++) {
                    float a = r.nextFloat() * 6.283f, sp = 1.5f + r.nextFloat() * 2.5f;
                    HitFx.emit(x, y, z, (float) Math.cos(a) * sp * 0.5f, 4f + r.nextFloat() * 3f, (float) Math.sin(a) * sp * 0.5f,
                            1f + r.nextFloat() * 0.6f, (0.1f + r.nextFloat() * 0.1f) * size, color(c, r.nextFloat()),
                            r.nextBoolean() ? HitFx.STAR : HitFx.SPARKLE, 9f);
                }
                HitFx.emit(x, y, z, 0, 0, 0, 0.18f, 1.2f * size, 0xFFFFFF, HitFx.GLOW, 0);
                sound = SoundEvents.AMETHYST_BLOCK_CHIME;
                pitch = 1.4f;
            }
            case 4 -> {
                int n = Math.round(18 * amount);
                for (int i = 0; i < n; i++) {
                    float a = r.nextFloat() * 6.283f;
                    HitFx.emit(x + Math.cos(a) * 0.3, y, z + Math.sin(a) * 0.3, (float) Math.cos(a) * 0.8f, 1.5f + r.nextFloat() * 1.5f,
                            (float) Math.sin(a) * 0.8f, 1.2f + r.nextFloat() * 0.5f, (0.12f + r.nextFloat() * 0.1f) * size,
                            color(c, r.nextFloat()), HitFx.HEART, -0.3f);
                }
                sound = SoundEvents.EXPERIENCE_ORB_PICKUP;
                pitch = 0.8f;
            }
            case 5 -> {
                // fajerwerk: kulisty wybuch kolorowych smug + iskry
                burst(x, y + 0.6, z, Math.round(70 * amount), 9 * size, color(c, 0), color(c, 1), HitFx.STREAK, 5f, r);
                burst(x, y + 0.6, z, Math.round(25 * amount), 4 * size, color(c, 0.3f), 0xFFFFFF, HitFx.SPARKLE, 3f, r);
                HitFx.emit(x, y + 0.6, z, 0, 0, 0, 0.2f, 1.8f * size, 0xFFFFFF, HitFx.GLOW, 0);
                sound = SoundEvents.FIREWORK_ROCKET_BLAST;
            }
            default -> {
                // wybuch światła: smugi, gwiazdki, dwie fale i błysk
                burst(x, y, z, Math.round(55 * amount), 8 * size, color(c, 0), color(c, 1), HitFx.STREAK, 4f, r);
                burst(x, y, z, Math.round(14 * amount), 3 * size, color(c, 0.5f), 0xFFFFFF, HitFx.STAR, 2f, r);
                HitFx.emit(x, y, z, 0, 0, 0, 0.45f, 1.5f * size, color(c, 0.2f), HitFx.RING, 0);
                HitFx.emit(x, y, z, 0, 0, 0, 0.6f, 2.4f * size, color(c, 0.8f), HitFx.RING, 0);
                HitFx.emit(x, y, z, 0, 0, 0, 0.18f, 1.8f * size, 0xFFFFFF, HitFx.GLOW, 0);
                sound = SoundEvents.FIREWORK_ROCKET_BLAST;
                pitch = 1.3f;
            }
        }
        if (c.kfSound && sound != null) mc.level.playLocalSound(x, y, z, sound, SoundSource.PLAYERS, 0.8f, pitch, false);
    }

    private static void burst(double x, double y, double z, int n, float speed, int c0, int c1, int kind, float grav, ThreadLocalRandom r) {
        for (int i = 0; i < n; i++) {
            float dx = r.nextFloat() * 2 - 1, dy = r.nextFloat() * 2 - 1, dz = r.nextFloat() * 2 - 1;
            float l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz) + 1e-4f, sp = speed * (0.4f + r.nextFloat() * 0.6f) / l;
            HitFx.emit(x, y, z, dx * sp, dy * sp + 1f, dz * sp, 0.6f + r.nextFloat() * 0.7f, 0.06f + r.nextFloat() * 0.08f,
                    HitFx.mix(c0, c1, r.nextFloat()), kind, grav);
        }
    }
}
