package dev.nyx.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.nyx.client.ui.MenuConfig;
import dev.nyx.client.ui.ViewModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Item w ręce (Visuals): rozmiar, pozycja, styl machania i animacja wyjmowania. */
@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {
    /** Edytor na żywo: główna ręka pokazuje item, którego dotyczą ustawienia. */
    @ModifyVariable(method = "renderArmWithItem", at = @At("HEAD"), argsOnly = true)
    private ItemStack nyx$shown(ItemStack stack, @Local(argsOnly = true) InteractionHand hand) {
        return ViewModel.shown(stack, hand);
    }

    /** Własny ruch bez opuszczania ręki po ataku; zmiana slotu dalej ma swoją animację. */
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getItemSwapScale(F)F"))
    private float nyx$steady(net.minecraft.client.player.LocalPlayer player, float partial, Operation<Float> op) {
        return ViewModel.steady() ? 1 : op.call(player, partial);
    }

    /** To samo, gdy item tylko się odświeża (wytrzymałość po ciosie, serwer) – ręka nie zjeżdża. */
    @Inject(method = "shouldInstantlyReplaceVisibleItem", at = @At("HEAD"), cancellable = true)
    private void nyx$sameItem(ItemStack visible, ItemStack held, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> cir) {
        if (ViewModel.refreshed(visible, held)) cir.setReturnValue(true);
    }

    /** …i po użyciu itemu, np. postawieniu bloku. */
    @Inject(method = "itemUsed", at = @At("HEAD"), cancellable = true)
    private void nyx$used(InteractionHand hand, CallbackInfo ci) {
        if (hand == InteractionHand.MAIN_HAND && ViewModel.steady()) ci.cancel();
    }

    @Inject(method = "renderArmWithItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V"))
    private void nyx$viewModel(AbstractClientPlayer player, float partial, float pitch, InteractionHand hand, float swing, ItemStack stack,
                               float equip, PoseStack ps, SubmitNodeCollector q, int light, CallbackInfo ci) {
        ViewModel.apply(ps, hand, stack);
        dev.nyx.client.ui.Visuals.shield(ps, stack);
    }

    /** Noże Nyx: zamiast miecza w pierwszej osobie. */
    @Inject(method = "renderItem", at = @At("HEAD"), cancellable = true)
    private void nyx$knife(net.minecraft.world.entity.LivingEntity entity, ItemStack stack, net.minecraft.world.item.ItemDisplayContext ctx, PoseStack ps,
                           SubmitNodeCollector q, int light, CallbackInfo ci) {
        if (dev.nyx.client.ui.Knives.render(stack, ctx, ps, q, light)) ci.cancel();
    }

    @WrapOperation(method = "renderArmWithItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;swingArm(FLcom/mojang/blaze3d/vertex/PoseStack;ILnet/minecraft/world/entity/HumanoidArm;)V"))
    private void nyx$swing(ItemInHandRenderer self, float p, PoseStack ps, int side, HumanoidArm arm, Operation<Void> op,
                           @Local(argsOnly = true) ItemStack stack, @Local(argsOnly = true) InteractionHand hand) {
        if (ViewModel.customSwing(stack, hand)) {
            ViewModel.swing(p, ps, side, stack, hand);
        } else {
            op.call(self, p, ps, side, arm);
        }
    }

    /** Włócznie mają w grze osobną animację pchnięcia – własne machanie zastępuje i ją. */
    @WrapOperation(method = "renderArmWithItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/effects/SpearAnimations;firstPersonAttack(FLcom/mojang/blaze3d/vertex/PoseStack;ILnet/minecraft/world/entity/HumanoidArm;)V"))
    private void nyx$stab(float p, PoseStack ps, int side, HumanoidArm arm, Operation<Void> op,
                          @Local(argsOnly = true) ItemStack stack, @Local(argsOnly = true) InteractionHand hand) {
        if (ViewModel.customSwing(stack, hand)) {
            ViewModel.swing(p, ps, side, stack, hand);
        } else {
            op.call(p, ps, side, arm);
        }
    }

    @ModifyArg(method = "renderArmWithItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;applyItemArmTransform(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/entity/HumanoidArm;F)V"),
            index = 2)
    private float nyx$noEquip(float equip) {
        MenuConfig c = MenuConfig.get();
        return c.vm && c.vmNoEquip ? 0 : equip;
    }
}
