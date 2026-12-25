package io.worxbend.lodeember.core.api;

import java.util.function.Consumer;

/** One expedition as the client drives it. */
public interface Run extends RunView, AutoCloseable {
    /** Advances 1/60 s. Does nothing while paused or after the end. */
    void tick(PlayerInput input);

    /** Queues a decision. Checks run when it is applied; a refusal is reported as a {@link GameEvent.Notice}. */
    void command(Command command);

    /** Takes the events since the last call. */
    void drain(Consumer<GameEvent> sink);

    @Override
    void close();
}
