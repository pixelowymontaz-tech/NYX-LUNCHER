package dev.nyx.client.mixin;

import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import dev.nyx.client.ui.WetPass;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Mokry świat: przebieg tuż przed przezroczystymi blokami (niski priorytet = przed podmianami innych modów). */
@Mixin(value = LevelRenderer.class, priority = 500)
public abstract class LevelRendererMixin {
    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void nyx$begin(GraphicsResourceAllocator pool, DeltaTracker tracker, boolean outline, Camera camera, GameRenderer game, Matrix4f view,
                           Matrix4f projection, CallbackInfo ci) {
        WetPass.begin();
    }

    @Inject(method = "renderSectionLayer", at = @At("HEAD"))
    private void nyx$wet(RenderType type, double x, double y, double z, Matrix4f view, Matrix4f projection, CallbackInfo ci) {
        if (type == RenderType.translucent()) WetPass.render(view, projection, x, y, z);
    }
}
