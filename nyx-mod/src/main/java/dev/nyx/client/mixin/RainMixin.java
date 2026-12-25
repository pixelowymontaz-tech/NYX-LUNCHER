package dev.nyx.client.mixin;

import dev.nyx.client.ui.Wet;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Mokry świat: „niech pada” (sam deszcz, bez ciemnego nieba) i cienkie smugi zamiast deszczu Minecrafta. */
@Mixin(WeatherEffectRenderer.class)
public abstract class RainMixin {
    //#if MC >= 12111
    @Inject(method = {"extractRenderState", "tickRainParticles"}, at = @At("HEAD"))
    //#else
    //$$ @Inject(method = {"render(Lnet/minecraft/world/level/Level;Lnet/minecraft/client/renderer/MultiBufferSource;IFLnet/minecraft/world/phys/Vec3;)V", "tickRainParticles"}, at = @At("HEAD"))
    //#endif
    private void nyx$rainOn(CallbackInfo ci) {
        Wet.weatherPass = true;
    }

    //#if MC >= 12111
    @Inject(method = {"extractRenderState", "tickRainParticles"}, at = @At("RETURN"))
    //#else
    //$$ @Inject(method = {"render(Lnet/minecraft/world/level/Level;Lnet/minecraft/client/renderer/MultiBufferSource;IFLnet/minecraft/world/phys/Vec3;)V", "tickRainParticles"}, at = @At("RETURN"))
    //#endif
    private void nyx$rainOff(CallbackInfo ci) {
        Wet.weatherPass = false;
    }

    //#if MC >= 12111
    @ModifyArg(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/rendertype/RenderTypes;weather(Lnet/minecraft/resources/Identifier;Z)Lnet/minecraft/client/renderer/rendertype/RenderType;"))
    //#else
    //$$ @ModifyArg(method = "render(Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/phys/Vec3;IFLjava/util/List;Ljava/util/List;)V", at = @At(value = "INVOKE",
    //$$         target = "Lnet/minecraft/client/renderer/RenderType;weather(Lnet/minecraft/resources/ResourceLocation;Z)Lnet/minecraft/client/renderer/RenderType;"))
    //#endif
    private Identifier nyx$streaks(Identifier tex) {
        return Wet.rainTexture(tex);
    }
}
