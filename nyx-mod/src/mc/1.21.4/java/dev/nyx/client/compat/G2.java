package dev.nyx.client.compat;

import com.mojang.math.Axis;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/** Rysowanie 2D niezależne od wersji (1.21.4: PoseStack i RenderType). */
public final class G2 {
    private G2() {
    }

    /** Ikona efektu mikstury. */
    public static void effect(GuiGraphics g, net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> e, int x, int y, int size, int color) {
        g.blitSprite(RenderType::guiTextured, net.minecraft.client.Minecraft.getInstance().getMobEffectTextures().get(e), x, y, size, size, color);
    }

    public static void push(GuiGraphics g) {
        g.pose().pushPose();
    }

    public static void pop(GuiGraphics g) {
        g.pose().popPose();
    }

    public static void translate(GuiGraphics g, float x, float y) {
        g.pose().translate(x, y, 0);
    }

    public static void scale(GuiGraphics g, float x, float y) {
        g.pose().scale(x, y, 1);
    }

    public static void rotate(GuiGraphics g, float rad) {
        g.pose().mulPose(Axis.ZP.rotation(rad));
    }

    public static void blit(GuiGraphics g, ResourceLocation id, int x, int y, float u, float v, int w, int h, int uw, int vh, int tw, int th, int color) {
        g.blit(RenderType::guiTextured, id, x, y, u, v, w, h, uw, vh, tw, th, color);
    }

    public static void blit(GuiGraphics g, ResourceLocation id, int x, int y, float u, float v, int w, int h, int tw, int th) {
        g.blit(RenderType::guiTextured, id, x, y, u, v, w, h, tw, th);
    }
}
