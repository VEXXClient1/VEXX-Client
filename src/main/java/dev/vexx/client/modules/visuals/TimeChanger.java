package dev.vexx.client.modules.visuals;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.HookDependent;
import dev.vexx.client.core.HookStatus;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.Setting;

/** Shows a fixed time of day on your screen only. The server's real time is not changed. */
@SuppressWarnings("this-escape")
public final class TimeChanger extends Module implements HookDependent {
    public final Setting.Num time = add(new Setting.Num("Time", "Time of day in ticks (0 sunrise, 6000 noon, 12000 sunset, 18000 midnight).", 6000, 0, 24000, 500));

    public TimeChanger() {
        super("time_changer", "Time Changer", "Shows a fixed time of day, client side only.", Restriction.NONE, Category.VISUALS);
    }

    @Override public String hook() { return HookStatus.TIME; }

    /** The time to show, or the real time when the module is off. */
    public long apply(long realTime) { return isEnabled() ? time.getInt() : realTime; }
}
