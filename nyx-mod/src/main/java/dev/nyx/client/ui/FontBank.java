package dev.nyx.client.ui;

import com.mojang.blaze3d.font.GlyphProvider;
import com.mojang.blaze3d.font.TrueTypeGlyphProvider;
import dev.nyx.client.mixin.FontManagerAccessor;
import dev.nyx.client.mixin.FontSetAccessor;
import dev.nyx.client.mixin.MinecraftFontsAccessor;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.font.AllMissingGlyphProvider;
import net.minecraft.client.gui.font.FontManager;
import net.minecraft.client.gui.font.FontOption;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.client.gui.font.providers.FreeTypeUtil;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.freetype.FT_Face;
import org.lwjgl.util.freetype.FT_Glyph_Metrics;
import org.lwjgl.util.freetype.FreeType;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntFunction;

/**
 * Czcionki dokładane do gry w locie: plik TTF/OTF → zestaw znaków w menedżerze czcionek Minecrafta, bez przeładowania zasobów.
 * Znaki, których czcionka nie ma (np. ikony z paczki serwera, chiński), biorą się ze zwykłej czcionki gry.
 * Wszystko tylko z wątku renderowania.
 */
final class FontBank {
    /** Wysokość wielkich liter i linia bazowa (w pikselach GUI, jak w czcionce gry: 7 i 7) oraz gęstość rysowania. */
    record Fit(float cap, float base, int oversample) {
    }

    private record Loaded(Identifier id, FontSet set, List<GlyphProvider> own) {
    }

    private record Dead(FontDescription font, long at) {
    }

    /** Znak-atrapa, dzięki której gra nie wyrzuca dostawcy „reszta znaków” z listy. */
    private static final int MARK = 0xFFFFD;
    private static final GlyphProvider MISSING = new AllMissingGlyphProvider();
    private static final Map<FontDescription, Loaded> ALIVE = new HashMap<>();
    private static final List<Dead> DEAD = new ArrayList<>();
    private static int serial;

    private FontBank() {
    }

    static FontDescription of(Identifier id) {
        //#if MC >= 12109
        return new FontDescription.Resource(id);
        //#else
        //$$ return id;
        //#endif
    }

    private static Map<Identifier, FontSet> sets() {
        FontManager m = ((MinecraftFontsAccessor) Minecraft.getInstance()).nyx$fontManager();
        return m == null ? Map.of() : ((FontManagerAccessor) m).nyx$fontSets();
    }

    /** Czcionki gry są już wczytane. */
    static boolean ready() {
        return sets().containsKey(Minecraft.DEFAULT_FONT);
    }

    static FontDescription add(byte[] file, Fit fit, float scale) throws IOException {
        GlyphProvider p = open(file, fit, scale);
        return install(List.of(new Own(p), new Rest()), List.of(p));
    }

    private static FontDescription install(List<GlyphProvider> providers, List<GlyphProvider> own) {
        Identifier id = Identifier.fromNamespaceAndPath("nyx", "f/" + serial++);
        var textures = Minecraft.getInstance().getTextureManager();
        //#if MC >= 12109
        FontSet set = new FontSet(new net.minecraft.client.gui.font.GlyphStitcher(textures, id));
        //#else
        //$$ FontSet set = new FontSet(textures, id);
        //#endif
        List<GlyphProvider.Conditional> list = new ArrayList<>();
        for (GlyphProvider p : providers) list.add(new GlyphProvider.Conditional(p, FontOption.Filter.ALWAYS_PASS));
        set.reload(list, Set.of());
        sets().put(id, set);
        FontDescription f = of(id);
        ALIVE.put(f, new Loaded(id, set, own));
        return f;
    }

    /** Usuwa po chwili: bieżąca klatka może jeszcze rysować tymi teksturami. */
    static void remove(FontDescription f) {
        if (f != null && ALIVE.containsKey(f)) DEAD.add(new Dead(f, System.currentTimeMillis()));
    }

    static void tick() {
        if (DEAD.isEmpty()) return;
        long now = System.currentTimeMillis();
        DEAD.removeIf(d -> {
            if (now - d.at < 1500) return false;
            Loaded l = ALIVE.remove(d.font);
            if (l == null) return true;
            sets().remove(l.id);
            l.set.close();
            //#if MC < 12109
            //$$ for (int i = 0; i < 64; i++) Minecraft.getInstance().getTextureManager().release(l.id.withSuffix("/" + i));
            //#endif
            l.own.forEach(GlyphProvider::close);
            return true;
        });
    }

    /** Gra przeładowała zasoby: zestawy już zamknęła sama, zostały tylko pliki czcionek. */
    static void reloaded() {
        ALIVE.values().forEach(l -> l.own.forEach(GlyphProvider::close));
        ALIVE.clear();
        DEAD.clear();
    }

    // ── wczytywanie pliku ──

    private static TrueTypeGlyphProvider open(byte[] file, Fit fit, float scale) throws IOException {
        ByteBuffer buf = MemoryUtil.memAlloc(file.length);
        FT_Face face = null;
        try {
            buf.put(file).flip();
            synchronized (FreeTypeUtil.LIBRARY_LOCK) {
                try (MemoryStack stack = MemoryStack.stackPush()) {
                    PointerBuffer ptr = stack.mallocPointer(1);
                    if (FreeType.FT_New_Memory_Face(FreeTypeUtil.getLibrary(), buf, 0, ptr) != 0) throw new IOException("to nie jest plik czcionki");
                    face = FT_Face.create(ptr.get(0));
                }
            }
            if ((face.face_flags() & FreeType.FT_FACE_FLAG_SCALABLE) == 0) throw new IOException("czcionka bez obrysów");
            if (FreeType.FT_Select_Charmap(face, FreeType.FT_ENCODING_UNICODE) != 0) throw new IOException("czcionka bez Unicode");
            float[] m = measure(face, fit, scale);
            return new TrueTypeGlyphProvider(buf, face, m[0], fit.oversample, 0, m[1], "");
        } catch (Throwable t) {
            if (face != null) {
                synchronized (FreeTypeUtil.LIBRARY_LOCK) {
                    FreeType.FT_Done_Face(face);
                }
            }
            MemoryUtil.memFree(buf);
            throw t instanceof IOException io ? io : new IOException(t);
        }
    }

    /**
     * Każda czcionka ma inne proporcje, więc rozmiar liczymy z liter: wielkie mają być tak wysokie jak w Minecrafcie,
     * drobne pismo odręczne trochę rośnie, a bardzo szerokie czcionki maleją, żeby napisy mieściły się w przyciskach.
     *
     * @return {rozmiar, przesunięcie w dół}
     */
    static float[] measure(FT_Face face, Fit fit, float scale) {
        float em = face.units_per_EM(), cap = 0;
        for (char ch : new char[]{'H', 'E', '0', 'x'}) if (cap <= 0) cap = glyph(face, ch, false);
        if (cap <= 0) cap = em * 0.7f;
        float size = fit.cap * em / cap;
        float x = glyph(face, 'x', false) / cap;
        if (x > 0 && x < 0.6f) size *= Math.min(1.2f, 0.6f / x);
        float sum = 0;
        int n = 0;
        for (char ch = 'a'; ch <= 'z'; ch++) {
            float a = glyph(face, ch, true);
            if (a > 0) {
                sum += a;
                n++;
            }
        }
        float wide = n == 0 ? 0 : sum / n / cap * (size * cap / em / fit.cap);
        if (wide > 0.95f) size *= Math.max(0.78f, 0.95f / wide);
        size *= scale;
        float h = cap / em * size, base = fit.base - (fit.cap - h) / 2;
        return new float[]{size, Math.round((base - 7) * fit.oversample) / (float) fit.oversample};
    }

    /** Wysokość nad linią bazową albo szerokość znaku w jednostkach czcionki; 0 = nie ma. */
    private static float glyph(FT_Face face, char ch, boolean advance) {
        if (FreeType.FT_Get_Char_Index(face, ch) == 0 || FreeType.FT_Load_Char(face, ch, FreeType.FT_LOAD_NO_SCALE) != 0) return 0;
        var slot = face.glyph();
        if (slot == null) return 0;
        FT_Glyph_Metrics m = slot.metrics();
        return advance ? m.horiAdvance() : m.horiBearingY();
    }

    // ── dostawcy znaków ──

    /** Prywatne znaki Unicode zostawiamy grze: tam serwery trzymają swoje ikony. */
    private static boolean reserved(int cp) {
        return cp >= 0xE000 && cp <= 0xF8FF || cp >= 0xF0000;
    }

    /** Znaki z pliku czcionki. */
    private static final class Own implements GlyphProvider {
        private final GlyphProvider p;

        Own(GlyphProvider p) {
            this.p = p;
        }

        @Override
        //#if MC >= 12109
        public com.mojang.blaze3d.font.UnbakedGlyph getGlyph(int cp) {
        //#else
        //$$ public com.mojang.blaze3d.font.GlyphInfo getGlyph(int cp) {
        //#endif
            if (reserved(cp)) return null;
            try {
                return p.getGlyph(cp);
            } catch (RuntimeException e) {
                return null; // uszkodzony znak w cudzym pliku nie może wywrócić gry
            }
        }

        @Override
        public IntSet getSupportedGlyphs() {
            // gra od razu mierzy wszystkie znaki z tej listy, więc podajemy tylko podstawowe (reszta i tak działa)
            IntSet out = new IntOpenHashSet();
            p.getSupportedGlyphs().forEach(cp -> {
                if (cp < 0x500) out.add(cp);
            });
            return out;
        }
    }

    /** Wszystko, czego nie ma w pliku: zwykła czcionka gry razem z paczkami zasobów. */
    private static final class Rest implements GlyphProvider {
        @Override
        //#if MC >= 12109
        public com.mojang.blaze3d.font.UnbakedGlyph getGlyph(int cp) {
        //#else
        //$$ public com.mojang.blaze3d.font.GlyphInfo getGlyph(int cp) {
        //#endif
            if (cp == MARK) return MISSING.getGlyph(cp);
            FontSet base = sets().get(Minecraft.DEFAULT_FONT);
            if (base == null) return null;
            for (GlyphProvider p : ((FontSetAccessor) base).nyx$activeProviders()) {
                var g = p.getGlyph(cp);
                if (g != null) return g;
            }
            return null;
        }

        @Override
        public IntSet getSupportedGlyphs() {
            return IntSet.of(MARK);
        }
    }

    // ── próbki do listy: wszystkie czcionki w jednym zestawie, żeby każda nie zajmowała osobnej tekstury ──

    static final int MAX_SAMPLES = 120;
    private static final int SAMPLE0 = 0xF0000, PAGE = 0x200;

    /** Napis zapisany znakami czcionki numer slot. */
    static String encode(int slot, String s) {
        StringBuilder b = new StringBuilder();
        s.codePoints().forEach(cp -> b.appendCodePoint(SAMPLE0 + slot * PAGE + (cp < PAGE ? cp : '?')));
        return b.toString();
    }

    /** Zestaw próbek; plik czcionki wczytuje się dopiero, gdy pierwszy raz widać jej nazwę. */
    static final class Samples implements GlyphProvider {
        private final IntFunction<byte[]> source;
        private final GlyphProvider[] fonts;
        private final boolean[] bad;
        private final int density;
        final FontDescription font;

        Samples(int count, int density, IntFunction<byte[]> source) {
            this.density = density;
            this.source = source;
            this.fonts = new GlyphProvider[count];
            this.bad = new boolean[count];
            this.font = install(List.of(this), List.of(this));
        }

        private GlyphProvider font(int slot) {
            if (slot >= fonts.length || bad[slot]) return null;
            if (fonts[slot] == null) {
                try {
                    fonts[slot] = open(source.apply(slot), new Fit(7, 8, density), 1);
                } catch (IOException | RuntimeException e) {
                    bad[slot] = true;
                }
            }
            return fonts[slot];
        }

        boolean ok(int slot) {
            return font(slot) != null;
        }

        @Override
        //#if MC >= 12109
        public com.mojang.blaze3d.font.UnbakedGlyph getGlyph(int cp) {
        //#else
        //$$ public com.mojang.blaze3d.font.GlyphInfo getGlyph(int cp) {
        //#endif
            if (cp == MARK) return MISSING.getGlyph(cp);
            if (cp < SAMPLE0) return null;
            GlyphProvider p = font((cp - SAMPLE0) / PAGE);
            try {
                return p == null ? null : p.getGlyph((cp - SAMPLE0) % PAGE);
            } catch (RuntimeException e) {
                return null;
            }
        }

        @Override
        public IntSet getSupportedGlyphs() {
            return IntSet.of(MARK);
        }

        @Override
        public void close() {
            for (int i = 0; i < fonts.length; i++) {
                if (fonts[i] != null) fonts[i].close();
                fonts[i] = null;
                bad[i] = true;
            }
        }
    }
}
