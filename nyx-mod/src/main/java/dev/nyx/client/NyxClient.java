package dev.nyx.client;

import dev.nyx.client.compat.C;
import dev.nyx.client.ui.NyxHud;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

/** Nyx Client – menu główne i HUD z wyspą. */
public class NyxClient implements ClientModInitializer {
    private static boolean rshift, worldOpened, panelOpened;
    private static int waitTicks;
    private static boolean cmdSent;

    @Override
    public void onInitializeClient() {
        //#if MC >= 12111
        // skrzydła: własna warstwa gracza (nie zależy od warstwy peleryny)
        net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, ctx) -> {
            if (renderer instanceof net.minecraft.client.renderer.entity.player.AvatarRenderer<?> avatar) {
                @SuppressWarnings("unchecked")
                var parent = (net.minecraft.client.renderer.entity.RenderLayerParent<net.minecraft.client.renderer.entity.state.AvatarRenderState,
                        net.minecraft.client.model.player.PlayerModel>) (Object) avatar;
                helper.register(new dev.nyx.client.ui.WingsLayer(parent));
            }
        });
        //#endif
        // kosmetyki 3D (czapki, okulary, buty…): osobna warstwa gracza
        net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, ctx) -> {
            //#if MC >= 12111
            if (renderer instanceof net.minecraft.client.renderer.entity.player.AvatarRenderer<?> avatar) {
                @SuppressWarnings("unchecked")
                var parent = (net.minecraft.client.renderer.entity.RenderLayerParent<net.minecraft.client.renderer.entity.state.AvatarRenderState,
                        net.minecraft.client.model.player.PlayerModel>) (Object) avatar;
                helper.register(new dev.nyx.client.ui.GearLayer(parent));
            }
            //#else
            //$$ if (renderer instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer p) helper.register(new dev.nyx.client.ui.GearLayer(p));
            //#endif
        });
        ClientTickEvents.END_CLIENT_TICK.register(NyxHud::tick);
        ClientTickEvents.END_CLIENT_TICK.register(dev.nyx.client.ui.Perf::tick);
        ClientTickEvents.END_CLIENT_TICK.register(mc -> dev.nyx.client.ui.Lyrics.update());
        ClientTickEvents.END_CLIENT_TICK.register(dev.nyx.client.ui.Modules::tick);
        ClientTickEvents.END_CLIENT_TICK.register(dev.nyx.client.ui.Cosmetics::tick);
        dev.nyx.client.ui.LockItems.register();
        ClientTickEvents.END_CLIENT_TICK.register(dev.nyx.client.ui.ReplayGuard::tick);
        ClientTickEvents.END_CLIENT_TICK.register(dev.nyx.client.ui.LowHp::tick);
        ClientTickEvents.END_CLIENT_TICK.register(mc -> dev.nyx.client.ui.NyxCapes.tick());
        //#if MC >= 12111
        dev.nyx.client.ui.Aura.register();
        //#endif
        dev.nyx.client.ui.Hearts.register();
        dev.nyx.client.ui.Atmo.register();
        dev.nyx.client.ui.JumpCircles.register();
        dev.nyx.client.ui.Bubble.register();
        ClientTickEvents.END_CLIENT_TICK.register(mc -> dev.nyx.client.ui.FreeLook.update());
        dev.nyx.client.ui.AtmoPass.register();
        //#if MC >= 12111
        dev.nyx.client.ui.HitFx.register();
        dev.nyx.client.ui.Trails.register();
        dev.nyx.client.ui.Hitboxes.register();
        dev.nyx.client.ui.WetPass.register();
        dev.nyx.client.ui.Lyrics3D.register();
        //#endif
        // test: -Dnyx.world=<folder świata> otwiera świat po starcie
        String world = System.getProperty("nyx.world");
        if (world != null) {
            ClientTickEvents.END_CLIENT_TICK.register(mc -> {
                if (!worldOpened && mc.level == null && mc.getOverlay() == null && mc.screen != null && ++waitTicks > 60) {
                    worldOpened = true;
                    mc.createWorldOpenFlows().openWorld(world, () -> {});
                }
                if (worldOpened && mc.level != null && mc.getConnection() != null && System.getProperty("nyx.cmd") != null && !cmdSent) {
                    cmdSent = true;
                    for (String cmd : System.getProperty("nyx.cmd").split(";")) mc.getConnection().sendCommand(cmd.replace('_', ' '));
                }
                if (worldOpened && mc.player != null && System.getProperty("nyx.spin") != null) {
                    mc.player.setYRot(mc.player.getYRot() + Float.parseFloat(System.getProperty("nyx.spin")));
                    if (System.getProperty("nyx.pitch") != null) mc.player.setXRot(Float.parseFloat(System.getProperty("nyx.pitch")));
                }
                if (worldOpened && mc.level != null && System.getProperty("nyx.thirdPerson") != null && mc.options.getCameraType().isFirstPerson()) {
                    mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
                }
                if (worldOpened && mc.level != null && System.getProperty("nyx.panelTab") != null && !panelOpened && ++waitTicks > 220) {
                    panelOpened = true;
                    dev.nyx.client.ui.NyxPanel.lastTab(Integer.parseInt(System.getProperty("nyx.panelTab")));
                    mc.setScreen(System.getProperty("nyx.hudEditor") != null ? new dev.nyx.client.ui.HudEditor(null)
                            : new dev.nyx.client.ui.NyxPanel(null));
                }
            });
        }
        // prawy Shift w grze → menu Nyx
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            boolean down = mc.getWindow() != null
                    && org.lwjgl.glfw.GLFW.glfwGetKey(C.window(mc), org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_SHIFT) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
            if (down && !rshift && mc.screen == null && mc.player != null) {
                mc.setScreen(new dev.nyx.client.ui.NyxPanel(null));
            }
            rshift = down;
        });
        ClientLifecycleEvents.CLIENT_STARTED.register(mc -> {
            dev.nyx.client.ui.Wallpapers.loadAsync();
            dev.nyx.client.ui.NyxCapes.ensure();
            dev.nyx.client.ui.NowPlaying.start();
        });
        C.hud("island", NyxHud::render);
    }
}
