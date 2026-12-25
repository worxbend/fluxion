package io.worxbend.lodeember.core.gen;

import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Kind;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.util.Rng;
import java.util.Arrays;

/** Grows ore veins in solid rock. Also used mid-run by {@code sys.vein_guard}, so it must work on a live world. */
public final class VeinGrower {
    private VeinGrower() {}

    /**
     * Turns up to {@code cells} rock cells around a point into ore and returns how many it managed: all of them unless
     * the rock there is too thin. Only plain rock changes; caves, liquids, other ore, bedrock and buildings stay.
     */
    public static int grow(CellWorld world, int x, int y, int mat, int cells, Rng rng) {
        int[] found = select(world, x, y, mat, cells, rng);
        for (int at : found) {
            world.set(at & 0xFFFF, at >>> 16, Cell.of(mat, rng.below(16)));
        }
        return found.length;
    }

    /** How each ore likes to lie in the rock. */
    private record Habit(float stretch, float steepest, int branches, float ragged) {}

    private static Habit habit(int mat) {
        return switch (mat) {
            case Mat.COAL -> new Habit(2.5f, 0.22f, 0, 0.35f);
            case Mat.GOLD -> new Habit(1.9f, 0.8f, 2, 0.5f);
            case Mat.BLASTSPAR -> new Habit(1f, 1.4f, 1, 0.7f);
            case Mat.RIMEGLASS -> new Habit(1.6f, 1.3f, 1, 0.3f);
            case Mat.EMBER -> new Habit(1.2f, 1.5f, 1, 0.45f);
            default -> new Habit(1.45f, 0.6f, 1, 0.8f);
        };
    }

    /** The cells a vein here would take, {@code y << 16 | x} each, nearest to its core first. */
    static int[] select(CellWorld world, int x, int y, int mat, int cells, Rng rng) {
        Habit habit = habit(mat);
        float length = (float) Math.sqrt(cells) * habit.stretch;
        // The core: a bent line with a few branches, as segments x0, y0, x1, y1.
        float[] seg = new float[4 * (4 + 2 * habit.branches)];
        int n = 0;
        float angle = rng.range(-habit.steepest, habit.steepest);
        float px = x - length / 2 * (float) StrictMath.cos(angle);
        float py = y - length / 2 * (float) StrictMath.sin(angle);
        for (int i = 0; i < 4; i++) {
            float a = angle + rng.range(-0.55f, 0.55f);
            n = segment(seg, n, px, py, a, length / 4);
            px = seg[n - 2];
            py = seg[n - 1];
        }
        for (int i = 0; i < habit.branches; i++) {
            int at = 4 * rng.between(1, 3);
            float a = angle + (rng.chance(0.5f) ? 1 : -1) * rng.range(0.6f, 1.3f);
            n = segment(seg, n, seg[at], seg[at + 1], a, length * 0.18f);
            n = segment(seg, n, seg[n - 2], seg[n - 1], a + rng.range(-0.5f, 0.5f), length * 0.14f);
        }
        int radius = (int) (length * 0.75f + Math.sqrt(cells)) + 6;
        int size = 2 * radius + 1;
        boolean[] seen = new boolean[size * size];
        int[] result = new int[cells];
        int count = 0;
        Noise2 noise = new Noise2(rng.next());
        // Always continue at the cell nearest to the core, so that the vein stays in one piece where the rock does.
        long[] heap = new long[256];
        int heapSize = 0;
        for (int ring = 0; ring <= radius * 2 / 3 && count < cells; ring++) {
            for (int k = 0; k < Math.max(1, 8 * ring) && count < cells; k++) {
                int sx = radius + ringX(ring, k);
                int sy = radius + ringY(ring, k);
                if (seen[sy * size + sx] || !host(world.mat(x + sx - radius, y + sy - radius))) {
                    continue;
                }
                seen[sy * size + sx] = true;
                heap = push(heap, heapSize++, 0L << 32 | sy * size + sx);
                while (heapSize > 0 && count < cells) {
                    int at = (int) heap[0];
                    heapSize = pop(heap, heapSize);
                    int cx = at % size;
                    int cy = at / size;
                    result[count++] = y + cy - radius << 16 | x + cx - radius;
                    for (int side = 0; side < 4; side++) {
                        int nx = cx + (side == 0 ? 1 : side == 1 ? -1 : 0);
                        int ny = cy + (side == 2 ? 1 : side == 3 ? -1 : 0);
                        int to = ny * size + nx;
                        if (nx < 0 || ny < 0 || nx >= size || ny >= size || seen[to]) {
                            continue;
                        }
                        seen[to] = true;
                        int wx = x + nx - radius;
                        int wy = y + ny - radius;
                        if (host(world.mat(wx, wy))) {
                            float d = distance(seg, n, wx, wy) * (1 + habit.ragged * noise.at(wx / 5f, wy / 5f)) + 1;
                            heap = push(heap, heapSize++, (long) (d * 256) << 32 | to);
                        }
                    }
                }
            }
        }
        return count == cells ? result : Arrays.copyOf(result, count);
    }

    private static int segment(float[] seg, int n, float x, float y, float angle, float length) {
        seg[n] = x;
        seg[n + 1] = y;
        seg[n + 2] = x + length * (float) StrictMath.cos(angle);
        seg[n + 3] = y + length * (float) StrictMath.sin(angle);
        return n + 4;
    }

    private static float distance(float[] seg, int n, float x, float y) {
        float best = Float.MAX_VALUE;
        for (int i = 0; i < n; i += 4) {
            float dx = seg[i + 2] - seg[i];
            float dy = seg[i + 3] - seg[i + 1];
            float t = Math.clamp(((x - seg[i]) * dx + (y - seg[i + 1]) * dy) / (dx * dx + dy * dy + 0.001f), 0, 1);
            best = Math.min(best, Tube.dist(x - seg[i] - t * dx, y - seg[i + 1] - t * dy));
        }
        return best;
    }

    private static int ringX(int r, int k) {
        return r == 0 ? 0 : k < 2 * r ? k - r : k < 4 * r ? r : k < 6 * r ? 5 * r - k : -r;
    }

    private static int ringY(int r, int k) {
        return r == 0 ? 0 : k < 2 * r ? -r : k < 4 * r ? k - 3 * r : k < 6 * r ? r : 7 * r - k;
    }

    private static long[] push(long[] heap, int i, long key) {
        if (i == heap.length) {
            heap = Arrays.copyOf(heap, 2 * i);
        }
        while (i > 0 && heap[i - 1 >> 1] > key) {
            heap[i] = heap[i - 1 >> 1];
            i = i - 1 >> 1;
        }
        heap[i] = key;
        return heap;
    }

    /** Removes the first entry and returns the new size. */
    private static int pop(long[] heap, int size) {
        long last = heap[--size];
        int i = 0;
        while (2 * i + 1 < size) {
            int child = 2 * i + 1;
            if (child + 1 < size && heap[child + 1] < heap[child]) {
                child++;
            }
            if (heap[child] >= last) {
                break;
            }
            heap[i] = heap[child];
            i = child;
        }
        heap[i] = last;
        return size;
    }

    static boolean host(int mat) {
        return Materials.KIND[mat] == Kind.SOLID && mat != Mat.BUILT_METAL && mat != Mat.PLATFORM && mat != Mat.ROOT
                && mat != Mat.MOSS && !Materials.is(mat, Materials.ORE | Materials.INDESTRUCTIBLE);
    }

    /** Cheap lumps for one vein, -1 to 1. {@link Noise} is too big to make for each. */
    private record Noise2(int seed) {
        float at(float x, float y) {
            int xi = (int) Math.floor(x);
            int yi = (int) Math.floor(y);
            float u = x - xi;
            float v = y - yi;
            return Noise.lerp(Noise.lerp(point(xi, yi), point(xi + 1, yi), u),
                    Noise.lerp(point(xi, yi + 1), point(xi + 1, yi + 1), u), v);
        }

        private float point(int x, int y) {
            return (Rng.mix(seed * 0x9E3779B97F4A7C15L ^ (long) y << 20 ^ x) >>> 40) * 0x1p-23f - 1;
        }
    }
}
