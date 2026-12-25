package io.worxbend.lodeember.client.audio;

/** Lets tests of other packages ask what can be heard. */
public final class KnownSounds {
    private KnownSounds() {}

    public static boolean has(String id) {
        return SoundTable.ALL.has(id);
    }
}
