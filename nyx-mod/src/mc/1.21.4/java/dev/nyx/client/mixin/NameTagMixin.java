package dev.nyx.client.mixin;

import dev.nyx.client.ui.MenuConfig;
import net.minecraft.client.renderer.entity.EntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** 1.21.4: nametagi – krycie tła i cień tekstu. */
@Mixin(EntityRenderer.class)
public abstract class NameTagMixin {
    private static final String DRAW = "Lnet/minecraft/client/gui/Font;drawInBatch(Lnet/minecraft/network/chat/Component;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/gui/Font$DisplayMode;II)I";

    @ModifyArg(method = "renderNameTag", at = @At(value = "INVOKE", target = DRAW, ordinal = 0), index = 8)
    private int nyx$background(int bg) {
        MenuConfig c = MenuConfig.get();
        if (!c.nametags || bg == 0) return bg;
        return (Math.round(c.ntBackground * 255) << 24) | (bg & 0xFFFFFF);
    }

    @ModifyArg(method = "renderNameTag", at = @At(value = "INVOKE", target = DRAW, ordinal = 1), index = 4)
    private boolean nyx$shadow(boolean shadow) {
        MenuConfig c = MenuConfig.get();
        return c.nametags && c.ntShadow || shadow;
    }
}
