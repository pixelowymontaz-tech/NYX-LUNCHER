package dev.nyx.client.mixin;

import dev.nyx.client.ui.MenuConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Własny nametag widoczny w trzeciej osobie. */
@Mixin(LivingEntityRenderer.class)
public abstract class ShowOwnNameMixin {
    @Inject(method = "shouldShowName(Lnet/minecraft/world/entity/LivingEntity;D)Z", at = @At("RETURN"), cancellable = true)
    private void nyx$self(LivingEntity entity, double dist, CallbackInfoReturnable<Boolean> cir) {
        MenuConfig c = MenuConfig.get();
        Minecraft mc = Minecraft.getInstance();
        if (c.nametags && c.ntSelf && entity == mc.player && !mc.options.getCameraType().isFirstPerson() && !mc.options.hideGui) {
            cir.setReturnValue(true);
        }
    }
}
