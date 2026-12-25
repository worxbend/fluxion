package io.worxbend.lodeember.core.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class RngTest {
    @Test
    void streamsRepeatAndDiffer() {
        assertEquals(Rng.of(5, "a").next(), Rng.of(5, "a").next());
        assertTrue(Rng.of(5, "a").next() != Rng.of(5, "b").next());
        assertTrue(Rng.of(5, "a").next() != Rng.of(6, "a").next());
    }

    @Test
    void rangesStayInBounds() {
        Rng r = new Rng(1);
        boolean[] seen = new boolean[6];
        for (int i = 0; i < 1000; i++) {
            seen[r.between(2, 5)] = true;
            float u = r.unit();
            assertTrue(u >= 0 && u < 1);
        }
        assertTrue(!seen[1] && seen[2] && seen[5]);
    }
}
