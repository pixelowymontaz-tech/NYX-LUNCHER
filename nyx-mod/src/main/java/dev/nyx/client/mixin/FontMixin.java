package dev.nyx.client.mixin;

import dev.nyx.client.ui.Fonts;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.FontDescription;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Czcionka całej gry: zwykły tekst dostaje wybraną czcionkę (samo porównanie, bez kosztu na literę). */
@Mixin(Font.class)
public abstract class FontMixin {
    //#if MC >= 12109
    @ModifyVariable(method = "getGlyphSource", at = @At("HEAD"), argsOnly = true)
    //#else
    //$$ @ModifyVariable(method = "getFontSet", at = @At("HEAD"), argsOnly = true)
    //#endif
    private FontDescription nyx$font(FontDescription f) {
        return Fonts.map(f);
    }
}
