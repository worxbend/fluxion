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

    /**
     * The siege in three acts: 1 comes from one side, 2 brings the heavy ones of the contract's layer, 3 is everyone.
     * Call it after {@link #mode} and whenever the act changes; without it a siege is the same from start to end.
     *
     * @param side -1 or 1, where the first act comes from
     */
    void act(int act, int side);

    /** The attacks of a siege get harder with every shift stayed after it, counted from 1. */
    default void overtime(int shift) {}

    /** Loud acts bring points of the next lull forward. */
    void noise(int points);
}
