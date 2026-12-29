package dev.nyx.client.compat;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Rysowanie w świecie niezależne od wersji (tu: 1.21.4, bufory wierzchołków). */
public final class W3 {
    private W3() {
    }

    /** Jedna klatka świata po narysowaniu encji. */
    public static final class Frame {
        private final MultiBufferSource buffers;
        private final PoseStack matrices;

        Frame(WorldRenderContext ctx) {
            this.buffers = ctx.consumers();
            this.matrices = ctx.matrixStack() != null ? ctx.matrixStack() : new PoseStack();
        }

        public PoseStack matrices() {
            return matrices;
        }

        public void quads(ResourceLocation tex, BiConsumer<PoseStack.Pose, VertexConsumer> draw) {
            if (buffers == null) return;
            draw.accept(matrices.last(), buffers.getBuffer(RenderType.entityCutoutNoCull(tex)));
        }

        /** Świecące, półprzezroczyste kwadraty (cząstki w powietrzu). */
        public void glow(ResourceLocation tex, BiConsumer<PoseStack.Pose, VertexConsumer> draw) {
            if (buffers == null) return;
            draw.accept(matrices.last(), buffers.getBuffer(RenderType.entityTranslucentEmissive(tex)));
        }

        /** Światło na ziemi: bez zapisu głębi, więc nakładające się warstwy się nie zasłaniają. */
        public void light(ResourceLocation tex, BiConsumer<PoseStack.Pose, VertexConsumer> draw) {
            if (buffers == null) return;
            draw.accept(matrices.last(), buffers.getBuffer(RenderType.eyes(tex)));
        }

        public void text(PoseStack ps, Font font, float x, float y, FormattedCharSequence seq, boolean shadow, int color) {
            if (buffers == null) return;
            font.drawInBatch(seq, x, y, color, shadow, ps.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        }
    }

    public static void afterEntities(Consumer<Frame> render) {
        WorldRenderEvents.AFTER_ENTITIES.register(ctx -> render.accept(new Frame(ctx)));
    }

    public static Vec3 pos(Camera c) {
        return c.getPosition();
    }

    public static Vector3fc left(Camera c) {
        return c.getLeftVector();
    }

    public static Vector3fc up(Camera c) {
        return c.getUpVector();
    }

    public static Vector3fc forward(Camera c) {
        return c.getLookVector();
    }
}
