package dev.nyx.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.nyx.client.ui.FreeLook;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Free look: kamera patrzy we własną stronę, gracz się nie obraca. */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @WrapOperation(method = "setup", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getViewYRot(F)F"))
    private float nyx$yaw(Entity e, float partial, Operation<Float> op) {
        FreeLook.update();
        return FreeLook.active() && e == Minecraft.getInstance().player ? FreeLook.yaw() : op.call(e, partial);
    }

    @WrapOperation(method = "setup", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getViewXRot(F)F"))
    private float nyx$pitch(Entity e, float partial, Operation<Float> op) {
        return FreeLook.active() && e == Minecraft.getInstance().player ? FreeLook.pitch() : op.call(e, partial);
    }
}
