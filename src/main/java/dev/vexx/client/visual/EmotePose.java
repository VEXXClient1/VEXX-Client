package dev.vexx.client.visual;

/**
 * Arm and head angles for each emote at a moment in time, in the game's model space: pitch swings an arm forward
 * (negative) and up to -PI, roll lifts it sideways (positive for the right arm, negative for the left).
 */
public record EmotePose(float rightPitch, float rightYaw, float rightRoll, float leftPitch, float leftYaw, float leftRoll,
                        float headPitch, float headRoll) {
    public static final String[] NAMES = {"Wave", "Salute", "Cheer", "Clap", "Dab"};

    public static EmotePose at(String name, double t) {
        float s = (float) Math.sin(t * Math.PI * 2);
        return switch (name) {
            case "Salute" -> new EmotePose(-2.15f, -0.75f, 0.15f, 0f, 0f, -0.05f, -0.05f, 0f);
            case "Cheer" -> {
                float hop = (float) Math.abs(Math.sin(t * Math.PI * 1.5));
                yield new EmotePose(-2.7f - 0.3f * hop, 0f, 0.35f - 0.15f * hop, -2.7f - 0.3f * hop, 0f, -0.35f + 0.15f * hop, -0.3f * hop, 0f);
            }
            case "Clap" -> {
                float gap = (float) Math.abs(Math.sin(t * Math.PI * 2.5));
                yield new EmotePose(-1.45f, -0.15f - 0.45f * (1f - gap), 0f, -1.45f, 0.15f + 0.45f * (1f - gap), 0f, 0.1f, 0f);
            }
            case "Dab" -> new EmotePose(-1.7f, -1.0f, 0f, -0.2f, 0f, -2.2f, 0.55f, -0.25f);
            default -> new EmotePose(0f, 0f, 2.55f + 0.35f * s, 0f, 0f, -0.05f, 0f, 0.08f * s);
        };
    }
}
