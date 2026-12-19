package dev.nyx.client.mixin;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import dev.nyx.client.ui.MotionBlur;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.LevelRenderer;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Zapamiętuje macierze kamery z tej klatki (dla motion blura). */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void nyx$capture(GraphicsResourceAllocator pool, DeltaTracker tracker, boolean outline, Camera camera, Matrix4f view, Matrix4f projection,
                             Matrix4f culling, GpuBufferSlice fog, Vector4f fogColor, boolean sky, CallbackInfo ci) {
        MotionBlur.capture(view, projection, camera.position());
        dev.nyx.client.ui.Waypoints.capture(view, projection, camera.position());
    }
}
