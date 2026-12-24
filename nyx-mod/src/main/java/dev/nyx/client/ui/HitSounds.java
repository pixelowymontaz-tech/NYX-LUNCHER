package dev.nyx.client.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.ALC10;

import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Dźwięki trafień: {@link Asmr} zamiast (albo obok) odgłosów gry, słyszalne tylko u gracza.
 * Próbki liczą się w tle, więc uderzenie nie zatrzymuje klatki; kolejna jest szykowana zaraz po zagraniu poprzedniej.
 */
public final class HitSounds {
    static final String[] MODES = {"one", "group", "all"};
    private static final int VARIANTS = 4, SOURCES = 8;
    private static final Random RNG = new Random();
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Nyx ASMR");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY + 1);
        return t;
    });

    private static long ctx;
    /** Bufory OpenAL na [dźwięk × wariant]; 0 = jeszcze nie ma. */
    private static final int[] buffers = new int[Asmr.COUNT * VARIANTS];
    private static final boolean[] pending = new boolean[buffers.length];
    private static final int[] src = new int[SOURCES];
    private static int nextSource, planned = -1, lastSlot = -1;
    private static long wanted;
    private static int wantedSlot = -1;
    private static boolean broken;

    private HitSounds() {
    }

    public static void onAttack(Entity e) {
        MenuConfig c = MenuConfig.get();
        if (!c.hitSounds || !(e instanceof LivingEntity)) return;
        play(planned >= 0 && fits(planned / VARIANTS, c) ? planned : pick(c));
        planned = pick(c);
        prepare(planned);
    }

    /** Podsłuch w panelu. */
    static void preview(int sound) {
        play(slot(sound));
    }

    static void previewMode() {
        play(pick(MenuConfig.get()));
    }

    static int first(int group) {
        int n = 0;
        for (int i = 0; i < group; i++) n += Asmr.GROUPS[i].sounds().length;
        return n;
    }

    private static int groupOf(int sound) {
        int g = 0;
        while (g < Asmr.GROUPS.length - 1 && sound >= first(g + 1)) g++;
        return g;
    }

    private static int selected(MenuConfig c) {
        return Math.max(0, Math.min(Asmr.COUNT - 1, c.hsSound));
    }

    private static boolean fits(int sound, MenuConfig c) {
        return c.hsMode == 2 || (c.hsMode == 1 ? groupOf(sound) == groupOf(selected(c)) : sound == selected(c));
    }

    private static int pick(MenuConfig c) {
        int s = selected(c);
        if (c.hsMode == 2) s = RNG.nextInt(Asmr.COUNT);
        else if (c.hsMode == 1) {
            int g = groupOf(s);
            s = first(g) + RNG.nextInt(Asmr.GROUPS[g].sounds().length);
        }
        return slot(s);
    }

    /** Losowy wariant, inny niż ostatnio. */
    private static int slot(int sound) {
        int v = sound * VARIANTS + RNG.nextInt(VARIANTS);
        return v == lastSlot ? sound * VARIANTS + (v + 1) % VARIANTS : v;
    }

    // ── OpenAL ──

    private static boolean ensure() {
        long cur = ALC10.alcGetCurrentContext();
        if (cur == 0) return false;
        if (cur != ctx) {
            // nowe urządzenie albo przeładowany dźwięk: stare bufory przepadły
            ctx = cur;
            java.util.Arrays.fill(buffers, 0);
            AL10.alGetError();
            for (int i = 0; i < SOURCES; i++) src[i] = AL10.alGenSources();
            if (AL10.alGetError() != AL10.AL_NO_ERROR) {
                broken = true;
                return false;
            }
        }
        return true;
    }

    private static void prepare(int slot) {
        if (broken || pending[slot] || !ensure() || buffers[slot] != 0) return;
        pending[slot] = true;
        WORKER.execute(() -> {
            short[] pcm = Asmr.make(slot / VARIANTS, slot % VARIANTS);
            Minecraft.getInstance().execute(() -> {
                pending[slot] = false;
                if (!ensure()) return;
                int b = AL10.alGenBuffers();
                AL10.alBufferData(b, AL10.AL_FORMAT_STEREO16, pcm, Asmr.RATE);
                if (AL10.alGetError() != AL10.AL_NO_ERROR) return;
                buffers[slot] = b;
                // uderzenie, które czekało na tę próbkę (o ile było przed chwilą)
                if (wantedSlot == slot) {
                    wantedSlot = -1;
                    if (System.currentTimeMillis() - wanted < 120) start(slot);
                }
            });
        });
    }

    private static void play(int slot) {
        if (broken || !ensure()) return;
        lastSlot = slot;
        if (buffers[slot] != 0) {
            start(slot);
            return;
        }
        wantedSlot = slot;
        wanted = System.currentTimeMillis();
        prepare(slot);
    }

    private static void start(int slot) {
        MenuConfig c = MenuConfig.get();
        // tylko głośność główna: suwakiem „Gracze” można wtedy przyciszyć zwykłe odgłosy bicia
        float v = c.hsVolume * Minecraft.getInstance().options.getSoundSourceVolume(SoundSource.MASTER);
        if (v <= 0.001f) return;
        int s = src[nextSource];
        nextSource = (nextSource + 1) % SOURCES;
        float pitch = (float) Math.pow(2, (c.hsPitch - 0.5f) * 1.4f) * (c.hsVary ? 0.95f + RNG.nextFloat() * 0.1f : 1);
        AL10.alSourceStop(s);
        AL10.alSourcei(s, AL10.AL_BUFFER, buffers[slot]);
        AL10.alSourcei(s, AL10.AL_SOURCE_RELATIVE, AL10.AL_TRUE);
        AL10.alSource3f(s, AL10.AL_POSITION, 0, 0, 0);
        AL10.alSourcef(s, AL10.AL_GAIN, Math.min(1, v));
        AL10.alSourcef(s, AL10.AL_PITCH, pitch);
        AL10.alSourcePlay(s);
        AL10.alGetError();
    }
}
