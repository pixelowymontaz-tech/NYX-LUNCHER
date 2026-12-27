package dev.nyx.client.mixin;

import dev.nyx.client.ui.Fonts;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Czcionka nicków nad głowami graczy. */
@Mixin(EntityRenderer.class)
public abstract class NickFontMixin {
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void nyx$font(Entity entity, EntityRenderState state, float delta, CallbackInfo ci) {
        if (state.nameTag != null && entity instanceof Player) state.nameTag = Fonts.nick(state.nameTag);
    }
}
