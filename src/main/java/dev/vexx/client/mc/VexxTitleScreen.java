package dev.vexx.client.mc;

import dev.vexx.client.gui.MainMenu;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerWarningScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.input.KeyInput;

/**
 * The VEXX title screen. It extends the vanilla title screen so anything that expects a TitleScreen (including the
 * game's own flow and test tools) still works, but draws and handles everything itself.
 */
public final class VexxTitleScreen extends TitleScreen {
    private final MainMenu menu = new MainMenu();
    private long lastNanos = System.nanoTime();

    public VexxTitleScreen() { super(false); }

    public MainMenu menu() { return menu; }

    @Override protected void init() { /* no vanilla widgets */ }

    private double pointerX() { return client.mouse.getScaledX(client.getWindow()); }
    private double pointerY() { return client.mouse.getScaledY(client.getWindow()); }

    @Override public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - lastNanos) / 1_000_000_000f);
        lastNanos = now;
        menu.setEnabled(MainMenu.Action.MULTIPLAYER, client.isMultiplayerEnabled());
        menu.render(new McRenderer(context), width, height, pointerX(), pointerY(), dt,
                "VEXX Client 1.0.0  |  Minecraft " + net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("minecraft").map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("?"));
    }

    private void perform(MainMenu.Action a) {
        switch (a) {
            case SINGLEPLAYER -> client.setScreen(new SelectWorldScreen(this));
            case MULTIPLAYER -> client.setScreen(client.options.skipMultiplayerWarning ? new MultiplayerScreen(this) : new MultiplayerWarningScreen(this));
            case SETTINGS -> client.setScreen(new OptionsScreen(this, client.options));
            case QUIT -> client.scheduleStop();
            default -> { }
        }
    }

    @Override public boolean mouseClicked(Click click, boolean doubled) {
        if (click.button() == 0) {
            MainMenu.Action a = menu.actionAt(pointerX(), pointerY());
            if (a != MainMenu.Action.NONE) { perform(a); return true; }
        }
        return false;
    }

    @Override public boolean keyPressed(KeyInput input) { return false; }

    @Override public boolean shouldCloseOnEsc() { return false; }
}
