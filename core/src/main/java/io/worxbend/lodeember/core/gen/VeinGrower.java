package io.worxbend.lodeember.core.gen;

import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Kind;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.util.Rng;

/** Grows ore veins in solid rock. Also used mid-run by {@code sys.vein_guard}, so it must work on a live world. */
public final class VeinGrower {
    private VeinGrower() {}

    /** Turns up to {@code cells} rock cells around a point into ore and returns how many it managed. */
    public static int grow(CellWorld world, int x, int y, int mat, int cells, Rng rng) {
        int placed = 0;
        int radius = (int) Math.ceil(Math.sqrt(cells / Math.PI));
        for (int tries = 0; placed < cells && tries < 24; tries++) {
            int bx = x + rng.between(-radius, radius);
            int by = y + rng.between(-radius / 2, radius / 2);
            int r = rng.between(3, 6);
            for (int dy = -r; dy <= r; dy++) {
                for (int dx = -r; dx <= r; dx++) {
                    if (dx * dx + dy * dy <= r * r && placed < cells && host(world.mat(bx + dx, by + dy))) {
                        world.set(bx + dx, by + dy, Cell.of(mat, rng.below(16)));
                        placed++;
                    }
                }
            }
        }
        return placed;
    }

    private static boolean host(int mat) {
        return Materials.KIND[mat] == Kind.SOLID && mat != Mat.BUILT_METAL && mat != Mat.PLATFORM
                && !Materials.is(mat, Materials.ORE | Materials.INDESTRUCTIBLE);
    }
}
