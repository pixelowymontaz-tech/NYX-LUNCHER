package dev.nyx.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.nyx.client.ui.Wet;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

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
        Wet.rainScan();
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

    // biomy bez opadów (pustynia, pustka na arenach): „niech pada” działa wszędzie
    @Inject(method = "getPrecipitationAt", at = @At("RETURN"), cancellable = true, require = 0)
    private void nyx$everywhere(Level level, BlockPos pos, CallbackInfoReturnable<Biome.Precipitation> cir) {
        if (Wet.makeRain() && level.hasChunkAt(pos)) cir.setReturnValue(Biome.Precipitation.RAIN);
    }

    // niewidzialny sufit z barier nie zatrzymuje deszczu
    //#if MC >= 12111
    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getHeight(Lnet/minecraft/world/level/levelgen/Heightmap$Types;II)I"), require = 0)
    //#else
    //$$ @WrapOperation(method = "collectColumnInstances", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getHeight(Lnet/minecraft/world/level/levelgen/Heightmap$Types;II)I"), require = 0)
    //#endif
    private int nyx$columnTop(Level level, Heightmap.Types type, int x, int z, Operation<Integer> op) {
        int h = op.call(level, type, x, z);
        return Wet.makeRain() ? Wet.top(level, x, z, h) : h;
    }

    @WrapOperation(method = "tickRainParticles", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;getHeightmapPos(Lnet/minecraft/world/level/levelgen/Heightmap$Types;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/core/BlockPos;"), require = 0)
    private BlockPos nyx$splashTop(ClientLevel level, Heightmap.Types type, BlockPos pos, Operation<BlockPos> op) {
        BlockPos p = op.call(level, type, pos);
        return Wet.makeRain() ? p.atY(Wet.top(level, p.getX(), p.getZ(), p.getY())) : p;
    }
}
