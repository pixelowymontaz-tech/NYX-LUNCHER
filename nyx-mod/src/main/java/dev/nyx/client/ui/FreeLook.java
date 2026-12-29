package dev.nyx.client.ui;

import dev.nyx.client.compat.C;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * Free look: przy trzymanym klawiszu kamera zza pleców obraca się sama, a gracz dalej patrzy i idzie w swoją stronę.
 * Serwer niczego o tym nie wie, ale niektóre go zabraniają – tam się nie włącza.
 */
public final class FreeLook {
    private static boolean active, wasDown;
    private static float yaw, pitch;
    private static CameraType before;

    private FreeLook() {
    }

    public static boolean active() {
        return active;
    }

    public static float yaw() {
        return yaw;
    }

    public static float pitch() {
        return pitch;
    }

    /** Ruch myszy podczas free looka (ta sama czułość co w grze). */
    public static void turn(double dx, double dy) {
        yaw += (float) dx * 0.15f;
        pitch = Math.max(-90, Math.min(90, pitch + (float) dy * 0.15f));
    }

    private static boolean forbidden(Minecraft mc) {
        var s = mc.getCurrentServer();
        if (s == null || s.ip == null) return false;
        String ip = s.ip.toLowerCase(java.util.Locale.ROOT);
        return ip.contains("hypixel.");
    }

    /** Co klatkę (przy ustawianiu kamery) i co tick. */
    public static void update() {
        Minecraft mc = Minecraft.getInstance();
        MenuConfig c = MenuConfig.get();
        if (!c.freelook || mc.player == null || mc.getWindow() == null || mc.getCameraEntity() != mc.player) {
            stop(mc);
            wasDown = false;
            return;
        }
        boolean down = mc.screen == null && c.flKey > 0 && GLFW.glfwGetKey(C.window(mc), c.flKey) == GLFW.GLFW_PRESS, press = down && !wasDown;
        wasDown = down;
        boolean want = c.flToggle ? press != active : down;
        if (want && !active) {
            if (forbidden(mc)) {
                if (press) mc.player.displayClientMessage(Component.translatable("nyx.freelook.forbidden"), true);
                return;
            }
            active = true;
            yaw = mc.player.getYRot();
            pitch = mc.player.getXRot();
            before = mc.options.getCameraType();
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        } else if (!want) stop(mc);
    }

    private static void stop(Minecraft mc) {
        if (!active) return;
        active = false;
        if (before != null && mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK) mc.options.setCameraType(before);
        before = null;
    }
}
