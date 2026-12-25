package dev.nyx.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.nyx.client.ui.Gloss;
import dev.nyx.client.ui.MenuConfig;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.EquipmentAssetManager;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.EquipmentAsset;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Dodaje błyszczącą warstwę na zbroję graczy (tylko wygląd). */
@Mixin(EquipmentLayerRenderer.class)
public abstract class GlossyArmorMixin {
    @Shadow
    @Final
    private EquipmentAssetManager equipmentAssets;

    @Inject(method = "renderLayers(Lnet/minecraft/client/resources/model/EquipmentClientInfo$LayerType;Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lnet/minecraft/world/item/ItemStack;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/resources/Identifier;II)V",
            at = @At("RETURN"))
    private <S> void nyx$gloss(EquipmentClientInfo.LayerType type, ResourceKey<EquipmentAsset> key, Model<? super S> model, S state, ItemStack stack,
                               PoseStack pose, SubmitNodeCollector collector, int light, Identifier texture, int outline, int order, CallbackInfo ci) {
        MenuConfig c = MenuConfig.get();
        if (!c.glossyArmor) return;
        if (type != EquipmentClientInfo.LayerType.HUMANOID && type != EquipmentClientInfo.LayerType.HUMANOID_LEGGINGS) return;
        if (equipmentAssets.get(key).getLayers(type).isEmpty()) return;
        if (c.glossOnlyEnchanted && !stack.hasFoil()) return;
        // daleko połysk to pojedyncze piksele: najpierw znika warstwa wzmacniająca, potem cały
        double d2 = state instanceof net.minecraft.client.renderer.entity.state.EntityRenderState e ? e.distanceToCameraSq : 0;
        if (d2 > 44 * 44) return;
        var types = Gloss.types();
        for (int i = 0; i < (d2 > 22 * 22 ? 1 : types.length); i++) {
            if (types[i] != null) {
                collector.order(order + 20 + i).submitModel(model, state, pose, types[i], light, OverlayTexture.NO_OVERLAY, -1, null, outline, null);
            }
        }
    }
}
