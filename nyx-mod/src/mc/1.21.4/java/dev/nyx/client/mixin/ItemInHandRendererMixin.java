package dev.nyx.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.nyx.client.ui.MenuConfig;
import dev.nyx.client.ui.ViewModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 1.21.4: item w ręce – rozmiar, pozycja, styl machania i animacja wyjmowania. */
@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {
    @Shadow
    private void applyItemArmTransform(PoseStack ps, HumanoidArm arm, float equip) {
        throw new AssertionError();
    }

    /** Edytor na żywo: główna ręka pokazuje item, którego dotyczą ustawienia. */
    @ModifyVariable(method = "renderArmWithItem", at = @At("HEAD"), argsOnly = true)
    private ItemStack nyx$shown(ItemStack stack, @Local(argsOnly = true) InteractionHand hand) {
        return ViewModel.shown(stack, hand);
    }

    @Inject(method = "renderArmWithItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
    private void nyx$viewModel(AbstractClientPlayer player, float partial, float pitch, InteractionHand hand, float swing, ItemStack stack,
                               float equip, PoseStack ps, MultiBufferSource buffers, int light, CallbackInfo ci) {
        ViewModel.apply(ps, hand, stack);
        dev.nyx.client.ui.Visuals.shield(ps, stack);
    }

    /** W 1.21.4 machanie samo ustawia rękę (applyItemArmTransform w środku) – robimy to samo przed własnym machaniem. */
    @WrapOperation(method = "renderArmWithItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;swingArm(FFLcom/mojang/blaze3d/vertex/PoseStack;ILnet/minecraft/world/entity/HumanoidArm;)V"))
    private void nyx$swing(ItemInHandRenderer self, float p, float equip, PoseStack ps, int side, HumanoidArm arm, Operation<Void> op,
                           @Local(argsOnly = true) ItemStack stack, @Local(argsOnly = true) InteractionHand hand) {
        if (ViewModel.customSwing(stack, hand)) {
            // najpierw miejsce ręki, potem ruch: item obraca się wokół dłoni, a nie wokół kamery
            MenuConfig c = MenuConfig.get();
            applyItemArmTransform(ps, arm, c.vm && c.vmNoEquip ? 0 : equip);
            ViewModel.swing(p, ps, side, stack, hand);
        } else {
            MenuConfig c = MenuConfig.get();
            op.call(self, p, c.vm && c.vmNoEquip ? 0 : equip, ps, side, arm);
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
