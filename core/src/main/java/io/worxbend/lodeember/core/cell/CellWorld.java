package io.worxbend.lodeember.core.cell;

import io.worxbend.lodeember.core.util.Rng;
import java.util.Arrays;

/**
 * The grid of cells. 1 cell = 1 px; y grows downward. Written on the tick thread between {@link CellSim} steps, or by
 * one world generator before the run starts.
 *
 * <p>A bedrock border of {@link #PAD} cells surrounds the world, so hot loops may read that far without bounds checks.
 * Each 64 x 64 chunk collects a dirty rectangle of cells to look at in the next step; an untouched chunk sleeps.
 */
public final class CellWorld {
    public static final int DEFAULT_W = 2048;
    public static final int DEFAULT_H = 6144;
    public static final int PAD = 32;
    public static final int CHUNK_SHIFT = 6;
    public static final int CHUNK = 1 << CHUNK_SHIFT;

    public final int w;
    public final int h;
    /** Cells per row of {@link #cells}, border included. */
    public final int stride;
    public final int chunksX;
    public final int chunksY;
    /** Raw packed cells for hot loops, indexed with {@link #idx}. Writers must wake what they change. */
    public final int[] cells;

    /** Next tick's dirty rectangles, chunk-local and inclusive; empty when maxX is below minX. */
    final byte[] dirtyMinX;
    final byte[] dirtyMinY;
    final byte[] dirtyMaxX;
    final byte[] dirtyMaxY;

    /** An all-air world. Sizes must be multiples of 64. */
    public CellWorld(int w, int h) {
        if (w <= 0 || h <= 0 || (w & CHUNK - 1) != 0 || (h & CHUNK - 1) != 0) {
            throw new IllegalArgumentException("World size must be a multiple of 64: " + w + " x " + h);
        }
        this.w = w;
        this.h = h;
        stride = w + 2 * PAD;
        chunksX = w >> CHUNK_SHIFT;
        chunksY = h >> CHUNK_SHIFT;
        cells = new int[stride * (h + 2 * PAD)];
        Arrays.fill(cells, Mat.BEDROCK);
        for (int y = 0; y < h; y++) {
            Arrays.fill(cells, idx(0, y), idx(0, y) + w, 0);
        }
        int n = chunksX * chunksY;
        dirtyMinX = new byte[n];
        dirtyMinY = new byte[n];
        dirtyMaxX = new byte[n];
        dirtyMaxY = new byte[n];
        Arrays.fill(dirtyMinX, (byte) CHUNK);
        Arrays.fill(dirtyMinY, (byte) CHUNK);
        Arrays.fill(dirtyMaxX, (byte) -1);
        Arrays.fill(dirtyMaxY, (byte) -1);
    }

    public int idx(int x, int y) {
        return (y + PAD) * stride + x + PAD;
    }

    public boolean inside(int x, int y) {
        return x >= 0 && y >= 0 && x < w && y < h;
    }

    /** Packed cell; outside the world this is bedrock. */
    public int get(int x, int y) {
        return inside(x, y) ? cells[idx(x, y)] : Mat.BEDROCK;
    }

    /** Material id; outside the world this is bedrock. */
    public int mat(int x, int y) {
        return get(x, y) & Cell.MAT_MASK;
    }

    /** Writes a packed cell and wakes the 3 x 3 around it. Ignored outside the world and on bedrock. */
    public void set(int x, int y, int cell) {
        if (!inside(x, y)) {
            return;
        }
        int i = idx(x, y);
        if ((cells[i] & Cell.MAT_MASK) == Mat.BEDROCK) {
            return;
        }
        cells[i] = cell;
        wake(x - 1, y - 1, x + 1, y + 1);
    }

    /** {@link #set} with a fresh cell: shade from the position, default life or timer for the material. */
    public void put(int x, int y, int mat) {
        set(x, y, fresh(mat, (int) (Rng.mix((long) y << 16 | x) >>> 60)));
    }

    /** A new cell of a material with its starting life or timer. */
    public static int fresh(int mat, int shade) {
        return Cell.of(mat, shade) | Materials.FRESH[mat];
    }

    /** Has the next step look at this rectangle (inclusive, clipped). */
    public void wake(int x0, int y0, int x1, int y1) {
        x0 = Math.max(x0, 0);
        y0 = Math.max(y0, 0);
        x1 = Math.min(x1, w - 1);
        y1 = Math.min(y1, h - 1);
        if (x0 > x1 || y0 > y1) {
            return;
        }
        for (int cy = y0 >> CHUNK_SHIFT; cy <= y1 >> CHUNK_SHIFT; cy++) {
            for (int cx = x0 >> CHUNK_SHIFT; cx <= x1 >> CHUNK_SHIFT; cx++) {
                int c = cy * chunksX + cx;
                int left = cx << CHUNK_SHIFT;
                int top = cy << CHUNK_SHIFT;
                wakeChunk(c, Math.max(x0 - left, 0), Math.max(y0 - top, 0),
                        Math.min(x1 - left, CHUNK - 1), Math.min(y1 - top, CHUNK - 1));
            }
        }
    }

    /** Adds a chunk-local rectangle to what the next step looks at in one chunk. */
    void wakeChunk(int c, int x0, int y0, int x1, int y1) {
        dirtyMinX[c] = (byte) Math.min(dirtyMinX[c], x0);
        dirtyMinY[c] = (byte) Math.min(dirtyMinY[c], y0);
        dirtyMaxX[c] = (byte) Math.max(dirtyMaxX[c], x1);
        dirtyMaxY[c] = (byte) Math.max(dirtyMaxY[c], y1);
    }

    public boolean awake(int chunkX, int chunkY) {
        int c = chunkY * chunksX + chunkX;
        return dirtyMaxX[c] >= dirtyMinX[c];
    }

    public int awakeChunks() {
        int n = 0;
        for (int c = 0; c < dirtyMinX.length; c++) {
            if (dirtyMaxX[c] >= dirtyMinX[c]) {
                n++;
            }
        }
        return n;
    }

    /** Forgets every dirty rectangle. For generators, once everything they placed is at rest. */
    public void sleepAll() {
        for (int c = 0; c < dirtyMinX.length; c++) {
            sleep(c);
        }
    }

    void sleep(int chunk) {
        dirtyMinX[chunk] = CHUNK;
        dirtyMinY[chunk] = CHUNK;
        dirtyMaxX[chunk] = -1;
        dirtyMaxY[chunk] = -1;
    }

    /** Hash of every cell, for determinism tests. */
    public long hash() {
        long hash = 1;
        for (int c : cells) {
            hash = hash * 0x100000001b3L ^ c;
        }
        return hash;
    }
}
