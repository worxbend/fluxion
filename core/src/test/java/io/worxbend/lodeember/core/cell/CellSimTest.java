package io.worxbend.lodeember.core.cell;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class CellSimTest {
    private static CellWorld basin() {
        CellWorld w = new CellWorld(256, 256);
        for (int x = 20; x < 236; x++) {
            w.put(x, 200, Mat.STONE);
        }
        for (int y = 100; y < 200; y++) {
            w.put(20, y, Mat.STONE);
            w.put(235, y, Mat.STONE);
        }
        for (int x = 40; x < 80; x++) {
            for (int y = 40; y < 90; y++) {
                w.put(x, y, Mat.WATER);
                w.put(x + 100, y, Mat.SAND);
            }
        }
        return w;
    }

    private static int count(CellWorld w, int mat) {
        int n = 0;
        for (int c : w.cells) {
            if (Cell.mat(c) == mat) {
                n++;
            }
        }
        return n;
    }

    @Test
    void sandAndWaterAreConservedAndGoToSleep() {
        CellWorld w = basin();
        try (CellSim sim = new GridCellSim(w, 5)) {
            int ticks = 0;
            while (w.awakeChunks() > 0 && ticks < 5000) {
                sim.step(SimWindow.all(w), List.of());
                ticks++;
            }
            assertTrue(ticks < 5000, "still awake");
        }
        assertEquals(2000, count(w, Mat.WATER));
        assertEquals(2000, count(w, Mat.SAND));
        assertEquals(Mat.SAND, w.mat(160, 199), "sand sinks to the floor");
        assertEquals(Mat.WATER, w.mat(30, 199), "water spreads to the wall");
    }

    @Test
    void sameSeedSameCells() {
        long[] hash = new long[2];
        for (int run = 0; run < 2; run++) {
            CellWorld w = basin();
            try (CellSim sim = new GridCellSim(w, 5)) {
                for (int i = 0; i < 200; i++) {
                    sim.step(SimWindow.all(w), List.of());
                }
            }
            hash[run] = w.hash();
        }
        assertEquals(hash[0], hash[1]);
    }

    @Test
    void outsideTheWindowNothingMoves() {
        CellWorld w = new CellWorld(256, 128);
        w.put(200, 10, Mat.SAND);
        try (CellSim sim = new GridCellSim(w, 1)) {
            sim.step(new SimWindow(0, 0, 2, 2), List.of());
            assertEquals(Mat.SAND, w.mat(200, 10));
            sim.step(SimWindow.all(w), List.of());
            assertEquals(Mat.AIR, w.mat(200, 10), "picks up where it froze");
        }
    }
}
