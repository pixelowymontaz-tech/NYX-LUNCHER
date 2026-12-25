package dev.nyx.client.mixin;

import dev.nyx.client.ui.GlassLook;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//#if MC >= 12111
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.entity.player.PlayerModelType;
//#else
//$$ import net.minecraft.client.renderer.RenderType;
//$$ import net.minecraft.client.renderer.entity.state.PlayerRenderState;
//$$ import net.minecraft.client.resources.PlayerSkin;
//#endif

/** Szklana postać: ciało twojego gracza rysowane szkłem zamiast skórką (kosmetyki i zbroja bez zmian). */
@Mixin(LivingEntityRenderer.class)
public abstract class GlassBodyMixin {
    @Inject(method = "getRenderType", at = @At("RETURN"), cancellable = true)
    private void nyx$glass(LivingEntityRenderState state, boolean visible, boolean ghost, boolean glowing, CallbackInfoReturnable<RenderType> cir) {
        if (!visible) return;
        //#if MC >= 12111
        if (!(state instanceof AvatarRenderState p)) return;
        RenderType t = GlassLook.body(p.id, p.skin.model() == PlayerModelType.SLIM);
        //#else
        //$$ if (!(state instanceof PlayerRenderState p)) return;
        //$$ RenderType t = GlassLook.body(p.id, p.skin.model() == PlayerSkin.Model.SLIM);
        //#endif
        if (t != null) cir.setReturnValue(t);
    }
}
