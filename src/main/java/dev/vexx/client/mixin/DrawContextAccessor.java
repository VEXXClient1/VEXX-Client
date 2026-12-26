package dev.vexx.client.mixin;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.render.state.GuiRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The list of things the GUI will draw this frame, so a batch of quads can be added as one element. */
@Mixin(DrawContext.class)
public interface DrawContextAccessor {
    @Accessor("state") GuiRenderState vexx$state();
}
