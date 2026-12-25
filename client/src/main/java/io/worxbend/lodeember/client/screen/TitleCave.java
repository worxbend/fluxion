package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.gen.Layout;
import io.worxbend.lodeember.core.gen.Place;
import io.worxbend.lodeember.core.gen.WorldGen;
import io.worxbend.lodeember.core.util.Rng;
import java.util.List;
import java.util.function.DoubleConsumer;

/**
 * The living picture behind the title: a cave with falling water, sand and lava, and the prospector in the middle whose
 * lamp follows the pointer. It is a real run in a small world, so it always looks like the game. The whole world counts
 * as base, which keeps the swarm away; the buildings stand out of sight on the left.
 */
final class TitleCave implements WorldGen, Layout {
    private static final int W = 1280;
    private static final int H = 384;
    /** Where the prospector stands. */
    static final int X = 960;
    static final int FLOOR = 236;

    private static final int WATER = X - 58;
    private static final int SAND = X + 78;
    private static final int LAVA = X + 196;

    @Override
    public Result generate(RunSpec spec, DoubleConsumer progress) {
        CellWorld world = new CellWorld(W, H);
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                int mat = y >= H - 16 || x < 16 || x >= W - 16 ? Mat.BEDROCK : rock(x, y);
                if (mat != Mat.AIR) {
                    world.put(x, y, mat);
                }
            }
        }
        fill(world, WATER - 24, FLOOR + 14, 48, 26, Mat.WATER);
        fill(world, X + 124, FLOOR + 22, 116, 22, Mat.LAVA);
        for (int[] ore : new int[][] {{X - 150, 150, Mat.GOLD}, {X - 20, 268, Mat.IRON}, {X + 40, 122, Mat.RIMEGLASS}, {X + 100, 274, Mat.EMBER},
                {X + 150, 118, Mat.GOLD}, {X - 190, 228, Mat.COAL}, {X - 150, 312, Mat.BLASTSPAR}, {X + 225, 190, Mat.EMBER}}) {
            vein(world, ore[0], ore[1], ore[2]);
        }
        world.sleepAll();
        return new Result(world, this, new Report(1, List.of(), 0));
    }

    private static int rock(int x, int y) {
        double ragged = 5 * Math.sin(x * 0.11) + 4 * Math.sin(x * 0.037 + 2) + 3 * Math.sin(x * 0.29);
        // A hall that opens to the right; the left, where the menu is, stays solid.
        double left = X - 132 + 8 * Math.sin(y * 0.09) + 5 * Math.sin(y * 0.31);
        double ceiling = 132 + ragged + Math.max(0, X - 60 - x) * 0.35 - Math.max(0, x - X) * 0.05;
        double floor = FLOOR + (Math.abs(x - X) < 22 ? 0 : ragged * 0.4);
        if (Math.abs(x - WATER) < 24) {
            floor = FLOOR + 40;
        }
        if (x > X + 104 && x < X + 262) {
            floor = FLOOR + 14 + Math.min(30, Math.min(x - X - 104, X + 262 - x));
        }
        boolean ledge = x > X + 118 && x < X + 176 && Math.abs(y - 200 - ragged * 0.3) < 7;
        if (x > left && y > ceiling && y < floor && !ledge) {
            return Mat.AIR;
        }
        if (x + 26 * BiomeStrip.noise(x / 14.0, y / 11.0, 3) > X + 112) {
            return Mat.BASALT;
        }
        return y > ceiling && y < ceiling + 3 && x > left || y >= floor && y < floor + 2 && x > left && x < X + 60 ? Mat.MOSS : Mat.STONE;
    }

    private static void vein(CellWorld world, int x, int y, int mat) {
        for (int dy = -9; dy <= 9; dy++) {
            for (int dx = -17; dx <= 17; dx++) {
                double d = dx * dx / 280.0 + dy * dy / 80.0 + (Rng.mix((y + dy) / 3 * 997L + (x + dx) / 3) & 255) / 400.0;
                int here = world.mat(x + dx, y + dy);
                if (d < 1 && (here == Mat.STONE || here == Mat.BASALT)) {
                    world.put(x + dx, y + dy, mat);
                }
            }
        }
    }

    private static void fill(CellWorld world, int x, int y, int w, int h, int mat) {
        for (int yy = y; yy < y + h; yy++) {
            for (int xx = x; xx < x + w; xx++) {
                if (world.mat(xx, yy) == Mat.AIR) {
                    world.put(xx, yy, mat);
                }
            }
        }
    }

    /** Keeps the falls going: new cells at the top, old ones gone at the bottom. Between two ticks of the run. */
    static void flow(RunContext run) {
        CellWorld world = run.world();
        long t = run.tick();
        for (int i = 0; i < 30; i++) {
            open(world, WATER + i % 3, 122 + i / 3, Mat.WATER);
        }
        for (int i = 0; i < 16; i++) {
            open(world, LAVA + i % 2, 118 + i / 2, Mat.LAVA);
        }
        if (t % 5 == 0) {
            open(world, SAND + (int) (t / 5 % 2), 126, Mat.SAND);
        }
        level(world, WATER - 24, WATER + 24, FLOOR + 13, Mat.WATER);
        level(world, X + 106, X + 260, FLOOR + 21, Mat.LAVA);
        level(world, SAND - 40, SAND + 26, FLOOR - 16, Mat.SAND);
    }

    /** Clears the chimney above a spring and lets one cell out. */
    private static void open(CellWorld world, int x, int y, int mat) {
        for (int yy = y; yy < y + 26; yy++) {
            if (world.mat(x, yy) == Mat.STONE || world.mat(x, yy) == Mat.BASALT || world.mat(x, yy) == Mat.MOSS) {
                world.put(x, yy, Mat.AIR);
            }
        }
        if (world.mat(x, y) == Mat.AIR) {
            world.put(x, y, mat);
        }
    }

    /** Takes out what rises above a line. */
    private static void level(CellWorld world, int x0, int x1, int y, int mat) {
        for (int x = x0; x < x1; x++) {
            if (world.mat(x, y) == mat && world.mat(x, y + 1) == mat) {
                world.put(x, y, Mat.AIR);
            }
        }
    }

    @Override
    public int baseX() {
        return 250;
    }

    @Override
    public int groundY() {
        return 300;
    }

    @Override
    public int shaftX() {
        return 500;
    }

    @Override
    public int tierAt(int x, int y) {
        return 1;
    }

    @Override
    public List<Place> places() {
        return List.of();
    }

    @Override
    public boolean inBase(float x, float y) {
        return true;
    }
}
