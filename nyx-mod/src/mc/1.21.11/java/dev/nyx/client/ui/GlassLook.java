package dev.nyx.client.ui;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.nyx.client.mixin.RenderPipelinesAccessor;
import dev.nyx.client.mixin.RenderTypeInvoker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;

/** Szklana postać (1.21.11): twój gracz ze szkła, przez które widać załamany świat. Tylko u ciebie na ekranie. */
public final class GlassLook {
    private static final RenderType[] TYPES = new RenderType[2];
    private static boolean world, grabbed, failed;

    private GlassLook() {
    }

    /** Początek rysowania świata. */
    static void begin() {
        world = true;
        grabbed = false;
    }

    /** Koniec rysowania postaci – potem (np. w ekwipunku) postać jest zwykła. */
    static void end() {
        world = false;
    }

    private static boolean on() {
        return MenuConfig.get().glass && !failed && Wet.env() != null && !Wet.shaderPack();
    }

    /** Typ renderu dla ciała gracza albo null, gdy ma zostać zwykła skórka. */
    public static RenderType body(int entityId, boolean slim) {
        Minecraft mc = Minecraft.getInstance();
        if (!world || mc.player == null || mc.player.getId() != entityId || !on()) return null;
        return type(slim, grabbed);
    }

    /** Ręka w pierwszej osobie. */
    public static RenderType hand() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !MenuConfig.get().glassHand || !on()) return null;
        // ręka rysuje się po całym świecie, więc potrzebuje świeżej kopii
        return type(mc.player.getSkin().model() == PlayerModelType.SLIM, false);
    }

    private static RenderType type(boolean slim, boolean fresh) {
        try {
            if (!fresh) {
                SceneCopy.grab();
                grabbed = true;
            }
            int i = slim ? 1 : 0;
            if (TYPES[i] == null) TYPES[i] = make(slim);
            return TYPES[i];
        } catch (Throwable e) {
            failed = true;
            System.err.println("[Nyx] Szklana postać: " + e);
            return null;
        }
    }

    // ── kałuża i szklane kółka ──

    private static final RenderType[] LIQUID = new RenderType[2];
    private static boolean liquidFailed;

    /** Po całym świecie z postaciami. */
    static void afterWorld(Runnable r) {
        net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents.END_MAIN.register(ctx -> r.run());
    }

    static boolean ready() {
        return !liquidFailed && Wet.env() != null && !Wet.shaderPack();
    }

    /** Narysuj od razu: kałuża albo szklane kółka; fresh – najpierw skopiuj obraz. */
    static void liquid(boolean pool, boolean fresh, java.util.function.Consumer<com.mojang.blaze3d.vertex.VertexConsumer> build) {
        try {
            if (fresh) SceneCopy.grab();
            int i = pool ? 1 : 0;
            if (LIQUID[i] == null) LIQUID[i] = makeLiquid(pool);
            var b = com.mojang.blaze3d.vertex.Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
            build.accept(b);
            var mesh = b.build();
            if (mesh != null) LIQUID[i].draw(mesh);
        } catch (Throwable e) {
            liquidFailed = true;
            System.err.println("[Nyx] Szklana kałuża: " + e);
        }
    }

    private static RenderType makeLiquid(boolean pool) {
        String name = pool ? "puddle" : "bubble";
        RenderPipeline p = RenderPipeline.builder(RenderPipelinesAccessor.nyx$matricesFog()).withLocation("pipeline/nyx_" + name)
                .withVertexShader(Identifier.fromNamespaceAndPath("nyx", pool ? "core/puddle" : "core/glass"))
                .withFragmentShader(Identifier.fromNamespaceAndPath("nyx", "core/" + name))
                .withSampler("Sampler0").withSampler("Sampler3").withCull(false).withDepthWrite(false)
                .withVertexFormat(DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS).build();
        return RenderTypeInvoker.nyx$create("nyx_" + name, RenderSetup.builder(p)
                .withTexture("Sampler0", SceneCopy.ID, () -> RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR))
                .withTexture("Sampler3", Wet.ENV, () -> RenderSystem.getSamplerCache().getSampler(AddressMode.REPEAT, AddressMode.CLAMP_TO_EDGE,
                        FilterMode.LINEAR, FilterMode.LINEAR, false))
                .createRenderSetup());
    }

    private static RenderType make(boolean slim) {
        Identifier shader = Identifier.fromNamespaceAndPath("nyx", "core/glass");
        var b = RenderPipeline.builder(RenderPipelinesAccessor.nyx$matricesFog()).withLocation(slim ? "pipeline/nyx_glass_slim" : "pipeline/nyx_glass")
                .withVertexShader(shader).withFragmentShader(shader).withSampler("Sampler0").withSampler("Sampler3").withCull(false)
                .withVertexFormat(DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS);
        if (slim) b.withShaderDefine("SLIM");
        return RenderTypeInvoker.nyx$create(slim ? "nyx_glass_slim" : "nyx_glass", RenderSetup.builder(b.build())
                .withTexture("Sampler0", SceneCopy.ID, () -> RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR))
                .withTexture("Sampler3", Wet.ENV, () -> RenderSystem.getSamplerCache().getSampler(AddressMode.REPEAT, AddressMode.CLAMP_TO_EDGE,
                        FilterMode.LINEAR, FilterMode.LINEAR, false))
                .createRenderSetup());
    }
}
