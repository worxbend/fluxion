package io.worxbend.lodeember.client.audio;

import com.badlogic.gdx.utils.Disposable;

/** Plays synthesised sound. Unknown ids are ignored. Render thread only. */
public interface AudioOut extends Disposable {
    /** @param pan -1 left to 1 right @param pitch 1 is as rendered */
    void play(String id, float gain, float pan, float pitch);

    /** A sound of the interface: in the middle, never varied. */
    default void ui(String id) {
        play(id, 1, 0, 1);
    }

    /** Keeps a loop sounding; one that is not asked for in a tick fades out. */
    void loop(String id, float gain, float pan, float pitch);

    /** @param track for example {@code mus.rootloam}, null for silence @param intensity 0 pad, 1 motif, 2 pulse, 3 drums */
    void music(String track, int intensity);

    /** Picks the motifs of the music made from now on: the same seed plays the same music. */
    default void seed(long seed) {}

    /** The bed of noise of a biome, for example {@code biome.rimevault}, null for none. */
    default void ambience(String biome) {}

    /** Everything but the pad falls silent for two bars. */
    default void calm() {}

    /** Lowers the music for a moment, to make room for something loud. */
    default void duck() {}

    /** Head under liquid: dull music, quieter effects. */
    default void muffle(boolean on) {}

    /** Once per tick: fades, ducking and music layers. */
    void tick();

    @Override
    default void dispose() {}

    /** For captures and tests. */
    static AudioOut silent() {
        return new AudioOut() {
            @Override
            public void play(String id, float gain, float pan, float pitch) {}

            @Override
            public void loop(String id, float gain, float pan, float pitch) {}

            @Override
            public void music(String track, int intensity) {}

            @Override
            public void tick() {}
        };
    }
}
