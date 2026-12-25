package io.worxbend.lodeember.client.render;

import io.worxbend.lodeember.client.sprite.TileNoise;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.gen.Layout;
import io.worxbend.lodeember.core.gen.Place;
import io.worxbend.lodeember.core.gen.WorldGen;
import java.util.List;
import java.util.function.DoubleConsumer;

/**
 * One cave as large as the screen, for judging pictures: the scene of docs/design/mock-scene.png in the rock of any
 * layer. Its upper left corner is at {@link #X}, {@link #y()}.
 *
 * @param tier 1 to 4, or 0 for the mix of cold stone and hot basalt in the design picture
 */
record Cavern(int tier) implements WorldGen, Layout {
    static final int X = 160;
    private static final int W = 480;
    private static final int H = 270;
    private static final TileNoise N = new TileNoise(512, 512);

    int y() {
        return switch (tier) {
            case 1 -> 1000;
            case 2 -> 2100;
            case 3, 0 -> 3600;
            default -> 5000;
        };
    }

    @Override
    public Result generate(RunSpec spec, DoubleConsumer progress) {
        CellWorld world = new CellWorld(832, y() + H + 200 + 63 & -64);
        for (int y = 0; y < world.h; y++) {
            for (int x = 0; x < world.w; x++) {
                int mat = y < groundY() ? Mat.AIR : y > y() - 100 ? cell(x - X, y - y()) : Mat.STONE;
                if (mat != Mat.AIR) {
                    world.put(x, y, mat);
                }
            }
        }
        for (int x = 0; x < W; x++) {
            moss(world, X + x);
        }
        world.sleepAll();
        return new Result(world, this, new Report(1, List.of(), 0));
    }

    private static float ellipse(float x, float y, float cx, float cy, float rx, float ry) {
        float a = (x - cx) / rx;
        float b = (y - cy) / ry;
        return 1 - (float) Math.sqrt(a * a + b * b);
    }

    private static float bump(float v, float size, int seed) {
        return N.smooth(v + 60, 8, size, 8, seed) - 0.5f;
    }

    private static float cloud(int x, int y, float sx, float sy, int seed) {
        return N.fractal(x + 120, y + 120, sx, sy, seed);
    }

    private int cell(int x, int y) {
        float rough = (cloud(x, y, 26, 22, 3) - 0.5f) * 0.75f + (cloud(x, y, 8, 8, 8) - 0.5f) * 0.2f;
        float d = Math.max(ellipse(x, y, 240, 116, 165, 66), ellipse(x, y, 95, 128, 72, 46));
        d = Math.max(d, Math.max(ellipse(x, y, 390, 150, 88, 80), ellipse(x, y, 258, 30, 34, 70) * 0.9f));
        d = Math.max(d, Math.max(ellipse(x, y, 180, 196, 62, 42), ellipse(x, y, 20, 90, 60, 26) * 0.8f));
        d = Math.max(d, ellipse(x, y, 470, 96, 50, 28));
        boolean air = d + rough > 0.06f;
        if (y > 168 + bump(x, 9, 4) * 7 && x < 136 + bump(y, 6, 4) * 9) {
            air = false;
        }
        if (y > 172 + bump(x, 11, 5) * 9 && x > 236 && x < 322 + (y - 172) * 0.35f) {
            air = false;
        }
        float bank = (cloud(x, y, 18, 14, 23) - 0.5f) * 26;
        float shore = 330 + bank + (y - 205) * 0.35f;
        if (y > 205 && x > shore && y < 250 + bump(x, 15, 5) * 16) {
            air = true;
        }
        if (y > 256 || y > 205 && x > 250 && x <= shore) {
            air = false;
        }
        if (x > 404 && y > 150 + bump(x, 10, 5) * 8 && y < 176 + (x - 404) * 0.25f) {
            air = false;
        }
        if (air) {
            return x > 300 && y > 222 ? pool(true) : x > 120 && x < 250 && y > 205 ? pool(false) : Mat.AIR;
        }
        float vein = cloud(x, y, 9, 7, 55) * 0.55f - 0.1f + Math.max(Math.max(ellipse(x, y, 352, 72, 34, 20), ellipse(x, y, 84, 206, 40, 17)),
                Math.max(ellipse(x, y, 268, 208, 24, 16), ellipse(x, y, 22, 58, 24, 14)));
        if (vein > 0.42f) {
            return ore(x);
        }
        return rock(x, y, cloud(x, y, 26, 24, 31));
    }

    private int pool(boolean right) {
        return switch (tier) {
            case 1 -> Mat.WATER;
            case 2 -> right ? Mat.OIL : Mat.WATER;
            case 3 -> right ? Mat.CRYO : Mat.WATER;
            case 4 -> right ? Mat.LAVA : Mat.OIL;
            default -> right ? Mat.LAVA : Mat.WATER;
        };
    }

    private int ore(int x) {
        return switch (tier) {
            case 1 -> x > 200 ? Mat.IRON : Mat.COAL;
            case 2 -> x > 300 ? Mat.BLASTSPAR : x > 200 ? Mat.IRON : Mat.GOLD;
            case 3 -> x > 300 ? Mat.GOLD : Mat.RIMEGLASS;
            case 4 -> x > 200 ? Mat.EMBER : Mat.IRON;
            default -> Mat.GOLD;
        };
    }

    private int rock(int x, int y, float n) {
        return switch (tier) {
            case 1 -> n > 0.56f ? Mat.STONE : n < 0.4f ? Mat.CLAY : Mat.LOAM;
            case 2 -> n > 0.6f ? Mat.STONE : Mat.SANDSTONE;
            case 3 -> n > 0.55f ? Mat.ICE : n < 0.34f ? Mat.QUARTZ : Mat.STONE;
            case 4 -> n > 0.6f ? Mat.OBSIDIAN : Mat.BASALT;
            default -> x + (n - 0.5f) * 130 + y * 0.45f > 405 ? Mat.BASALT : Mat.STONE;
        };
    }

    private void moss(CellWorld world, int x) {
        int film = switch (tier) {
            case 0, 1 -> Mat.MOSS;
            case 2 -> Mat.SAND;
            case 3 -> Mat.SNOW;
            default -> Mat.ASH;
        };
        for (int y = y() + 20; y < y() + H; y++) {
            boolean floor = world.mat(x, y - 1) == Mat.AIR && WorldPainter.solid(world.mat(x, y));
            if (floor && world.mat(x, y) != Mat.BASALT) {
                int deep = Math.round((N.smooth(x, y, 11, 20, 61) - 0.42f) * 14);
                for (int k = 0; k < Math.min(4, deep); k++) {
                    if (WorldPainter.solid(world.mat(x, y + k))) {
                        world.put(x, y + k, film);
                    }
                }
            }
        }
    }

    @Override
    public int baseX() {
        return 400;
    }

    @Override
    public int groundY() {
        return 320;
    }

    @Override
    public int shaftX() {
        return 700;
    }

    @Override
    public int tierAt(int x, int y) {
        return y < groundY() ? 0 : Math.max(1, tier);
    }

    @Override
    public List<Place> places() {
        return List.of();
    }
}
