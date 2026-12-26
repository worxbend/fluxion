package io.worxbend.lodeember.core.gen;

import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Kind;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import java.util.stream.IntStream;

/**
 * Step 9: brings everything loose to rest and puts plain rock between things that would react, so that a world stays as
 * it is until somebody touches it.
 */
final class Finish {
    private Finish() {}

    /** Loose rock behind a cave wall gets a solid crust. Runs before the dressing, whose loose heaps lie on floors. */
    static void crust(CellWorld world, BiomeDef b) {
        int[] cells = world.cells;
        int s = world.stride;
        IntStream.range(b.y0() - 40, b.y1() + 40).parallel().forEach(y -> {
            int row = world.idx(0, y);
            for (int i = row + Plan.SIDE; i < row + world.w - Plan.SIDE; i++) {
                int mat = cells[i] & Cell.MAT_MASK;
                if (mat != Mat.SAND && mat != Mat.GRAVEL) {
                    continue;
                }
                // Reads only what is not loose rock, so rows may run in any order.
                boolean edge = false;
                for (int k = 1; k <= 3 && !edge; k++) {
                    edge = loose(cells[i - k]) || loose(cells[i + k]) || loose(cells[i + k * s]) || loose(cells[i - k * s])
                            || k < 3 && (loose(cells[i + k * s - k]) || loose(cells[i + k * s + k]));
                }
                if (edge) {
                    cells[i] = cells[i] & ~Cell.MAT_MASK | (mat == Mat.SAND ? Mat.SANDSTONE : Mat.STONE);
                }
            }
        });
    }

    private static boolean loose(int c) {
        Kind k = Materials.KIND[c & Cell.MAT_MASK];
        return k != Kind.SOLID && k != Kind.POWDER;
    }

    /** Removes crumbs of rock that hang in the air without touching anything. */
    static void crumbs(CellWorld world) {
        int least = 60;
        int[] cells = world.cells;
        int[] around = {1, -1, world.stride, -world.stride};
        java.util.BitSet seen = new java.util.BitSet(cells.length);
        int[] found = new int[least + 4];
        for (int y = 440; y < Plan.FLOOR; y++) {
            int row = world.idx(0, y);
            for (int start = row; start < row + world.w; start++) {
                if (cells[start] == 0 || cells[start - 1] != 0 || seen.get(start) || !firm(cells[start])) {
                    continue;
                }
                int n = 0;
                boolean held = false;
                found[n++] = start;
                seen.set(start);
                for (int k = 0; k < n && !held; k++) {
                    for (int side : around) {
                        int to = found[k] + side;
                        if (!firm(cells[to])) {
                            // A hole in a pool would not be at rest.
                            held |= Materials.KIND[cells[to] & Cell.MAT_MASK] == Kind.LIQUID;
                            continue;
                        }
                        if (!seen.get(to)) {
                            seen.set(to);
                            found[n++] = to;
                        } else if (!in(found, n, to)) {
                            // Part of something already known to be big.
                            held = true;
                        }
                    }
                    held |= n >= least;
                }
                for (int k = 0; k < n && !held; k++) {
                    cells[found[k]] = 0;
                }
            }
        }
    }

    private static boolean firm(int c) {
        return Materials.KIND[c & Cell.MAT_MASK] == Kind.SOLID;
    }

    private static boolean in(int[] list, int n, int what) {
        for (int k = 0; k < n; k++) {
            if (list[k] == what) {
                return true;
            }
        }
        return false;
    }

    /** Lets powder fall and roll until none can. What would end up in a reserved way is left out. */
    static void settle(Brush brush) {
        CellWorld world = brush.world;
        for (int pass = 0; pass < 200; pass++) {
            int moved = 0;
            for (int y = world.h - 1; y >= 0; y--) {
                int row = world.idx(0, y);
                for (int i = row; i < row + world.w; i++) {
                    if (Materials.KIND[world.cells[i] & Cell.MAT_MASK] == Kind.POWDER && drop(brush, i)) {
                        moved++;
                    }
                }
            }
            if (moved == 0) {
                return;
            }
        }
    }

    private static boolean drop(Brush brush, int from) {
        int[] cells = brush.world.cells;
        int s = brush.world.stride;
        int at = from;
        for (int steps = 0; steps < 400; steps++) {
            if (loose(cells[at + s])) {
                at += s;
            } else if (loose(cells[at - 1]) && loose(cells[at + s - 1])) {
                at += s - 1;
            } else if (loose(cells[at + 1]) && loose(cells[at + s + 1])) {
                at += s + 1;
            } else {
                break;
            }
        }
        if (at == from) {
            return false;
        }
        int c = cells[from];
        int x = at % s - CellWorld.PAD;
        int y = at / s - CellWorld.PAD;
        // In a pool it would push the surface up, which would not be at rest.
        if (cells[at] == 0 && !brush.is(x, y, Brush.TUNNEL | Brush.ROUTE | Brush.ROOM)) {
            cells[at] = c;
        }
        cells[from] = 0;
        return true;
    }

    /** Turns the solid side of every contact that would react into rock that does not. */
    static void isolate(CellWorld world) {
        int[] cells = world.cells;
        int s = world.stride;
        int[] around = {1, -1, s, -s};
        for (int y = 440; y < Plan.FLOOR + 1; y++) {
            int row = world.idx(0, y);
            for (int i = row; i < row + world.w; i++) {
                int mat = cells[i] & Cell.MAT_MASK;
                if (mat != Mat.LAVA && mat != Mat.WATER && mat != Mat.ACID && mat != Mat.EMBER && mat != Mat.OIL) {
                    continue;
                }
                for (int side : around) {
                    int other = cells[i + side] & Cell.MAT_MASK;
                    if (mat == Mat.EMBER && other == Mat.WATER) {
                        // The ember gives way: a hole in the pool would let the water fall.
                        cells[i] = cells[i] & ~Cell.MAT_MASK | Builder.wall(Biomes.at(y).tier());
                        break;
                    }
                    if (reacts(mat, other)) {
                        cells[i + side] = cells[i + side] & ~Cell.MAT_MASK
                                | (mat == Mat.ACID ? Mat.QUARTZ : Materials.KIND[other] == Kind.SOLID
                                        || Materials.KIND[other] == Kind.POWDER ? Builder.wall(Biomes.at(y).tier()) : Mat.AIR);
                    }
                }
            }
        }
    }

    /** Would touching this neighbour change either of the two? Same pairs as the reaction table of engine.md 4. */
    static boolean reacts(int mat, int other) {
        Kind kind = Materials.KIND[other];
        if (kind == Kind.EMPTY || other == mat) {
            return false;
        }
        return switch (mat) {
            case Mat.LAVA, Mat.EMBER -> other == Mat.ICE || other == Mat.SNOW || other == Mat.RIMEGLASS || other == Mat.WATER
                    || other == Mat.METHANE || other == Mat.SAND || other == Mat.GOLD || Materials.FLAMMABLE[other] > 0
                    || mat == Mat.LAVA && other == Mat.EMBER;
            // Loose material would slide into a pool.
            case Mat.WATER, Mat.OIL -> other == Mat.BLASTSPAR || other == Mat.EMBER || other == Mat.LAVA || other == Mat.ACID
                    || kind == Kind.POWDER;
            case Mat.ACID -> kind != Kind.GAS && !Materials.is(other, Materials.ACID_PROOF);
            default -> false;
        };
    }
}
