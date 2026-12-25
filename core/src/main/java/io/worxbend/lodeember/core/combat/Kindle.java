package io.worxbend.lodeember.core.combat;

import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;

/** Sparks: sets fire to what burns. The cell simulation takes it from there. */
public final class Kindle {
    private Kindle() {}

    /**
     * Lights gas and flammable cells in a square around a point.
     *
     * @param max how many cells to light at most
     * @return how many caught fire
     */
    public static int at(CellWorld world, int x, int y, int radius, int max) {
        int lit = 0;
        for (int yy = y - radius; yy <= y + radius && lit < max; yy++) {
            for (int xx = x - radius; xx <= x + radius && lit < max; xx++) {
                lit += light(world, xx, yy) ? 1 : 0;
            }
        }
        return lit;
    }

    /** Lights gas only: the small spark of a rivet. */
    public static void gas(CellWorld world, int x, int y, int radius) {
        for (int yy = y - radius; yy <= y + radius; yy++) {
            for (int xx = x - radius; xx <= x + radius; xx++) {
                if (world.mat(xx, yy) == Mat.METHANE) {
                    world.put(xx, yy, Mat.FIRE);
                }
            }
        }
    }

    private static boolean light(CellWorld world, int x, int y) {
        int c = world.get(x, y);
        int m = Cell.mat(c);
        if (m == Mat.METHANE) {
            world.put(x, y, Mat.FIRE);
            return true;
        }
        if (Materials.FLAMMABLE[m] > 0 && !Cell.burning(c)) {
            world.set(x, y, c | Cell.BURNING);
            return true;
        }
        return false;
    }
}
