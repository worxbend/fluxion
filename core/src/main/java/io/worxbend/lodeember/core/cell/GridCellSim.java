package io.worxbend.lodeember.core.cell;

import io.worxbend.lodeember.core.util.Rng;
import java.util.List;
import java.util.concurrent.atomic.AtomicIntegerArray;

/**
 * The cell step: heat zones, then every awake chunk of the window, spread over a {@link WorkerPool}.
 *
 * <p><b>Order.</b> Chunk rows go from the bottom of the window to the top; within a row every other chunk goes first, and
 * which half that is alternates by tick. A chunk starts when the up to five neighbours before it in that order are done.
 * Cells reach only a few px out of their chunk, so chunks that are not neighbours never meet, and the result is the same
 * for any number of threads. Going upwards also means a falling mass finds the chunk below already moved on: with a plain
 * checkerboard, sand and water broke into slabs at chunk borders.
 *
 * <p><b>Load cap.</b> With more than {@link #MAX_CELLS} to look at, chunks away from the player take turns, half of them
 * per tick. It counts cells, never time, so runs still repeat.
 */
public final class GridCellSim implements CellSim {
    static final int MAX_CELLS = 400_000;
    /** Cells that are worth waking another thread for. */
    private static final int CELLS_PER_THREAD = 20_000;
    private static final int DEPS = 5;

    private final CellWorld world;
    private final long seed;
    private final WorkerPool pool;
    private final boolean ownPool;
    private final ChunkStep[] steps;
    private final CellEvents events = new CellEvents();
    private final Rng zoneRng = new Rng(1);
    private final WorkerPool.Job runJob = this::runJob;

    // One entry per scheduled chunk, in order. Rewritten by the tick thread before each run.
    private int jobs;
    private int[] chunk = new int[0];
    private int[] deps;
    private int[] marks;
    private int[] worker;
    private int[] eventsFrom;
    private int[] eventsTo;
    /** Equal to {@link #run} once the job is finished; publishes its cells to the jobs that wait for it. */
    private AtomicIntegerArray done;
    /** Job of each chunk of the world, valid if {@link #jobRun} says so. */
    private final int[] jobOf;
    private final int[] jobRun;
    private int run;

    private Stats stats = new Stats(0, 0, false, 0);
    private long tick;

    public GridCellSim(CellWorld world, long seed) {
        this(world, seed, WorkerPool.shared(), false);
    }

    /** With threads of its own, for tests and measurements. */
    GridCellSim(CellWorld world, long seed, int threads) {
        this(world, seed, new WorkerPool(threads), true);
    }

    private GridCellSim(CellWorld world, long seed, WorkerPool pool, boolean ownPool) {
        this.world = world;
        this.seed = seed;
        this.pool = pool;
        this.ownPool = ownPool;
        steps = new ChunkStep[pool.threads()];
        for (int i = 0; i < steps.length; i++) {
            steps[i] = new ChunkStep(world);
        }
        jobOf = new int[world.chunksX * world.chunksY];
        jobRun = new int[world.chunksX * world.chunksY];
    }

    @Override
    public void step(SimWindow window, List<HeatZone> zones) {
        long start = System.nanoTime();
        events.clear();
        for (int i = 0; i < zones.size(); i++) {
            zoneRng.reseed(seed ^ tick * 0x9E3779B97F4A7C15L + i);
            Heat.apply(world, zones.get(i), zoneRng, events);
        }
        int wanted = cellsAwake(window);
        boolean shed = wanted > MAX_CELLS;
        int visited = schedule(window, shed);
        for (ChunkStep s : steps) {
            s.events.clear();
        }
        pool.run(runJob, jobs, 1 + visited / CELLS_PER_THREAD);
        for (int j = 0; j < jobs; j++) {
            events.addRange(steps[worker[j]].events, eventsFrom[j], eventsTo[j]);
            wakeMarked(j);
        }
        tick++;
        stats = new Stats(jobs, visited, shed, System.nanoTime() - start);
    }

    private int cellsAwake(SimWindow w) {
        int n = 0;
        for (int cy = w.cy0(); cy < w.cy1(); cy++) {
            for (int cx = w.cx0(); cx < w.cx1(); cx++) {
                n += area(cy * world.chunksX + cx);
            }
        }
        return n;
    }

    private int area(int c) {
        return world.dirtyMaxX[c] < world.dirtyMinX[c] ? 0
                : (world.dirtyMaxX[c] - world.dirtyMinX[c] + 1) * (world.dirtyMaxY[c] - world.dirtyMinY[c] + 1);
    }

    /** Lists the chunks to run and what each has to wait for. Returns how many cells that is. */
    private int schedule(SimWindow w, boolean shed) {
        reserve((w.cx1() - w.cx0()) * (w.cy1() - w.cy0()));
        run++;
        jobs = 0;
        int cells = 0;
        int odd = (int) tick & 1;
        for (int cy = w.cy1() - 1; cy >= w.cy0(); cy--) {
            for (int half = 0; half < 2; half++) {
                for (int cx = w.cx0(); cx < w.cx1(); cx++) {
                    int c = cy * world.chunksX + cx;
                    int area = area(c);
                    if ((cx + half + odd & 1) != 0 || area == 0 || shed && !w.near(cx, cy) && (cx + cy + tick & 1) != 0) {
                        continue;
                    }
                    int d = jobs * DEPS;
                    deps[d] = jobAt(cx - 1, cy + 1);
                    deps[d + 1] = jobAt(cx, cy + 1);
                    deps[d + 2] = jobAt(cx + 1, cy + 1);
                    deps[d + 3] = half == 0 ? -1 : jobAt(cx - 1, cy);
                    deps[d + 4] = half == 0 ? -1 : jobAt(cx + 1, cy);
                    jobOf[c] = jobs;
                    jobRun[c] = run;
                    chunk[jobs++] = c;
                    cells += area;
                }
            }
        }
        return cells;
    }

    private int jobAt(int cx, int cy) {
        if (cx < 0 || cx >= world.chunksX || cy >= world.chunksY) {
            return -1;
        }
        int c = cy * world.chunksX + cx;
        return jobRun[c] == run ? jobOf[c] : -1;
    }

    private void reserve(int n) {
        if (chunk.length < n) {
            chunk = new int[n];
            deps = new int[n * DEPS];
            marks = new int[n * ChunkStep.MARKS];
            worker = new int[n];
            eventsFrom = new int[n];
            eventsTo = new int[n];
            done = new AtomicIntegerArray(n);
        }
    }

    private void runJob(int j, int by) {
        try {
            for (int d = j * DEPS; d < (j + 1) * DEPS; d++) {
                for (int spins = 0; deps[d] >= 0 && done.getAcquire(deps[d]) != run; spins++) {
                    WorkerPool.relax(spins);
                }
            }
            int c = chunk[j];
            int x = c % world.chunksX << CellWorld.CHUNK_SHIFT;
            int y = c / world.chunksX << CellWorld.CHUNK_SHIFT;
            int x0 = x + world.dirtyMinX[c];
            int y0 = y + world.dirtyMinY[c];
            int x1 = x + world.dirtyMaxX[c];
            int y1 = y + world.dirtyMaxY[c];
            // Nothing else reads or writes these until all jobs are done: marks for other chunks are kept aside.
            world.sleep(c);
            ChunkStep s = steps[by];
            worker[j] = by;
            eventsFrom[j] = s.events.size();
            s.run(x0, y0, x1, y1, seed + tick * 0x9E3779B97F4A7C15L + c * 0xD1B54A32D192ED03L, tick, marks, j * ChunkStep.MARKS);
            eventsTo[j] = s.events.size();
        } finally {
            done.setRelease(j, run);
        }
    }

    private void wakeMarked(int j) {
        int cx = chunk[j] % world.chunksX;
        int cy = chunk[j] / world.chunksX;
        int at = j * ChunkStep.MARKS;
        for (int ny = cy - 1; ny <= cy + 1; ny++) {
            for (int nx = cx - 1; nx <= cx + 1; nx++, at += 4) {
                boolean marked = marks[at + 2] >= marks[at];
                if (marked && nx >= 0 && ny >= 0 && nx < world.chunksX && ny < world.chunksY) {
                    world.wakeChunk(ny * world.chunksX + nx, marks[at], marks[at + 1], marks[at + 2], marks[at + 3]);
                }
            }
        }
    }

    @Override
    public CellEvents events() {
        return events;
    }

    @Override
    public Stats stats() {
        return stats;
    }

    @Override
    public void close() {
        if (ownPool) {
            pool.close();
        }
    }
}
