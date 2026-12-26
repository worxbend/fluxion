package io.worxbend.lodeember.core.gen;

import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.gen.Variants.Variant;
import io.worxbend.lodeember.core.util.Rng;
import java.util.stream.IntStream;

/** Step 2: turns the large shapes into cells, each layer with its own rock and its own kind of edge. */
final class Rock {
    /** Above this the noise makes a loose pocket: 15 to 20% of the rock. */
    private static final float DUST_POCKETS = 0.2f;

    private final Caves caves;
    private final Noise a;
    private final Noise b;
    private final Noise c;
    private final long seed;
    private final Plan plan;
    private final Variant[] variants = new Variant[5];
    private final float[] surface = new float[CellWorld.DEFAULT_W];

    Rock(Caves caves, Plan plan, long seed) {
        this.caves = caves;
        this.plan = plan;
        for (int tier = 0; tier < variants.length; tier++) {
            variants[tier] = Variants.of(plan.spec, tier);
        }
        this.seed = seed;
        a = new Noise(Rng.mix(seed ^ 0x20C1));
        b = new Noise(Rng.mix(seed ^ 0x20C2));
        c = new Noise(Rng.mix(seed ^ 0x20C3));
        for (int x = 0; x < surface.length; x++) {
            surface[x] = groundAt(x);
        }
    }

    /** First solid row at a column: flat at the base and the shaft, a mountain to the west, hills to the east. */
    int surface(int x) {
        return Math.round(surface[x]);
    }

    private float groundAt(int x) {
        float west = Math.clamp((760 - x) / 560f, 0, 1);
        float east = Math.clamp((x - 1370) / 260f, 0, 1);
        float rough = 26 * a.fractal(x / 120f, 7.7f, 4);
        float mountain = west * west * (3 - 2 * west) * 175;
        float hills = east * (14 + 40 * a.fractal(x / 260f, 3.1f, 2));
        return Plan.GROUND - mountain - hills + rough * Math.max(Math.min(1, west * 5), east);
    }

    void fill(CellWorld world) {
        IntStream.range(0, world.h).parallel().forEach(y -> {
            int row = world.idx(0, y);
            for (int x = 0; x < world.w; x++) {
                world.cells[row + x] = Cell.of(at(x, y), (int) (Rng.mix(seed + y * 4096L + x) >>> 60));
            }
        });
    }

    private int at(int x, int y) {
        if (y < surface[x]) {
            return Mat.AIR;
        }
        if (x < Plan.SIDE || x >= CellWorld.DEFAULT_W - Plan.SIDE || y >= Plan.FLOOR) {
            return Mat.BEDROCK;
        }
        int tier = tier(x, y);
        float d = depth(tier, x, y);
        return d < 0 ? Mat.AIR : host(tier, x, y, d);
    }

    /** The layer whose rock is here; ragged for 20 px on both sides of a boundary. */
    int tier(int x, int y) {
        BiomeDef here = Biomes.at(y);
        if (y - here.y0() < 24 && here.tier() > 1 || here.y1() - y < 24 && here.tier() < 4) {
            here = Biomes.at(y + Math.round(26 * Math.clamp(b.fractal(x / 42f, y / 26f, 2) * 1.6f, -0.77f, 0.77f)));
        }
        return Math.max(1, here.tier());
    }

    private float depth(int tier, int x, int y) {
        return switch (tier) {
            case 1 -> caves.at(x, y) + 3.2f * a.fractal(x / 13f, y / 13f, 2);
            case 2 -> {
                // Beds of 14 px: each keeps its height for a while, then steps to the next.
                float t = (y + 12 * b.at(x / 140f, y / 300f)) / 14;
                float bed = (float) Math.floor(t);
                float within = Math.clamp((t - bed - 0.3f) / 0.4f, 0, 1);
                yield caves.at(x, y + (bed + within - t) * 14) + 1.6f * a.at(x / 9f, y / 5f);
            }
            case 3 -> caves.at(x, y) + 2.2f * a.at(x / 24f, y / 15f) + 0.8f * a.at(x / 6f, y / 6f);
            default -> {
                // Columns of 9 px, each a little higher or lower than the next.
                int column = Math.floorDiv(Math.round(x + 5 * b.at(x / 60f, y / 80f)), 9);
                int shift = (int) (Rng.mix(seed ^ column * 77L) >>> 60) - 8;
                yield caves.at(column * 9 + 4 + (x - column * 9 - 4) * 0.45f, y + shift) + 1.2f * a.at(x / 7f, y / 11f);
            }
        };
    }

    /** The rock of a layer, {@code d} px behind a wall. */
    int host(int tier, int x, int y, float d) {
        // The mountain and the ground below the base stay what they are.
        return variants[tier] == Variant.PLAIN || y < 500 ? plain(tier, x, y, d) : switch (variants[tier]) {
            case DUST -> dust(x, y, d);
            // The same beds, but mostly of stone.
            case BLACKDAMP -> {
                float bed = y + 16 * b.at(x / 170f, y / 260f);
                if (d > 5 && c.fractal(x / 75f, y / 27f, 2) > 0.34f) {
                    yield Mat.SAND;
                }
                yield a.at(x / 420f, bed / 17f) > -0.08f ? Mat.STONE : Mat.SANDSTONE;
            }
            case DROWNED -> Math.abs(c.fractal(x / 75f, y / 58f, 2)) < 0.045f || a.fractal(x / 95f, y / 62f, 3) < -0.3f
                    ? Mat.QUARTZ : Mat.STONE;
            default -> Math.abs(c.fractal(x / 64f, y / 100f, 2)) < 0.14f * b.at(x / 100f, y / 80f) || a.at(x / 90f, y / 55f) > 0.35f
                    ? Mat.OBSIDIAN : Mat.BASALT;
        };
    }

    private int dust(int x, int y, float d) {
        float loose = c.fractal(x / 58f, y / 34f, 2);
        if (d > 5 && loose > DUST_POCKETS && !plan.onRoute(x, y, 40) && !nearRoom(x, y)) {
            return b.at(x / 70f, y / 44f) > 0.2f ? Mat.GRAVEL : Mat.SAND;
        }
        return a.fractal(x / 95f, y / 16f, 2) > 0.2f ? Mat.STONE : Mat.SANDSTONE;
    }

    /** What stands on or under a floor that was built must not be loose. */
    private boolean nearRoom(int x, int y) {
        for (Room r : plan.rooms) {
            if (r.contains(x, y, r.shell() + 8)) {
                return true;
            }
        }
        return false;
    }

    private int plain(int tier, int x, int y, float d) {
        return switch (tier) {
            case 1 -> {
                float deep = Math.clamp((y - 448) / 1150f, 0, 1);
                if (Math.abs(c.at(x / 60f, y / 95f)) < 0.05f * (b.at(x / 80f, y / 80f) - 0.12f) && y < 1200 && d > 2) {
                    yield Mat.ROOT;
                }
                if (a.fractal(x / 52f, y / 38f, 2) > 0.44f - 0.24f * deep) {
                    yield Mat.STONE;
                }
                yield b.fractal(x / 110f, y / 20f, 2) > 0.27f ? Mat.CLAY : Mat.LOAM;
            }
            case 2 -> {
                float bed = y + 16 * b.at(x / 170f, y / 260f);
                if (d > 5 && c.fractal(x / 75f, y / 27f, 2) > 0.34f) {
                    yield Mat.SAND;
                }
                yield a.at(x / 420f, bed / 17f) > 0.24f ? Mat.STONE : Mat.SANDSTONE;
            }
            case 3 -> {
                if (Math.abs(c.fractal(x / 75f, y / 58f, 2)) < 0.03f && b.at(x / 120f, y / 120f) > -0.1f) {
                    yield Mat.QUARTZ;
                }
                yield a.fractal(x / 95f, y / 62f, 3) > 0.13f ? Mat.STONE : Mat.ICE;
            }
            default -> Math.abs(c.fractal(x / 64f, y / 100f, 2)) < 0.14f * b.at(x / 100f, y / 80f) || a.at(x / 90f, y / 55f) > 0.52f
                    ? Mat.OBSIDIAN : Mat.BASALT;
        };
    }
}
