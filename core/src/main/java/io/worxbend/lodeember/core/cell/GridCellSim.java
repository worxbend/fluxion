package io.worxbend.lodeember.core.cell;

import java.util.List;

/**
 * Baseline cell step: powders, liquids and gases move, chunks sleep. One thread, but already in the four checkerboard
 * phases of engine.md 5, so workers can be added without changing the result.
 *
 * <p>Still to do (simulation workstream): worker pool, reactions, burning, timers, heat zones, events and the load cap.
 */
public final class GridCellSim implements CellSim {
    private final CellWorld world;
    private final int[] cells;
    private final int stride;
    private final long seed;
    private final CellEvents events = new CellEvents();
    /** This tick's rectangles, fixed before the first phase: x0, y0, x1, y1 in world cells per listed chunk. */
    private final int[][] phase = new int[4][];
    private final int[] phaseSize = new int[4];
    private Stats stats = new Stats(0, 0, false, 0);
    private long tick;
    private int stamp;
    private int random;

    public GridCellSim(CellWorld world, long seed) {
        this.world = world;
        this.seed = seed;
        cells = world.cells;
        stride = world.stride;
        for (int p = 0; p < 4; p++) {
            phase[p] = new int[world.chunksX * world.chunksY * 5];
        }
    }

    @Override
    public void step(SimWindow window, List<HeatZone> zones) {
        long start = System.nanoTime();
        events.clear();
        int awake = 0;
        int visited = 0;
        java.util.Arrays.fill(phaseSize, 0);
        for (int cy = window.cy0(); cy < window.cy1(); cy++) {
            for (int cx = window.cx0(); cx < window.cx1(); cx++) {
                if (!world.awake(cx, cy)) {
                    continue;
                }
                int c = cy * world.chunksX + cx;
                int p = cx & 1 | (cy & 1) << 1;
                int[] list = phase[p];
                int at = phaseSize[p]++ * 5;
                int left = cx << CellWorld.CHUNK_SHIFT;
                int top = cy << CellWorld.CHUNK_SHIFT;
                list[at] = left + world.dirtyMinX[c];
                list[at + 1] = top + world.dirtyMinY[c];
                list[at + 2] = left + world.dirtyMaxX[c];
                list[at + 3] = top + world.dirtyMaxY[c];
                list[at + 4] = c;
                world.sleep(c);
                awake++;
                visited += (list[at + 2] - list[at] + 1) * (list[at + 3] - list[at + 1] + 1);
            }
        }
        stamp = (int) (tick & 3) << Cell.STAMP_SHIFT;
        for (int k = 0; k < 4; k++) {
            int p = (int) (k + tick & 3);
            for (int i = 0; i < phaseSize[p]; i++) {
                int at = i * 5;
                int[] list = phase[p];
                stepChunk(list[at], list[at + 1], list[at + 2], list[at + 3], list[at + 4]);
            }
        }
        tick++;
        stats = new Stats(awake, visited, false, System.nanoTime() - start);
    }

    private void stepChunk(int x0, int y0, int x1, int y1, int chunk) {
        random = (int) io.worxbend.lodeember.core.util.Rng.mix(seed + tick * 0x9E3779B97F4A7C15L + chunk * 0xD1B54A32D192ED03L) | 1;
        for (int y = y1; y >= y0; y--) {
            boolean leftToRight = ((tick ^ y) & 1) == 0;
            for (int k = 0; k <= x1 - x0; k++) {
                int x = leftToRight ? x0 + k : x1 - k;
                int i = world.idx(x, y);
                int c = cells[i];
                Kind kind = Materials.KIND[c & Cell.MAT_MASK];
                if (kind == Kind.EMPTY || kind == Kind.SOLID) {
                    continue;
                }
                if ((c & Cell.STAMP_MASK) == stamp) {
                    // Moved already this tick, or an old stamp that happens to match: look again next tick.
                    mark(x, y);
                    continue;
                }
                switch (kind) {
                    case POWDER -> powder(i, x, y, c);
                    case LIQUID -> liquid(i, x, y, c);
                    default -> gas(i, x, y, c);
                }
            }
        }
    }

    private int roll() {
        random ^= random << 13;
        random ^= random >>> 17;
        random ^= random << 5;
        return random;
    }

    private void mark(int x, int y) {
        world.wake(x - 1, y - 1, x + 1, y + 1);
    }

    private int stamped(int c) {
        return c & ~Cell.STAMP_MASK | stamp;
    }

    private void swap(int i, int j, int x, int y, int x2, int y2, int c) {
        int other = cells[j];
        cells[j] = stamped(c);
        cells[i] = (other & Cell.MAT_MASK) == Mat.AIR ? 0 : stamped(other);
        mark(x, y);
        mark(x2, y2);
    }

    /** Can something this dense take the place of that cell? */
    private static boolean yields(int c, int density) {
        int m = c & Cell.MAT_MASK;
        return switch (Materials.KIND[m]) {
            case EMPTY, GAS, FIRE -> true;
            case LIQUID -> Materials.DENSITY[m] < density;
            default -> false;
        };
    }

    private void powder(int i, int x, int y, int c) {
        int m = c & Cell.MAT_MASK;
        int density = Materials.DENSITY[m];
        int below = cells[i + stride];
        if (yields(below, density)) {
            int speed = Cell.aux(c);
            int j = i + stride;
            int y2 = y + 1;
            if ((below & Cell.MAT_MASK) == Mat.AIR) {
                int reach = 1 + (speed >> 2);
                while (y2 - y < reach && (cells[j + stride] & Cell.MAT_MASK) == Mat.AIR) {
                    j += stride;
                    y2++;
                }
                speed = Math.min(speed + 1, 28);
            } else {
                speed = 0;
                if (Materials.KIND[below & Cell.MAT_MASK] == Kind.LIQUID && (roll() & 3) == 0) {
                    cells[i] = stamped(c);
                    mark(x, y);
                    return;
                }
            }
            swap(i, j, x, y, x, y2, Cell.withAux(c, speed));
            return;
        }
        int d = (roll() & 1) * 2 - 1;
        for (int side = 0; side < 2; side++, d = -d) {
            if (yields(cells[i + d], density) && yields(cells[i + stride + d], density)) {
                if ((roll() >>> 24) <= Materials.SLIDE[m]) {
                    swap(i, i + stride + d, x, y, x + d, y + 1, Cell.withAux(c, 0));
                } else {
                    cells[i] = stamped(c);
                    mark(x, y);
                }
                return;
            }
        }
        cells[i] = stamped(Cell.withAux(c, 0));
    }

    private void liquid(int i, int x, int y, int c) {
        int m = c & Cell.MAT_MASK;
        int density = Materials.DENSITY[m];
        int below = cells[i + stride];
        int aux = Cell.aux(c);
        if (yields(below, density)) {
            int speed = aux & 15;
            int j = i + stride;
            int y2 = y + 1;
            if ((below & Cell.MAT_MASK) == Mat.AIR) {
                int reach = 1 + (speed >> 1);
                while (y2 - y < reach && (cells[j + stride] & Cell.MAT_MASK) == Mat.AIR) {
                    j += stride;
                    y2++;
                }
                speed = Math.min(speed + 1, 15);
            } else {
                speed = 0;
            }
            swap(i, j, x, y, x, y2, Cell.withAux(c, speed));
            return;
        }
        int d = (c & Cell.DIR) != 0 ? 1 : -1;
        for (int side = 0; side < 2; side++, d = -d) {
            if (yields(cells[i + d], density) && yields(cells[i + stride + d], density)) {
                swap(i, i + stride + d, x, y, x + d, y + 1, facing(Cell.withAux(c, 0), d));
                return;
            }
        }
        int rest = aux >> 4;
        for (int side = 0; side < 2; side++, d = -d) {
            int n = 0;
            int j = i;
            boolean drop = false;
            while (n < Materials.SPREAD[m] && !drop && yields(cells[j + d], density)) {
                j += d;
                n++;
                drop = yields(cells[j + stride], density);
                if ((cells[j] & Cell.MAT_MASK) != Mat.AIR) {
                    break;
                }
            }
            if (n > 0 && (drop || rest < 15)) {
                swap(i, j, x, y, x + d * n, y, facing(Cell.withAux(c, (drop ? 0 : rest + 1) << 4), d));
                return;
            }
        }
        cells[i] = stamped(Cell.withAux(c, aux & 0xF0));
    }

    private static int facing(int c, int d) {
        return d > 0 ? c | Cell.DIR : c & ~Cell.DIR;
    }

    private void gas(int i, int x, int y, int c) {
        int q = roll();
        int life = Cell.aux(c) - (q & 1);
        if (life <= 0) {
            cells[i] = 0;
            mark(x, y);
            return;
        }
        c = Cell.withAux(c, life);
        int dx = (q >>> 10 & 3) - 1;
        if (dx == 2) {
            dx = 0;
        }
        int dy = (q >>> 13 & 3) != 0 ? -1 : 0;
        int j = i + dy * stride + dx;
        if (j != i && (cells[j] & Cell.MAT_MASK) == Mat.AIR) {
            swap(i, j, x, y, x + dx, y + dy, c);
            return;
        }
        cells[i] = stamped(c);
        mark(x, y);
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
    public void close() {}
}
