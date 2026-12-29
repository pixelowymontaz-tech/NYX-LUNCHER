package dev.nyx.client.ui;

import com.mojang.blaze3d.buffers.GpuBuffer;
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

/** Mokry świat (1.21.11): jeden pełnoekranowy przebieg po terenie i postaciach, a przed wodą, cząsteczkami i deszczem. */
public final class WetPass {
    private static final int SIZE = 192;
    private static final ByteBuffer DATA = ByteBuffer.allocateDirect(SIZE).order(ByteOrder.nativeOrder());
    private static final long START = System.nanoTime();
    private static final Matrix4f vp = new Matrix4f(), inv = new Matrix4f();
    private static final Vector4f fog = new Vector4f();
    private static RenderPipeline pipe;
    private static GpuBuffer uniforms;
    private static Vec3 cam = Vec3.ZERO;
    private static boolean captured, failed;

    private WetPass() {
    }

    public static void register() {
        WorldRenderEvents.BEFORE_TRANSLUCENT.register(ctx -> render());
    }

    /** Początek rysowania świata: macierze, kamera i kolor mgły tej klatki. */
    public static void begin(Matrix4f view, Matrix4f proj, Vec3 camPos, Vector4f fogColor) {
        MenuConfig c = MenuConfig.get();
        boolean bubble = Bubble.wanted();
        captured = c.wet || c.glass || bubble;
        GlassLook.begin();
        if (!captured) return;
        vp.set(proj).mul(view);
        cam = camPos;
        fog.set(fogColor);
        if (c.glass || bubble) sky();
    }

    private static void sky() {
        Wet.sky(cam, fog.x, fog.y, fog.z);
    }

    private static void render() {
        GlassLook.end();
        Minecraft mc = Minecraft.getInstance();
        if (!captured || failed || mc.level == null || !Wet.on()) return;
        captured = false;
        float wet = Wet.wetness();
        if (wet <= 0.001f) return;
        try {
            sky();
            Wet.scan(cam);
            RenderTarget rt = mc.getMainRenderTarget();
            SceneCopy scene = SceneCopy.grab();
            write(wet);
            var samplers = RenderSystem.getSamplerCache();
            try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Nyx wet world", rt.getColorTextureView(),
                    OptionalInt.empty())) {
                pass.setPipeline(pipeline());
                pass.setUniform("WetConfig", uniforms);
                pass.bindTexture("Scene", scene.getTextureView(), samplers.getClampToEdge(FilterMode.LINEAR));
                pass.bindTexture("Depth", rt.getDepthTextureView(), samplers.getClampToEdge(FilterMode.NEAREST));
                pass.bindTexture("Env", Wet.env().getTextureView(),
                        samplers.getSampler(AddressMode.REPEAT, AddressMode.CLAMP_TO_EDGE, FilterMode.LINEAR, FilterMode.LINEAR, false));
                pass.bindTexture("Heights", Wet.heights().getTextureView(), samplers.getRepeat(FilterMode.NEAREST));
                pass.draw(0, 3);
            }
        } catch (Throwable e) {
            failed = true;
            System.err.println("[Nyx] Mokry świat: " + e);
        }
    }

    private static void write(float wet) {
        MenuConfig c = MenuConfig.get();
        if (uniforms == null || uniforms.isClosed()) {
            uniforms = RenderSystem.getDevice().createBuffer(() -> "Nyx wet world", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, SIZE);
        }
        int bx = (int) Math.floor(cam.x), bz = (int) Math.floor(cam.z);
        inv.set(vp).invert();
        DATA.clear();
        vp.get(0, DATA);
        inv.get(64, DATA);
        put(128, (float) (cam.x - bx), (float) cam.y, (float) (cam.z - bz), (System.nanoTime() - START) / 1e9f);
        put(144, bx & 4095, bz & 4095, wet, Wet.everywhere() ? 1 : 0);
        put(160, c.wetReflect, c.wetPuddles, c.wetRipples, Wet.drops());
        put(176, Wet.steps(), 0, 0, 0);
        RenderSystem.getDevice().createCommandEncoder().writeToBuffer(uniforms.slice(), DATA);
    }

    private static void put(int at, float x, float y, float z, float w) {
        DATA.putFloat(at, x).putFloat(at + 4, y).putFloat(at + 8, z).putFloat(at + 12, w);
    }

    private static RenderPipeline pipeline() {
        if (pipe == null) {
            pipe = RenderPipeline.builder().withLocation("pipeline/nyx_wet")
                    .withVertexShader("core/screenquad").withFragmentShader(Identifier.fromNamespaceAndPath("nyx", "core/wet"))
                    .withShaderDefine("NYX_UBO")
                    .withSampler("Scene").withSampler("Depth").withSampler("Env").withSampler("Heights")
                    .withUniform("WetConfig", UniformType.UNIFORM_BUFFER)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST).withDepthWrite(false).withCull(false).withoutBlend()
                    .withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES).build();
        }
        return pipe;
    }
}
