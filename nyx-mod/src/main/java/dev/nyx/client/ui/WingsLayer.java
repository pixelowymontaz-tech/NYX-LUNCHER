package dev.nyx.client.ui;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;

/**
 * Własna warstwa postaci ze skrzydłami (rejestrowana przez Fabric API) – działa niezależnie od warstwy peleryny,
 * którą podmieniają mody jak Wavey Capes.
 */
public final class WingsLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    public WingsLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        super(parent);
    }

    @Override
    public void submit(PoseStack ps, SubmitNodeCollector q, int light, AvatarRenderState st, float yRot, float xRot) {
        Wings.render(ps, q, light, st, getParentModel());
    }
}
