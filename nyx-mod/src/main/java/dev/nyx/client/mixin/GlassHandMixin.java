package dev.nyx.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.nyx.client.ui.GlassLook;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
//#if MC >= 12111
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
//#else
//$$ import net.minecraft.client.renderer.RenderType;
//$$ import net.minecraft.client.renderer.entity.player.PlayerRenderer;
//#endif

/** Szklana ręka w pierwszej osobie. */
//#if MC >= 12111
@Mixin(AvatarRenderer.class)
//#else
//$$ @Mixin(PlayerRenderer.class)
//#endif
public abstract class GlassHandMixin {
    //#if MC >= 12111
    @WrapOperation(method = "renderHand", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/rendertype/RenderTypes;entityTranslucent(Lnet/minecraft/resources/Identifier;)Lnet/minecraft/client/renderer/rendertype/RenderType;"))
    //#else
    //$$ @WrapOperation(method = "renderHand", at = @At(value = "INVOKE",
    //$$         target = "Lnet/minecraft/client/renderer/RenderType;entityTranslucent(Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/client/renderer/RenderType;"))
    //#endif
    private RenderType nyx$glass(Identifier skin, Operation<RenderType> op) {
        RenderType t = GlassLook.hand();
        return t != null ? t : op.call(skin);
    }
}
