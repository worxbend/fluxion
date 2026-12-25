package io.worxbend.lodeember.core.api;

/** The contract in progress. */
public interface MissionView {
    /** For example "Ore Quota: Iron". */
    String title();

    /** What to do now, one short line. */
    String task();

    int done();

    int target();

    default float progress01() {
        return target() == 0 ? 0 : Math.min(1, done() / (float) target());
    }
}
