package io.worxbend.lodeember.core.gen;

import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Kind;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.gen.Variants.Variant;
import io.worxbend.lodeember.core.util.Rng;
import java.util.List;

/**
 * Step 7: liquid in natural basins and gas under natural domes. A pool is every open cell below its level that connects
 * to the deepest point, so nothing can flow and the pool starts at rest. Gas is the same upside down.
 */
final class Pools {
    /** Liquid on the route in layers 1 to 3 stays shallower than this, below the limit of 60 px. */
    private static final int ROUTE_DEPTH = 50;

    private final Brush brush;
    private final Rng rng;
    /** Cells taken so far, deepest first, and where each new level starts. */
    private final int[] taken;
    private int count;
    private final int[] heap = new int[60_000];
    private int heapSize;

    Pools(Brush brush, Rng rng) {
        this.brush = brush;
        this.rng = rng;
        taken = new int[26_000];
    }

    /** What a pool may be. */
    private record Rule(int mat, int least, int most, int deep, int brim) {}

    void fill(Plan plan) {
        List<Room> rooms = plan.rooms;
        for (Room r : rooms) {
            if (r.kind() == Room.Kind.LAKE) {
                int deep = r.tier() == 1 ? 30 : r.tier() == 4 ? 44 : 52;
                pour(r.tier(), r.x(), r.y() - 8, new Rule(r.fill(), 700, 24_000, deep, 4));
            } else if (r.kind() == Room.Kind.DOME) {
                pour(r.tier(), r.x(), r.top() + 14, new Rule(r.fill(), 300, 9000, 44, 8));
            }
        }
        scatter(1, 60, 9, new Rule(Mat.WATER, 260, 2600, 24, 3));
        scatter(1, 90, 9, new Rule(Mat.METHANE, 60, 420, 13, 3));
        boolean damp = Variants.of(plan.spec, 2) == Variant.BLACKDAMP;
        scatter(2, 50, damp ? 11 : 7, new Rule(Mat.OIL, 260, 2600, 28, 3));
        scatter(2, 50, 4, new Rule(Mat.WATER, 260, 2600, 28, 3));
        scatter(2, 70, 8, new Rule(damp ? Mat.WATER : Mat.ACID, 70, 520, 14, 3));
        scatter(2, damp ? 90 : 60, damp ? 11 : 5, new Rule(Mat.METHANE, 120, 1500, 22, 4));
        boolean drowned = Variants.of(plan.spec, 3) == Variant.DROWNED;
        scatter(3, drowned ? 180 : 90, drowned ? 28 : 14, new Rule(Mat.WATER, 300, 6000, 44, 4));
        if (Variants.of(plan.spec, 4) == Variant.GLASS) {
            scatter(4, 140, 11, new Rule(Mat.LAVA, 200, 6000, 40, 4));
            scatter(4, 90, 10, new Rule(Mat.WATER, 160, 1400, 22, 4));
        } else {
            scatter(4, 140, 22, new Rule(Mat.LAVA, 200, 6000, 40, 4));
        }
    }

    /** Tries {@code tries} random spots of a layer until {@code wanted} pools hold. */
    private void scatter(int tier, int tries, int wanted, Rule rule) {
        BiomeDef b = Biomes.BY_TIER.get(tier);
        int margin = 60;
        for (int i = 0; i < tries * 4 && wanted > 0; i++) {
            int x = rng.between(60, CellWorld.DEFAULT_W - 60);
            int y = rng.between(Math.max(b.y0() + margin, 540), b.y1() - margin);
            if (brush.air(x, y) && pour(tier, x, y, rule) > 0) {
                wanted--;
            }
        }
    }

    /** Fills the basin below a point, or the dome above it for a gas. Returns the cells filled, 0 if it did not work. */
    private int pour(int tier, int x, int y, Rule rule) {
        int dir = Materials.KIND[rule.mat] == Kind.GAS ? -1 : 1;
        if (!brush.air(x, y)) {
            return 0;
        }
        // Run down to the bottom.
        for (int step = 0; step < 80; step++) {
            while (brush.air(x, y + dir)) {
                y += dir;
            }
            int drop = 0;
            for (int k = 1; k < 48 && drop == 0; k++) {
                if (open(x, y, k, dir)) {
                    drop = k;
                } else if (open(x, y, -k, dir)) {
                    drop = -k;
                }
            }
            if (drop == 0) {
                break;
            }
            x += drop;
            y += dir;
        }
        if (Biomes.at(y).tier() != tier) {
            return 0;
        }
        CellWorld world = brush.world;
        count = 0;
        heapSize = 0;
        push(x, y, dir);
        int bottom = y;
        int level = y;
        int[] startOf = new int[rule.deep + 2];
        boolean route = false;
        boolean spilled = false;
        while (heapSize > 0) {
            int next = pop();
            int nx = next & 2047;
            int ny = dir > 0 ? world.h - 1 - (next >> 11) : next >> 11;
            if ((ny - bottom) * dir > 0) {
                // A deeper basin behind the brim: this pool would drain into it.
                heap[heapSize++] = next;
                spilled = true;
                break;
            }
            if ((level - ny) * dir > 0) {
                int depth = (bottom - ny) * dir;
                if (depth > (route && rule.mat != Mat.LAVA ? Math.min(rule.deep, ROUTE_DEPTH) : rule.deep)) {
                    heap[heapSize++] = next;
                    break;
                }
                level = ny;
                startOf[depth] = count;
            }
            taken[count++] = next;
            boolean onRoute = brush.is(nx, ny, Brush.ROUTE);
            boolean keepOut = brush.is(nx, ny, Brush.ROOM)
                    || (rule.mat == Mat.LAVA || rule.mat == Mat.ACID || dir < 0) && brush.is(nx, ny, Brush.ROUTE | Brush.TUNNEL);
            route |= onRoute;
            if (keepOut || count > rule.most || count + 8 > taken.length || heapSize + 8 > heap.length
                    || !spread(nx, ny, dir)) {
                spilled = true;
                break;
            }
        }
        // The level where it stopped is not complete; a spill leaves some brim above the surface.
        int depth = (bottom - level) * dir - (spilled ? rule.brim : 0);
        if (route && dir > 0) {
            depth = Math.min(depth, ROUTE_DEPTH);
        }
        int keep = depth > 0 ? startOf[depth] : 0;
        if (keep < rule.least) {
            keep = 0;
        }
        for (int i = keep; i < count; i++) {
            erase(taken[i], dir);
        }
        for (int i = 0; i < heapSize; i++) {
            erase(heap[i], dir);
        }
        for (int i = 0; i < keep; i++) {
            int py = dir > 0 ? world.h - 1 - (taken[i] >> 11) : taken[i] >> 11;
            brush.put(taken[i] & 2047, py, rule.mat);
        }
        return keep;
    }

    private boolean open(int x, int y, int k, int dir) {
        // All cells up to there must be free, else it is another basin.
        return brush.air(x + k, y) && brush.air(x + Integer.signum(k) * (Math.abs(k) - 1), y) && brush.air(x + k, y + dir)
                && !brush.blocks(x + k / 2, y);
    }

    /** False if the pool would touch another liquid or gas. */
    private boolean spread(int x, int y, int dir) {
        for (int side = 0; side < 4; side++) {
            int nx = x + (side == 0 ? 1 : side == 1 ? -1 : 0);
            int ny = y + (side == 2 ? 1 : side == 3 ? -1 : 0);
            int c = brush.world.get(nx, ny);
            int mat = c & Cell.MAT_MASK;
            if (mat == Mat.AIR) {
                push(nx, ny, dir);
            } else if (c != TEMP && !Materials.blocks(mat)) {
                return false;
            }
        }
        return true;
    }

    /** Marks cells that are only being tried. */
    private static final int TEMP = Cell.withTimer(Mat.WATER, 255);

    private void push(int x, int y, int dir) {
        brush.world.cells[brush.world.idx(x, y)] = TEMP;
        // Deepest first, then left to right.
        int key = (dir > 0 ? brush.world.h - 1 - y : y) << 11 | x;
        int i = heapSize++;
        while (i > 0 && heap[i - 1 >> 1] > key) {
            heap[i] = heap[i - 1 >> 1];
            i = i - 1 >> 1;
        }
        heap[i] = key;
    }

    private int pop() {
        int top = heap[0];
        int last = heap[--heapSize];
        int i = 0;
        while (2 * i + 1 < heapSize) {
            int child = 2 * i + 1;
            if (child + 1 < heapSize && heap[child + 1] < heap[child]) {
                child++;
            }
            if (heap[child] >= last) {
                break;
            }
            heap[i] = heap[child];
            i = child;
        }
        heap[i] = last;
        return top;
    }

    private void erase(int key, int dir) {
        int y = dir > 0 ? brush.world.h - 1 - (key >> 11) : key >> 11;
        brush.world.cells[brush.world.idx(key & 2047, y)] = 0;
    }
}
