package io.worxbend.lodeember.core.enemy;

import io.worxbend.lodeember.core.api.Director;
import io.worxbend.lodeember.core.api.RunContext;

/** Placeholder: runs the clock and the beats but spawns nothing. To be written by the enemy workstream. */
public final class SwarmDirector implements Director {
    private static final float LULL = 35;
    private static final float BUILD = 30;
    private static final float CYCLE = 90;

    private Mode mode = Mode.OFF;
    private float seconds;
    private float cycle;

    public SwarmDirector(RunContext ctx) {}

    @Override
    public void tick() {
        // The threat clock always runs, but the cycle waits while a mode holds one beat.
        if (mode != Mode.OFF) {
            seconds += RunContext.DT;
        }
        if (mode == Mode.CYCLE) {
            cycle += RunContext.DT;
        }
    }

    @Override
    public void mode(Mode next) {
        mode = next;
    }

    @Override
    public void noise(int points) {}

    @Override
    public Beat beat() {
        float at = cycle % CYCLE;
        if (mode != Mode.CYCLE) {
            return mode == Mode.OFF ? Beat.CALM : mode == Mode.FLIGHT ? Beat.BUILD : Beat.SURGE;
        }
        return at < LULL ? Beat.LULL : at < LULL + BUILD ? Beat.BUILD : Beat.SURGE;
    }

    @Override
    public float untilSurge() {
        float at = cycle % CYCLE;
        return mode == Mode.CYCLE && at < LULL + BUILD ? LULL + BUILD - at : 0;
    }

    @Override
    public float minute() {
        return seconds / 60;
    }
}
