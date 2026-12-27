package dev.nyx.client.mixin;

import dev.nyx.client.ui.Fonts;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Czcionka czatu: nakładana przy łamaniu wiadomości na wiersze, zapisana wiadomość zostaje bez zmian. */
@Mixin(ChatComponent.class)
public abstract class ChatFontMixin {
    @ModifyVariable(method = "addMessageToDisplayQueue", at = @At("HEAD"), argsOnly = true)
    private GuiMessage nyx$font(GuiMessage m) {
        return Fonts.chat(m);
    }
}
