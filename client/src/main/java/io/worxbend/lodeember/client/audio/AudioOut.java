package io.worxbend.lodeember.client.audio;

import com.badlogic.gdx.utils.Disposable;

/** Plays synthesised sound. Unknown ids are ignored. Render thread only. */
public interface AudioOut extends Disposable {
    /** @param pan -1 left to 1 right @param pitch 1 is as rendered */
    void play(String id, float gain, float pan, float pitch);

    /** Keeps a loop sounding; one that is not asked for in a tick fades out. */
    void loop(String id, float gain, float pan, float pitch);

    /** @param track for example {@code mus.rootloam}, null for silence @param intensity 0 pad, 1 motif, 2 pulse, 3 drums */
    void music(String track, int intensity);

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
