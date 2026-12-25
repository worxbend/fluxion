package io.worxbend.lodeember.core.gen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Mat;
import org.junit.jupiter.api.Test;

/** The checker itself: a check that never fails would prove nothing. */
class WalkGridTest {
    /** A hall at the top and one at the bottom, joined by a shaft of the given width. */
    private static CellWorld halls(int width) {
        CellWorld w = new CellWorld(256, 512);
        for (int y = 0; y < 512; y++) {
            for (int x = 0; x < 256; x++) {
                boolean hall = x >= 32 && x < 224 && (y >= 32 && y < 72 || y >= 440 && y < 480);
                boolean shaft = Math.abs(x - 128) < width / 2 && y >= 72 && y < 440;
                w.put(x, y, hall || shaft ? Mat.AIR : Mat.STONE);
            }
        }
        return w;
    }

    private static final int TOP_X = 60;

    private static boolean falls(CellWorld w) {
        WalkGrid g = new WalkGrid(w);
        return g.reach(g.node(TOP_X, 60))[g.node(TOP_X, 468)];
    }

    private static boolean climbs(CellWorld w) {
        WalkGrid g = new WalkGrid(w);
        return g.climb(g.openNode(TOP_X, 468), null).gets(g.openNode(TOP_X, 60));
    }

    @Test
    void aNarrowShaftIsClosedAndAWideOneOpen() {
        assertFalse(falls(halls(8)));
        assertTrue(falls(halls(26)));
    }

    @Test
    void aLongClimbNeedsLedges() {
        CellWorld w = halls(40);
        assertFalse(climbs(w), "368 px without a rest");
        for (int y = 170; y < 440; y += 100) {
            for (int x = 108; x < 122; x++) {
                w.put(x, y, Mat.STONE);
            }
        }
        assertTrue(climbs(w));
        assertTrue(falls(w));
    }

    @Test
    void lavaAndAcidAreNoWayThroughButWaterIs() {
        for (int mat : new int[] {Mat.LAVA, Mat.ACID, Mat.WATER}) {
            CellWorld w = halls(30);
            for (int y = 200; y < 230; y++) {
                for (int x = 113; x < 143; x++) {
                    w.put(x, y, mat);
                }
            }
            assertEquals(mat == Mat.WATER, falls(w));
        }
    }
}
