package dev.nyx.client.ui;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.TextureFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;

/** Kopia obrazu świata – z niej biorą się odbicia i to, co widać przez szkło. */
final class SceneCopy extends AbstractTexture {
    static final Identifier ID = Identifier.fromNamespaceAndPath("nyx", "scene_copy");
    private static SceneCopy copy;

    /** Skopiuj aktualny obraz (nie w trakcie przebiegu renderowania). */
    static SceneCopy grab() {
        RenderTarget rt = Minecraft.getInstance().getMainRenderTarget();
        if (copy == null) {
            copy = new SceneCopy();
            Minecraft.getInstance().getTextureManager().register(ID, copy);
        }
        GpuTexture t = copy.texture;
        if (t == null || t.isClosed() || t.getWidth(0) != rt.width || t.getHeight(0) != rt.height) {
            copy.close();
            copy.texture = RenderSystem.getDevice().createTexture(() -> "Nyx scene copy", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
                    TextureFormat.RGBA8, rt.width, rt.height, 1, 1);
            copy.textureView = RenderSystem.getDevice().createTextureView(copy.texture);
        }
        RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(rt.getColorTexture(), copy.texture, 0, 0, 0, 0, 0, rt.width, rt.height);
        return copy;
    }
}
