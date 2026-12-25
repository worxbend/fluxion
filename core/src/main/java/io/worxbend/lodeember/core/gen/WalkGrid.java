package io.worxbend.lodeember.core.gen;

import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import java.util.Arrays;
import java.util.stream.IntStream;

/**
 * Where the player fits: one node per 8 x 8 px, open if a box of 10 x 18 px standing on its lower edge, or at most 2 px
 * beside that, is free of rock, powder, lava and acid.
 */
final class WalkGrid {
    static final int STEP = 8;
    /** Height a jetpack climbs with a margin: the tank is good for 190 px. */
    static final int CLIMB = 150;

    private static final int[] NUDGE = {0, -2, 2};

    final int w;
    final int h;
    final boolean[] open;
    /** Has something to stand on within 8 px below. */
    final boolean[] stand;
    private final CellWorld world;

    WalkGrid(CellWorld world) {
        this.world = world;
        w = world.w / STEP;
        h = world.h / STEP;
        open = new boolean[w * h];
        stand = new boolean[w * h];
        IntStream.range(0, h).parallel().forEach(j -> {
            for (int i = 0; i < w; i++) {
                open[j * w + i] = fits(i * STEP - 1, j * STEP - 10);
                stand[j * w + i] = open[j * w + i] && !dry(i * STEP - 1, j * STEP + 8, 10, 8);
            }
        });
    }

    /**
     * @param cost height flown since the last rest by node, above {@link #CLIMB} where it cannot get
     * @param parent the node before, -1 at the start @param end the node of the stop set it found, or -1
     */
    record Climb(int[] cost, int[] parent, int end) {
        boolean gets(int node) {
            return cost[node] <= CLIMB;
        }
    }

    int node(float x, float y) {
        return Math.clamp((int) y / STEP, 0, h - 1) * w + Math.clamp((int) x / STEP, 0, w - 1);
    }

    int x(int node) {
        return node % w * STEP + 4;
    }

    int y(int node) {
        return node / w * STEP + 4;
    }

    /** An open node at a spot or right beside it. */
    int openNode(int x, int y) {
        for (int r = 0; r <= 24; r += 8) {
            for (int dy = -r; dy <= r; dy += 8) {
                for (int dx = -r; dx <= r; dx += 8) {
                    int at = node(x + dx, y + dy);
                    if (open[at]) {
                        return at;
                    }
                }
            }
        }
        return node(x, y);
    }

    /** Where one stands on entering a room. */
    int entry(Room r) {
        // Beside the vessel, on the plinth, or in the middle.
        return openNode(r.kind() == Room.Kind.CRUCIBLE ? r.x() + 44 : r.x(), r.y() - 9);
    }

    private boolean fits(int x, int y) {
        for (int k = 0; k < 9; k++) {
            if (free(x + NUDGE[k % 3], y + NUDGE[k / 3], 10, 18)) {
                return true;
            }
        }
        return false;
    }

    private boolean free(int x, int y, int bw, int bh) {
        if (x < 0 || y < 0 || x + bw > world.w || y + bh > world.h) {
            return false;
        }
        for (int yy = y; yy < y + bh; yy++) {
            int row = world.idx(x, yy);
            for (int i = row; i < row + bw; i++) {
                int mat = world.cells[i] & Cell.MAT_MASK;
                if (Materials.blocks(mat) || mat == Mat.LAVA || mat == Mat.ACID) {
                    return false;
                }
            }
        }
        return true;
    }

    /** No rock or powder here. */
    private boolean dry(int x, int y, int bw, int bh) {
        for (int yy = y; yy < y + bh; yy++) {
            for (int xx = x; xx < x + bw; xx++) {
                if (Materials.blocks(world.mat(xx, yy))) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Every node one can get to from here, falling and flying without limit. */
    boolean[] reach(int from) {
        boolean[] seen = new boolean[w * h];
        int[] queue = new int[w * h];
        int n = 0;
        if (open[from]) {
            seen[from] = true;
            queue[n++] = from;
        }
        for (int k = 0; k < n; k++) {
            int at = queue[k];
            for (int side = 0; side < 4; side++) {
                int to = neighbour(at, side);
                if (to >= 0 && open[to] && !seen[to]) {
                    seen[to] = true;
                    queue[n++] = to;
                }
            }
        }
        return seen;
    }

    /**
     * Nodes one can get to from here on a jetpack that is refilled only by standing: rising costs its height, moving
     * sideways in the air costs 6 px of climb per node, falling is free.
     *
     * @param stop ends the search at the first node of this set, or null to visit everything
     */
    Climb climb(int from, boolean[] stop) {
        int[] cost = new int[w * h];
        Arrays.fill(cost, Integer.MAX_VALUE);
        int[][] bucket = new int[CLIMB + 1][256];
        int[] size = new int[CLIMB + 1];
        int[] parent = new int[w * h];
        cost[from] = 0;
        parent[from] = -1;
        bucket[0][size[0]++] = from;
        int c = 0;
        while (c <= CLIMB) {
            if (size[c] == 0) {
                c++;
                continue;
            }
            int at = bucket[c][--size[c]];
            if (cost[at] != c) {
                continue;
            }
            if (stop != null && stop[at]) {
                return new Climb(cost, parent, at);
            }
            for (int side = 0; side < 4; side++) {
                int to = neighbour(at, side);
                if (to < 0 || !open[to]) {
                    continue;
                }
                int next = stand[to] ? 0 : c + (side == 0 ? STEP : side == 1 ? 0 : 6);
                if (next <= CLIMB && next < cost[to]) {
                    cost[to] = next;
                    parent[to] = at;
                    if (size[next] == bucket[next].length) {
                        bucket[next] = Arrays.copyOf(bucket[next], 2 * size[next]);
                    }
                    bucket[next][size[next]++] = to;
                    c = Math.min(c, next);
                }
            }
        }
        return new Climb(cost, parent, -1);
    }

    /** @param side 0 up, 1 down, 2 left, 3 right; -1 outside the world */
    int neighbour(int at, int side) {
        return switch (side) {
            case 0 -> at >= w ? at - w : -1;
            case 1 -> at < w * (h - 1) ? at + w : -1;
            case 2 -> at % w > 0 ? at - 1 : -1;
            default -> at % w < w - 1 ? at + 1 : -1;
        };
    }
}
