package dev.vexx.client.util;

/**
 * Frame-rate independent exponential smoothing toward a target. Used for every GUI animation and for
 * visual transitions, so motion looks the same at 30 and 240 FPS.
 */
public final class Smooth {
    private float value;
    private float target;

    public Smooth(float initial) {
        this.value = initial;
        this.target = initial;
    }

    public void setTarget(float t) { this.target = t; }
    public float target() { return target; }
    public float get() { return value; }
    public void snap(float v) { this.value = v; this.target = v; }

    /** @param dt seconds since last update; @param speed higher is snappier (10 to 20 feels good for UI) */
    public void update(float dt, float speed) {
        float k = 1f - (float) Math.exp(-speed * Math.max(0f, dt));
        value += (target - value) * k;
        if (Math.abs(target - value) < 0.0005f) value = target;
    }

    /** Smooth colour version. Channels are kept as floats so tiny steps never stall on integer rounding. */
    public static final class Colour {
        private final float[] ch = new float[4]; // a, r, g, b
        private int current;

        public Colour(int initial) {
            set(initial);
        }

        private void set(int c) {
            ch[0] = ColorUtil.a(c);
            ch[1] = ColorUtil.r(c);
            ch[2] = ColorUtil.g(c);
            ch[3] = ColorUtil.b(c);
            current = c;
        }

        public int get() { return current; }

        public int update(float dt, float speed, int target) {
            float k = 1f - (float) Math.exp(-speed * Math.max(0f, dt));
            float[] t = {ColorUtil.a(target), ColorUtil.r(target), ColorUtil.g(target), ColorUtil.b(target)};
            float worst = 0f;
            for (int i = 0; i < 4; i++) {
                ch[i] += (t[i] - ch[i]) * k;
                worst = Math.max(worst, Math.abs(t[i] - ch[i]));
            }
            if (worst < 0.5f) {
                set(target);
            } else {
                current = ColorUtil.argb(Math.round(ch[0]), Math.round(ch[1]), Math.round(ch[2]), Math.round(ch[3]));
            }
            return current;
        }
    }
}
