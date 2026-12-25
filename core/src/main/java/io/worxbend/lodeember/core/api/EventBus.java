package io.worxbend.lodeember.core.api;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Events of one run. Core listeners run at once, in subscription order, on the tick thread. The client takes the
 * backlog with {@link #drain} after each tick. Subscribe while the run is being built, never during a tick.
 */
public final class EventBus {
    /** A headless run nobody drains must not grow forever. */
    private static final int MAX_BACKLOG = 4096;

    private record Listener<T>(Class<T> type, Consumer<? super T> action) {
        void offer(GameEvent e) {
            if (type.isInstance(e)) {
                action.accept(type.cast(e));
            }
        }
    }

    private final List<Listener<?>> listeners = new ArrayList<>();
    private List<GameEvent> backlog = new ArrayList<>();

    public <T extends GameEvent> void on(Class<T> type, Consumer<? super T> action) {
        listeners.add(new Listener<>(type, action));
    }

    public void emit(GameEvent e) {
        if (backlog.size() < MAX_BACKLOG) {
            backlog.add(e);
        }
        for (Listener<?> l : listeners) {
            l.offer(e);
        }
    }

    /** Shorthand for a {@link GameEvent.Cue} at full strength. */
    public void cue(String id, float x, float y) {
        emit(new GameEvent.Cue(id, x, y, 1));
    }

    /** Hands over and forgets everything emitted since the last call. */
    public void drain(Consumer<GameEvent> sink) {
        List<GameEvent> taken = backlog;
        backlog = new ArrayList<>();
        taken.forEach(sink);
    }
}
