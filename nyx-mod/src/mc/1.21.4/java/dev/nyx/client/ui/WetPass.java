package dev.nyx.client.ui;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.CompiledShaderProgram;
import net.minecraft.client.renderer.FogParameters;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.client.renderer.ShaderProgram;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Mokry świat (1.21.4): jeden pełnoekranowy przebieg po terenie i postaciach, a przed wodą, cząsteczkami i deszczem. */
public final class WetPass {
    private static final ShaderProgram SHADER = new ShaderProgram(ResourceLocation.fromNamespaceAndPath("nyx", "core/wet"),
            DefaultVertexFormat.BLIT_SCREEN, ShaderDefines.EMPTY);
    private static final long START = System.nanoTime();
    private static final Matrix4f vp = new Matrix4f(), inv = new Matrix4f();
    private static boolean failed;

    private WetPass() {
    }

    /** Początek rysowania świata. */
    public static void begin() {
        GlassLook.begin();
    }

    /** Teraz będzie rysowana woda i inne przezroczyste bloki. */
    public static void render(Matrix4f view, Matrix4f proj, double x, double y, double z) {
        GlassLook.end();
        Minecraft mc = Minecraft.getInstance();
        if (failed || mc.level == null || !Wet.on()) return;
        float wet = Wet.wetness();
        if (wet <= 0.001f) return;
        try {
            CompiledShaderProgram p = RenderSystem.setShader(SHADER);
            if (p == null) {
                failed = true;
                return;
            }
            MenuConfig c = MenuConfig.get();
            Vec3 cam = new Vec3(x, y, z);
            sky(cam);
            Wet.scan(cam);
            RenderTarget rt = mc.getMainRenderTarget();
            int scene = SceneCopy.grab();
            int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
            vp.set(proj).mul(view);
            inv.set(vp).invert();
            p.safeGetUniform("ViewProj").set(vp);
            p.safeGetUniform("InvViewProj").set(inv);
            p.safeGetUniform("Cam").set((float) (x - bx), (float) y, (float) (z - bz), (System.nanoTime() - START) / 1e9f);
            p.safeGetUniform("Block").set((float) (bx & 4095), (float) (bz & 4095), wet, Wet.everywhere() ? 1f : 0f);
            p.safeGetUniform("Params").set(c.wetReflect, c.wetPuddles, c.wetRipples, Wet.drops());
            p.safeGetUniform("Extra").set((float) Wet.steps(), 0f, 0f, 0f);
            p.bindSampler("Scene", scene);
            p.bindSampler("Depth", rt.getDepthTextureId());
            p.bindSampler("Env", Wet.env().getId());
            p.bindSampler("Heights", Wet.heights().getId());
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableBlend();
            BufferBuilder b = RenderSystem.renderThreadTesselator().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.BLIT_SCREEN);
            b.addVertex(0, 0, 0);
            b.addVertex(1, 0, 0);
            b.addVertex(1, 1, 0);
            b.addVertex(0, 1, 0);
            BufferUploader.drawWithShader(b.buildOrThrow());
        } catch (Throwable e) {
            failed = true;
            System.err.println("[Nyx] Mokry świat: " + e);
        } finally {
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
        }
    }

    static void sky(Vec3 cam) {
        FogParameters f = RenderSystem.getShaderFog();
        Wet.sky(cam, f.red(), f.green(), f.blue());
    }
}
