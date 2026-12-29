package dev.nyx.client.compat;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Rysowanie w świecie niezależne od wersji (tu: 1.21.11, kolejka poleceń). */
public final class W3 {
    private W3() {
    }

    /** Jedna klatka świata po narysowaniu encji. */
    public static final class Frame {
        private final WorldRenderContext ctx;

        Frame(WorldRenderContext ctx) {
            this.ctx = ctx;
        }

        public PoseStack matrices() {
            return ctx.matrices();
        }

        /** Własna geometria z teksturą (encja, bez cieniowania stron). */
        public void quads(Identifier tex, BiConsumer<PoseStack.Pose, VertexConsumer> draw) {
            ctx.commandQueue().submitCustomGeometry(ctx.matrices(), RenderTypes.entityCutoutNoCull(tex), draw::accept);
        }

        /** Świecące, półprzezroczyste kwadraty (cząstki w powietrzu). */
        public void glow(Identifier tex, BiConsumer<PoseStack.Pose, VertexConsumer> draw) {
            ctx.commandQueue().submitCustomGeometry(ctx.matrices(), RenderTypes.eyes(tex), draw::accept);
        }

        /** Światło na ziemi: bez zapisu głębi, więc nakładające się warstwy się nie zasłaniają. */
        public void light(Identifier tex, BiConsumer<PoseStack.Pose, VertexConsumer> draw) {
            ctx.commandQueue().submitCustomGeometry(ctx.matrices(), dev.nyx.client.ui.Fx.additive(tex), draw::accept);
        }

        public void text(PoseStack ps, Font font, float x, float y, FormattedCharSequence seq, boolean shadow, int color) {
            ctx.commandQueue().submitText(ps, x, y, seq, shadow, Font.DisplayMode.NORMAL, LightTexture.FULL_BRIGHT, color, 0, 0);
        }
    }

    public static void afterEntities(Consumer<Frame> render) {
        WorldRenderEvents.AFTER_ENTITIES.register(ctx -> render.accept(new Frame(ctx)));
    }

    public static Vec3 pos(Camera c) {
        return c.position();
    }

    public static Vector3fc left(Camera c) {
        return c.leftVector();
    }

    public static Vector3fc up(Camera c) {
        return c.upVector();
    }

    public static Vector3fc forward(Camera c) {
        return c.forwardVector();
    }
}
