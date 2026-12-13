package dev.nyx.client.ui;

import dev.nyx.client.compat.C;
import dev.nyx.client.mixin.ContainerScreenAccessor;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import org.lwjgl.glfw.GLFW;

/**
 * Lock items: blokujesz sloty paska (klawisz z ustawień, domyślnie L – w grze trzymany slot, w ekwipunku slot pod kursorem).
 * Zablokowanego itemu nie wyrzucisz (Q / Ctrl+Q) ani nie przeniesiesz w ekwipunku.
 */
public final class LockItems {
    private static boolean keyDown;

    private LockItems() {
    }

    private static MenuConfig c() {
        return MenuConfig.get();
    }

    public static boolean locked(int hotbar) {
        return c().lockItems && hotbar >= 0 && hotbar < 9 && (c().lockedSlots & (1 << hotbar)) != 0;
    }

    private static void toggle(int hotbar) {
        if (hotbar < 0 || hotbar > 8) return;
        c().lockedSlots ^= 1 << hotbar;
        MenuConfig.save();
    }

    static int selected(Inventory inv) {
        //#if MC >= 12105
        return inv.getSelectedSlot();
        //#else
        //$$ return inv.selected;
        //#endif
    }

    /** Slot z ekwipunku gracza na pasku (0–8) albo -1. */
    static int hotbarOf(Slot s) {
        Minecraft mc = Minecraft.getInstance();
        if (s == null || mc.player == null || s.container != mc.player.getInventory()) return -1;
        int i = s.getContainerSlot();
        return i >= 0 && i < 9 ? i : -1;
    }

    /** Wyrzucenie trzymanego itemu (Q) – false = zablokowane. */
    public static boolean canDrop() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null || !locked(selected(mc.player.getInventory()));
    }

    /** Kliknięcie w ekwipunku – false = zablokowane. */
    public static boolean canClick(int containerId, int slotId, int button, ClickType type) {
        Minecraft mc = Minecraft.getInstance();
        if (!c().lockItems || mc.player == null) return true;
        var menu = mc.player.containerMenu;
        if (menu == null || menu.containerId != containerId) return true;
        // zamiana klawiszem 1–9 z zablokowanym slotem paska
        if (type == ClickType.SWAP && button >= 0 && button < 9 && locked(button)) return false;
        if (slotId < 0 || slotId >= menu.slots.size()) return true;
        return !locked(hotbarOf(menu.getSlot(slotId)));
    }

    public static void register() {
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(LockItems::tick);
        C.hud("lockitems", (g, d) -> hud(g));
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
            if (screen instanceof AbstractContainerScreen<?> cs)
                ScreenEvents.afterRender(screen).register((s, g, mx, my, delta) -> slots(g, cs));
        });
    }

    private static void tick(Minecraft mc) {
        boolean down = mc.getWindow() != null && c().lockKey > 0 && GLFW.glfwGetKey(C.window(mc), c().lockKey) == GLFW.GLFW_PRESS;
        if (down && !keyDown && c().lockItems && mc.player != null) {
            if (mc.screen == null) {
                toggle(selected(mc.player.getInventory()));
            } else if (mc.screen instanceof AbstractContainerScreen<?> cs && !(mc.screen instanceof CreativeModeInventoryScreen)) {
                toggle(hotbarOf(((ContainerScreenAccessor) cs).nyx$hovered()));
            }
        }
        keyDown = down;
    }

    /** Kłódka 7×8 w prawym górnym rogu slotu 16×16. */
    private static void lock(GuiGraphics g, int x, int y) {
        int lx = x + 10, ly = y - 1;
        int shackle = 0xFFE8E8EC, body = 0xFFF2C14E, dark = 0xFF1A1A1E;
        g.fill(lx, ly - 1, lx + 7, ly + 9, dark);
        g.fill(lx + 1, ly, lx + 6, ly + 1, shackle);
        g.fill(lx + 1, ly, lx + 2, ly + 4, shackle);
        g.fill(lx + 5, ly, lx + 6, ly + 4, shackle);
        g.fill(lx, ly + 3, lx + 7, ly + 8, body);
        g.fill(lx + 3, ly + 5, lx + 4, ly + 7, dark);
    }

    private static void hud(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (!c().lockItems || c().lockedSlots == 0 || mc.player == null || mc.options.hideGui || mc.player.isSpectator()) return;
        int w = g.guiWidth(), h = g.guiHeight();
        for (int i = 0; i < 9; i++) if (locked(i)) lock(g, w / 2 - 88 + i * 20, h - 19);
    }

    private static void slots(GuiGraphics g, AbstractContainerScreen<?> cs) {
        if (!c().lockItems || c().lockedSlots == 0 || cs instanceof CreativeModeInventoryScreen) return;
        ContainerScreenAccessor a = (ContainerScreenAccessor) cs;
        for (Slot s : cs.getMenu().slots) {
            if (locked(hotbarOf(s))) lock(g, a.nyx$left() + s.x, a.nyx$top() + s.y);
        }
    }
}
