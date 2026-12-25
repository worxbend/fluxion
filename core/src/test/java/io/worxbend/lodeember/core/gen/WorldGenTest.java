package io.worxbend.lodeember.core.gen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Mat;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;

@ResourceLock("big-world")
class WorldGenTest {
    private static WorldGen.Result make(long seed) {
        return new LayeredWorldGen().generate(RunSpec.first(seed), _ -> {});
    }

    @Test
    void sameSpecSameWorld() {
        long first = make(7).world().hash();
        assertEquals(first, make(7).world().hash());
        assertTrue(first != make(8).world().hash());
    }

    @Test
    void baseShaftAndGatesAreWhereTheLayoutSays() {
        WorldGen.Result made = make(11);
        CellWorld w = made.world();
        Layout l = made.layout();
        for (int x = l.baseX() - 210; x < l.baseX() + 210; x++) {
            assertEquals(Mat.BEDROCK, w.mat(x, l.groundY()));
            assertEquals(Mat.AIR, w.mat(x, l.groundY() - 1));
        }
        assertTrue(!l.inBase(l.shaftX(), l.groundY()), "the shaft opens beside the base");
        assertEquals(Mat.AIR, w.mat(l.shaftX(), l.groundY() + 60));
        assertEquals(8, l.places(Place.Type.GATE).size());
        for (Place g : l.places(Place.Type.GATE)) {
            assertEquals(Mat.BEDROCK, w.mat(g.x(), g.y()), g.ref());
            assertEquals(Mat.AIR, w.mat(g.x(), g.y() - 1), g.ref());
            assertEquals(g.tier(), l.tierAt(g.x(), g.y()), g.ref());
        }
        assertEquals(0, w.awakeChunks(), "a new world is at rest");
    }
}
