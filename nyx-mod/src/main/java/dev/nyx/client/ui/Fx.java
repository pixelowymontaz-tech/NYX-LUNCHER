package dev.nyx.client.ui;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.nyx.client.mixin.RenderPipelinesAccessor;
import dev.nyx.client.mixin.RenderTypeInvoker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;

/** Wspólne efekty świetlne: addytywny render bez zapisu głębi (prawdziwa poświata) i tekstury generowane w kodzie. */
public final class Fx {
    private static RenderPipeline pipe;
    private static boolean failed;
    private static final Map<Identifier, RenderType> TYPES = new HashMap<>();

    private Fx() {
    }

    public interface Shader {
        /** Jasność 0..1 dla punktu (x, y) w zakresie 0..1. */
        float at(float x, float y);
    }

    /** Wygeneruj i zarejestruj teksturę (biała, jasność = kolor i alfa). */
    public static Identifier texture(String name, int w, int h, Shader s) {
        Identifier id = Identifier.fromNamespaceAndPath("nyx", "fx_" + name);
        DynamicTexture tex = new DynamicTexture(() -> "nyx fx " + name, w, h, false);
        NativeImage img = tex.getPixels();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int c = Math.round(Math.max(0, Math.min(1, s.at((x + 0.5f) / w, (y + 0.5f) / h))) * 255);
                img.setPixel(x, y, (c << 24) | (c << 16) | (c << 8) | c);
            }
        }
        tex.upload();
        Minecraft.getInstance().getTextureManager().register(id, tex);
        return id;
    }

    /** Addytywny typ renderu dla tekstury (kolor wierzchołka = jasność; alfa nieużywana). */
    public static RenderType additive(Identifier tex) {
        RenderType t = TYPES.get(tex);
        if (t != null) return t;
        if (pipe == null && !failed) {
            try {
                pipe = RenderPipeline.builder(RenderPipelinesAccessor.nyx$matricesFog())
                        .withLocation("pipeline/nyx_additive")
                        .withVertexShader("core/entity").withFragmentShader("core/entity")
                        .withShaderDefine("EMISSIVE").withShaderDefine("NO_OVERLAY").withShaderDefine("NO_CARDINAL_LIGHTING")
                        .withSampler("Sampler0").withBlend(BlendFunction.ADDITIVE).withDepthWrite(false).withCull(false)
                        .withVertexFormat(DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS).build();
            } catch (Throwable e) {
                failed = true;
                System.err.println("[Nyx] Efekty: brak addytywnego pipeline'u, używam zwykłego: " + e);
            }
        }
        if (pipe != null) {
            try {
                t = RenderTypeInvoker.nyx$create("nyx_add_" + tex.getPath(), RenderSetup.builder(pipe)
                        .withTexture("Sampler0", tex, () -> RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR))
                        // bez sortowania: przy dodawaniu świateł kolejność nie zmienia obrazu, a sortowanie co klatkę kosztuje
                        .createRenderSetup());
            } catch (Throwable e) {
                System.err.println("[Nyx] Efekty: " + e);
            }
        }
        if (t == null) t = RenderTypes.eyes(tex);
        TYPES.put(tex, t);
        return t;
    }

    /** Kolor ARGB → jasność do mieszania addytywnego (rgb × alfa, alfa pełna). */
    public static int premultiply(int argb) {
        int a = (argb >>> 24) & 0xFF;
        if (a == 255) return argb;
        int r = ((argb >> 16) & 0xFF) * a / 255, g = ((argb >> 8) & 0xFF) * a / 255, b = (argb & 0xFF) * a / 255;
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    public static float smooth(float e0, float e1, float x) {
        float t = Math.max(0, Math.min(1, (x - e0) / (e1 - e0)));
        return t * t * (3 - 2 * t);
    }
}
