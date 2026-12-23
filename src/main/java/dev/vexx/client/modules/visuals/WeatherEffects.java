package dev.vexx.client.modules.visuals;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;
import dev.vexx.client.game.GameSnapshot;
import dev.vexx.client.visual.ParticleRequest;
import dev.vexx.client.visual.ParticleSource;
import java.util.List;
import java.util.Random;

/**
 * Falling rain or snow around you, whatever the real weather is. Real Minecraft particles, client side only.
 * Nothing falls while you are under a roof, and particles are only created where the sky is open above them.
 */
@SuppressWarnings("this-escape")
public final class WeatherEffects extends Module implements ParticleSource {
    private final Setting.Mode kind = add(new Setting.Mode("Weather", "What falls.", "Snow", "Snow", "Rain"));
    private final Setting.Num intensity = add(new Setting.Num("Intensity", "How much falls (particles per tick).", 12, 1, 60, 1));
    private final Setting.Num radius = add(new Setting.Num("Radius", "How far around you it falls, in blocks.", 10, 4, 24, 1));
    private final Setting.Num ceiling = add(new Setting.Num("Height", "How high above you it starts, in blocks.", 8, 3, 16, 1));
    private final Setting.Num wind = add(new Setting.Num("Wind", "Sideways drift.", 0.0, -1.0, 1.0, 0.1));

    private final Random rng = new Random(23);

    public WeatherEffects() {
        super("weather_effects", "Weather Effects", "Rain or snow falling around you, whatever the real weather is. Only where the sky is open. Client side only.", Restriction.NONE, Category.VISUALS);
    }

    @Override
    public void emit(GameSnapshot g, List<ParticleRequest> out) {
        if (!g.inWorld()) return;
        boolean snow = kind.get().equals("Snow");
        double r = radius.get(), top = ceiling.get(), w = wind.get() * 0.06;
        int n = intensity.getInt();
        for (int i = 0; i < n; i++) {
            double a = rng.nextDouble() * 6.2832, d = r * Math.sqrt(rng.nextDouble());
            double y = g.playerY() + 1.0 + rng.nextDouble() * top;
            out.add(new ParticleRequest(snow ? ParticleRequest.Kind.SNOWFLAKE : ParticleRequest.Kind.WATER,
                    g.playerX() + Math.cos(a) * d, y, g.playerZ() + Math.sin(a) * d,
                    w, snow ? -0.02 : -0.3, 0, 0xFFFFFFFF, 1f, true));
        }
    }
}
