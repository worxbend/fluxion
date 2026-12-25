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

    public SwarmDirector(RunContext ctx) {}

    @Override
    public void tick() {
        if (mode != Mode.OFF) {
            seconds += RunContext.DT;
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
        float at = seconds % CYCLE;
        return mode == Mode.OFF ? Beat.CALM : at < LULL ? Beat.LULL : at < LULL + BUILD ? Beat.BUILD : Beat.SURGE;
    }

    @Override
    public float untilSurge() {
        float at = seconds % CYCLE;
        return at < LULL + BUILD ? LULL + BUILD - at : 0;
    }

    @Override
    public float minute() {
        return seconds / 60;
    }
}
