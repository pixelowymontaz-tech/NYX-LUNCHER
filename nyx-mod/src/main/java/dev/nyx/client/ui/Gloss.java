package dev.nyx.client.ui;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import dev.nyx.client.mixin.RenderTypeInvoker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.TextureTransform;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;

/**
 * Glossy Armor: błyszcząca warstwa na zbroi (jak enchant, tylko połysk w wybranym kolorze).
 * Tekstura połysku jest generowana z ustawień, więc suwaki działają płynnie.
 */
public final class Gloss {
    public static final String[] STYLES = {"sweep", "sheen", "chrome"};
    private static final int N = 128;
    private static final Identifier TEX = Identifier.fromNamespaceAndPath("nyx", "gloss_dynamic");
    private static final Identifier TEX2 = Identifier.fromNamespaceAndPath("nyx", "gloss_dynamic_extra");
    private static DynamicTexture tex, tex2;
    /** Ta sama tablica co klatkę (bez alokacji na każdą część zbroi). */
    private static RenderType[] cached;
    private static RenderType type, type2;
    private static long builtFor = Long.MIN_VALUE;

    private Gloss() {
    }

    /** Moc połysku 0..2 (suwak 0..1 → 0–200%). */
    private static float strength(MenuConfig c) {
        return Math.max(0, Math.min(1, c.glossStrength)) * 2f;
    }

    private static Matrix4f matrix() {
        MenuConfig c = MenuConfig.get();
        double speed = (0.1 + c.glossSpeed * 2.2) * (c.glossReverse ? -1 : 1);
        double ms = System.currentTimeMillis() % 3_600_000L;
        float t = (float) ((ms * speed / 8000.0) % 1.0);
        if (c.glossStyle == 2) t *= 0.35f; // chrom: odbicia przesuwają się wolniej
        float scale = 0.12f + (1 - c.glossSize) * 0.4f;
        return new Matrix4f().translate(-t, 0, 0).rotateZ((float) Math.toRadians(c.glossAngle * 90)).scale(scale);
    }

    private static long key(MenuConfig c) {
        long k = c.glossStyle;
        k = k * 31 + c.glossColor;
        k = k * 31 + Float.floatToIntBits(c.glossStrength);
        k = k * 31 + Float.floatToIntBits(c.glossWidth);
        k = k * 31 + c.glossBands;
        return k;
    }

    /** Jasność połysku w punkcie (x,y ∈ 0..1, kafelkowane). */
    private static float shape(MenuConfig c, float x, float y) {
        float w = 0.012f + c.glossWidth * 0.09f;
        int bands = Math.max(1, Math.min(3, c.glossBands));
        switch (c.glossStyle) {
            case 1 -> {
                // lakier: miękkie, szerokie lśnienie + delikatna baza
                double s = 0.5 + 0.5 * Math.sin(2 * Math.PI * (x * bands + 0.15 * Math.sin(2 * Math.PI * y)));
                return (float) (Math.pow(s, 2 + (1 - c.glossWidth) * 10) * 0.85 + 0.14);
            }
            case 2 -> {
                // chrom: kilka ostrych odbić o różnej jasności, jak polerowany metal
                float v = 0.1f;
                float[] pos = {0.18f, 0.43f, 0.71f, 0.86f};
                float[] amp = {1f, 0.55f, 0.8f, 0.35f};
                for (int i = 0; i < pos.length; i++) {
                    float d = dist(x + 0.04f * (float) Math.sin(2 * Math.PI * y), pos[i]);
                    v += amp[i] * (float) Math.exp(-Math.pow(d / (w * (0.6f + i * 0.25f)), 2));
                }
                return v;
            }
            default -> {
                // błysk: ostra linia + poświata, 1–3 pasy
                float v = 0;
                for (int i = 0; i < bands; i++) {
                    float d = dist(x, 0.5f + i * 0.17f);
                    float amp = i == 0 ? 1f : 0.55f;
                    v += amp * ((float) Math.exp(-Math.pow(d / w, 2)) + 0.35f * (float) Math.exp(-Math.pow(d / (w * 3.5f), 2)));
                }
                return v;
            }
        }
    }

    private static float dist(float x, float center) {
        float d = Math.abs(((x - center) % 1 + 1.5f) % 1 - 0.5f);
        return d;
    }

    private static void fill(NativeImage img, MenuConfig c, float gain) {
        int r = (c.glossColor >> 16) & 0xFF, g = (c.glossColor >> 8) & 0xFF, b = c.glossColor & 0xFF;
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                float v = Math.max(0, Math.min(1, shape(c, (x + 0.5f) / N, (y + 0.5f) / N) * gain));
                img.setPixel(x, y, 0xFF000000 | (Math.round(r * v) << 16) | (Math.round(g * v) << 8) | Math.round(b * v));
            }
        }
    }

    private static void rebuild(MenuConfig c) {
        float s = strength(c);
        if (tex == null) {
            tex = new DynamicTexture(() -> "nyx gloss", N, N, false);
            tex2 = new DynamicTexture(() -> "nyx gloss extra", N, N, false);
            Minecraft.getInstance().getTextureManager().register(TEX, tex);
            Minecraft.getInstance().getTextureManager().register(TEX2, tex2);
            type = make("nyx_gloss", TEX);
            type2 = make("nyx_gloss_extra", TEX2);
        }
        fill(tex.getPixels(), c, Math.min(1, s));
        tex.upload();
        fill(tex2.getPixels(), c, Math.max(0, s - 1));
        tex2.upload();
    }

    private static RenderType make(String name, Identifier id) {
        return RenderTypeInvoker.nyx$create(name, RenderSetup.builder(RenderPipelines.GLINT)
                .withTexture("Sampler0", id, () -> RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR))
                .setTextureTransform(new TextureTransform(name, Gloss::matrix))
                .setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING)
                .createRenderSetup());
    }

    /** Typy renderu dla obecnych ustawień: [podstawowy, dodatkowy (przy mocy >100%) albo null]. */
    public static RenderType[] types() {
        MenuConfig c = MenuConfig.get();
        long k = key(c);
        if (k != builtFor) {
            builtFor = k;
            rebuild(c);
        }
        boolean extra = strength(c) > 1.01f;
        if (cached == null || cached[0] != type || (cached[1] != null) != extra) cached = new RenderType[]{type, extra ? type2 : null};
        return cached;
    }
}
