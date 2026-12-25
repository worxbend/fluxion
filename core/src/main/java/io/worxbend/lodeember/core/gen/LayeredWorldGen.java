package io.worxbend.lodeember.core.gen;

import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.util.Rng;
import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleConsumer;
import java.util.stream.IntStream;

/**
 * Baseline world: layered rock, noise caves, one shaft to the bottom, gate rooms, veins and a few resting lakes.
 *
 * <p>Still to do (world workstream): the plan, validation and repair of engine.md 11, hazards, points of interest,
 * mission rooms and real surface dressing.
 */
public final class LayeredWorldGen implements WorldGen {
    private static final int GROUND = 384;
    private static final int BASE_X = 1024;
    private static final int BASE_HALF = 210;
    private static final int SHAFT_X = 1290;
    private static final int FLOOR = 6000;
    private static final int SIDE = 16;

    @Override
    public Result generate(RunSpec spec, DoubleConsumer progress) {
        long start = System.nanoTime();
        CellWorld world = new CellWorld(CellWorld.DEFAULT_W, CellWorld.DEFAULT_H);
        rock(world, spec.seed(), progress);
        List<Place> places = new ArrayList<>();
        veins(world, Rng.of(spec.seed(), "gen.veins"), places);
        route(world, Rng.of(spec.seed(), "gen.route"), places);
        lakes(world, Rng.of(spec.seed(), "gen.lakes"));
        base(world);
        // The world starts asleep: everything above was placed at rest.
        world.sleepAll();
        progress.accept(1);
        return new Result(world, new Surface(List.copyOf(places)), new Report(1, List.of(), System.nanoTime() - start));
    }

    private record Surface(List<Place> places) implements Layout {
        @Override
        public int baseX() {
            return BASE_X;
        }

        @Override
        public int groundY() {
            return GROUND;
        }

        @Override
        public int shaftX() {
            return SHAFT_X;
        }

        @Override
        public int tierAt(int x, int y) {
            return Biomes.at(y).tier();
        }
    }

    private static void rock(CellWorld world, long seed, DoubleConsumer progress) {
        Noise caves = new Noise(Rng.mix(seed ^ 1));
        Noise patches = new Noise(Rng.mix(seed ^ 2));
        // Each cell depends only on its position, so the order of rows does not matter.
        int band = 512;
        for (int top = 0; top < world.h; top += band) {
            IntStream.range(top, Math.min(top + band, world.h)).parallel().forEach(y -> {
                int row = world.idx(0, y);
                for (int x = 0; x < world.w; x++) {
                    int shade = (int) (Rng.mix(seed + y * 4096L + x) >>> 60);
                    world.cells[row + x] = Cell.of(rockAt(x, y, caves, patches), shade);
                }
            });
            progress.accept(0.8 * top / world.h);
        }
    }

    private static int rockAt(int x, int y, Noise caves, Noise patches) {
        if (x < SIDE || x >= CellWorld.DEFAULT_W - SIDE || y >= FLOOR) {
            return y < GROUND - 60 ? Mat.AIR : Mat.BEDROCK;
        }
        // Flat at the base and the shaft, hills further out.
        float away = Math.clamp((Math.abs(x - 1100) - 320) / 200f, 0, 1);
        float ground = GROUND + away * 50 * (patches.fractal(x / 170f, 3.5f, 2) - 0.6f);
        if (y < ground) {
            return Mat.AIR;
        }
        BiomeDef biome = Biomes.at(y);
        if (Biomes.at(y - 20) != Biomes.at(y + 20)) {
            biome = Biomes.at(Math.round(y + 40 * (patches.fractal(x / 30f, y / 30f, 2) - 0.5f)));
        }
        if (y > ground + 40) {
            float open = caves.fractal(x / 90f, y / 55f, 4);
            // The noise is bell-shaped around 0.5, so the threshold is only roughly the open share.
            if (open < 0.35f + 0.27f * biome.openShare()) {
                return Mat.AIR;
            }
        }
        float patch = patches.fractal(x / 60f, y / 40f, 3);
        int[] host = biome.host();
        int pick = patch < 0.52f ? 0 : patch < 0.64f || host.length < 3 ? 1 : 2;
        return host[pick];
    }

    private static void veins(CellWorld world, Rng rng, List<Place> places) {
        for (BiomeDef biome : Biomes.BY_TIER) {
            for (BiomeDef.Vein vein : biome.veins()) {
                for (int i = 0; i < vein.count(); i++) {
                    int x = rng.between(60, world.w - 60);
                    int y = rng.between(biome.y0() + 60, biome.y1() - 40);
                    int cells = Math.round(vein.cells() * rng.range(0.7f, 1.3f));
                    if (VeinGrower.grow(world, x, y, vein.mat(), cells, rng) > 0) {
                        String ref = io.worxbend.lodeember.core.cell.Materials.id(vein.mat());
                        places.add(new Place(Place.Type.VEIN, ref, biome.tier(), x, y, 40, 24));
                    }
                }
            }
        }
    }

    /** A wandering tube from the shaft mouth to the bottom, with two gate rooms per layer. */
    private static void route(CellWorld world, Rng rng, List<Place> places) {
        float x = SHAFT_X;
        float drift = 0;
        int[] at = new int[FLOOR];
        for (int y = GROUND - 4; y < FLOOR - 40; y++) {
            if (y > 520) {
                drift = Math.clamp(drift + rng.range(-0.25f, 0.25f), -1.6f, 1.6f);
                x += drift;
                if (x < 240 || x > world.w - 240) {
                    drift = -drift;
                    x = Math.clamp(x, 240, world.w - 240);
                }
            }
            at[y] = Math.round(x);
            carve(world, at[y] - 13, y, 26, 1);
            // A ledge every so often, so climbs have somewhere to rest.
            if (y > 520 && y % 120 < 3) {
                int side = (y / 120 & 1) == 0 ? at[y] - 12 : at[y] + 2;
                fill(world, side, y, 10, 1, Mat.STONE);
            }
        }
        for (BiomeDef biome : Biomes.BY_TIER.subList(1, 5)) {
            int height = biome.y1() - biome.y0();
            gate(world, "gate.t" + biome.tier() + "_a", biome.tier(), at, biome.y0() + height / 5, 60, places);
            gate(world, "gate.t" + biome.tier() + "_b", biome.tier(), at, biome.y0() + height * 4 / 5, 500, places);
        }
    }

    private static void gate(CellWorld world, String id, int tier, int[] route, int y, int away, List<Place> places) {
        int x = route[y] + (route[y] < world.w / 2 ? away : -away);
        carve(world, x - 32, y - 64, 64, 64);
        carve(world, Math.min(x, route[y]), y - 22, Math.abs(x - route[y]), 22);
        fill(world, Math.min(x, route[y]) + 13, y, Math.abs(x - route[y]) - 13, 3, Mat.STONE);
        fill(world, x - 32, y, 64, 6, Mat.BEDROCK);
        places.add(new Place(Place.Type.GATE, id, tier, x, y, 64, 64));
    }

    private static void lakes(CellWorld world, Rng rng) {
        for (BiomeDef biome : Biomes.BY_TIER.subList(1, 5)) {
            for (int i = 0; i < 6; i++) {
                int w = rng.between(70, 130);
                int x = rng.between(40, world.w - 180);
                int y = rng.between(biome.y0() + 80, biome.y1() - 80);
                if (!clear(world, x - 6, y, w + 12, 40)) {
                    continue;
                }
                fill(world, x - 5, y + 10, w + 10, 30, biome.host()[0]);
                fill(world, x, y + 10, w, 24, biome.tier() == 4 ? Mat.LAVA : Mat.WATER);
                carve(world, x, y - 20, w, 30);
            }
        }
    }

    /** No bedrock in the way: lakes must not cut into gate plinths. */
    private static boolean clear(CellWorld world, int x, int y, int w, int h) {
        for (int yy = y; yy < y + h; yy += 3) {
            for (int xx = x; xx < x + w; xx += 3) {
                if (world.mat(xx, yy) == Mat.BEDROCK) {
                    return false;
                }
            }
        }
        return true;
    }

    private static void base(CellWorld world) {
        carve(world, BASE_X - BASE_HALF, GROUND - 200, 2 * BASE_HALF, 200);
        fill(world, BASE_X - BASE_HALF, GROUND, 2 * BASE_HALF, 12, Mat.BEDROCK);
    }

    private static void carve(CellWorld world, int x, int y, int w, int h) {
        fill(world, x, y, w, h, Mat.AIR);
    }

    private static void fill(CellWorld world, int x, int y, int w, int h, int mat) {
        for (int yy = y; yy < y + h; yy++) {
            for (int xx = x; xx < x + w; xx++) {
                world.put(xx, yy, mat);
            }
        }
    }
}
