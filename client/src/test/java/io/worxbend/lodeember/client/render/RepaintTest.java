package io.worxbend.lodeember.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class RepaintTest {
    private static final long FRAME_144 = 1_000_000_000 / 144;

    @Test
    void aFastScreenPaintsOncePerTick() {
        Repaint r = new Repaint();
        int painted = 0;
        long nextTick = 0;
        for (long t = 0; t < 1_000_000_000L; t += FRAME_144) {
            if (t >= nextTick) {
                r.changed();
                nextTick += 1_000_000_000 / 60;
            }
            painted += r.due(t) ? 1 : 0;
        }
        assertEquals(60, painted, 1);
    }

    @Test
    void aMenuRefreshesTenTimesASecond() {
        Repaint r = new Repaint();
        int painted = 0;
        for (long t = 0; t < 1_000_000_000L; t += FRAME_144) {
            painted += r.due(t) ? 1 : 0;
        }
        assertTrue(painted >= 9 && painted <= 11, "painted " + painted);
    }

    @Test
    void whatChangedIsShownAtOnce() {
        Repaint r = new Repaint();
        assertTrue(r.due(5));
        assertFalse(r.due(6));
        r.changed();
        assertTrue(r.due(7));
        assertFalse(r.due(8));
    }
}
