package dev.nyx.client.ui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.CoreShaders;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/** Custom sky (1.21.4): panorama zamiast nieba Minecrafta, rysowana w przebiegu nieba jak niebo Endu. */
public final class CustomSky {
    public static final List<String> SKIES = SkyIds.NIGHT;
    public static final List<String> DAY_SKIES = SkyIds.DAY;
    private static final int SEG = 64, RING = 32;
    private static VertexBuffer buffer;

    private CustomSky() {
    }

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
        if (!c.sky || mc.level == null || mc.level.effects().skyType() != DimensionSpecialEffects.SkyType.OVERWORLD) return 0;
        float k = Math.max(0, Math.min(1, c.skyBrightness));
        return k * (1 - mc.level.getRainLevel(1f) * 0.75f);
    }

    public static float nightStrength() {
        Minecraft mc = Minecraft.getInstance();
        float b = base(mc);
        if (b <= 0 || MenuConfig.get().skyId.isEmpty()) return 0;
        return b * night(mc);
    }

    public static float dayStrength() {
        Minecraft mc = Minecraft.getInstance();
        float b = base(mc);
        if (b <= 0 || MenuConfig.get().skyDayId.isEmpty()) return 0;
        return b * (1 - night(mc));
    }

    public static float strength() {
        return nightStrength() + dayStrength();
    }

    private static void build() {
        buffer = VertexBuffer.uploadStatic(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR, b -> {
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
        });
    }

    private static void vert(VertexConsumer b, float r, double lat, double lon, float u, float v) {
        float x = (float) (Math.cos(lat) * Math.cos(lon) * r), y = (float) (Math.sin(lat) * r), z = (float) (Math.cos(lat) * Math.sin(lon) * r);
        b.addVertex(x, y, z).setUv(u, v).setColor(-1);
    }

    public static void render() {
        float d = dayStrength(), n = nightStrength();
        if (d <= 0.001f && n <= 0.001f) return;
        if (buffer == null || buffer.isInvalid()) build();
        MenuConfig c = MenuConfig.get();
        if (d > 0.001f && DAY_SKIES.contains(c.skyDayId)) draw(c.skyDayId, d);
        if (n > 0.001f && SKIES.contains(c.skyId)) draw(c.skyId, n);
    }

    private static void draw(String id, float alpha) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(CoreShaders.POSITION_TEX_COLOR);
        RenderSystem.setShaderTexture(0, ResourceLocation.fromNamespaceAndPath("nyx", "textures/sky/" + id + ".png"));
        RenderSystem.setShaderColor(1, 1, 1, alpha);
        buffer.bind();
        buffer.drawWithShader(RenderSystem.getModelViewMatrix(), RenderSystem.getProjectionMatrix(), RenderSystem.getShader());
        VertexBuffer.unbind();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
    }
}
