package dev.nyx.client.compat;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Ekran Nyx: na 1.21.9+ zwykły Screen (zdarzenia myszy i klawiatury jako obiekty). */
public abstract class NyxScreen extends Screen {
    protected NyxScreen(Component title) {
        super(title);
    }

    /** Wpisany znak (jednakowo w obu wersjach gry); true = obsłużony. */
    protected boolean typed(int codepoint) {
        return false;
    }

    @Override
    public boolean charTyped(net.minecraft.client.input.CharacterEvent e) {
        return e.isAllowedChatCharacter() && typed(e.codepoint()) || super.charTyped(e);
    }
}
