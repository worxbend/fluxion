package io.worxbend.lodeember.core.run;

import io.worxbend.lodeember.core.api.Channel;
import io.worxbend.lodeember.core.api.Marker;
import java.util.List;

/** The objective of one contract type. Ticked only until it is {@link #complete}. */
interface Contract {
    void tick();

    boolean complete();

    String title();

    String task();

    int done();

    int target();

    /** Finer than done of target, for the bar and the warning at 80%. */
    default float progress01() {
        return Math.min(1, done() / (float) target());
    }

    default void spots(List<Spot> out) {}

    default void markers(List<Marker> out) {}

    default Channel channel() {
        return null;
    }

    /** What a job done well pays on top, as a share of the reward. */
    default float bonus() {
        return 0;
    }

    /** Whatever the public view does not show but decides the future. */
    default int hiddenState() {
        return 0;
    }
}
