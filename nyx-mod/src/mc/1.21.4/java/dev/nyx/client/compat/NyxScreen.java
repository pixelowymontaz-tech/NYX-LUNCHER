package dev.nyx.client.compat;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Ekran Nyx na 1.21.4: tłumaczy stare zdarzenia (x, y, przycisk) na obiekty jak w 1.21.9+. */
public abstract class NyxScreen extends Screen {
    protected NyxScreen(Component title) {
        super(title);
    }

    /** Wpisany znak (jednakowo w obu wersjach gry); true = obsłużony. */
    protected boolean typed(int codepoint) {
        return false;
    }

    @Override
    public boolean charTyped(char ch, int modifiers) {
        return net.minecraft.util.StringUtil.isAllowedChatCharacter(ch) && typed(ch) || super.charTyped(ch, modifiers);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        return mouseClicked(new MouseButtonEvent(x, y, button), false);
    }

    public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        return super.mouseClicked(e.x(), e.y(), e.button());
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        return mouseDragged(new MouseButtonEvent(x, y, button), dx, dy);
    }

    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        return super.mouseDragged(e.x(), e.y(), e.button(), dx, dy);
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        return mouseReleased(new MouseButtonEvent(x, y, button));
    }

    public boolean mouseReleased(MouseButtonEvent e) {
        return super.mouseReleased(e.x(), e.y(), e.button());
    }

    @Override
    public boolean keyPressed(int key, int scancode, int modifiers) {
        return keyPressed(new KeyEvent(key, scancode, modifiers));
    }

    public boolean keyPressed(KeyEvent e) {
        return super.keyPressed(e.key(), e.scancode(), e.modifiers());
    }
}
