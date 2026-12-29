package dev.nyx.client.ui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.client.renderer.ShaderProgram;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;

/** Szklana postać (1.21.4): twój gracz ze szkła, przez które widać załamany świat. Tylko u ciebie na ekranie. */
public final class GlassLook {
    private static final RenderType[] TYPES = new RenderType[2];
    private static boolean world, grabbed, failed;

    private GlassLook() {
    }

    static void begin() {
        world = true;
        grabbed = false;
    }

    static void end() {
        world = false;
    }

    private static boolean on() {
        return MenuConfig.get().glass && !failed && !Wet.shaderPack();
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
        return type(mc.player.getSkin().model() == PlayerSkin.Model.SLIM, false);
    }

    private static RenderType type(boolean slim, boolean fresh) {
        try {
            int i = slim ? 1 : 0;
            if (TYPES[i] == null) TYPES[i] = new Glass(slim);
            if (!fresh) {
                WetPass.sky(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition());
                SceneCopy.grab();
                grabbed = true;
            }
            return TYPES[i];
        } catch (Throwable e) {
            failed = true;
            System.err.println("[Nyx] Szklana postać: " + e);
            return null;
        }
    }

    // ── bańka ──

    private static RenderType bubble;
    private static boolean bubbleFailed;

    /** Po całym świecie z postaciami, więc przez bańkę widać też gracza w środku. */
    static void afterWorld(Runnable r) {
        net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents.AFTER_TRANSLUCENT.register(ctx -> r.run());
    }

    static boolean ready() {
        return !bubbleFailed && !Wet.shaderPack();
    }

    /** Narysuj od razu powierzchnie ze szkła bańki. */
    static void bubble(java.util.function.Consumer<com.mojang.blaze3d.vertex.VertexConsumer> build) {
        try {
            WetPass.sky(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition());
            SceneCopy.grab();
            if (bubble == null) bubble = new Glass();
            var b = RenderSystem.renderThreadTesselator().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
            build.accept(b);
            var mesh = b.build();
            if (mesh != null) bubble.draw(mesh);
        } catch (Throwable e) {
            bubbleFailed = true;
            System.err.println("[Nyx] Szklana bańka: " + e);
        }
    }

    private static final ShaderProgram BUBBLE = new ShaderProgram(ResourceLocation.fromNamespaceAndPath("nyx", "core/bubble"), DefaultVertexFormat.NEW_ENTITY, ShaderDefines.EMPTY);

    private static final class Glass extends RenderType {
        /** Bańka: bez zapisu głębi, żeby nie wycinała chmur i deszczu za sobą. */
        Glass() {
            super("nyx_bubble", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, false, false, () -> {
                RenderSystem.setShader(BUBBLE);
                RenderSystem.setShaderTexture(0, SceneCopy.id());
                RenderSystem.setShaderTexture(3, Wet.env().getId());
                RenderSystem.disableBlend();
                RenderSystem.enableDepthTest();
                RenderSystem.depthFunc(515);
                RenderSystem.depthMask(false);
                RenderSystem.disableCull();
            }, () -> {
                RenderSystem.enableCull();
                RenderSystem.depthMask(true);
            });
        }

        Glass(boolean slim) {
            this(slim, new ShaderProgram(ResourceLocation.fromNamespaceAndPath("nyx", "core/glass"), DefaultVertexFormat.NEW_ENTITY,
                    slim ? ShaderDefines.builder().define("SLIM").build() : ShaderDefines.EMPTY));
        }

        private Glass(boolean slim, ShaderProgram shader) {
            super(slim ? "nyx_glass_slim" : "nyx_glass", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, false, false, () -> {
                RenderSystem.setShader(shader);
                RenderSystem.setShaderTexture(0, SceneCopy.id());
                RenderSystem.setShaderTexture(3, Wet.env().getId());
                RenderSystem.disableBlend();
                RenderSystem.enableDepthTest();
                RenderSystem.depthFunc(515);
                RenderSystem.depthMask(true);
                RenderSystem.disableCull();
            }, RenderSystem::enableCull);
        }
    }
}
