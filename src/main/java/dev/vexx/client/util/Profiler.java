package dev.vexx.client.util;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A tiny section profiler for the in-game test. It is off in normal play, where every call is one boolean check.
 * When on, it records how often each named section ran, the time and the memory allocated on this thread inside it,
 * and the slowest single run (which is what shows up as a lag spike).
 */
public final class Profiler {
    public static volatile boolean ON;
    private static final Map<String, Stat> STATS = new HashMap<>();
    private static final com.sun.management.ThreadMXBean THREADS = threadBean();

    private static com.sun.management.ThreadMXBean threadBean() {
        try { return (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean(); } catch (Throwable t) { return null; }
    }

    public static final class Stat {
        public final String name;
        public long calls, nanos, maxNanos, bytes;
        Stat(String name) { this.name = name; }
        public double avgMicros() { return calls == 0 ? 0 : nanos / 1000.0 / calls; }
        public double maxMicros() { return maxNanos / 1000.0; }
        public double bytesPerCall() { return calls == 0 ? 0 : (double) bytes / calls; }
    }

    private Profiler() {}

    /** Returns a start stamp, or 0 when profiling is off. */
    public static long begin() { return ON ? System.nanoTime() : 0L; }

    public static long beginAlloc() { return ON && THREADS != null ? THREADS.getThreadAllocatedBytes(Thread.currentThread().threadId()) : 0L; }

    public static void end(String section, long t0) { end(section, t0, 0L); }

    public static void end(String section, long t0, long alloc0) {
        if (t0 == 0L) return;
        long dt = System.nanoTime() - t0;
        long bytes = alloc0 != 0L && THREADS != null ? THREADS.getThreadAllocatedBytes(Thread.currentThread().threadId()) - alloc0 : 0L;
        synchronized (STATS) {
            Stat s = STATS.computeIfAbsent(section, Stat::new);
            s.calls++;
            s.nanos += dt;
            s.bytes += bytes;
            if (dt > s.maxNanos) s.maxNanos = dt;
        }
    }

    public static void reset() { synchronized (STATS) { STATS.clear(); } }

    /** Sections sorted by total time, slowest first. */
    public static List<Stat> snapshot() {
        synchronized (STATS) {
            List<Stat> out = new ArrayList<>(STATS.values());
            out.sort((a, b) -> Long.compare(b.nanos, a.nanos));
            return out;
        }
    }
}
