package dev.nyx.client.ui;

import java.util.Random;

/**
 * Synteza 50 krótkich dźwięków ASMR (stereo, bez plików): klawiatury, miód, krojenie, slime, woda, chrupanie, stukanie, „pop” i dzwonki.
 * Każdy powstaje z kilku klocków: tłumionych tonów, szumu przez filtr pasmowy, bąbelków i ziaren. {@code variant} zmienia drobne
 * szczegóły (strojenie, czasy, strona), żeby seria uderzeń nie brzmiała jak jedna powtarzana próbka.
 */
final class Asmr {
    static final int RATE = 44100;

    /** Grupa dźwięków w panelu; numery dźwięków idą po kolei przez wszystkie grupy. */
    record Group(String id, String... sounds) {
    }

    static final Group[] GROUPS = {
            new Group("keys", "honeyKeys", "creamy", "thock", "clicky", "glassKeys", "jellyKeys", "iceKeys", "woodKeys", "bubbleKeys", "typewriter"),
            new Group("honey", "honeyDrip", "honeycomb", "syrup", "tape", "caramel"),
            new Group("cut", "glassFruit", "soap", "sand", "crystalCut", "sponge"),
            new Group("slime", "squish", "poke", "beadSlime", "butter", "jelly"),
            new Group("water", "drop", "bubble", "plop", "cave", "fizz"),
            new Group("crunch", "chips", "ice", "snow", "leaves", "wafer"),
            new Group("tap", "wood", "nailGlass", "nailPlastic", "box", "cup"),
            new Group("pop", "bubbleWrap", "cork", "popIt", "tongue", "can"),
            new Group("bell", "crystal", "bowl", "chimes", "kalimba", "musicBox")};
    static final int COUNT;
    /** Szum o amplitudzie 1 ma być mniej więcej tak głośny jak ton o amplitudzie 1, niezależnie od szerokości pasma. */
    private static final double NOISE = 0.62;

    static {
        int n = 0;
        for (Group g : GROUPS) n += g.sounds.length;
        COUNT = n;
    }

    private float[] l, r;
    private final Random rnd;
    /** Strojenie wariantu i strona, z której „leci” dźwięk. */
    private final double tune;
    private final double side;

    private Asmr(int id, int variant) {
        rnd = new Random(id * 7919L + variant * 104729L + 17);
        tune = variant == 0 ? 1 : 1 + (rnd.nextDouble() - 0.5) * 0.07;
        side = variant % 2 == 0 ? -1 : 1;
    }

    /** Gotowa próbka: przeplatane kanały L, P. */
    static short[] make(int id, int variant) {
        Asmr a = new Asmr(id, variant);
        a.build(id);
        return a.pcm();
    }

    // ── klocki ──

    private void len(double sec) {
        l = new float[(int) (sec * RATE)];
        r = new float[l.length];
    }

    private double j(double range) {
        return (rnd.nextDouble() * 2 - 1) * range;
    }

    /** Dodaje próbkę w miejscu {@code pan} (−1..1): różnica głośności i ułamek milisekundy opóźnienia dalszego ucha. */
    private void put(int i, double v, double gl, double gr, int dl, int dr) {
        if (i + dl < l.length) l[i + dl] += (float) (v * gl);
        if (i + dr < r.length) r[i + dr] += (float) (v * gr);
    }

    /** Tłumiony ton; {@code glide} = o ile (ułamek) ton przesuwa się w górę lub w dół w trakcie zanikania. */
    private void tone(double at, double amp, double hz, double tau, double glide, double pan) {
        int s0 = Math.max(0, (int) (at * RATE)), n = Math.min(l.length - s0, (int) (tau * 7 * RATE));
        double p = pan * side, gl = Math.sqrt((1 - p * 0.8) / 2), gr = Math.sqrt((1 + p * 0.8) / 2), ph = 0;
        int dl = p > 0 ? (int) (p * 22) : 0, dr = p < 0 ? (int) (-p * 22) : 0;
        hz *= tune;
        for (int i = 0; i < n; i++) {
            double t = i / (double) RATE;
            ph += 2 * Math.PI * hz * (1 + glide * (1 - Math.exp(-t / tau))) / RATE;
            put(s0 + i, Math.sin(ph) * Math.exp(-t / tau) * Math.min(1, t / 0.0007) * amp, gl, gr, dl, dr);
        }
    }

    /** Szum przez filtr pasmowy płynący od {@code f1} do {@code f2}; uszy dostają częściowo różny szum, stąd szerokość. */
    private void air(double at, double dur, double amp, double f1, double f2, double q, double attack, double tau, double pan) {
        int s0 = Math.max(0, (int) (at * RATE)), n = Math.min(l.length - s0, (int) (dur * RATE));
        double p = pan * side, gl = Math.sqrt((1 - p * 0.8) / 2), gr = Math.sqrt((1 + p * 0.8) / 2);
        double lowL = 0, bandL = 0, lowR = 0, bandR = 0, damp = 1 / q;
        for (int i = 0; i < n; i++) {
            double t = i / (double) RATE, k = i / (double) n;
            // filtr stanu w wersji stabilnej także przy wysokich częstotliwościach
            double w = Math.tan(Math.PI * Math.min(0.32, f1 * Math.pow(f2 / f1, k) * tune / RATE)), d = 1 / (1 + w * (w + damp));
            double c = rnd.nextDouble() * 2 - 1, wl = c * 0.6 + (rnd.nextDouble() * 2 - 1) * 0.6, wr = c * 0.6 + (rnd.nextDouble() * 2 - 1) * 0.6;
            double hl = (wl - (damp + w) * bandL - lowL) * d, outL = bandL + w * hl, hr = (wr - (damp + w) * bandR - lowR) * d, outR = bandR + w * hr;
            bandL = outL + w * hl;
            lowL += 2 * w * outL;
            bandR = outR + w * hr;
            lowR += 2 * w * outR;
            double env = (t < attack ? t / attack : Math.exp(-(t - attack) / tau)) * Math.min(1, (1 - k) * 8) * amp * damp * NOISE / Math.sqrt(w * damp + 0.02);
            l[s0 + i] += (float) (outL * env * gl);
            r[s0 + i] += (float) (outR * env * gr);
        }
    }

    /** Bąbelek: ton, który przyspiesza w górę (tak brzmi pęcherzyk powietrza w cieczy). */
    private void bubble(double at, double amp, double hz, double tau, double rise, double pan) {
        int s0 = Math.max(0, (int) (at * RATE)), n = Math.min(l.length - s0, (int) (tau * 6 * RATE));
        double p = pan * side, gl = Math.sqrt((1 - p * 0.8) / 2), gr = Math.sqrt((1 + p * 0.8) / 2), ph = 0;
        int dl = p > 0 ? (int) (p * 22) : 0, dr = p < 0 ? (int) (-p * 22) : 0;
        hz *= tune;
        for (int i = 0; i < n; i++) {
            double t = i / (double) RATE;
            ph += 2 * Math.PI * hz * (1 + rise * Math.min(3, t / tau)) / RATE;
            put(s0 + i, Math.sin(ph) * Math.exp(-t / tau) * Math.min(1, t / 0.0015) * amp, gl, gr, dl, dr);
        }
    }

    /** Wiele drobnych bąbelków rozsianych w czasie i między uszami (lepkie, mokre brzmienie). */
    private void bubbles(double at, double dur, int count, double amp, double lo, double hi) {
        for (int i = 0; i < count; i++) {
            double t = at + dur * Math.pow(rnd.nextDouble(), 1.3), hz = lo * Math.pow(hi / lo, rnd.nextDouble());
            bubble(t, amp * (0.35 + 0.65 * rnd.nextDouble()), hz, 4.5 / hz + 0.002, 0.2 + rnd.nextDouble() * 0.5, j(0.9));
        }
    }

    /** Ziarna: krótkie trzaski o losowej wysokości (chrupanie, piasek, liście). {@code skew} &gt; 1 skupia je na początku. */
    private void grains(double at, double dur, int count, double amp, double lo, double hi, double tau, double skew) {
        for (int i = 0; i < count; i++) {
            double t = at + dur * Math.pow(rnd.nextDouble(), skew), hz = lo * Math.pow(hi / lo, rnd.nextDouble());
            double a = amp * Math.pow(rnd.nextDouble(), 1.8) * (1 - 0.6 * (t - at) / dur), p = j(0.9);
            air(t, tau * 7, a * 1.8, hz, hz * 0.8, 2.2, 0.0003, tau, p);
            tone(t, a * 0.35, hz * 0.7, tau * 1.4, -0.1, p);
        }
    }

    /** Krótkie stuknięcie: trzask i dwa rezonanse obudowy. */
    private void knock(double at, double amp, double body, double ring, double tau, double snap, double pan) {
        tone(at, amp, body, tau, -0.12, pan);
        tone(at, amp * 0.45, ring, tau * 0.55, -0.04, pan * 0.6);
        air(at, 0.02, amp * snap, ring * 2.2, ring * 1.6, 1.2, 0.0003, 0.003, pan);
    }

    /** Szkło lub kryształ: niecharmoniczne alikwoty. */
    private void glass(double at, double amp, double hz, double tau, double pan) {
        double[] ratio = {1, 2.32, 4.25, 6.63}, gain = {1, 0.5, 0.26, 0.12};
        for (int i = 0; i < ratio.length; i++) {
            if (hz * ratio[i] < 14000) tone(at, amp * gain[i], hz * ratio[i] * (1 + j(0.004)), tau / (1 + i * 0.75), 0, pan * (i % 2 == 0 ? 1 : -0.7));
        }
    }

    // ── dźwięki ──

    private void build(int id) {
        switch (id) {
            // klawiatury: wciśnięcie, a po chwili cichsze odbicie klawisza
            case 0 -> { // miodowa: miękki „thock” zatopiony w miodzie, lepkie odklejenie
                len(0.42);
                knock(0, 0.8, 190, 560, 0.024, 0.4, 0.2);
                air(0.004, 0.17, 0.9, 480, 1350, 4, 0.03, 0.05, -0.3);
                bubbles(0.012, 0.16, 16, 0.75, 480, 1900);
                knock(0.125, 0.4, 380, 1150, 0.011, 0.5, -0.3);
                bubbles(0.145, 0.18, 11, 0.5, 800, 2600);
            }
            case 1 -> { // kremowa: gładka, bez ostrego kliku
                len(0.22);
                knock(0, 1, 290, 760, 0.017, 0.35, 0.2);
                tone(0, 0.5, 145, 0.022, -0.1, 0);
                knock(0.085 + j(0.008), 0.32, 410, 1050, 0.010, 0.4, -0.3);
            }
            case 2 -> { // głęboki „thock”
                len(0.26);
                knock(0, 1, 135, 390, 0.034, 0.5, 0.15);
                tone(0.001, 0.4, 82, 0.04, -0.1, 0);
                knock(0.1 + j(0.01), 0.35, 215, 640, 0.014, 0.6, -0.25);
            }
            case 3 -> { // klikająca
                len(0.2);
                air(0, 0.012, 1.6, 5200, 3900, 1.6, 0.0002, 0.0018, 0.3);
                tone(0, 0.5, 2650, 0.006, 0, 0.3);
                knock(0.009, 0.75, 420, 1650, 0.010, 1.1, 0.1);
                air(0.078 + j(0.006), 0.01, 1.0, 5900, 4600, 1.8, 0.0002, 0.0015, -0.4);
                tone(0.078, 0.22, 3100, 0.005, 0, -0.4);
            }
            case 4 -> { // szklana
                len(0.55);
                glass(0, 1, 1480, 0.075, 0.3);
                knock(0, 0.55, 310, 900, 0.014, 0.8, 0);
                glass(0.095 + j(0.008), 0.3, 1890, 0.05, -0.5);
            }
            case 5 -> { // żelkowa
                len(0.32);
                bubble(0, 1, 165, 0.042, 0.35, 0.2);
                air(0, 0.09, 0.5, 620, 330, 2.5, 0.006, 0.026, 0);
                bubble(0.09, 0.5, 260, 0.026, 0.6, -0.4);
                bubbles(0.04, 0.12, 5, 0.18, 600, 1500);
            }
            case 6 -> { // lodowa: klawisz i pękający lód
                len(0.38);
                knock(0, 0.8, 520, 1950, 0.012, 1.2, 0.2);
                glass(0.002, 0.45, 2700, 0.028, -0.2);
                grains(0.012, 0.16, 20, 0.85, 2600, 9000, 0.0016, 1.8);
                glass(0.1 + j(0.01), 0.25, 3300, 0.03, 0.6);
            }
            case 7 -> { // drewniana
                len(0.24);
                knock(0, 1, 415, 1130, 0.016, 0.7, 0.2);
                tone(0, 0.4, 208, 0.02, -0.05, 0);
                knock(0.092 + j(0.008), 0.4, 560, 1420, 0.010, 0.7, -0.35);
            }
            case 8 -> { // bąbelkowa: każdy klawisz to „pop”
                len(0.26);
                bubble(0, 1, 430, 0.016, 0.9, 0.2);
                air(0, 0.014, 0.8, 2100, 1300, 1.3, 0.0004, 0.003, 0.2);
                bubble(0.075 + j(0.008), 0.55, 690, 0.012, 1.0, -0.5);
                bubble(0.12, 0.25, 980, 0.009, 1.0, 0.7);
            }
            case 9 -> { // maszyna do pisania
                len(0.34);
                air(0, 0.03, 1.5, 3600, 2300, 1.1, 0.0002, 0.004, 0.2);
                knock(0.001, 0.9, 240, 1240, 0.013, 1.2, 0.2);
                tone(0.001, 0.22, 3750, 0.045, 0, 0.1);
                tone(0.001, 0.14, 5230, 0.03, 0, -0.2);
                knock(0.074 + j(0.006), 0.5, 760, 2150, 0.007, 1.4, -0.4);
            }
            // miód i lepkie
            case 10 -> { // kapiący miód
                len(0.62);
                bubble(0, 1, 118, 0.07, 0.35, 0.1);
                bubble(0.05, 0.55, 210, 0.05, 0.5, -0.4);
                air(0.01, 0.3, 0.42, 300, 720, 3.5, 0.06, 0.09, 0.2);
                bubbles(0.12, 0.34, 9, 0.24, 300, 950);
            }
            case 11 -> { // gryziony plaster miodu: chrupnięcie i lepkie mlaśnięcie
                len(0.5);
                air(0, 0.05, 0.8, 1500, 900, 1.2, 0.001, 0.014, 0);
                grains(0, 0.13, 30, 1, 900, 5200, 0.0026, 1.5);
                bubbles(0.1, 0.28, 16, 0.5, 420, 1700);
                air(0.1, 0.24, 0.5, 520, 1300, 3, 0.05, 0.07, -0.3);
            }
            case 12 -> { // syrop: gęste, niskie „glup”
                len(0.5);
                bubble(0, 1, 92, 0.085, 0.8, 0);
                bubble(0.11, 0.7, 128, 0.06, 1.0, 0.4);
                bubble(0.21, 0.45, 175, 0.045, 1.1, -0.5);
                air(0, 0.2, 0.25, 260, 480, 3, 0.03, 0.06, 0);
            }
            case 13 -> { // odklejana taśma
                len(0.4);
                air(0, 0.32, 0.55, 1900, 4600, 1.2, 0.012, 0.3, 0.2);
                double t = 0;
                while (t < 0.31) {
                    air(t, 0.008, 0.9 + j(0.4), 2600 + t * 7000, 2400 + t * 6000, 2, 0.0002, 0.0014, j(0.5));
                    t += 0.0055 + rnd.nextDouble() * 0.006;
                }
                air(0.32, 0.02, 1.7, 3800, 2300, 1.2, 0.0003, 0.004, -0.3);
            }
            case 14 -> { // łamany karmel
                len(0.34);
                air(0, 0.02, 1.8, 3300, 1900, 1, 0.0002, 0.003, 0.2);
                knock(0, 0.9, 640, 1720, 0.009, 1, 0.2);
                grains(0.006, 0.09, 16, 0.8, 1500, 6200, 0.002, 2);
                bubbles(0.07, 0.2, 8, 0.32, 500, 1500);
            }
            // krojenie: nóż wchodzi (szum), potem dotyka deski
            case 15 -> { // szklany owoc
                len(0.85);
                air(0, 0.13, 0.55, 4200, 8800, 1.6, 0.03, 0.05, -0.2);
                glass(0.012, 0.35, 2950, 0.05, -0.5);
                glass(0.1, 1, 1760, 0.17, 0.2);
                glass(0.118, 0.45, 2637, 0.13, 0.7);
                grains(0.1, 0.14, 12, 0.4, 3800, 9500, 0.0018, 1.8);
                knock(0.1, 0.4, 230, 700, 0.018, 0.4, 0);
            }
            case 16 -> { // mydło: suche, kruche krojenie
                len(0.4);
                air(0, 0.2, 0.5, 1300, 2300, 1.4, 0.02, 0.1, 0);
                grains(0, 0.2, 34, 0.75, 1100, 3600, 0.003, 0.9);
                knock(0.2, 0.55, 260, 720, 0.016, 0.5, 0.1);
            }
            case 17 -> { // piasek kinetyczny
                len(0.42);
                air(0, 0.32, 0.7, 2100, 3400, 0.9, 0.04, 0.12, 0);
                grains(0, 0.3, 90, 0.42, 2300, 8000, 0.0011, 0.9);
                tone(0.2, 0.35, 125, 0.03, -0.2, 0);
            }
            case 18 -> { // kryształ
                len(0.8);
                air(0, 0.1, 0.5, 5200, 9500, 2, 0.02, 0.04, 0.3);
                glass(0.06, 0.8, 2349, 0.13, 0.3);
                glass(0.085, 0.5, 3136, 0.11, -0.6);
                glass(0.115, 0.35, 3951, 0.09, 0.7);
            }
            case 19 -> { // gąbka
                len(0.36);
                air(0, 0.26, 1, 520, 1050, 1.1, 0.05, 0.09, 0);
                grains(0.02, 0.2, 40, 0.3, 700, 2400, 0.004, 1);
                tone(0.0, 0.3, 105, 0.05, -0.2, 0);
            }
            // slime
            case 20 -> { // zgniatany
                len(0.46);
                air(0, 0.3, 0.9, 380, 1350, 3.8, 0.07, 0.09, 0.2);
                bubbles(0, 0.3, 24, 0.5, 350, 1900);
                bubble(0, 0.5, 130, 0.05, 0.5, 0);
            }
            case 21 -> { // palec w slime
                len(0.3);
                bubble(0, 1, 205, 0.03, 0.9, 0.1);
                air(0.03, 0.12, 0.6, 1300, 520, 3, 0.02, 0.03, -0.2);
                bubble(0.12, 0.7, 340, 0.02, 1.4, -0.5);
                bubbles(0.05, 0.12, 6, 0.28, 700, 1900);
            }
            case 22 -> { // chrupiący, z koralikami
                len(0.46);
                grains(0, 0.32, 46, 0.85, 2300, 5200, 0.0028, 1);
                bubbles(0.02, 0.32, 16, 0.42, 450, 1600);
                air(0, 0.25, 0.4, 500, 1200, 3, 0.04, 0.08, 0);
            }
            case 23 -> { // maślany: gładki i głuchy
                len(0.36);
                air(0, 0.26, 1, 270, 560, 2, 0.05, 0.07, 0);
                bubble(0.02, 0.6, 98, 0.05, 0.3, 0.1);
                air(0.05, 0.2, 0.22, 1500, 2300, 1.6, 0.05, 0.05, 0.4);
            }
            case 24 -> { // galaretka: sprężyste „bloink”
                len(0.45);
                for (int i = 0; i < 5; i++) bubble(i * 0.062, Math.pow(0.6, i), 188 * (1 + i * 0.13), 0.03, i % 2 == 0 ? 0.5 : -0.12, i % 2 == 0 ? 0.3 : -0.4);
                air(0, 0.05, 0.3, 900, 500, 2, 0.003, 0.013, 0);
            }
            // woda
            case 25 -> { // kropla
                len(0.3);
                air(0, 0.008, 0.6, 3300, 2500, 1.4, 0.0003, 0.0015, 0);
                bubble(0.012, 1, 940, 0.022, 0.75, 0.2);
                bubble(0.075, 0.28, 1480, 0.014, 0.8, -0.5);
            }
            case 26 -> { // bąbelek
                len(0.24);
                bubble(0, 1, 520, 0.026, 1.4, 0.2);
                bubble(0.05, 0.35, 830, 0.016, 1.4, -0.4);
            }
            case 27 -> { // „plum”
                len(0.46);
                air(0, 0.1, 0.55, 1900, 850, 1, 0.001, 0.028, 0);
                bubble(0.022, 1, 265, 0.05, 1.0, 0.1);
                bubbles(0.1, 0.26, 10, 0.26, 650, 2200);
            }
            case 28 -> { // jaskinia: kropla z echem
                len(1.15);
                double[] at = {0, 0.17, 0.31, 0.49, 0.68}, g = {1, 0.4, 0.26, 0.15, 0.08};
                for (int i = 0; i < at.length; i++) {
                    bubble(at[i], g[i], 1120, 0.03, 0.55, i == 0 ? 0 : i % 2 == 0 ? 0.9 : -0.9);
                    tone(at[i] + 0.02, g[i] * 0.16, 1890, 0.07, 0, i % 2 == 0 ? -0.6 : 0.6);
                }
            }
            case 29 -> { // gazowany napój
                len(0.55);
                air(0, 0.5, 0.5, 6800, 5200, 0.8, 0.008, 0.16, 0);
                grains(0, 0.46, 80, 0.42, 3600, 10000, 0.0009, 1.3);
                bubbles(0, 0.3, 10, 0.26, 900, 2600);
            }
            // chrupanie
            case 30 -> { // chipsy
                len(0.32);
                air(0, 0.04, 1, 2600, 1500, 0.9, 0.0008, 0.011, 0);
                grains(0, 0.2, 46, 1.1, 1200, 6500, 0.0024, 1.7);
            }
            case 31 -> { // pękający lód
                len(0.5);
                air(0, 0.012, 1.5, 5000, 2700, 1.2, 0.0002, 0.0022, 0.2);
                tone(0, 0.6, 1750, 0.02, -0.45, 0.2);
                tone(0.028, 0.4, 2450, 0.03, -0.5, -0.5);
                grains(0.02, 0.3, 26, 0.75, 2600, 9000, 0.0015, 1.6);
                glass(0.06, 0.16, 3500, 0.05, 0.6);
            }
            case 32 -> { // śnieg pod butem
                len(0.4);
                air(0, 0.28, 0.45, 900, 1700, 1.1, 0.03, 0.09, 0);
                double t = 0;
                while (t < 0.24) {
                    air(t, 0.02, 0.8, 1250 + t * 2200, 950 + t * 2200, 3.2, 0.001, 0.004, j(0.4));
                    t += 0.009 + rnd.nextDouble() * 0.006;
                }
                tone(0, 0.3, 118, 0.04, -0.3, 0);
            }
            case 33 -> { // suche liście
                len(0.42);
                air(0, 0.34, 0.35, 3600, 5200, 0.8, 0.03, 0.12, 0);
                grains(0, 0.32, 60, 0.95, 2200, 9500, 0.0015, 1.2);
            }
            case 34 -> { // wafelek: dwa kęsy
                len(0.34);
                grains(0, 0.06, 20, 1, 800, 3600, 0.0034, 1.6);
                air(0, 0.03, 0.9, 1700, 1000, 1, 0.0006, 0.008, 0.2);
                grains(0.105, 0.09, 18, 0.75, 1000, 4200, 0.003, 1.6);
                air(0.105, 0.03, 0.6, 1900, 1200, 1, 0.0006, 0.008, -0.3);
            }
            // stukanie paznokciem i palcem
            case 35 -> {
                len(0.2);
                knock(0, 1, 610, 1560, 0.012, 0.6, 0.2);
                knock(0.07 + j(0.008), 0.6, 660, 1680, 0.011, 0.6, -0.3);
            }
            case 36 -> {
                len(0.4);
                glass(0, 1, 2050, 0.03, 0.2);
                air(0, 0.006, 1, 5600, 4600, 1.6, 0.0002, 0.0011, 0.2);
                glass(0.066 + j(0.006), 0.65, 2130, 0.028, -0.4);
                air(0.066, 0.006, 0.6, 5600, 4600, 1.6, 0.0002, 0.0011, -0.4);
            }
            case 37 -> { // trzy szybkie stuknięcia o plastik
                len(0.24);
                for (int i = 0; i < 3; i++) knock(i * 0.047 + (i == 0 ? 0 : j(0.005)), 1 - i * 0.24, 930 + i * 45, 2550, 0.0065, 1.2, i % 2 == 0 ? 0.4 : -0.4);
            }
            case 38 -> { // karton
                len(0.26);
                knock(0, 1, 168, 340, 0.026, 0.3, 0.1);
                air(0, 0.06, 0.5, 700, 420, 1.2, 0.001, 0.015, 0);
                knock(0.085 + j(0.008), 0.55, 185, 380, 0.022, 0.3, -0.3);
            }
            case 39 -> { // porcelana
                len(0.5);
                tone(0, 1, 1310, 0.055, 0, 0.2);
                tone(0, 0.5, 3420, 0.03, 0, -0.3);
                tone(0, 0.25, 5870, 0.015, 0, 0.4);
                knock(0, 0.4, 480, 1200, 0.01, 0.8, 0);
            }
            // „pop”
            case 40 -> { // folia bąbelkowa
                len(0.16);
                air(0, 0.02, 1.7, 1900, 950, 0.9, 0.0002, 0.0035, 0.2);
                bubble(0, 0.8, 330, 0.011, 1.2, 0.2);
                air(0.05 + j(0.01), 0.012, 0.35, 3300, 2600, 1.2, 0.0004, 0.003, -0.5);
            }
            case 41 -> { // korek
                len(0.32);
                bubble(0, 1, 285, 0.024, 1.3, 0);
                tone(0, 0.6, 570, 0.022, 0.5, 0.2);
                air(0.004, 0.22, 0.32, 2600, 1300, 0.8, 0.004, 0.05, 0);
            }
            case 42 -> { // pop-it: guzik gumy w tę i z powrotem
                len(0.24);
                bubble(0, 1, 245, 0.016, 0.9, 0.3);
                air(0, 0.014, 0.6, 1300, 800, 1.2, 0.0004, 0.003, 0.3);
                bubble(0.098 + j(0.01), 0.6, 335, 0.013, 0.9, -0.4);
                air(0.098, 0.012, 0.4, 1600, 1000, 1.2, 0.0004, 0.003, -0.4);
            }
            case 43 -> { // cmoknięcie językiem
                len(0.18);
                air(0, 0.012, 1, 2500, 1500, 1.6, 0.0002, 0.0024, 0);
                tone(0, 1, 1060, 0.011, -0.45, 0.1);
                tone(0, 0.5, 2150, 0.007, -0.3, -0.2);
            }
            case 44 -> { // otwierana puszka
                len(0.62);
                air(0, 0.014, 1.7, 4200, 2600, 1.2, 0.0002, 0.0025, 0.2);
                tone(0, 0.5, 1890, 0.012, -0.1, 0.2);
                air(0.012, 0.4, 0.62, 6200, 4300, 0.8, 0.005, 0.085, -0.1);
                knock(0.105, 0.6, 520, 2300, 0.012, 0.9, 0.3);
                grains(0.12, 0.42, 34, 0.24, 4200, 9500, 0.0009, 1.1);
            }
            // dzwonki
            case 45 -> {
                len(1.0);
                glass(0, 1, 1568, 0.24, 0.2);
                glass(0.004, 0.35, 1576, 0.24, -0.7);
            }
            case 46 -> { // misa tybetańska: dudnienie dwóch bliskich tonów
                len(1.5);
                tone(0, 1, 262, 0.42, 0, 0.4);
                tone(0, 0.8, 264.6, 0.42, 0, -0.4);
                tone(0, 0.45, 712, 0.26, 0, 0.3);
                tone(0, 0.22, 1345, 0.15, 0, -0.5);
                air(0, 0.03, 0.3, 700, 450, 1.2, 0.001, 0.008, 0);
            }
            case 47 -> { // dzwonki na wietrze, skala pentatoniczna
                len(1.25);
                double[] hz = {2093, 2349, 2637, 3136, 3520};
                for (int i = 0; i < 4; i++) glass(i * 0.066 + (i == 0 ? 0 : j(0.02)), 1 - i * 0.17, hz[rnd.nextInt(hz.length)], 0.19, i % 2 == 0 ? 0.8 : -0.8);
            }
            case 48 -> { // kalimba
                len(0.9);
                double[] hz = {523.3, 587.3, 659.3, 784, 880};
                double f = hz[rnd.nextInt(hz.length)];
                tone(0, 1, f, 0.2, 0, 0.2);
                tone(0, 0.22, f * 2.0, 0.09, 0, -0.3);
                tone(0, 0.16, f * 5.4, 0.022, 0, 0.3);
                knock(0, 0.28, 210, 620, 0.012, 0.5, 0);
            }
            default -> { // pozytywka: dwie nutki
                len(0.95);
                double[] hz = {1046.5, 1174.7, 1318.5, 1568, 1760};
                int n = rnd.nextInt(hz.length - 2);
                for (int i = 0; i < 2; i++) {
                    double f = hz[n + i * 2], t = i * 0.1, a = 1 - i * 0.25, p = i == 0 ? 0.4 : -0.5;
                    tone(t, a, f, 0.17, 0, p);
                    tone(t, a * 0.35, f * 3.01, 0.06, 0, -p);
                    air(t, 0.005, a * 0.4, 5200, 4300, 1.5, 0.0002, 0.001, p);
                }
            }
        }
    }

    private float peak() {
        float p = 1e-4f;
        for (int i = 0; i < l.length; i++) p = Math.max(p, Math.max(Math.abs(l[i]), Math.abs(r[i])));
        return p;
    }

    /** Wyrównana głośność (najgłośniejsze 40 ms), miękkie ścięcie szczytów i wyciszona końcówka. */
    private short[] pcm() {
        int n = l.length, win = RATE / 25;
        // usuń składową stałą i dudnienie poniżej ~45 Hz
        double k = Math.exp(-2 * Math.PI * 45 / RATE);
        for (float[] c : new float[][]{l, r}) {
            double prev = 0, y = 0;
            for (int i = 0; i < n; i++) {
                double x = c[i];
                y = k * (y + x - prev);
                prev = x;
                c[i] = (float) y;
            }
        }
        // miara przybliżona do słuchu: bas liczy się słabiej, górę zmiękcza lekki filtr
        double sum = 0, best = 1e-9, lp = 0, lo = 0, ro = 0, soft = 1 - Math.exp(-2 * Math.PI * 9500 / RATE), bass = 1 - Math.exp(-2 * Math.PI * 420 / RATE);
        double[] e2 = new double[n];
        for (int i = 0; i < n; i++) {
            l[i] = (float) (lo += soft * (l[i] - lo));
            r[i] = (float) (ro += soft * (r[i] - ro));
            double m = (l[i] + r[i]) * 0.5;
            lp += bass * (m - lp);
            double h = m - lp * 0.8;
            e2[i] = h * h * 2;
            sum += e2[i];
            if (i >= win) sum -= e2[i - win];
            best = Math.max(best, sum);
        }
        double gain = Math.min(0.15 / Math.sqrt(best / (2 * Math.min(win, n))), 0.95 / peak());
        short[] out = new short[n * 2];
        int fade = Math.min(n, RATE / 80);
        for (int i = 0; i < n; i++) {
            double e = i >= n - fade ? (n - i) / (double) fade : 1;
            out[i * 2] = (short) Math.round(Math.tanh(l[i] * gain * e) * 32000);
            out[i * 2 + 1] = (short) Math.round(Math.tanh(r[i] * gain * e) * 32000);
        }
        return out;
    }
}
