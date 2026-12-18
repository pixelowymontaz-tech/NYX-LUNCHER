package dev.nyx.client.ui;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.nyx.client.mixin.PostChainAccessor;
import dev.nyx.client.mixin.PostPassAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Prawdziwy motion blur kamery: każdy piksel jest rozmywany wzdłuż drogi, jaką przebył na ekranie
 * od poprzedniej klatki (z bufora głębi i macierzy kamery). Ręka i HUD zostają ostre.
 * Długość smugi jest liczona względem 60 FPS, więc wygląda tak samo przy każdym FPS.
 */
public final class MotionBlur {
    private static final Identifier ID = Identifier.fromNamespaceAndPath("nyx", "motion_blur");
    public static final int[] SAMPLES = {4, 8, 12};
    private static final ByteBuffer DATA = ByteBuffer.allocateDirect(144).order(ByteOrder.nativeOrder());
    private static PostChain patched;
    private static GpuBuffer uniforms;
    private static boolean failed;

    private static final Matrix4f view = new Matrix4f(), proj = new Matrix4f();
    private static final Matrix4f prevView = new Matrix4f(), prevProj = new Matrix4f();
    /** Robocze macierze (bez nowych obiektów co klatkę). */
    private static final Matrix4f inv = new Matrix4f(), prevVp = new Matrix4f();
    private static Vec3 cam = Vec3.ZERO, prevCam;
    private static boolean captured;
    private static long lastFrame;

    private MotionBlur() {
    }

    /** Macierze bieżącej klatki (wołane na początku rysowania świata). */
    public static void capture(Matrix4f v, Matrix4f p, Vec3 camPos) {
        view.set(v);
        proj.set(p);
        cam = camPos;
        captured = true;
    }

    public static void apply(GraphicsResourceAllocator pool) {
        MenuConfig c = MenuConfig.get();
        Minecraft mc = Minecraft.getInstance();
        long now = System.nanoTime();
        float dt = lastFrame == 0 ? 0 : (now - lastFrame) / 1e9f;
        lastFrame = now;
        if (!c.motionBlur || failed || mc.level == null || !captured) {
            prevCam = null;
            return;
        }
        captured = false;
        try {
            // pierwsza klatka, teleport albo długa przerwa: bez smugi
            if (prevCam == null || cam.distanceToSqr(prevCam) > 16 || dt <= 0 || dt > 0.25f) {
                remember();
                return;
            }
            // kamera stoi – nie ma czego rozmywać, pomijamy cały pełnoekranowy przebieg
            if (cam.distanceToSqr(prevCam) < 1e-10 && view.equals(prevView, 1e-6f) && proj.equals(prevProj, 1e-6f)) {
                remember();
                return;
            }
            PostChain chain = mc.getShaderManager().getPostChain(ID, LevelTargetBundle.MAIN_TARGETS);
            if (chain == null) return;
            if (chain != patched) patch(chain);

            inv.set(proj).mul(view).invert();
            prevVp.set(prevProj).mul(prevView).translate((float) (cam.x - prevCam.x), (float) (cam.y - prevCam.y), (float) (cam.z - prevCam.z));
            // długość smugi jak przy 60 FPS: przy 240 FPS klatka jest 4× krótsza, więc smugę wydłużamy 4×
            float shutter = (0.15f + 1.6f * Math.max(0, Math.min(1, c.mbStrength))) * Math.min(6f, 1f / (dt * 60f));
            int samples = SAMPLES[Math.max(0, Math.min(2, c.mbQuality))];
            DATA.clear();
            inv.get(0, DATA);
            prevVp.get(64, DATA);
            DATA.putFloat(128, shutter);
            DATA.putFloat(132, samples);
            DATA.putFloat(136, 0.12f);
            DATA.putFloat(140, 0);
            RenderSystem.getDevice().createCommandEncoder().writeToBuffer(uniforms.slice(), DATA);
            chain.process(mc.getMainRenderTarget(), pool);
            remember();
        } catch (Exception e) {
            failed = true;
            System.err.println("[Nyx] Motion blur: " + e);
        }
    }

    private static void remember() {
        prevView.set(view);
        prevProj.set(proj);
        prevCam = cam;
    }

    /** Podmień stały bufor „MotionConfig” na nasz zapisywalny. */
    private static void patch(PostChain chain) {
        if (uniforms == null || uniforms.isClosed()) {
            uniforms = RenderSystem.getDevice().createBuffer(() -> "Nyx motion blur", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, 144);
        }
        for (PostPass pass : ((PostChainAccessor) chain).nyx$passes()) {
            var u = ((PostPassAccessor) pass).nyx$uniforms();
            if (u.containsKey("MotionConfig")) {
                GpuBuffer old = u.put("MotionConfig", uniforms);
                if (old != null && old != uniforms) old.close();
            }
        }
        patched = chain;
    }
}
