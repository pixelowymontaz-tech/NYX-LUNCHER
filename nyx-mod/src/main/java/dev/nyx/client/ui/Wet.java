package dev.nyx.client.ui;

import com.mojang.blaze3d.platform.NativeImage;
import dev.nyx.client.compat.C;
import dev.nyx.client.compat.W3;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
//#if MC >= 12111
import net.minecraft.world.attribute.EnvironmentAttributes;
//#endif

import java.io.InputStream;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Mokry świat i szklana postać – wspólne dane dla obu wersji gry: mapa wysokości wokół gracza (żeby pod dachem
 * było sucho), panorama nieba do odbić i poziom mokrości. Samo rysowanie jest w {@link WetPass} i {@link GlassLook}.
 */
public final class Wet {
    public static final int[] STEPS = {18, 32, 48};
    /** Panorama nieba dla odbić (też dla szklanej postaci). */
    public static final Identifier ENV = Identifier.fromNamespaceAndPath("nyx", "env_dynamic");
    private static final Identifier STREAKS = Identifier.fromNamespaceAndPath("nyx", "textures/misc/rain_streaks.png");
    private static final int N = 256, EW = 512, EH = 256;

    /** Prawda tylko w czasie rysowania pogody – dlatego „niech pada” nie przyciemnia nieba. */
    public static boolean weatherPass;

    private static DynamicTexture heights, env;
    /** Który chunk leży w danej komórce mapy (Long.MIN_VALUE = pusto). */
    private static final long[] chunks = new long[256];
    /** Wysokość gruntu (pierwszy wolny blok nad nim) w tych samych komórkach co mapa. */
    private static final int[] tops = new int[N * N];
    /** Blok gruntu w tych samych komórkach: kolumny bez zmian nie liczymy drugi raz (biom i opady są drogie). */
    private static final BlockState[] states = new BlockState[N * N];
    private static Object level;
    /** Środek mapy, dla którego wszystkie chunki są już wczytane. */
    private static int fullX, fullZ;
    private static boolean full;
    private static long lastUpload;
    private static int cursor, nearCursor;
    private static long lastScan;
    private static boolean dirty;

    private static float wet;
    private static long lastWet;

    private static final Map<String, int[]> SKIES = new ConcurrentHashMap<>();
    private static final Map<String, Boolean> LOADING = new ConcurrentHashMap<>();
    private static CompletableFuture<int[]> mixing;
    private static long envKey = Long.MIN_VALUE, envAt;

    private static boolean iris;
    private static long irisAt;

    private Wet() {
    }

    // ── kiedy działa ──

    /** Paczka shaderów Irisa ma własny render – wtedy nasze efekty się wyłączają. */
    public static boolean shaderPack() {
        long now = System.currentTimeMillis();
        if (now - irisAt < 500) return iris;
        irisAt = now;
        iris = false;
        if (FabricLoader.getInstance().isModLoaded("iris")) {
            try {
                Object api = Class.forName("net.irisshaders.iris.api.v0.IrisApi").getMethod("getInstance").invoke(null);
                iris = (boolean) api.getClass().getMethod("isShaderPackInUse").invoke(api);
            } catch (Throwable ignored) {
            }
        }
        return iris;
    }

    public static boolean on() {
        return MenuConfig.get().wet && !shaderPack();
    }

    /** „Niech pada”: deszcz tylko u gracza, wszędzie (też na pustyni, w pustce i na arenach). */
    public static boolean makeRain() {
        MenuConfig c = MenuConfig.get();
        return c.wet && c.wetRain;
    }

    /** Poziom deszczu dla samej pogody (krople, plusk): „niech pada” działa tylko tutaj. */
    public static float rain(float level) {
        return weatherPass && makeRain() ? 1 : level;
    }

    /** Czy ziemia może być mokra także w biomach, w których gra nie zna deszczu. */
    public static boolean everywhere() {
        return MenuConfig.get().wetMode == 1 || makeRain();
    }

    /** Pierwszy wolny blok nad gruntem; niewidzialny sufit z barier (areny) to nie dach. */
    public static int top(Level world, int x, int z, int vanilla) {
        if (chunks[slot(x >> 4, z >> 4)] == key(x >> 4, z >> 4) && level == world) {
            int t = tops[(x & 255) | (z & 255) << 8];
            if (t != Integer.MIN_VALUE) return t;
        }
        ChunkAccess ch = world.getChunk(x >> 4, z >> 4, ChunkStatus.FULL, false);
        return ch == null ? vanilla : ground(ch, x, z, vanilla - 1) + 1;
    }

    /** Czy nad tym punktem jest dach albo inny blok. */
    static boolean covered(double x, double y, double z) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        if (chunks[slot(bx >> 4, bz >> 4)] != key(bx >> 4, bz >> 4)) return true;
        int t = tops[(bx & 255) | (bz & 255) << 8];
        return t == Integer.MIN_VALUE || y < t;
    }

    /** Najwyższy prawdziwy blok kolumny: spod barier schodzimy do pierwszego widocznego. */
    private static int ground(ChunkAccess ch, int x, int z, int y) {
        int min = ch.getMinY();
        if (y < min || !ch.getBlockState(POS.set(x, y, z)).is(Blocks.BARRIER)) return y;
        while (y >= min) {
            if (ch.getSection(ch.getSectionIndex(y)).hasOnlyAir()) {
                y = (y >> 4 << 4) - 1;
                continue;
            }
            BlockState st = ch.getBlockState(POS.set(x, y, z));
            if (!st.is(Blocks.BARRIER) && (st.blocksMotion() || !st.getFluidState().isEmpty())) return y;
            y--;
        }
        return min - 1;
    }

    /** Cienkie smugi zamiast deszczu Minecrafta. */
    public static Identifier rainTexture(Identifier vanilla) {
        MenuConfig c = MenuConfig.get();
        return c.wet && c.wetStreaks && vanilla.getPath().endsWith("/rain.png") ? STREAKS : vanilla;
    }

    // ── dane na klatkę ──

    /** Jak mokro jest teraz (0..1): schnie wolniej, niż moknie. */
    public static float wetness() {
        MenuConfig c = MenuConfig.get();
        Minecraft mc = Minecraft.getInstance();
        long now = System.nanoTime();
        float dt = lastWet == 0 ? 0 : Math.min(0.25f, (now - lastWet) / 1e9f);
        lastWet = now;
        boolean always = c.wetMode == 1;
        float target = always || makeRain() || mc.level.getRainLevel(1f) > 0.2f ? 1 : 0;
        wet = target > wet ? Math.min(target, wet + dt / (always ? 1f : 5f)) : Math.max(target, wet - dt / 20f);
        return wet;
    }

    /** Ile kropli uderza w kałuże. */
    public static float drops() {
        if (makeRain()) return 1;
        return Math.max(Minecraft.getInstance().level.getRainLevel(1f), MenuConfig.get().wetMode == 1 ? 0.3f : 0);
    }

    public static int steps() {
        return STEPS[Math.max(0, Math.min(2, MenuConfig.get().wetQuality))];
    }

    public static DynamicTexture heights() {
        return heights;
    }

    public static DynamicTexture env() {
        return env;
    }

    /** Mapa gruntu dla samego deszczu (działa też, gdy efekt kałuż jest wyłączony przez shadery). */
    public static void rainScan() {
        Minecraft mc = Minecraft.getInstance();
        if (makeRain() && mc.level != null) scan(W3.pos(mc.gameRenderer.getMainCamera()));
    }

    /** Dosuń mapę wysokości do kamery. Najwyżej kilkanaście chunków na klatkę, zwykle żaden albo jeden. */
    public static void scan(Vec3 cam) {
        Minecraft mc = Minecraft.getInstance();
        if (heights == null) {
            heights = C.texture("nyx heights", N, N);
            level = null;
        }
        if (level != mc.level) {
            level = mc.level;
            Arrays.fill(chunks, Long.MIN_VALUE);
            full = false;
        }
        int cx = (int) Math.floor(cam.x) >> 4, cz = (int) Math.floor(cam.z) >> 4;
        int budget = full && fullX == cx && fullZ == cz ? 0 : 24;
        // najpierw brakujące chunki, od najbliższych
        for (int r = 0; r <= 8 && budget > 0; r++) {
            for (int dz = -r; dz <= r && budget > 0; dz++) {
                for (int dx = -r; dx <= r && budget > 0; dx += Math.abs(dz) == r ? 1 : Math.max(1, 2 * r)) {
                    if (dx > 7 || dz > 7) continue;
                    if (chunks[slot(cx + dx, cz + dz)] == key(cx + dx, cz + dz)) continue;
                    read(mc, cx + dx, cz + dz);
                    budget--;
                }
            }
        }
        if (budget > 0) {
            full = true;
            fullX = cx;
            fullZ = cz;
        }
        // potem odświeżanie po kolei (ktoś postawił blok, chunk się doładował); blisko gracza częściej
        long now = System.currentTimeMillis();
        if (now - lastScan >= 6) {
            lastScan = now;
            if ((cursor & 1) == 0) {
                nearCursor = (nearCursor + 1) % 9;
                read(mc, cx - 1 + nearCursor % 3, cz - 1 + nearCursor / 3);
            }
            cursor = (cursor + 1) & 511;
            int i = cursor >> 1;
            read(mc, cx - 8 + (i & 15), cz - 8 + (i >> 4));
        }
        // w locie nowe chunki dochodzą co klatkę: tekstura idzie na kartę najwyżej 25 razy na sekundę
        if (dirty && now - lastUpload >= 40) {
            dirty = false;
            lastUpload = now;
            heights.upload();
        }
    }

    private static int slot(int x, int z) {
        return (x & 15) | (z & 15) << 4;
    }

    private static long key(int x, int z) {
        return (long) x << 32 | z & 0xFFFFFFFFL;
    }

    private static final BlockPos.MutableBlockPos POS = new BlockPos.MutableBlockPos();

    /** Wysokości i rodzaj gruntu z jednego chunka: 0 – suchy (liście, śnieg, lawa), 1 – mokry, 2 – biom bez deszczu (pustynia, śnieżny, pustka). */
    private static void read(Minecraft mc, int cx, int cz) {
        NativeImage img = heights.getPixels();
        if (img == null) return;
        LevelChunk ch = (LevelChunk) mc.level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
        boolean known = chunks[slot(cx, cz)] == key(cx, cz);
        chunks[slot(cx, cz)] = key(cx, cz);
        int sea = mc.level.getSeaLevel(), kind = 0;
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int px = 0xFF000000;
                if (ch == null) tops[((cx << 4) + x & 255) | ((cz << 4) + z & 255) << 8] = Integer.MIN_VALUE;
                else {
                    int bx = (cx << 4) + x, bz = (cz << 4) + z, h = ground(ch, bx, bz, ch.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z));
                    POS.set(bx, h, bz);
                    BlockState st = ch.getBlockState(POS);
                    int at = (bx & 255) | (bz & 255) << 8;
                    if (known && tops[at] == h + 1 && states[at] == st) continue;
                    tops[at] = h + 1;
                    states[at] = st;
                    Biome.Precipitation p = ch.getNoiseBiome(bx >> 2, h >> 2, bz >> 2).value().getPrecipitationAt(POS, sea);
                    kind = p == Biome.Precipitation.RAIN ? 1 : 2;
                    if (!st.getFluidState().isEmpty() && !st.blocksMotion() || st.is(BlockTags.LEAVES) || st.is(Blocks.SNOW) || st.is(Blocks.SNOW_BLOCK)
                            || st.is(Blocks.POWDER_SNOW)) kind = 0;
                    int v = Math.max(0, Math.min(65535, h + 1 + 2048));
                    px |= (v >> 8) << 16 | (v & 255) << 8 | kind;
                }
                int ix = (cx << 4) + x & 255, iz = (cz << 4) + z & 255;
                if (img.getPixel(ix, iz) != px) {
                    img.setPixel(ix, iz, px);
                    dirty = true;
                }
            }
        }
    }

    // ── panorama nieba do odbić ──

    /** Niebo Nyx (dzienne i nocne) nałożone na kolory nieba gry. Liczone w tle i tylko wtedy, gdy coś się zmieni. */
    public static void sky(Vec3 cam, float fr, float fg, float fb) {
        Minecraft mc = Minecraft.getInstance();
        if (env == null) {
            env = C.texture("nyx env", EW, EH);
            mc.getTextureManager().register(ENV, env);
            C.smooth(env);
            fill(env, null);
        }
        if (mixing != null) {
            if (!mixing.isDone()) return;
            int[] px = null;
            try {
                px = mixing.join();
            } catch (Throwable e) {
                System.err.println("[Nyx] Odbicie nieba: " + e);
            }
            mixing = null;
            if (px != null) fill(env, px);
        }
        long now = System.currentTimeMillis();
        if (now - envAt < 200) return;
        envAt = now;
        MenuConfig c = MenuConfig.get();
        float day = CustomSky.dayStrength(), night = CustomSky.nightStrength();
        int[] di = day > 0.001f ? panorama(c.skyDayId) : null, ni = night > 0.001f ? panorama(c.skyId) : null;
        //#if MC >= 12111
        int sky = mc.gameRenderer.getMainCamera().attributeProbe().getValue(EnvironmentAttributes.SKY_COLOR, 1f);
        //#else
        //$$ int sky = mc.level.getSkyColor(cam, 1f);
        //#endif
        int fog = byt(fr) << 16 | byt(fg) << 8 | byt(fb);
        long k = (sky & 0xFCFCFC) * 31L + (fog & 0xFCFCFC);
        k = k * 31 + Math.round(day * 50);
        k = k * 31 + Math.round(night * 50);
        k = k * 31 + (di == null ? 0 : c.skyDayId.hashCode());
        k = k * 31 + (ni == null ? 0 : c.skyId.hashCode());
        if (k == envKey) return;
        envKey = k;
        mixing = CompletableFuture.supplyAsync(() -> mix(sky, fog, di, day, ni, night));
    }

    private static int byt(float v) {
        return Math.max(0, Math.min(255, Math.round(v * 255)));
    }

    private static void fill(DynamicTexture t, int[] px) {
        NativeImage img = t.getPixels();
        if (img == null) return;
        for (int y = 0; y < EH; y++) for (int x = 0; x < EW; x++) img.setPixel(x, y, px == null ? 0xFF7FA8E0 : px[y * EW + x]);
        t.upload();
    }

    private static int[] mix(int sky, int fog, int[] day, float da, int[] night, float na) {
        int[] out = new int[EW * EH];
        for (int y = 0; y < EH; y++) {
            float up = (float) Math.sin(Math.PI * (0.5 - (y + 0.5) / EH));
            float t = Math.max(0, Math.min(1, up / 0.4f));
            int base = lerp(fog, sky, t * t * (3 - 2 * t));
            for (int x = 0; x < EW; x++) {
                int i = y * EW + x, c = base;
                if (day != null) c = lerp(c, day[i], da);
                if (night != null) c = lerp(c, night[i], na);
                out[i] = 0xFF000000 | c;
            }
        }
        return out;
    }

    private static int lerp(int a, int b, float t) {
        int r = Math.round((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t);
        int g = Math.round((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t);
        int l = Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
        return r << 16 | g << 8 | l;
    }

    /** Pomniejszona panorama nieba; wczytuje się w tle, więc przez chwilę może być null. */
    private static int[] panorama(String id) {
        int[] px = SKIES.get(id);
        if (px != null || LOADING.putIfAbsent(id, true) != null) return px;
        // w pamięci trzymamy tylko używane nieba
        if (SKIES.size() > 3) {
            SKIES.clear();
            LOADING.clear();
            LOADING.put(id, true);
        }
        var rm = Minecraft.getInstance().getResourceManager();
        CompletableFuture.runAsync(() -> {
            try (InputStream in = rm.open(Identifier.fromNamespaceAndPath("nyx", "textures/sky/" + id + ".png")); NativeImage img = NativeImage.read(in)) {
                int sx = Math.max(1, img.getWidth() / EW), sy = Math.max(1, img.getHeight() / EH);
                int[] out = new int[EW * EH];
                for (int y = 0; y < EH; y++) {
                    for (int x = 0; x < EW; x++) {
                        int r = 0, g = 0, b = 0, x0 = x * img.getWidth() / EW, y0 = y * img.getHeight() / EH;
                        for (int j = 0; j < sy; j++) {
                            for (int i = 0; i < sx; i++) {
                                int p = img.getPixel(x0 + i, y0 + j);
                                r += p >> 16 & 255;
                                g += p >> 8 & 255;
                                b += p & 255;
                            }
                        }
                        int n = sx * sy;
                        out[y * EW + x] = r / n << 16 | g / n << 8 | b / n;
                    }
                }
                SKIES.put(id, out);
            } catch (Throwable e) {
                System.err.println("[Nyx] Odbicie nieba " + id + ": " + e);
            }
        });
        return null;
    }
}
