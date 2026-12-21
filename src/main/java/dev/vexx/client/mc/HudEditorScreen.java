package dev.vexx.client.mc;

// NOT COMPILED here. Names and descriptors were checked against the Yarn 1.21.11 mappings (tools/yarn_check.py, tools/mixin_check.py).

import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.modules.ModuleRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;

/** Drag HUD elements around. Enabled elements only; turn more on in the click GUI first. */
public final class HudEditorScreen extends Screen {
    private final ModuleRegistry registry;

    public HudEditorScreen(ModuleRegistry registry) {
        super(Text.literal("Vexx HUD editor"));
        this.registry = registry;
    }

    @Override public boolean shouldPause() { return false; }

    @Override public boolean shouldCloseOnEsc() { return false; }

    @Override public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        McRenderer r = new McRenderer(context);
        GameSnapshot g = McGameView.snapshot(MinecraftClient.getInstance(), delta, false, false);
        context.fill(0, 0, width, height, 0x66000000);
        registry.hud.render(r, g, width, height, true);
        String hint = "Drag to move  |  Arrow keys nudge (Shift = bigger)  |  R resets the selected element, Shift+R resets all  |  Esc closes";
        float hs = Math.min(1f, width / 700f), hw = r.textWidth(hint, hs) + 20f * hs, hh = r.lineHeight(hs) + 10f * hs;
        float hx = (width - hw) / 2f, hy = height * 0.78f;
        r.fillRoundRect(hx, hy, hw, hh, 6f * hs, 0xE00D0D11);
        r.strokeRoundRect(hx, hy, hw, hh, 6f * hs, 1f, 0xAAB8B8C0);
        r.drawText(hint, hx + 10f * hs, hy + 5f * hs, 0xFFEDEBF5, hs);
        var sel = registry.hud.selected();
        if (sel != null) {
            String info = sel.name + "   X " + String.format("%.1f", sel.posX.get()) + "%   Y " + String.format("%.1f", sel.posY.get()) + "%";
            float iw = r.textWidth(info, hs) + 20f * hs;
            r.fillRoundRect((width - iw) / 2f, hy - hh - 4f * hs, iw, hh, 6f * hs, 0xE00D0D11);
            r.drawText(info, (width - iw) / 2f + 10f * hs, hy - hh - 4f * hs + 5f * hs, 0xFFB8B8C0, hs);
        }
    }

    // The click event's own x and y have no stable Yarn names, so the pointer comes from the mouse, in GUI units.
    private double pointerX() { return client.mouse.getScaledX(client.getWindow()); }
    private double pointerY() { return client.mouse.getScaledY(client.getWindow()); }

    @Override public boolean mouseClicked(Click click, boolean doubled) {
        return click.button() == 0 && registry.hud.mousePressed((float) pointerX(), (float) pointerY());
    }

    @Override public boolean mouseDragged(Click click, double offsetX, double offsetY) {
        registry.hud.mouseDragged((float) pointerX(), (float) pointerY(), width, height);
        return true;
    }

    @Override public boolean mouseReleased(Click click) {
        registry.hud.mouseReleased();
        return true;
    }

    @Override public boolean keyPressed(KeyInput input) {
        if (input.isEscape()) {
            close();
            return true;
        }
        double step = input.hasShift() ? 2.0 : 0.5;
        switch (input.getKeycode()) {
            case 263: return registry.hud.nudge(-step, 0);
            case 262: return registry.hud.nudge(step, 0);
            case 265: return registry.hud.nudge(0, -step);
            case 264: return registry.hud.nudge(0, step);
            case 82: // R
                if (input.hasShift()) { registry.hud.resetAll(); return true; }
                return registry.hud.resetSelected();
            default: return super.keyPressed(input);
        }
    }

    @Override public void close() {
        VexxClient.saveConfig();
        super.close();
    }
}
