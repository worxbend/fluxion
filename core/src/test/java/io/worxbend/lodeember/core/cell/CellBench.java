package io.worxbend.lodeember.core.cell;

import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.run.Expedition;
import io.worxbend.lodeember.core.scenario.Scenario;
import io.worxbend.lodeember.core.scenario.Scenarios;
import io.worxbend.lodeember.core.util.Rng;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Prints what a cell step costs on a full window, by scene and thread count. Not a test: a busy machine would fail it at
 * random. Run the main class from the compiled test classes; arguments are thread counts, default 1 2 3 4.
 */
final class CellBench {
    private static final int REFILL = 120;
    private static final int WARM_UP = 6;
    private static final int ROUNDS = 16;
    private static final int[] LOOSE = {Mat.SAND, Mat.GRAVEL, Mat.WATER, Mat.OIL, Mat.LAVA, Mat.ACID, Mat.SMOKE};

    private CellBench() {}

    interface Scene {
        int cell(int x, int y, Rng rng);
    }

    record Named(String name, Scene scene) {}

    static final List<Named> SCENES = List.of(
            new Named("chaos", (_, _, rng) -> rng.below(2) == 0 ? 0 : 1 + rng.below(Materials.count() - 1)),
            new Named("loose", (_, _, rng) -> rng.below(2) == 0 ? 0 : LOOSE[rng.below(LOOSE.length)]),
            new Named("fire", (x, y, rng) -> y % 8 < 3 ? Mat.COAL | Cell.BURNING : y % 8 == 3 ? Mat.OIL | Cell.BURNING : 0),
            new Named("cave", (x, y, rng) -> {
                boolean rock = (x >> 5 ^ y >> 5) % 3 == 0 || y % 96 > 80;
                return rock ? rng.below(12) == 0 ? Mat.SAND : Mat.STONE
                        : y % 96 > 60 ? x % 512 < 400 ? Mat.WATER : Mat.LAVA : rng.below(10) == 0 ? Mat.SAND : 0;
            }));

    static void fill(CellWorld w, Scene scene, long seed) {
        Rng rng = new Rng(seed);
        for (int y = 0; y < w.h; y++) {
            for (int x = 0; x < w.w; x++) {
                int c = scene.cell(x, y, rng);
                int m = c & Cell.MAT_MASK;
                w.cells[w.idx(x, y)] = m == Mat.BEDROCK ? 0 : CellWorld.fresh(m, rng.below(16)) | c & ~Cell.MAT_MASK;
            }
        }
        w.wake(0, 0, w.w - 1, w.h - 1);
    }

    public static void main(String[] args) {
        int[] threads = args.length == 0 ? new int[] {1, 2, 3, 4} : Arrays.stream(args).mapToInt(Integer::parseInt).toArray();
        runs();
        System.out.println("scene   threads  cells/tick   median    95th    99th   worst ms");
        for (Named n : SCENES) {
            for (int t : threads) {
                CellWorld w = new CellWorld(1024, 768);
                long[] nanos = new long[ROUNDS * REFILL];
                long cells = 0;
                try (GridCellSim sim = new GridCellSim(w, 7, t)) {
                    for (int round = -WARM_UP; round < ROUNDS; round++) {
                        fill(w, n.scene(), 100 + round);
                        for (int i = 0; i < REFILL; i++) {
                            sim.step(SimWindow.all(w), List.of());
                            if (round >= 0) {
                                nanos[round * REFILL + i] = sim.stats().nanos();
                                cells += sim.stats().visitedCells();
                            }
                        }
                    }
                }
                Arrays.sort(nanos);
                System.out.printf(Locale.ROOT, "%-7s %5d %12d %9.2f %7.2f %7.2f %7.2f%n", n.name(), t, cells / nanos.length,
                        ms(nanos, 0.5), ms(nanos, 0.95), ms(nanos, 0.99), ms(nanos, 1));
            }
        }
    }

    /** Whole ticks of a run with the shared pool, everything included but drawing. */
    private static void runs() {
        System.out.println("scenario, " + WorkerPool.shared().threads() + " threads     median    95th    99th   worst ms");
        for (String name : new String[] {"cellstorm", "chain", "lakebreak", "mossfuse"}) {
            Scenario s = Scenarios.all().get(name);
            long[] nanos = new long[12 * 200];
            for (int round = -4; round < 12; round++) {
                try (Expedition run = s.start(50 + round)) {
                    for (int i = 0; i < 200; i++) {
                        PlayerInput in = s.script().input(i, run);
                        long start = System.nanoTime();
                        run.tick(in);
                        if (round >= 0) {
                            nanos[round * 200 + i] = System.nanoTime() - start;
                        }
                    }
                }
            }
            Arrays.sort(nanos);
            System.out.printf(Locale.ROOT, "%-21s %9.2f %7.2f %7.2f %7.2f%n", name, ms(nanos, 0.5), ms(nanos, 0.95),
                    ms(nanos, 0.99), ms(nanos, 1));
        }
    }

    private static double ms(long[] sorted, double share) {
        return sorted[(int) Math.min(sorted.length - 1, sorted.length * share)] / 1e6;
    }
}
