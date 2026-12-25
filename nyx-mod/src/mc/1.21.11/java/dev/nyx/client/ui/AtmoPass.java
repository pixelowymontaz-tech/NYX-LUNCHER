package dev.nyx.client.ui;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.OptionalInt;

/** Atmosfera (1.21.11): mgła i promienie nałożone na gotowy świat, przed chmurami, deszczem i ręką. */
public final class AtmoPass {
    private static final int SIZE = 176;
    private static final ByteBuffer DATA = ByteBuffer.allocateDirect(SIZE).order(ByteOrder.nativeOrder());
    private static final Matrix4f vp = new Matrix4f(), inv = new Matrix4f();
    private static final Vector4f fog = new Vector4f();
    private static RenderPipeline pipe;
    private static GpuBuffer uniforms;
    private static Vec3 cam = Vec3.ZERO;
    private static boolean captured, failed;

    private AtmoPass() {
    }

    public static void register() {
        WorldRenderEvents.END_MAIN.register(ctx -> render());
    }

    public static void begin(Matrix4f view, Matrix4f proj, Vec3 camPos, Vector4f fogColor) {
        captured = MenuConfig.get().atmo && !failed;
        if (!captured) return;
        vp.set(proj).mul(view);
        cam = camPos;
        fog.set(fogColor);
    }

    private static void render() {
        Minecraft mc = Minecraft.getInstance();
        if (!captured || mc.level == null || !Atmo.on()) return;
        captured = false;
        try {
            Atmo.update(cam, vp);
            MenuConfig c = MenuConfig.get();
            if (Atmo.outdoor < 0.01f || c.atmoHaze + c.atmoGround + c.atmoRays < 0.01f) return;
            Wet.sky(cam, fog.x, fog.y, fog.z);
            RenderTarget rt = mc.getMainRenderTarget();
            write(c, (float) rt.width / rt.height);
            var samplers = RenderSystem.getSamplerCache();
            try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Nyx atmosphere", rt.getColorTextureView(),
                    OptionalInt.empty())) {
                pass.setPipeline(pipeline());
                pass.setUniform("AtmoConfig", uniforms);
                pass.bindTexture("Depth", rt.getDepthTextureView(), samplers.getClampToEdge(FilterMode.NEAREST));
                pass.bindTexture("Env", Wet.env().getTextureView(),
                        samplers.getSampler(AddressMode.REPEAT, AddressMode.CLAMP_TO_EDGE, FilterMode.LINEAR, FilterMode.LINEAR, false));
                pass.draw(0, 3);
            }
        } catch (Throwable e) {
            failed = true;
            System.err.println("[Nyx] Atmosfera: " + e);
        }
    }

    private static void write(MenuConfig c, float aspect) {
        if (uniforms == null || uniforms.isClosed()) {
            uniforms = RenderSystem.getDevice().createBuffer(() -> "Nyx atmosphere", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, SIZE);
        }
        int bx = (int) Math.floor(cam.x), bz = (int) Math.floor(cam.z);
        inv.set(vp).invert();
        float[] m = Atmo.fogColor();
        DATA.clear();
        inv.get(0, DATA);
        put(64, (float) (cam.x - bx), Atmo.height, (float) (cam.z - bz), Atmo.seconds());
        put(80, bx & 4095, bz & 4095, Atmo.day, aspect);
        put(96, Atmo.sun.x, Atmo.sun.y, Atmo.sun.z, Atmo.power);
        put(112, Atmo.rayX, Atmo.rayY, Atmo.rayVis, Atmo.RAY_STEPS);
        put(128, Atmo.light[0], Atmo.light[1], Atmo.light[2], 0);
        put(144, m[0], m[1], m[2], Atmo.tint());
        put(160, c.atmoHaze * Atmo.outdoor, c.atmoGround * Atmo.outdoor, c.atmoRays, 0);
        RenderSystem.getDevice().createCommandEncoder().writeToBuffer(uniforms.slice(), DATA);
    }

    private static void put(int at, float x, float y, float z, float w) {
        DATA.putFloat(at, x).putFloat(at + 4, y).putFloat(at + 8, z).putFloat(at + 12, w);
    }

    private static RenderPipeline pipeline() {
        if (pipe == null) {
            pipe = RenderPipeline.builder().withLocation("pipeline/nyx_atmo")
                    .withVertexShader("core/screenquad").withFragmentShader(Identifier.fromNamespaceAndPath("nyx", "core/atmo"))
                    .withShaderDefine("NYX_UBO")
                    .withSampler("Depth").withSampler("Env")
                    .withUniform("AtmoConfig", UniformType.UNIFORM_BUFFER)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST).withDepthWrite(false).withCull(false)
                    .withBlend(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA)
                    .withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES).build();
        }
        return pipe;
    }
}
