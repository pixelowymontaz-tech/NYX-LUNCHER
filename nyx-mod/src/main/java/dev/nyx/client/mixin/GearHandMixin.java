package dev.nyx.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.nyx.client.ui.GearWorld;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#if MC >= 12111
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
//#else
//$$ import net.minecraft.client.model.PlayerModel;
//$$ import net.minecraft.client.renderer.MultiBufferSource;
//$$ import net.minecraft.client.renderer.entity.player.PlayerRenderer;
//#endif

/** Kosmetyki na ręce (zegarek, bransoletki, rękawice) także w pierwszej osobie. */
//#if MC >= 12111
@Mixin(AvatarRenderer.class)
//#else
//$$ @Mixin(PlayerRenderer.class)
//#endif
public abstract class GearHandMixin {
    @Inject(method = "renderHand", at = @At("TAIL"))
    //#if MC >= 12111
    private void nyx$gear(PoseStack ps, SubmitNodeCollector q, int light, Identifier skin, ModelPart arm, boolean sleeve, CallbackInfo ci) {
    //#else
    //$$ private void nyx$gear(PoseStack ps, MultiBufferSource q, int light, Identifier skin, ModelPart arm, boolean sleeve, CallbackInfo ci) {
    //#endif
        PlayerModel m = (PlayerModel) ((net.minecraft.client.renderer.entity.LivingEntityRenderer<?, ?, ?>) (Object) this).getModel();
        GearWorld.hand(ps, q, light, arm, arm == m.leftArm);
    }
}
