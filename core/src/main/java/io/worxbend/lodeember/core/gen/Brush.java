package io.worxbend.lodeember.core.gen;

import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Kind;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;

/** Writes cells without waking them, and remembers what each 4 x 4 px block is reserved for. */
final class Brush {
    /** Part of the main route: no lava, no acid, nothing that narrows it. */
    static final byte ROUTE = 1;
    /** Inside a room: no liquid but its own, no dressing. */
    static final byte ROOM = 1 << 1;
    /** Belongs to a closed room: tunnels and veins keep out. */
    static final byte SEALED = 1 << 2;
    /** A tunnel that some room needs. */
    static final byte TUNNEL = 1 << 3;
    /** The wall of a closed room: nothing carves it. */
    static final byte WALL = 1 << 4;

    final CellWorld world;
    private final byte[] flags;
    private final int flagsW;

    Brush(CellWorld world) {
        this.world = world;
        flagsW = world.w >> 2;
        flags = new byte[flagsW * (world.h >> 2)];
    }

    int mat(int x, int y) {
        return world.mat(x, y);
    }

    boolean air(int x, int y) {
        return world.mat(x, y) == Mat.AIR;
    }

    boolean solid(int x, int y) {
        return Materials.KIND[world.mat(x, y)] == Kind.SOLID;
    }

    /** Solid or powder. */
    boolean blocks(int x, int y) {
        return Materials.blocks(world.mat(x, y));
    }

    /** Leaves bedrock alone. */
    void put(int x, int y, int mat) {
        if (world.inside(x, y)) {
            int i = world.idx(x, y);
            if ((world.cells[i] & Cell.MAT_MASK) != Mat.BEDROCK) {
                world.cells[i] = CellWorld.fresh(mat, shade(x, y));
            }
        }
    }

    static int shade(int x, int y) {
        return (int) (io.worxbend.lodeember.core.util.Rng.mix((long) y << 16 | x) >>> 60);
    }

    void rect(int x, int y, int w, int h, int mat) {
        for (int yy = y; yy < y + h; yy++) {
            for (int xx = x; xx < x + w; xx++) {
                put(xx, yy, mat);
            }
        }
    }

    void disc(float cx, float cy, float r, int mat) {
        for (int y = (int) Math.floor(cy - r); y <= cy + r; y++) {
            for (int x = (int) Math.floor(cx - r); x <= cx + r; x++) {
                if ((x - cx) * (x - cx) + (y - cy) * (y - cy) <= r * r) {
                    put(x, y, mat);
                }
            }
        }
    }

    boolean is(int x, int y, int flag) {
        return world.inside(x, y) && (flags[(y >> 2) * flagsW + (x >> 2)] & flag) != 0;
    }

    /** Marks every block that the rectangle touches. */
    void flag(int x, int y, int w, int h, int flag) {
        int x1 = Math.min(world.w - 1, x + w - 1) >> 2;
        int y1 = Math.min(world.h - 1, y + h - 1) >> 2;
        for (int by = Math.max(0, y) >> 2; by <= y1; by++) {
            for (int bx = Math.max(0, x) >> 2; bx <= x1; bx++) {
                flags[by * flagsW + bx] |= (byte) flag;
            }
        }
    }
}
