package dev.nyx.client.ui;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/** Item w ręce: rozmiar, pozycja i styl machania (np. tylko góra–dół) dla mieczy i narzędzi. */
public final class ViewModel {
    private ViewModel() {
    }

    /** Miecze, siekiery, kilofy, łopaty, motyki, trójzęby… */
    public static boolean tool(ItemStack s) {
        //#if MC >= 12111
        return s != null && !s.isEmpty() && (s.has(DataComponents.TOOL) || s.has(DataComponents.WEAPON));
        //#else
        //$$ return s != null && !s.isEmpty() && (s.has(DataComponents.TOOL) || s.is(net.minecraft.tags.ItemTags.SWORDS));
        //#endif
    }

    /** Czy machanie tego itemu ma iść po naszemu. */
    public static boolean customSwing(ItemStack s) {
        MenuConfig c = MenuConfig.get();
        return c.vm && (c.vmSwing != 0 || Math.abs(c.vmSwingAmount - 1) > 0.01f) && (!c.vmToolsOnly || tool(s));
    }

    /** Rozmiar i przesunięcie itemu tuż przed narysowaniem. */
    public static void apply(PoseStack ps, InteractionHand hand, ItemStack s) {
        MenuConfig c = MenuConfig.get();
        if (!c.vm || s == null || s.isEmpty()) return;
        float side = hand == InteractionHand.MAIN_HAND ? 1 : -1;
        ps.translate(c.vmX * side, c.vmY, c.vmZ);
        float sc = c.vmScale;
        ps.scale(sc, sc, sc);
    }

    /** Machanie: 0 jak w grze, 1 tylko góra–dół, 2 płynne, 3 brak; k = siła ruchu. */
    public static void swing(float p, PoseStack ps, int side) {
        MenuConfig c = MenuConfig.get();
        float k = c.vmSwingAmount;
        switch (c.vmSwing) {
            case 1 -> {
                float g = (float) Math.sin(Math.sqrt(p) * Math.PI);
                ps.translate(0, -0.32f * g * k, -0.04f * g * k);
                ps.mulPose(Axis.YP.rotationDegrees(side * 45f));
                ps.mulPose(Axis.XP.rotationDegrees(-12f * g * k));
                ps.mulPose(Axis.YP.rotationDegrees(side * -45f));
            }
            case 3 -> {
            }
            default -> {
                if (c.vmSwing == 2) {
                    p = p * p * (3 - 2 * p);
                    k *= 0.6f;
                }
                float sq = (float) Math.sqrt(p);
                ps.translate(side * -0.4f * (float) Math.sin(sq * Math.PI) * k, 0.2f * (float) Math.sin(sq * Math.PI * 2) * k,
                        -0.2f * (float) Math.sin(p * Math.PI) * k);
                float f = (float) Math.sin(p * p * Math.PI), g = (float) Math.sin(sq * Math.PI);
                ps.mulPose(Axis.YP.rotationDegrees(side * (45f + f * -20f * k)));
                ps.mulPose(Axis.ZP.rotationDegrees(side * g * -20f * k));
                ps.mulPose(Axis.XP.rotationDegrees(g * -80f * k));
                ps.mulPose(Axis.YP.rotationDegrees(side * -45f));
            }
        }
    }
}
