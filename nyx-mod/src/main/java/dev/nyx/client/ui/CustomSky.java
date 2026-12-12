package dev.nyx.client.ui;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.List;
import java.util.OptionalDouble;
import java.util.OptionalInt;

/**
 * Custom sky: panorama (zorza, galaktyka, zachód, kosmos, czarno-białe) zamiast nieba Minecrafta.
 * Rysowana tak jak niebo Endu – w przebiegu nieba, więc teren i fake chunki rysują się normalnie na wierzchu.
 */
public final class CustomSky {
    public static final List<String> SKIES = List.of("aurora", "galaxy", "nebula", "moonlit", "synth", "sunset", "space", "mono");
    public static final List<String> DAY_SKIES = List.of("clear", "anime", "pastel", "golden", "mono_day");
    private static final int SEG = 48, RING = 24;
    private static GpuBuffer buffer;
    private static int indexCount;

    private CustomSky() {
    }

    /** Jak bardzo jest teraz noc: 0 dzień … 1 noc, płynnie o zmierzchu i świcie. */
    private static float night(Minecraft mc) {
        float t = mc.level.getDayTime() % 24000L;
        float n;
        if (t < 12000) n = 0;
        else if (t < 13500) n = (t - 12000) / 1500f;
        else if (t < 22500) n = 1;
        else n = 1 - (t - 22500) / 1500f;
        return n * n * (3 - 2 * n);
    }

    private static float base(Minecraft mc) {
        MenuConfig c = MenuConfig.get();
        // każdy wymiar z niebem jak w overworldzie (też lobby na serwerach, np. „goxy_hub”)
        if (!c.sky || mc.level == null || mc.level.dimensionType().skybox() != net.minecraft.world.level.dimension.DimensionType.Skybox.OVERWORLD) {
            return 0;
        }
        float k = Math.max(0, Math.min(1, c.skyBrightness));
        return k * (1 - mc.level.getRainLevel(1f) * 0.75f);
    }

    /** Siła nocnego nieba. */
    public static float nightStrength() {
        Minecraft mc = Minecraft.getInstance();
        float b = base(mc);
        if (b <= 0 || MenuConfig.get().skyId.isEmpty()) return 0;
        return b * night(mc);
    }

    /** Siła dziennego nieba. */
    public static float dayStrength() {
        Minecraft mc = Minecraft.getInstance();
        float b = base(mc);
        if (b <= 0 || MenuConfig.get().skyDayId.isEmpty()) return 0;
        return b * (1 - night(mc));
    }

    /** Łączna siła naszego nieba teraz (0 = zwykłe niebo). */
    public static float strength() {
        return nightStrength() + dayStrength();
    }

    private static void build() {
        int quads = SEG * RING;
        try (ByteBufferBuilder bb = ByteBufferBuilder.exactlySized(quads * 4 * DefaultVertexFormat.POSITION_TEX_COLOR.getVertexSize())) {
            BufferBuilder b = new BufferBuilder(bb, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            float r = 100;
            for (int i = 0; i < RING; i++) {
                double la0 = Math.PI / 2 - Math.PI * i / RING, la1 = Math.PI / 2 - Math.PI * (i + 1) / RING;
                float v0 = (float) i / RING, v1 = (float) (i + 1) / RING;
                for (int j = 0; j < SEG; j++) {
                    double lo0 = 2 * Math.PI * j / SEG, lo1 = 2 * Math.PI * (j + 1) / SEG;
                    float u0 = (float) j / SEG, u1 = (float) (j + 1) / SEG;
                    vert(b, r, la0, lo0, u0, v0);
                    vert(b, r, la1, lo0, u0, v1);
                    vert(b, r, la1, lo1, u1, v1);
                    vert(b, r, la0, lo1, u1, v0);
                }
            }
            try (MeshData mesh = b.buildOrThrow()) {
                buffer = RenderSystem.getDevice().createBuffer(() -> "Nyx sky", GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST, mesh.vertexBuffer());
            }
        }
        indexCount = quads * 6;
    }

    private static void vert(BufferBuilder b, float r, double lat, double lon, float u, float v) {
        float x = (float) (Math.cos(lat) * Math.cos(lon) * r), y = (float) (Math.sin(lat) * r), z = (float) (Math.cos(lat) * Math.sin(lon) * r);
        b.addVertex(x, y, z).setUv(u, v).setColor(-1);
    }

    /** Rysuje niebo dzienne i nocne (z płynnym przejściem). */
    public static void render() {
        float d = dayStrength(), n = nightStrength();
        if (d <= 0.001f && n <= 0.001f) return;
        if (buffer == null || buffer.isClosed()) build();
        MenuConfig c = MenuConfig.get();
        if (d > 0.001f && DAY_SKIES.contains(c.skyDayId)) draw(c.skyDayId, d);
        if (n > 0.001f && SKIES.contains(c.skyId)) draw(c.skyId, n);
    }

    private static void draw(String id, float alpha) {
        Minecraft mc = Minecraft.getInstance();
        AbstractTexture tex = mc.getTextureManager().getTexture(Identifier.fromNamespaceAndPath("nyx", "textures/sky/" + id + ".png"));
        RenderSystem.AutoStorageIndexBuffer idx = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
        GpuBuffer ib = idx.getBuffer(indexCount);
        RenderTarget rt = mc.getMainRenderTarget();
        GpuBufferSlice tr = RenderSystem.getDynamicUniforms().writeTransform(RenderSystem.getModelViewMatrix(),
                new Vector4f(1, 1, 1, alpha), new Vector3f(), new Matrix4f());
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Nyx sky",
                rt.getColorTextureView(), OptionalInt.empty(), rt.getDepthTextureView(), OptionalDouble.empty())) {
            pass.setPipeline(RenderPipelines.END_SKY);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", tr);
            pass.bindTexture("Sampler0", tex.getTextureView(), tex.getSampler());
            pass.setVertexBuffer(0, buffer);
            pass.setIndexBuffer(ib, idx.type());
            pass.drawIndexed(0, 0, indexCount, 1);
        }
    }
}
