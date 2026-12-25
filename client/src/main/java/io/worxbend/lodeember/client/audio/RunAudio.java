package io.worxbend.lodeember.client.audio;

import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.RunView;

/** Turns what happens in a run into sound. Baseline: plays the cues, placed by distance from the player. */
public final class RunAudio {
    private static final float EARSHOT = 420;

    private final AudioOut out;

    public RunAudio(AudioOut out) {
        this.out = out;
    }

    public void event(GameEvent event, RunView run) {
        if (event instanceof GameEvent.Cue cue && cue.id().startsWith("sfx.")) {
            float dx = cue.x() - run.player().body().centerX();
            float dy = cue.y() - run.player().body().centerY();
            float d = (float) Math.sqrt(dx * dx + dy * dy);
            if (d < EARSHOT) {
                out.play(cue.id(), cue.strength() / (1 + d * d / 14400), Math.clamp(dx / 240, -1, 1), 1);
            }
        }
    }

    /** Loops and music, once per tick. */
    public void tick(RunView run) {}
}
