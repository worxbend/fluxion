package io.worxbend.lodeember.core.api;

/** The contract in progress. */
public interface MissionView {
    /** For example "Ore Quota: Iron". */
    String title();

    /** What to do now, one short line. */
    String task();

    /** Units of the side job brought together so far, never more than it asks for; 0 without one. */
    default int sideDone() {
        return 0;
    }

    int done();

    int target();

    default float progress01() {
        return target() == 0 ? 0 : Math.min(1, done() / (float) target());
    }
}
