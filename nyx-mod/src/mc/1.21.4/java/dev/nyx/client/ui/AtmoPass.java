package dev.nyx.client.ui;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.CompiledShaderProgram;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.client.renderer.ShaderProgram;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Atmosfera (1.21.4): mgła i promienie nałożone na gotowy świat, przed chmurami, deszczem i ręką. */
public final class AtmoPass {
    private static final ShaderProgram SHADER = new ShaderProgram(ResourceLocation.fromNamespaceAndPath("nyx", "core/atmo"),
            DefaultVertexFormat.BLIT_SCREEN, ShaderDefines.EMPTY);
    private static final Matrix4f vp = new Matrix4f(), inv = new Matrix4f();
    private static boolean failed;

    private AtmoPass() {
    }

    public static void register() {
        WorldRenderEvents.AFTER_TRANSLUCENT.register(AtmoPass::render);
    }

    private static void render(WorldRenderContext ctx) {
        Minecraft mc = Minecraft.getInstance();
        if (failed || mc.level == null || !Atmo.on()) return;
        try {
            MenuConfig c = MenuConfig.get();
            Vec3 cam = ctx.camera().getPosition();
            vp.set(ctx.projectionMatrix()).mul(ctx.positionMatrix());
            Atmo.update(cam, vp);
            if (Atmo.outdoor < 0.01f || c.atmoHaze + c.atmoGround + c.atmoRays < 0.01f) return;
            WetPass.sky(cam);
            CompiledShaderProgram p = RenderSystem.setShader(SHADER);
            if (p == null) {
                failed = true;
                return;
            }
            RenderTarget rt = mc.getMainRenderTarget();
            rt.bindWrite(false);
            int bx = (int) Math.floor(cam.x), bz = (int) Math.floor(cam.z);
            float[] m = Atmo.fogColor();
            inv.set(vp).invert();
            p.safeGetUniform("InvViewProj").set(inv);
            p.safeGetUniform("Cam").set((float) (cam.x - bx), Atmo.height, (float) (cam.z - bz), Atmo.seconds());
            p.safeGetUniform("Block").set((float) (bx & 4095), (float) (bz & 4095), Atmo.day, (float) rt.width / rt.height);
            p.safeGetUniform("Sun").set(Atmo.sun.x, Atmo.sun.y, Atmo.sun.z, Atmo.power);
            p.safeGetUniform("SunUv").set(Atmo.rayX, Atmo.rayY, Atmo.rayVis, Atmo.RAY_STEPS);
            p.safeGetUniform("SunCol").set(Atmo.light[0], Atmo.light[1], Atmo.light[2], 0f);
            p.safeGetUniform("Tint").set(m[0], m[1], m[2], Atmo.tint());
            p.safeGetUniform("Params").set(c.atmoHaze * Atmo.outdoor, c.atmoGround * Atmo.outdoor, c.atmoRays, 0f);
            p.bindSampler("Depth", rt.getDepthTextureId());
            p.bindSampler("Env", Wet.env().getId());
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            BufferBuilder b = RenderSystem.renderThreadTesselator().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.BLIT_SCREEN);
            b.addVertex(0, 0, 0);
            b.addVertex(1, 0, 0);
            b.addVertex(1, 1, 0);
            b.addVertex(0, 1, 0);
            BufferUploader.drawWithShader(b.buildOrThrow());
        } catch (Throwable e) {
            failed = true;
            System.err.println("[Nyx] Atmosfera: " + e);
        } finally {
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
        }
    }
}
