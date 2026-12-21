package dev.vexx.client.mc;

// NOT COMPILED here. Names and descriptors were checked against the Yarn 1.21.11 mappings (tools/yarn_check.py, tools/mixin_check.py).

import dev.vexx.client.gui.ClickGui;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;

/** The screen that shows the Vexx click GUI. All behaviour lives in {@link ClickGui}. */
public final class VexxScreen extends Screen {
    private final ClickGui gui;
    private long lastNanos = System.nanoTime();

    public VexxScreen(ClickGui gui) {
        super(Text.literal("VEXX Client"));
        this.gui = gui;
    }

    @Override public boolean shouldPause() { return false; }

    @Override public boolean shouldCloseOnEsc() { return false; }

    @Override public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - lastNanos) / 1_000_000_000f);
        lastNanos = now;
        long pt = dev.vexx.client.util.Profiler.begin(), pa = pt != 0L ? dev.vexx.client.util.Profiler.beginAlloc() : 0L;
        gui.render(new McRenderer(context), width, height, mouseX, mouseY, dt);
        dev.vexx.client.util.Profiler.end("menu frame (open)", pt, pa);
    }

    // The click event's own x and y have no stable Yarn names, so the pointer comes from the mouse, in GUI units.
    private double pointerX() { return client.mouse.getScaledX(client.getWindow()); }
    private double pointerY() { return client.mouse.getScaledY(client.getWindow()); }

    @Override public boolean mouseClicked(Click click, boolean doubled) {
        return gui.mouseClicked(pointerX(), pointerY(), click.button()) || super.mouseClicked(click, doubled);
    }

    @Override public boolean mouseDragged(Click click, double offsetX, double offsetY) {
        gui.mouseDragged(pointerX(), pointerY());
        return true;
    }

    @Override public boolean mouseReleased(Click click) {
        gui.mouseReleased();
        return true;
    }

    @Override public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        return gui.mouseScrolled(mouseX, mouseY, vertical);
    }

    @Override public boolean keyPressed(KeyInput input) {
        if (input.getKeycode() == ClickGui.OPEN_KEY && !gui.isTyping()) {
            close();
            return true;
        }
        boolean used = gui.keyPressed(input.getKeycode());
        if (!gui.isOpen()) close();
        return used || super.keyPressed(input);
    }

    @Override public boolean charTyped(CharInput input) {
        String typed = input.asString();
        if (!typed.isEmpty() && input.isValidChar()) gui.charTyped(typed.charAt(0));
        return true;
    }

    @Override public void close() {
        gui.setOpen(false);
        VexxClient.saveConfig();
        super.close();
    }
}
