package dev.nyx.client.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.ALC10;

import java.util.Random;

/**
 * Dźwięki noży syntezowane w kodzie (metal, kliknięcia, świst) i grane przez OpenAL gry – bez plików .ogg.
 * Bufory tworzone raz na kontekst audio (po przeładowaniu dźwięku – od nowa).
 */
public final class Sfx {
    public static final int DEPLOY = 0, CLACK = 1, WHOOSH = 2, SLASH = 3, TICK = 4, FLIP = 5, RING = 6, SPIN = 7, CATCH = 8, SHING = 9;
    private static final int RATE = 44100, SOURCES = 6;
    private static long ctx;
    private static int[] buffers;
    private static final int[] src = new int[SOURCES];
    private static int next;
    private static boolean broken;
    private static final Random RNG = new Random();

    private Sfx() {
    }

    public static void play(int id, float volume) {
        play(id, volume, 0.94f + RNG.nextFloat() * 0.12f);
    }

    public static void play(int id, float volume, float pitch) {
        if (broken) return;
        try {
            Minecraft mc = Minecraft.getInstance();
            float v = volume * mc.options.getSoundSourceVolume(SoundSource.MASTER) * mc.options.getSoundSourceVolume(SoundSource.PLAYERS);
            if (v <= 0.001f || !ensure()) return;
            int s = src[next];
            next = (next + 1) % SOURCES;
            AL10.alSourceStop(s);
            AL10.alSourcei(s, AL10.AL_BUFFER, buffers[id]);
            AL10.alSourcei(s, AL10.AL_SOURCE_RELATIVE, AL10.AL_TRUE);
            AL10.alSource3f(s, AL10.AL_POSITION, 0, 0, 0);
            AL10.alSourcef(s, AL10.AL_GAIN, Math.min(1, v));
            AL10.alSourcef(s, AL10.AL_PITCH, pitch);
            AL10.alSourcePlay(s);
            AL10.alGetError();
        } catch (Throwable t) {
            broken = true;
            System.err.println("[Nyx] Dźwięki noży wyłączone: " + t);
        }
    }

    private static boolean ensure() {
        long cur = ALC10.alcGetCurrentContext();
        if (cur == 0) return false;
        if (cur == ctx && buffers != null) return true;
        ctx = cur;
        AL10.alGetError();
        short[][] all = {deploy(), clack(), whoosh(0.30f, 1f), slash(), tick(), flip(), ring(), spin(), caught(), shing()};
        buffers = new int[all.length];
        for (int i = 0; i < all.length; i++) {
            buffers[i] = AL10.alGenBuffers();
            AL10.alBufferData(buffers[i], AL10.AL_FORMAT_MONO16, all[i], RATE);
        }
        for (int i = 0; i < SOURCES; i++) src[i] = AL10.alGenSources();
        return AL10.alGetError() == AL10.AL_NO_ERROR;
    }

    // ── synteza ──

    private static short[] pcm(float[] f) {
        float peak = 1e-4f;
        for (float v : f) peak = Math.max(peak, Math.abs(v));
        float k = 0.85f / peak;
        short[] s = new short[f.length];
        for (int i = 0; i < f.length; i++) s[i] = (short) Math.round(f[i] * k * 32767);
        return s;
    }

    private static float[] buf(float seconds) {
        return new float[Math.round(seconds * RATE)];
    }

    /** Metaliczne „dzwonienie” – niecharmoniczne alikwoty z własnym zanikaniem. */
    private static void metal(float[] o, float start, float amp, float base, float decay, float glide) {
        float[] ratio = {1f, 1.58f, 2.31f, 3.07f, 4.12f};
        float[] dec = {1f, 0.7f, 0.5f, 0.36f, 0.25f};
        float[] gain = {1f, 0.75f, 0.55f, 0.4f, 0.25f};
        int s0 = Math.round(start * RATE);
        double[] ph = new double[ratio.length];
        for (int i = s0; i < o.length; i++) {
            float t = (i - s0) / (float) RATE;
            float gl = 1 + glide * (1 - (float) Math.exp(-t / 0.05f));
            float v = 0;
            for (int k = 0; k < ratio.length; k++) {
                ph[k] += 2 * Math.PI * base * ratio[k] * gl / RATE;
                v += (float) Math.sin(ph[k]) * gain[k] * (float) Math.exp(-t / (decay * dec[k]));
            }
            float att = Math.min(1, t / 0.002f);
            o[i] += v * amp * att;
        }
    }

    /** Szum z filtrem pasmowym (dwa filtry jednobiegunowe), obwiednia dana funkcją. */
    private static void noise(float[] o, float start, float len, float amp, float lowHz, float highHz, boolean sweep) {
        Random r = new Random(7);
        int s0 = Math.round(start * RATE), n = Math.round(len * RATE);
        float lp = 0, hp = 0, prev = 0;
        for (int i = 0; i < n && s0 + i < o.length; i++) {
            float t = i / (float) n;
            float hi = sweep ? lowHz + (highHz - lowHz) * (float) Math.sin(Math.PI * t) : highHz;
            float aL = 1 - (float) Math.exp(-2 * Math.PI * hi / RATE);
            float aH = (float) Math.exp(-2 * Math.PI * lowHz * 0.5f / RATE);
            float w = r.nextFloat() * 2 - 1;
            lp += aL * (w - lp);
            hp = aH * (hp + lp - prev);
            prev = lp;
            float env = sweep ? (float) Math.pow(Math.sin(Math.PI * t), 2) : (float) Math.exp(-t * 6);
            o[s0 + i] += hp * env * amp;
        }
    }

    private static void click(float[] o, float start, float amp, float tone) {
        Random r = new Random(Float.floatToIntBits(start));
        int s0 = Math.round(start * RATE);
        for (int i = 0; i < RATE * 0.06f && s0 + i < o.length; i++) {
            float t = i / (float) RATE;
            float v = (r.nextFloat() * 2 - 1) * (float) Math.exp(-t / 0.0035f)
                    + (float) Math.sin(2 * Math.PI * tone * t) * 0.6f * (float) Math.exp(-t / 0.018f)
                    + (float) Math.sin(2 * Math.PI * tone * 0.58f * t) * 0.35f * (float) Math.exp(-t / 0.03f);
            o[s0 + i] += v * amp;
        }
    }

    /** Wyjęcie noża: szuranie metalu i jasne „dzyń”. */
    private static short[] deploy() {
        float[] o = buf(0.7f);
        noise(o, 0, 0.16f, 0.9f, 2500, 9000, true);
        metal(o, 0.05f, 0.55f, 2350, 0.32f, 0.035f);
        click(o, 0.02f, 0.4f, 3400);
        return pcm(o);
    }

    /** Motylek: dwa trzaski rękojeści. */
    private static short[] clack() {
        float[] o = buf(0.22f);
        click(o, 0, 1f, 3100);
        click(o, 0.065f, 0.8f, 3550);
        metal(o, 0, 0.15f, 2900, 0.05f, 0);
        return pcm(o);
    }

    private static short[] whoosh(float len, float amp) {
        float[] o = buf(len);
        noise(o, 0, len, amp, 500, 2600, true);
        return pcm(o);
    }

    /** Cięcie: krótki świst i delikatny metal. */
    private static short[] slash() {
        float[] o = buf(0.34f);
        noise(o, 0, 0.2f, 1f, 900, 5200, true);
        metal(o, 0.03f, 0.12f, 3100, 0.12f, 0.02f);
        return pcm(o);
    }

    /** Inspekcja: ciche stuknięcie i brzęk. */
    private static short[] tick() {
        float[] o = buf(0.2f);
        noise(o, 0, 0.04f, 0.5f, 400, 2000, false);
        metal(o, 0.005f, 0.2f, 4200, 0.06f, 0);
        return pcm(o);
    }

    /** Otwarcie noża składanego / sprężynowego. */
    private static short[] flip() {
        float[] o = buf(0.4f);
        click(o, 0, 1f, 2800);
        metal(o, 0.004f, 0.4f, 2650, 0.2f, 0);
        return pcm(o);
    }

    /** Kręcenie: krótki, wysoki świst powietrza. */
    private static short[] spin() {
        float[] o = buf(0.17f);
        noise(o, 0, 0.17f, 1f, 1500, 7000, true);
        metal(o, 0.06f, 0.05f, 3900, 0.04f, 0);
        return pcm(o);
    }

    /** Złapanie noża: głuche uderzenie w dłoń i lekki brzęk. */
    private static short[] caught() {
        float[] o = buf(0.35f);
        for (int i = 0; i < o.length; i++) {
            float t = i / (float) RATE;
            o[i] += (float) Math.sin(2 * Math.PI * 140 * t) * (float) Math.exp(-t / 0.035f) * 0.9f;
        }
        click(o, 0, 0.55f, 1900);
        metal(o, 0.004f, 0.16f, 3500, 0.1f, 0);
        return pcm(o);
    }

    /** Wyciągnięcie ostrza: dłuższe szuranie i czysty dźwięk stali. */
    private static short[] shing() {
        float[] o = buf(0.8f);
        noise(o, 0, 0.3f, 0.8f, 3000, 11000, true);
        metal(o, 0.2f, 0.5f, 2600, 0.38f, 0.02f);
        return pcm(o);
    }

    /** Długie dzwonienie ostrza (koniec inspekcji). */
    private static short[] ring() {
        float[] o = buf(0.9f);
        metal(o, 0, 0.5f, 1980, 0.45f, 0.01f);
        return pcm(o);
    }
}
