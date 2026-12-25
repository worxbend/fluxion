package io.worxbend.lodeember.core.cell;

import io.worxbend.lodeember.core.util.Rng;

/** What a {@link HeatZone} does to the cells it picks. Runs on the tick thread, before any chunk moves. */
final class Heat {
    private Heat() {}

    static void apply(CellWorld world, HeatZone zone, Rng rng, CellEvents events) {
        int r = zone.radius();
        for (int n = 0; n < zone.intensity(); n++) {
            int dx = rng.between(-r, r);
            int dy = rng.between(-r, r);
            while (dx * dx + dy * dy > r * r) {
                dx = rng.between(-r, r);
                dy = rng.between(-r, r);
            }
            int x = zone.x() + dx;
            int y = zone.y() + dy;
            int c = world.get(x, y);
            if (c != 0) {
                int next = zone.cold() ? chill(c, x, y, events) : heat(c, x, y, events);
                if (next != c) {
                    world.set(x, y, next);
                }
            }
        }
    }

    private static int heat(int c, int x, int y, CellEvents events) {
        int m = Cell.mat(c);
        switch (m) {
            case Mat.GOLD -> {
                events.add(CellEvents.Type.ORE_MELTED, x, y, m);
                return to(Mat.MOLTEN_GOLD, c);
            }
            case Mat.MOLTEN_GOLD -> {
                return Cell.withTimer(c, Materials.LASTS[m]);
            }
            case Mat.ICE, Mat.SNOW -> {
                return to(Mat.WATER, c);
            }
            case Mat.RIMEGLASS -> {
                events.add(CellEvents.Type.ORE_BURNT, x, y, m);
                return to(Mat.WATER, c);
            }
            case Mat.CRYO -> {
                return 0;
            }
            case Mat.METHANE -> {
                events.add(CellEvents.Type.GAS_IGNITED, x, y, m);
                return to(Mat.FIRE, c);
            }
            case Mat.BLASTSPAR -> {
                if (Cell.timer(c) != 0) {
                    return c;
                }
                events.add(CellEvents.Type.FUSE_LIT, x, y, m);
                return Cell.withTimer(c, Cell.FUSE_FULL);
            }
            default -> {
                return Materials.FLAMMABLE[m] > 0 ? c | Cell.BURNING : c;
            }
        }
    }

    private static int chill(int c, int x, int y, CellEvents events) {
        int m = Cell.mat(c);
        switch (m) {
            case Mat.WATER -> {
                return to(Mat.ICE, c);
            }
            case Mat.LAVA -> {
                return to(Mat.OBSIDIAN, c);
            }
            case Mat.MOLTEN_GOLD -> {
                events.add(CellEvents.Type.ORE_SET, x, y, Mat.GOLD);
                return to(Mat.GOLD, c);
            }
            case Mat.EMBER -> {
                events.add(CellEvents.Type.QUENCHED, x, y, m);
                return Cell.withTimer(to(Mat.EMBER_QUENCHED, c), Cell.QUENCH_FULL);
            }
            case Mat.STEAM -> {
                return to(Mat.WATER, c);
            }
            case Mat.FIRE -> {
                return 0;
            }
            default -> {
                return Cell.lit(c) ? Cell.withTimer(c, 0) : c & ~Cell.BURNING;
            }
        }
    }

    private static int to(int mat, int old) {
        return CellWorld.fresh(mat, Cell.shade(old));
    }
}
