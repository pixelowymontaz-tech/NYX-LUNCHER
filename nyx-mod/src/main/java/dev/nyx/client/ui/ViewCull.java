package dev.nyx.client.ui;

import dev.nyx.client.compat.W3;
import net.minecraft.client.Minecraft;
import org.joml.Vector3fc;

/**
 * Tani test „czy byt jest na ekranie” dla efektów 3D (hitboxy, aura, smugi): stożek widzenia kamery
 * z zapasem na sprint i rozmiar bytu. To, czego nie widać, nie jest w ogóle liczone ani wysyłane do GPU.
 */
public final class ViewCull {
    private static double fx, fy, fz, sin, cos;
    private static boolean on;

    private ViewCull() {
    }

    /** Raz na klatkę, przed pętlą po bytach. */
    public static void begin(Minecraft mc) {
        Vector3fc f = W3.forward(mc.gameRenderer.getMainCamera());
        fx = f.x();
        fy = f.y();
        fz = f.z();
        var win = mc.getWindow();
        double aspect = win.getHeight() > 0 ? win.getWidth() / (double) win.getHeight() : 16 / 9.0;
        double halfY = Math.toRadians(Math.min(170, mc.options.fov().get() * 1.2)) / 2;
        double cone = Math.atan(Math.tan(halfY) * Math.sqrt(1 + aspect * aspect)) + 0.12;
        on = cone < Math.toRadians(85);
        sin = Math.sin(cone);
        cos = Math.cos(cone);
    }

    /** Czy kula o promieniu rad wokół punktu (rx, ry, rz) względem kamery może być widoczna. */
    public static boolean visible(double rx, double ry, double rz, double rad) {
        double dot = rx * fx + ry * fy + rz * fz;
        if (dot < -rad) return false;
        if (!on) return true;
        double d2 = rx * rx + ry * ry + rz * rz;
        return Math.sqrt(Math.max(0, d2 - dot * dot)) * cos - dot * sin <= rad;
    }
}
