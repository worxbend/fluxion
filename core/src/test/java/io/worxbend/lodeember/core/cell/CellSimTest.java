package io.worxbend.lodeember.core.cell;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Movement, sleeping, scheduling and repeatability. Reactions have their own test. */
class CellSimTest {
    private static Box basin(long seed) {
        Box b = new Box(256, 256, seed);
        b.fill(20, 200, 236, 201, Mat.STONE).fill(20, 100, 21, 200, Mat.STONE).fill(235, 100, 236, 200, Mat.STONE);
        return b.fill(40, 40, 80, 90, Mat.WATER).fill(140, 40, 180, 90, Mat.SAND);
    }

    @Test
    void sandAndWaterAreConservedAndGoToSleep() {
        try (Box b = basin(5)) {
            int ticks = b.settle(3000);
            assertTrue(ticks < 3000, "still awake");
            assertEquals(2000, b.count(Mat.WATER));
            assertEquals(2000, b.count(Mat.SAND));
            assertEquals(Mat.SAND, b.w.mat(160, 199), "sand sinks to the floor");
            assertEquals(Mat.WATER, b.w.mat(30, 199), "water spreads to the wall");
        }
    }

    @Test
    void oilFloatsAndAcidSinksInWater() {
        try (Box b = new Box(64, 64, 2)) {
            b.fill(0, 60, 64, 64, Mat.QUARTZ).fill(10, 10, 11, 60, Mat.QUARTZ).fill(30, 10, 31, 60, Mat.QUARTZ);
            b.fill(11, 30, 30, 36, Mat.ACID).fill(11, 36, 30, 42, Mat.WATER).fill(11, 42, 30, 48, Mat.OIL);
            b.run(1500);
            assertEquals(Mat.ACID, b.w.mat(20, 58));
            assertEquals(Mat.WATER, b.w.mat(20, 51));
            assertEquals(Mat.OIL, b.w.mat(20, 44));
        }
    }

    @Test
    void methanePoolsUnderACeilingAndRests() {
        try (Box b = new Box(128, 128, 3)) {
            b.fill(20, 20, 100, 22, Mat.STONE).fill(20, 22, 22, 40, Mat.STONE).fill(98, 22, 100, 40, Mat.STONE);
            b.fill(50, 80, 60, 100, Mat.METHANE);
            assertTrue(b.settle(4000) < 4000, "still awake");
            assertEquals(200, b.count(Mat.METHANE));
            assertEquals(Mat.METHANE, b.w.mat(24, 22));
            assertEquals(Mat.METHANE, b.w.mat(95, 22));
            assertEquals(Mat.AIR, b.w.mat(60, 30));
        }
    }

    @Test
    void aFallingMassDoesNotBreakAtChunkBorders() {
        for (int mat : new int[] {Mat.SAND, Mat.WATER}) {
            try (Box b = new Box(192, 576, 4)) {
                b.fill(20, 10, 170, 210, mat);
                for (int t = 0; t < 45; t++) {
                    b.step();
                    int first = 576;
                    int last = 0;
                    int[] row = new int[576];
                    for (int y = 0; y < 576; y++) {
                        for (int x = 20; x < 170; x++) {
                            row[y] += b.w.mat(x, y) == mat ? 1 : 0;
                        }
                        if (row[y] > 75) {
                            first = Math.min(first, y);
                            last = y;
                        }
                    }
                    for (int y = first; y <= last; y++) {
                        assertTrue(row[y] > 38, Materials.id(mat) + " has a gap at y " + y + " in tick " + t);
                    }
                }
            }
        }
    }

    @Test
    void aSteepPileSlumps() {
        try (Box b = new Box(256, 128, 4)) {
            b.fill(100, 28, 140, 128, Mat.SAND);
            b.run(300);
            int top = 0;
            while (b.w.mat(120, top) != Mat.SAND) {
                top++;
            }
            assertTrue(top > 50, "4000 cells stand no higher than a heap, top at " + top);
        }
    }

    @Test
    void outsideTheWindowNothingMoves() {
        try (Box b = new Box(256, 128, 1)) {
            b.w.put(200, 10, Mat.SAND);
            b.sim.step(new SimWindow(0, 0, 2, 2), List.of());
            assertEquals(Mat.SAND, b.w.mat(200, 10));
            b.step();
            assertEquals(Mat.AIR, b.w.mat(200, 10), "picks up where it froze");
        }
    }

    @Test
    void differentSeedsDiffer() {
        try (Box a = basin(1); Box b = basin(2)) {
            a.run(30);
            b.run(30);
            assertNotEquals(a.w.hash(), b.w.hash());
        }
    }

    /** Runs a full window, so chaos and fire are above the load cap at first and may fall below it later. */
    @Test
    void theResultDoesNotDependOnTheNumberOfThreads() {
        HeatZone[] zones = {new HeatZone(400, 300, 60, 300, false), new HeatZone(700, 400, 60, 300, true)};
        for (CellBench.Named scene : CellBench.SCENES) {
            long expected = 0;
            CellEvents events = null;
            boolean shed = false;
            for (int threads : new int[] {1, 2, 3, 4, 8}) {
                CellWorld w = new CellWorld(1024, 768);
                CellBench.fill(w, scene.scene(), 9);
                CellEvents all = new CellEvents();
                try (GridCellSim sim = new GridCellSim(w, 21, threads)) {
                    for (int i = 0; i < 40; i++) {
                        sim.step(SimWindow.all(w), List.of(zones));
                        all.addAll(sim.events());
                        shed |= sim.stats().shed();
                    }
                }
                if (threads == 1) {
                    expected = w.hash();
                    events = all;
                    continue;
                }
                assertEquals(expected, w.hash(), scene.name() + " with " + threads + " threads");
                assertEquals(events.size(), all.size());
                for (int i = 0; i < all.size(); i++) {
                    assertTrue(events.type(i) == all.type(i) && events.x(i) == all.x(i) && events.y(i) == all.y(i), "event " + i);
                }
            }
            assertTrue(shed, "load cap in " + scene.name());
        }
    }

    @Test
    void theLoadCapSlowsOnlyWhatIsFarFromThePlayer() {
        CellWorld w = new CellWorld(1024, 768);
        SimWindow window = SimWindow.around(w, 60, 60);
        try (GridCellSim sim = new GridCellSim(w, 1, 1)) {
            int[] moves = new int[2];
            for (int i = 0; i < 40; i++) {
                // Two lone flames in chunks that are looked at in full.
                int flame = Cell.withAux(Mat.FIRE, 200) | (i + 2 & 3) << Cell.STAMP_SHIFT;
                w.wake(0, 0, 1023, 767);
                w.set(100, 100, flame);
                w.set(900, 700, flame);
                sim.step(window, List.of());
                assertTrue(sim.stats().shed());
                moves[0] += w.get(100, 100) == flame ? 0 : 1;
                moves[1] += w.get(900, 700) == flame ? 0 : 1;
                for (int y = 0; y < 768; y++) {
                    java.util.Arrays.fill(w.cells, w.idx(0, y), w.idx(0, y) + 1024, 0);
                }
            }
            assertEquals(40, moves[0], "near the player");
            assertEquals(20, moves[1], "far from the player");
        }
    }

    /** What lets chunks run at the same time: the cells a chunk touches lie at most 9 px outside it. */
    @Test
    void aChunkLeavesFarCellsAlone() {
        for (int m = 1; m < Materials.count(); m++) {
            int mat = m;
            CellWorld w = new CellWorld(192, 192);
            CellBench.fill(w, (_, _, rng) -> switch (rng.below(5)) {
                case 0 -> mat;
                case 1 -> 1 + rng.below(Materials.count() - 1);
                default -> 0;
            }, m);
            // Give the middle room to fall and run at full speed.
            for (int i = 0; i < w.cells.length; i++) {
                if (Materials.PHASE[w.cells[i] & 0x7F] == Materials.PHASE_POWDER) {
                    w.cells[i] = Cell.withAux(w.cells[i], 28);
                }
            }
            int[] before = w.cells.clone();
            try (GridCellSim sim = new GridCellSim(w, m, 1)) {
                sim.step(new SimWindow(1, 1, 2, 2), List.of());
            }
            for (int y = 0; y < 192; y++) {
                for (int x = 0; x < 192; x++) {
                    boolean reachable = x >= 64 - ChunkStep.REACH && x < 128 + ChunkStep.REACH
                            && y >= 64 - ChunkStep.REACH && y < 128 + ChunkStep.REACH;
                    if (!reachable) {
                        assertEquals(before[w.idx(x, y)], w.cells[w.idx(x, y)], Materials.id(m) + " at " + x + ", " + y);
                    }
                }
            }
        }
    }

    @Test
    void aSleepingWorldIsNotTouched() {
        try (Box b = basin(5)) {
            b.settle(3000);
            int[] before = b.w.cells.clone();
            b.run(10);
            assertEquals(0, b.sim.stats().awakeChunks());
            assertArrayEquals(before, b.w.cells);
            assertFalse(b.sim.stats().shed());
        }
    }
}
