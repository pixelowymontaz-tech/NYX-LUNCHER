package dev.nyx.client.compat;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Ekran Nyx: na 1.21.9+ zwykły Screen (zdarzenia myszy i klawiatury jako obiekty). */
public abstract class NyxScreen extends Screen {
    protected NyxScreen(Component title) {
        super(title);
    }
}
