package dev.nyx.client.compat;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** Rysowanie 2D niezależne od wersji (1.21.6+: macierz 3×2 i potoki renderowania). */
public final class G2 {
    private G2() {
    }

    /** Ikona efektu mikstury. */
    public static void effect(GuiGraphics g, net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> e, int x, int y, int size, int color) {
        g.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, net.minecraft.client.gui.Gui.getMobEffectSprite(e), x, y, size, size, color);
    }

    public static void push(GuiGraphics g) {
        g.pose().pushMatrix();
    }

    public static void pop(GuiGraphics g) {
        g.pose().popMatrix();
    }

    public static void translate(GuiGraphics g, float x, float y) {
        g.pose().translate(x, y);
    }

    public static void scale(GuiGraphics g, float x, float y) {
        g.pose().scale(x, y);
    }

    public static void rotate(GuiGraphics g, float rad) {
        g.pose().rotate(rad);
    }

    public static void blit(GuiGraphics g, Identifier id, int x, int y, float u, float v, int w, int h, int uw, int vh, int tw, int th, int color) {
        g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, u, v, w, h, uw, vh, tw, th, color);
    }

    public static void blit(GuiGraphics g, Identifier id, int x, int y, float u, float v, int w, int h, int tw, int th) {
        g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, u, v, w, h, tw, th);
    }
}
