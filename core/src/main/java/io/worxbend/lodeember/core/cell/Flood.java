package io.worxbend.lodeember.core.cell;

/** Fills rows of the world without simulating a pour. Used by the ember tide and the boss arena. */
public final class Flood {
    private Flood() {}

    /**
     * Turns every open, gas, powder and liquid cell of rows {@code y0} (inclusive) to {@code y1} (exclusive) into a
     * liquid. Solids stay. Only the first row is woken: what is below it is full and at rest.
     */
    public static void rows(CellWorld world, int y0, int y1, int liquid) {
        area(world, 0, y0, world.w, y1, liquid);
    }

    /** {@link #rows} between two columns, {@code x1} exclusive. For the boss arena, whose lava rises on its own. */
    public static void area(CellWorld world, int x0, int y0, int x1, int y1, int liquid) {
        x0 = Math.max(0, x0);
        x1 = Math.min(world.w, x1);
        for (int y = Math.max(0, y0); y < Math.min(world.h, y1); y++) {
            int row = world.idx(0, y);
            for (int x = x0; x < x1; x++) {
                int i = row + x;
                if (Materials.KIND[world.cells[i] & Cell.MAT_MASK] != Kind.SOLID) {
                    world.cells[i] = Cell.of(liquid, shade(x, y));
                }
            }
        }
        world.wake(x0, y0 - 1, x1 - 1, y0);
    }

    /** Without stripes, and without a random stream. */
    private static int shade(int x, int y) {
        int n = x * 374_761_393 + y * 668_265_263;
        n = (n ^ n >>> 13) * 1_274_126_177;
        return n >>> 16;
    }
}
