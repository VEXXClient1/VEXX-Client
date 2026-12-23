package dev.vexx.client.visual;

/** One particle a cosmetic module wants in the world. The game layer turns it into a real Minecraft particle. */
public record ParticleRequest(Kind kind, double x, double y, double z, double vx, double vy, double vz,
                              int color, float scale, boolean needsSky) {
    public enum Kind { DUST, END_ROD, SNOWFLAKE, WATER, ENCHANT }
}
