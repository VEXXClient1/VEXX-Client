package dev.vexx.client.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/** Minimal typed event bus. A failing listener is logged and never stops the others. */
public final class EventBus {
    private static final System.Logger LOG = System.getLogger("VexxClient");
    private final Map<Class<?>, List<Consumer<Object>>> listeners = new ConcurrentHashMap<>();

    /** Registers a listener and returns a handle that removes it. */
    @SuppressWarnings("unchecked")
    public <T> Runnable register(Class<T> type, Consumer<? super T> listener) {
        Consumer<Object> wrapped = (Consumer<Object>) (Consumer<?>) listener;
        listeners.computeIfAbsent(type, k -> new CopyOnWriteArrayList<>()).add(wrapped);
        return () -> {
            List<Consumer<Object>> list = listeners.get(type);
            if (list != null) list.remove(wrapped);
        };
    }

    public void post(Object event) {
        List<Consumer<Object>> list = listeners.get(event.getClass());
        if (list == null) return;
        for (Consumer<Object> l : new ArrayList<>(list)) {
            try {
                l.accept(event);
            } catch (RuntimeException ex) {
                LOG.log(System.Logger.Level.ERROR, "Listener failed for " + event.getClass().getSimpleName(), ex);
            }
        }
    }
}
