package dev.nyx.client.mixin;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.renderer.RenderPipelines;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Dostęp do wspólnego fragmentu (macierze + mgła) – potrzebny do własnego, addytywnego pipeline'u cząsteczek. */
@Mixin(RenderPipelines.class)
public interface RenderPipelinesAccessor {
    @Accessor("MATRICES_FOG_SNIPPET")
    static RenderPipeline.Snippet nyx$matricesFog() {
        throw new AssertionError();
    }
}
