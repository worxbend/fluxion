package io.worxbend.lodeember.client.audio;

import io.worxbend.lodeember.core.util.Rng;
import java.util.function.Function;

/**
 * One sound of the table.
 *
 * @param priority who gives way when voices run out: 0 player hurt and warnings, 1 explosions, 2 enemies and weapons,
 *     3 the rest
 * @param variants how many takes to render, for sounds heard often
 * @param peak loudest sample, 0 to 1
 * @param loop runs into its own start
 */
record SoundDef(String id, int priority, int variants, double peak, boolean loop, Function<Synth, Tape> recipe) {
    static final int RATE = 44_100;
    private static final double OVERLAP = 0.12;

    /** Renders one take. The same variant is always the same sound. */
    short[] render(int variant) {
        Tape tape = recipe.apply(new Synth(RATE, Rng.mix(id.hashCode() * 31L + variant)));
        if (loop) {
            return tape.dcBlock().closeLoop(OVERLAP).normalize(peak).toShorts();
        }
        return tape.finish(peak).toShorts();
    }
}
