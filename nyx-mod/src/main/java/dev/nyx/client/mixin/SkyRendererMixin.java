package dev.nyx.client.mixin;

import dev.nyx.client.ui.CustomSky;
import net.minecraft.client.renderer.SkyRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Custom sky: nasza panorama zamiast tarczy nieba (słońce i księżyc zostają). */
@Mixin(SkyRenderer.class)
public abstract class SkyRendererMixin {
    @Inject(method = "renderSkyDisc", at = @At("TAIL"))
    private void nyx$sky(int color, CallbackInfo ci) {
        CustomSky.render();
    }

    @Inject(method = "renderDarkDisc", at = @At("HEAD"), cancellable = true)
    private void nyx$dark(CallbackInfo ci) {
        if (CustomSky.strength() > 0.001f) ci.cancel();
    }

    @Inject(method = "renderSunriseAndSunset", at = @At("HEAD"), cancellable = true)
    private void nyx$sunrise(CallbackInfo ci) {
        // zachód/wschód Minecrafta zostaje przy zwykłym dziennym niebie, a znika przy naszym nocnym
        if (CustomSky.nightStrength() > 0.3f || CustomSky.dayStrength() > 0.3f) ci.cancel();
    }
}
