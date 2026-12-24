package dev.nyx.client.ui;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
//#if MC >= 12111
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
//#else
//$$ import net.minecraft.client.model.PlayerModel;
//$$ import net.minecraft.client.renderer.MultiBufferSource;
//$$ import net.minecraft.client.renderer.entity.state.PlayerRenderState;
//#endif

/** Warstwa postaci z kosmetykami 3D (rejestrowana przez Fabric API). */
//#if MC >= 12111
public final class GearLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    public GearLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        super(parent);
    }

    @Override
    public void submit(PoseStack ps, SubmitNodeCollector q, int light, AvatarRenderState st, float yRot, float xRot) {
        GearWorld.render(ps, q, light, st, getParentModel());
    }
}
//#else
//$$ public final class GearLayer extends RenderLayer<PlayerRenderState, PlayerModel> {
//$$     public GearLayer(RenderLayerParent<PlayerRenderState, PlayerModel> parent) {
//$$         super(parent);
//$$     }
//$$
//$$     @Override
//$$     public void render(PoseStack ps, MultiBufferSource q, int light, PlayerRenderState st, float yRot, float xRot) {
//$$         GearWorld.render(ps, q, light, st, getParentModel());
//$$     }
//$$ }
//#endif
