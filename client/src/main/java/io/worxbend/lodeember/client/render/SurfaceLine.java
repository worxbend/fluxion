package io.worxbend.lodeember.client.render;

import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Mat;

/**
 * Where the open sky ends, for each column of the world. Read once from the untouched world, so that a hole dug later
 * shows rock behind it and not the sky.
 */
final class SurfaceLine {
    /** Openings narrower than twice this are holes in the ground, such as the shaft mouth. */
    private static final int HOLE = 40;

    private SurfaceLine() {}

    static int[] of(CellWorld world, int groundY) {
        int lowest = Math.min(world.h - 1, groundY + 130);
        int[] first = new int[world.w];
        for (int x = 0; x < world.w; x++) {
            int y = 0;
            while (y < lowest && !ground(world.mat(x, y))) {
                y++;
            }
            first[x] = y;
        }
        // Closing: raise holes to the level of their rims, then give wide valleys back.
        return sweep(sweep(first, true), false);
    }

    /** Trees and snow stand on the ground, they are not it. */
    private static boolean ground(int mat) {
        return WorldPainter.solid(mat) && mat != Mat.ROOT && mat != Mat.MOSS && mat != Mat.BUILT_METAL && mat != Mat.PLATFORM;
    }

    private static int[] sweep(int[] in, boolean highest) {
        int[] out = new int[in.length];
        for (int x = 0; x < in.length; x++) {
            int best = in[x];
            for (int i = Math.max(0, x - HOLE); i <= Math.min(in.length - 1, x + HOLE); i++) {
                best = highest ? Math.min(best, in[i]) : Math.max(best, in[i]);
            }
            out[x] = best;
        }
        return out;
    }
}
