package io.worxbend.lodeember.client.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class MixerTest {
    private static final int BAR = 22_050;

    /** Each stem is a constant, so that the output shows which ones are open. */
    private static Mixer.Track steps() {
        short[][] stems = new short[Composer.STEMS][BAR * 4];
        for (int s = 0; s < stems.length; s++) {
            Arrays.fill(stems[s], (short) (2000 << s));
        }
        return new Mixer.Track("test", stems, BAR);
    }

    private static short[] seconds(Mixer m, double seconds) {
        short[] out = new short[(int) (seconds * 44_100) / 2 * 2];
        m.fill(out);
        return out;
    }

    @Test
    void layersOpenOnTheBarLineOnly() {
        Mixer m = new Mixer();
        m.play(steps());
        seconds(m, 3.5);
        m.intensity(1);
        short[] rest = seconds(m, 0.49);
        assertEquals(2000, rest[rest.length - 1], 40, "still the old bar");
        assertEquals(6000, seconds(m, 1.2)[(int) (1.15 * 44_100)], 60, "one bar later the second layer is in");
        m.intensity(0);
        seconds(m, 2);
        assertTrue(seconds(m, 0.1)[0] > 2500, "going out takes four bars");
        assertEquals(2000, seconds(m, 4)[(int) (3.9 * 44_100)], 40);
    }

    @Test
    void afterASurgeOnlyThePadIsLeftForTwoBars() {
        Mixer m = new Mixer();
        m.intensity(3);
        m.play(steps());
        seconds(m, 4.5);
        m.calm();
        short[] out = seconds(m, 4);
        assertEquals(2000, out[(int) (1.7 * 44_100)], 60);
        assertTrue(out[(int) (3.9 * 44_100)] > 20_000, "then the drums are back, got " + out[(int) (3.9 * 44_100)]);
    }

    @Test
    void neverClipsAndChangesPiecesWithoutAStep() {
        short[][] loud = new short[Composer.STEMS][BAR];
        for (int i = 0; i < BAR; i++) {
            for (short[] stem : loud) {
                stem[i] = (short) (30_000 * Math.sin(i * 2 * Math.PI * 100 / BAR));
            }
        }
        Mixer m = new Mixer();
        m.intensity(3);
        m.play(new Mixer.Track("a", loud, BAR));
        seconds(m, 3);
        m.play(new Mixer.Track("b", loud, BAR));
        short last = 0;
        for (short x : seconds(m, 3)) {
            assertTrue(Math.abs(x) < 32_000);
            assertTrue(Math.abs(x - last) < 6000, "step from " + last + " to " + x);
            last = x;
        }
        m.play(null);
        seconds(m, 3);
        assertEquals(0, seconds(m, 0.1)[0]);
    }

    @Test
    void ducksForLoudThingsAndComesBack() {
        Mixer m = new Mixer();
        m.play(steps());
        seconds(m, 3);
        m.duck();
        assertTrue(seconds(m, 0.4)[(int) (0.35 * 44_100)] < 1300);
        assertEquals(2000, seconds(m, 1.5)[(int) (1.4 * 44_100)], 40);
    }

    @Test
    void aCrowdKeepsTheImportantVoices() {
        VoicePool pool = new VoicePool();
        List<String> stopped = new ArrayList<>();
        for (int i = 0; i < VoicePool.MAX; i++) {
            String id = "rest" + i / 2;
            assertTrue(pool.admit(id, 3, i * 3L));
            pool.add(new VoicePool.Voice(id, 3, i * 3L, 1000, () -> stopped.add(id)));
        }
        assertTrue(pool.admit("hurt", 0, 100));
        assertEquals(List.of("rest0"), stopped, "the oldest of the least important goes");
        pool.add(new VoicePool.Voice("hurt", 0, 100, 1000, () -> stopped.add("hurt")));
        assertFalse(pool.admit("hurt", 0, 101), "too soon after the last one");
        assertTrue(pool.admit("hurt", 0, 105));
        assertTrue(pool.admit("late", 3, 2000), "finished voices make room");
        assertEquals(0, pool.size());
    }

    @Test
    void threeOfAKindAtMost() {
        VoicePool pool = new VoicePool();
        List<Long> stopped = new ArrayList<>();
        for (long t = 0; t < 50; t += 10) {
            assertTrue(pool.admit("shot", 2, t));
            long started = t;
            pool.add(new VoicePool.Voice("shot", 2, t, 1000, () -> stopped.add(started)));
        }
        assertEquals(List.of(0L, 10L), stopped);
        assertEquals(3, pool.size());
    }
}
