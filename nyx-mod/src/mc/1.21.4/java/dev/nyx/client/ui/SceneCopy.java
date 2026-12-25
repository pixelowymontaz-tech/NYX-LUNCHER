package dev.nyx.client.ui;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/** Kopia obrazu świata (1.21.4) – z niej biorą się odbicia i to, co widać przez szkło. */
final class SceneCopy {
    private static RenderTarget copy;

    private SceneCopy() {
    }

    /** Skopiuj aktualny obraz; zwraca id tekstury i zostawia podpięty główny cel. */
    static int grab() {
        RenderTarget rt = Minecraft.getInstance().getMainRenderTarget();
        if (copy == null) {
            copy = new TextureTarget(rt.width, rt.height, false);
            copy.setFilterMode(GL11.GL_LINEAR);
        } else if (copy.width != rt.width || copy.height != rt.height) {
            copy.resize(rt.width, rt.height);
            copy.setFilterMode(GL11.GL_LINEAR);
        }
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, rt.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copy.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, rt.width, rt.height, 0, 0, rt.width, rt.height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        rt.bindWrite(true);
        return copy.getColorTextureId();
    }

    static int id() {
        return copy == null ? 0 : copy.getColorTextureId();
    }
}
