package io.worxbend.lodeember.core.api;

/** Decides what spawns, where and when. */
public interface Director extends DirectorView {
    /** OFF spawns nothing; FLIGHT is the climb from the tide; SIEGE attacks the base. */
    enum Mode { OFF, CYCLE, FLIGHT, SIEGE }

    void tick();

    void mode(Mode mode);

    /** Loud acts bring points of the next lull forward. */
    void noise(int points);
}
