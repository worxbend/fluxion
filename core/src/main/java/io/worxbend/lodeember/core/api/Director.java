package io.worxbend.lodeember.core.api;

/** Decides what spawns, where and when. */
public interface Director extends DirectorView {
    /**
     * OFF spawns nothing and stops the threat clock. CYCLE is the normal lull, build and surge. SURGE holds the surge
     * beat while it is set, for a boiler that has to be defended; the cycle goes on from where it was. FLIGHT is the
     * climb from the tide. SIEGE attacks the base.
     */
    enum Mode { OFF, CYCLE, SURGE, FLIGHT, SIEGE }

    void tick();

    void mode(Mode mode);

    /** Loud acts bring points of the next lull forward. */
    void noise(int points);
}
