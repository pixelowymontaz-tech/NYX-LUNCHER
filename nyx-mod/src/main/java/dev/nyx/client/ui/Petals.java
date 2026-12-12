package dev.nyx.client.ui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Cząsteczki tła: płatki spadające z drzewa i z nieba (trzy warstwy głębi – bliskie są duże i rozmyte)
 * albo, przy portalach, świecące iskry unoszące się do góry.
 */
public final class Petals {
    private static final Identifier PETAL = Draw.tex("petal"), SOFT = Draw.tex("petal_soft"), SPARK = Draw.tex("spark");
    // x, y, vx, vy, rot, vr, size, phase, alpha, layer, life
    private final List<float[]> list = new ArrayList<>();
    private final Random rnd = new Random();
    private float wind;
    private boolean sparks;

    public void mode(boolean sparks) {
        if (this.sparks != sparks) {
            this.sparks = sparks;
            list.clear();
            wind = 0;
        }
    }

    private float[] spawn(int w, int h, boolean initial) {
        float layer = rnd.nextFloat() < 0.12f ? 2 : rnd.nextFloat() < 0.5f ? 1 : 0;
        float depth = 0.55f + layer * 0.45f;
        float x, y;
        if (sparks) {
            x = w * (0.3f + rnd.nextFloat() * 0.4f);
            y = initial ? h * (0.15f + rnd.nextFloat() * 0.6f) : h * (0.45f + rnd.nextFloat() * 0.3f);
            return new float[]{x, y, (rnd.nextFloat() - 0.5f) * 8, -(6 + rnd.nextFloat() * 14) * depth, 0, 0,
                    (1.5f + rnd.nextFloat() * 2.5f) * depth, rnd.nextFloat() * 6.28f, 0.5f + rnd.nextFloat() * 0.5f, layer, initial ? 1 : 0};
        }
        boolean tree = rnd.nextFloat() < 0.6f;
        if (tree) {
            x = w * (0.33f + rnd.nextFloat() * 0.34f);
            y = h * (0.12f + rnd.nextFloat() * 0.33f);
        } else {
            x = rnd.nextFloat() * w * 1.3f - w * 0.3f;
            y = initial ? rnd.nextFloat() * h : -10 - rnd.nextFloat() * 30;
        }
        return new float[]{x, y, (10 + rnd.nextFloat() * 16) * depth, (9 + rnd.nextFloat() * 14) * depth, rnd.nextFloat() * 360,
                (rnd.nextFloat() - 0.5f) * 140, (2.4f + rnd.nextFloat() * 3) * (layer == 2 ? 2.6f : depth), rnd.nextFloat() * 6.28f,
                layer == 0 ? 0.45f + rnd.nextFloat() * 0.25f : 0.7f + rnd.nextFloat() * 0.3f, layer, tree || initial ? (initial ? 1 : 0) : 1};
    }

    public void update(float dt, int w, int h) {
        wind += dt;
        int want = sparks ? Math.max(26, w * h / 6000) : Math.max(36, w * h / 3000);
        while (list.size() < want) list.add(spawn(w, h, wind < 0.1f));
        float gust = (float) Math.sin(wind * 0.35) * 7 + (float) Math.sin(wind * 1.1) * 3;
        list.removeIf(p -> {
            p[10] = Math.min(1, p[10] + dt * 1.4f);
            p[7] += dt * 1.5f;
            if (sparks) {
                p[0] += (p[2] + (float) Math.sin(p[7]) * 4) * dt;
                p[1] += p[3] * dt;
                return p[1] < h * 0.05f || p[0] < -10 || p[0] > w + 10;
            }
            p[0] += (p[2] + gust * (0.5f + p[9] * 0.4f) + (float) Math.sin(p[7]) * 9) * dt;
            p[1] += p[3] * dt;
            p[4] += p[5] * dt;
            return p[1] > h + 16 || p[0] > w + 30;
        });
    }

    public void render(GuiGraphics g, float alpha, int color) {
        long t = System.currentTimeMillis();
        for (float[] p : list) {
            float a = p[8] * alpha * p[10];
            if (sparks) {
                float tw = 0.55f + 0.45f * (float) Math.sin(t / 260.0 + p[7] * 3);
                float top = Math.min(1, (p[1] / (g.guiHeight() * 0.25f)));
                float s = p[6] * 2;
                Draw.image(g, SPARK, p[0] - s, p[1] - s, s * 2, s * 2, 64, 64, Draw.alpha(color, a * tw * top));
                continue;
            }
            float s = p[6];
            g.pose().pushMatrix();
            g.pose().translate(p[0], p[1]);
            g.pose().rotate((float) Math.toRadians(p[4]));
            g.pose().scale(s / 16f, s / 16f * (0.3f + 0.7f * Math.abs((float) Math.cos(p[7] * 1.3f))));
            g.blit(RenderPipelines.GUI_TEXTURED, p[9] == 2 ? SOFT : PETAL, -16, -16, 0f, 0f, 32, 32, 64, 64, 64, 64, Draw.alpha(color, a));
            g.pose().popMatrix();
        }
    }
}
