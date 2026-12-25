package io.worxbend.lodeember.core.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.Status;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.phys.Body;
import org.junit.jupiter.api.Test;

class StatusSetTest {
    private final Body body = new Body(8, 16);

    private float pass(StatusSet s, float seconds) {
        float damage = 0;
        for (int i = 0; i < Math.round(seconds * 60); i++) {
            damage += s.tick(body, 1 / 60f);
        }
        return damage;
    }

    @Test
    void burningHurtsThenEnds() {
        StatusSet s = new StatusSet(false);
        s.apply(Status.BURNING);
        assertEquals(18, pass(s, 4), 0.3f);
        assertEquals(0, s.bits());
    }

    @Test
    void oilDoublesAndWaterPutsOut() {
        StatusSet s = new StatusSet(false);
        s.apply(Status.OILED | Status.BURNING);
        assertEquals(12, pass(s, 1), 0.3f);
        s.apply(Status.WET);
        assertFalse(s.has(Status.BURNING));
        s.apply(Status.BURNING);
        assertFalse(s.has(Status.BURNING), "too wet to catch fire");
        pass(s, 1.1f);
        s.apply(Status.BURNING);
        assertTrue(s.has(Status.BURNING));
    }

    @Test
    void lavaBurnsOnContact() {
        StatusSet s = new StatusSet(false);
        body.touchLo = 1L << Mat.LAVA;
        assertEquals(46, pass(s, 1), 1f);
        assertTrue(s.has(Status.BURNING));
    }

    @Test
    void onlyEnemiesFreeze() {
        for (boolean enemy : new boolean[] {true, false}) {
            StatusSet s = new StatusSet(enemy);
            body.touchLo = 1L << Mat.CRYO;
            pass(s, 2.1f);
            assertEquals(enemy, s.has(Status.FROZEN));
            assertEquals(enemy ? 0 : 0.65f, s.speed());
        }
    }

    @Test
    void aShortEffectNeitherLastsLongerNorCutsALongOne() {
        StatusSet s = new StatusSet(true);
        s.apply(Status.CHILLED, 1);
        pass(s, 1.1f);
        assertFalse(s.has(Status.CHILLED));
        s.apply(Status.CHILLED);
        s.apply(Status.CHILLED, 1);
        pass(s, 1.5f);
        assertTrue(s.has(Status.CHILLED));
    }
}
