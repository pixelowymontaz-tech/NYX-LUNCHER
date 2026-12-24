package dev.nyx.client.ui;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
//#if MC >= 12111
import com.mojang.blaze3d.textures.FilterMode;
//#endif
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.awt.image.BufferedImage;

/** Tekstury tworzone w locie (zdjęcia, okładki, ikony serwerów) – z wygładzaniem. */
public final class Textures {
    private Textures() {}

    /**
     * Kopiuje obraz z zachowaniem przezroczystości (ikony serwerów to PNG z alfą).
     * Całkiem przezroczyste piksele dostają kolor sąsiada, żeby wygładzanie nie robiło ciemnej obwódki.
     */
    public static NativeImage toNative(BufferedImage img) {
        int w = img.getWidth(), h = img.getHeight();
        int[] px = img.getRGB(0, 0, w, h, null, 0, w);
        int[] out = px.clone();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int i = y * w + x;
                if ((px[i] >>> 24) != 0) continue;
                int rgb = -1;
                for (int dy = -1; dy <= 1 && rgb < 0; dy++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        int nx = x + dx, ny = y + dy;
                        if (nx < 0 || ny < 0 || nx >= w || ny >= h) continue;
                        int c = px[ny * w + nx];
                        if ((c >>> 24) != 0) {
                            rgb = c & 0xFFFFFF;
                            break;
                        }
                    }
                }
                out[i] = rgb < 0 ? 0 : rgb;
            }
        }
        NativeImage n = new NativeImage(w, h, false);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                n.setPixel(x, y, out[y * w + x]);
            }
        }
        return n;
    }

    /** Rejestruje obraz jako teksturę – wywoływać na wątku renderowania. */
    public static void register(Identifier id, NativeImage img) {
        Minecraft.getInstance().getTextureManager().register(id, new LinearTexture(id.toString(), img));
    }

    /** Tekstura do częstego podmieniania pikseli, z wygładzaniem. */
    static DynamicTexture linear(String name, NativeImage img) {
        return new LinearTexture(name, img);
    }

    private static final class LinearTexture extends DynamicTexture {
        LinearTexture(String name, NativeImage img) {
            //#if MC >= 12111
            super(() -> name, img);
            this.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
            //#else
            //$$ super(img);
            //$$ setFilter(true, false);
            //#endif
        }
    }
}
