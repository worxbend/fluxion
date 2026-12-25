package io.worxbend.lodeember.client.audio;

import io.worxbend.lodeember.core.util.Registry;
import java.util.List;

/**
 * What a piece of music is made of, art-audio.md 10.4. Notes are MIDI numbers.
 *
 * @param bpm 72, or 144 where it has to drive
 * @param chords four of them, four bars each: bass note first
 * @param scale notes the motif picks from
 * @param pad how the held chords sound
 * @param voice what plays the motif
 * @param riff fixed motif in steps of an eighth, 0 for a rest; empty to let the seed pick one
 * @param room share of reverb
 * @param drums which hits the drum stem prefers
 */
record Score(String id, double bpm, List<int[]> chords, int[] scale, Pad pad, Voice voice, int[] riff, double room,
        Drums drums) {
    enum Pad { WARM, GLASS, MACHINE, LOW_SAW }

    enum Voice { PLUCK, WOOD, BELL, GLASS, MACHINE, METAL, SAW, HORN }

    enum Drums { SOFT, WOOD, MACHINE, ICE, METAL, WAR }

    static final int BARS = 16;
    static final int BEATS = 4;

    static final Registry<Score> ALL = new Registry<>("music", Score::id);

    private static final int[] DORIAN = {62, 64, 65, 67, 69, 71, 72, 74, 76, 77};
    private static final int[] PHRYGIAN = {62, 63, 65, 67, 69, 70, 72, 74, 75};
    private static final int[] LYDIAN = {62, 64, 66, 68, 69, 73, 74, 76, 78, 81};
    private static final List<int[]> HOME = List.of(new int[] {38, 50, 57, 60, 64}, new int[] {34, 46, 53, 57, 62},
            new int[] {31, 43, 50, 59, 62}, new int[] {33, 45, 52, 57, 60});
    /** D A E F: the four notes that stand for the game. */
    private static final int[] TITLE = {62, 0, 69, 0, 76, 0, 77, 0, 0, 0, 0, 0, 74, 0, 0, 0,
            62, 0, 69, 0, 76, 0, 72, 0, 0, 0, 69, 0, 0, 0, 0, 0};

    static {
        ALL.add(new Score("mus.title", 72, HOME, DORIAN, Pad.WARM, Voice.BELL, TITLE, 0.45, Drums.SOFT));
        ALL.add(new Score("mus.base", 72, List.of(new int[] {41, 53, 57, 60, 64}, new int[] {38, 50, 57, 60, 65},
                new int[] {43, 50, 55, 59, 62}, new int[] {36, 48, 55, 60, 64}), DORIAN, Pad.WARM, Voice.PLUCK, new int[0], 0.25,
                Drums.SOFT));
        ALL.add(new Score("mus.rootloam", 72, HOME, DORIAN, Pad.WARM, Voice.WOOD, new int[0], 0.3, Drums.WOOD));
        ALL.add(new Score("mus.tar_hollows", 72, List.of(new int[] {38, 50, 53, 57, 62}, new int[] {39, 51, 55, 58, 63},
                new int[] {36, 48, 51, 55, 60}, new int[] {38, 50, 53, 57, 62}), PHRYGIAN, Pad.MACHINE, Voice.MACHINE, new int[0],
                0.3, Drums.MACHINE));
        ALL.add(new Score("mus.rimevault", 72, List.of(new int[] {38, 57, 62, 69, 76}, new int[] {40, 56, 64, 71, 76},
                new int[] {45, 57, 64, 73, 76}, new int[] {38, 57, 62, 68, 74}), LYDIAN, Pad.GLASS, Voice.GLASS, new int[0], 0.6,
                Drums.ICE));
        ALL.add(new Score("mus.emberdeep", 72, List.of(new int[] {38, 50, 57, 62, 63}, new int[] {32, 44, 50, 56, 62},
                new int[] {39, 51, 55, 58, 63}, new int[] {32, 44, 51, 56, 60}), PHRYGIAN, Pad.LOW_SAW, Voice.METAL, new int[0],
                0.4, Drums.METAL));
        ALL.add(new Score("mus.boss", 144, List.of(new int[] {38, 50, 57, 62, 63}, new int[] {38, 50, 57, 62, 63},
                new int[] {39, 51, 55, 58, 63}, new int[] {32, 44, 50, 56, 62}), PHRYGIAN, Pad.LOW_SAW, Voice.SAW,
                new int[] {38, 0, 38, 38, 39, 0, 38, 0, 44, 0, 44, 43, 0, 43, 0, 0}, 0.2, Drums.WAR));
        ALL.add(new Score("mus.siege", 144, HOME, DORIAN, Pad.WARM, Voice.HORN, TITLE, 0.4, Drums.WAR));
    }

    double beat() {
        return 60 / bpm;
    }

    double bar() {
        return BEATS * beat();
    }

    double seconds() {
        return BARS * bar();
    }

    int[] chordOfBar(int bar) {
        return chords.get(bar / 4 % chords.size());
    }
}
