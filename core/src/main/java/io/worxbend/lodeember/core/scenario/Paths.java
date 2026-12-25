package io.worxbend.lodeember.core.scenario;

import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Kind;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;

/**
 * Ways for {@link Miner} on squares of 8 px, through caves where there are some and through rock where that is quicker.
 * A cost of 1 is one square walked, about 0.09 s.
 */
final class Paths {
    static final int G = 8;
    private static final float WALL = 1e6f;
    /** Drilling a square of 1 E per px takes this much longer than walking it. */
    private static final float DIG = 1.4f;

    private final CellWorld world;
    private final int w;
    private final int h;
    private final float[] cost;
    private final int[] from;
    /** Heap of squares by estimate. */
    private int[] heap = new int[4096];
    private float[] keys = new float[4096];
    private int size;
    /** Rows below this are lava, or soon will be. */
    int floor;

    Paths(CellWorld world) {
        this.world = world;
        w = world.w / G;
        h = world.h / G;
        floor = world.h;
        cost = new float[w * h];
        from = new int[w * h];
    }

    /** Squares from a place to another, feet at the bottom of a square. Empty if there is no way. */
    Deque<int[]> find(float x, float footY, float toX, float toFootY) {
        int start = at(x, footY);
        int goal = at(toX, toFootY);
        Deque<int[]> way = new ArrayDeque<>();
        if (!search(start, goal)) {
            return way;
        }
        for (int n = goal; n != start; n = from[n]) {
            way.addFirst(new int[] {n % w * G + G / 2, n / w * G + G});
        }
        return way;
    }

    /** What the last {@link #find} came to. */
    float length(float toX, float toFootY) {
        return cost[at(toX, toFootY)];
    }

    private int at(float x, float footY) {
        return Math.clamp((int) (footY - 1) / G, 2, h - 1) * w + Math.clamp((int) x / G, 1, w - 2);
    }

    private boolean search(int start, int goal) {
        Arrays.fill(cost, Float.MAX_VALUE);
        cost[start] = 0;
        size = 0;
        push(start, 0);
        int gx = goal % w;
        int gy = goal / w;
        while (size > 0) {
            int n = heap[0];
            float key = keys[0];
            drop();
            if (n == goal) {
                return true;
            }
            int x = n % w;
            int y = n / w;
            if (key > cost[n] + Math.abs(gx - x) + Math.abs(gy - y) + 1e-3f) {
                continue;
            }
            step(n, x + 1, y, 1, gx, gy);
            step(n, x - 1, y, 1, gx, gy);
            step(n, x, y + 1, 1, gx, gy);
            step(n, x, y - 1, 1.6f, gx, gy);
        }
        return false;
    }

    private void step(int from0, int x, int y, float base, int gx, int gy) {
        if (x < 1 || y < 2 || x > w - 2 || y > h - 3) {
            return;
        }
        int n = y * w + x;
        float c = cost[from0] + base + price(x, y) + (base > 1 ? height(x, y) : 0);
        if (c < cost[n] && c < WALL) {
            cost[n] = c;
            from[n] = from0;
            push(n, c + Math.abs(gx - x) + Math.abs(gy - y));
        }
    }

    /** A tank carries 190 px: in the open far above any floor there is no going up. */
    private float height(int x, int y) {
        for (int k = 1; k <= 16; k++) {
            if (Materials.blocks(world.mat(x * G + 4, (y + k) * G + 4))) {
                return 0;
            }
        }
        for (int side = -2; side <= 2; side += 4) {
            if (Materials.blocks(world.mat((x + side) * G + 4, y * G + 4))) {
                return 2;
            }
        }
        return 30;
    }

    private float price(int x, int y) {
        float sum = 0;
        for (int py = (y - 1) * G + 1; py < (y + 1) * G; py += 3) {
            for (int px = x * G - 3; px < x * G + G + 3; px += 3) {
                int m = world.mat(px, py);
                if (Materials.KIND[m] == Kind.EMPTY) {
                    continue;
                }
                if (m == Mat.BEDROCK) {
                    return WALL;
                }
                sum += Materials.is(m, Materials.HOT) ? 40 : m == Mat.ACID ? 12 : m == Mat.BUILT_METAL ? 30
                        : m == Mat.BLASTSPAR ? 20 : Materials.is(m, Materials.CHOKES) || Materials.KIND[m] == Kind.LIQUID ? 0.6f
                        : Materials.DIG_E16[m] / 16f * DIG;
            }
        }
        return sum / 30 + scorch(x, y) + ((y + 1) * G > floor ? 200 : 0);
    }

    /** Lava next to a square, or under it with nothing between. */
    private float scorch(int x, int y) {
        for (int side = -2; side <= 2; side++) {
            if (Materials.is(world.mat((x + side) * G + 4, y * G + 4), Materials.HOT)) {
                return 12;
            }
        }
        for (int k = 1; k <= 14; k++) {
            int m = world.mat(x * G + 4, (y + k) * G + 4);
            if (Materials.is(m, Materials.HOT)) {
                return 6;
            }
            if (Materials.blocks(m)) {
                return 0;
            }
        }
        return 0;
    }

    private void push(int n, float key) {
        if (size == heap.length) {
            heap = Arrays.copyOf(heap, 2 * size);
            keys = Arrays.copyOf(keys, 2 * size);
        }
        int i = size++;
        while (i > 0 && keys[(i - 1) / 2] > key) {
            heap[i] = heap[(i - 1) / 2];
            keys[i] = keys[(i - 1) / 2];
            i = (i - 1) / 2;
        }
        heap[i] = n;
        keys[i] = key;
    }

    private void drop() {
        int n = heap[--size];
        float key = keys[size];
        int i = 0;
        while (2 * i + 1 < size) {
            int c = 2 * i + 1;
            if (c + 1 < size && keys[c + 1] < keys[c]) {
                c++;
            }
            if (keys[c] >= key) {
                break;
            }
            heap[i] = heap[c];
            keys[i] = keys[c];
            i = c;
        }
        heap[i] = n;
        keys[i] = key;
    }
}
