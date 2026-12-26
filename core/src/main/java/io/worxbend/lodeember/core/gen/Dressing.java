package io.worxbend.lodeember.core.gen;

import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Kind;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.gen.Variants.Variant;
import io.worxbend.lodeember.core.util.Rng;

/** What grows, hangs, drips and lies about: the details that tell one layer from the next. */
final class Dressing {
    private final Brush brush;
    private final Plan plan;
    private final Rock rock;
    private final Rng rng;
    private final Noise spots;
    private final boolean dust;
    private final boolean drowned;

    Dressing(Brush brush, Plan plan, Rock rock, long seed) {
        this.brush = brush;
        this.plan = plan;
        this.rock = rock;
        rng = Rng.of(seed, "gen.dressing");
        dust = Variants.of(plan.spec, 1) == Variant.DUST;
        drowned = Variants.of(plan.spec, 3) == Variant.DROWNED;
        spots = new Noise(Rng.mix(seed ^ 0xD2E55));
    }

    void caves() {
        CellWorld w = brush.world;
        for (int y = 500; y < Plan.FLOOR - 4; y++) {
            int tier = Biomes.at(y).tier();
            int row = w.idx(0, y);
            for (int x = Plan.SIDE; x < w.w - Plan.SIDE; x++) {
                int here = w.cells[row + x] & Cell.MAT_MASK;
                if (Materials.KIND[here] != Kind.SOLID) {
                    continue;
                }
                boolean floor = (w.cells[row + x - w.stride] & Cell.MAT_MASK) == Mat.AIR;
                boolean ceiling = (w.cells[row + x + w.stride] & Cell.MAT_MASK) == Mat.AIR;
                if ((floor || ceiling) && VeinGrower.host(here) && !brush.is(x, y, Brush.ROOM)) {
                    if (floor) {
                        floor(tier, x, y);
                    } else {
                        ceiling(tier, x, y);
                    }
                }
            }
        }
    }

    private void floor(int tier, int x, int y) {
        float spot = spots.at(x / 46f, y / 46f);
        switch (tier) {
            case 1 -> {
                if (dust) {
                    if (Math.abs(spot) > 0.16f) {
                        heap(x, y, 0.16f - Math.abs(spot), 5, spot > 0 ? Mat.SAND : Mat.GRAVEL);
                    } else if (rng.chance(0.006f)) {
                        spike(x, y, -1, rng.between(5, 14), 0.5f, Mat.SANDSTONE);
                    }
                } else if (spot > 0.02f) {
                    skin(x, y, 1, spot > 0.3f ? 3 : 2, Mat.MOSS);
                    if (rng.chance(0.09f)) {
                        // A blade of grass.
                        for (int k = rng.between(1, 3); k > 0; k--) {
                            grow(x, y - k, Mat.MOSS);
                        }
                    }
                } else if (spot < -0.42f) {
                    heap(x, y, spot + 0.42f, 4, Mat.GRAVEL);
                } else if (rng.chance(0.004f)) {
                    spike(x, y, -1, rng.between(6, 16), 0.32f, Mat.STONE);
                }
            }
            case 2 -> {
                if (spot > 0.16f) {
                    heap(x, y, 0.16f - spot, 6, Mat.SAND);
                } else if (spot < -0.4f) {
                    heap(x, y, spot + 0.4f, 4, Mat.GRAVEL);
                } else if (rng.chance(0.0012f)) {
                    wheel(x, y);
                } else if (rng.chance(0.0016f)) {
                    post(x, y);
                }
            }
            case 3 -> {
                if (drowned) {
                    if (spot > 0.2f) {
                        heap(x, y, 0.2f - spot, 4, Mat.GRAVEL);
                    } else if (rng.chance(0.014f)) {
                        crystals(x, y);
                    }
                } else if (spot > -0.12f) {
                    heap(x, y, -0.12f - spot, 4, Mat.SNOW);
                } else if (rng.chance(0.012f)) {
                    crystals(x, y);
                } else if (rng.chance(0.02f)) {
                    spike(x, y, -1, rng.between(8, 30), 0.24f, Mat.ICE);
                }
            }
            default -> {
                if (spot > 0.2f) {
                    heap(x, y, 0.2f - spot, 4, Mat.ASH);
                } else if (rng.chance(0.012f)) {
                    spike(x, y, -1, rng.between(8, 26), 0.3f, Mat.BASALT);
                }
            }
        }
    }

    private void ceiling(int tier, int x, int y) {
        float spot = spots.at(x / 40f + 50, y / 40f);
        switch (tier) {
            case 1 -> {
                if (dust) {
                    if (rng.chance(0.012f)) {
                        spike(x, y, 1, rng.between(5, 18), 0.5f, Mat.SANDSTONE);
                    }
                } else if (spot > 0.05f && rng.chance(0.075f)) {
                    strand(x, y, rng.between(8, 46), rng.chance(0.3f) ? 2 : 1, Mat.ROOT);
                } else if (spot > -0.1f && rng.chance(0.05f)) {
                    strand(x, y, rng.between(4, 22), 1, Mat.MOSS);
                } else if (rng.chance(0.007f)) {
                    spike(x, y, 1, rng.between(6, 18), 0.3f, Mat.STONE);
                }
            }
            case 2 -> {
                if (rng.chance(0.0022f)) {
                    pipe(x, y);
                } else if (rng.chance(0.006f)) {
                    spike(x, y, 1, rng.between(5, 14), 0.5f, Mat.SANDSTONE);
                }
            }
            case 3 -> {
                if (drowned) {
                    // Dripstone, which stays up.
                    if (rng.chance(spot > 0 ? 0.03f : 0.008f)) {
                        spike(x, y, 1, rng.between(6, 24), 0.26f, Mat.STONE);
                    }
                } else if (rng.chance(spot > 0 ? 0.075f : 0.018f)) {
                    int length = rng.between(8, 26) + (rng.chance(0.18f) ? rng.between(14, 34) : 0);
                    spike(x, y, 1, length, 0.17f, Mat.ICE);
                }
            }
            default -> {
                if (rng.chance(spot > 0.1f ? 0.05f : 0.012f)) {
                    spike(x, y, 1, rng.between(8, 30), 0.26f, Mat.BASALT);
                }
            }
        }
    }

    /** Recolours the top cells of a floor. */
    private void skin(int x, int y, int from, int deep, int mat) {
        for (int k = 0; k < deep; k++) {
            if (VeinGrower.host(brush.mat(x, y + k)) && (k < from || rng.chance(0.6f))) {
                brush.put(x, y + k, mat);
            }
        }
    }

    /** Loose material; {@code strength} below 0, the lower the thicker. Never on the route's inner 10 px, never in a pool. */
    private void heap(int x, int y, float strength, int most, int mat) {
        int high = Math.min(most, 1 + (int) (-strength * most * 2.6f));
        for (int k = 1; k <= high; k++) {
            if (!brush.air(x, y - k) || brush.is(x, y - k, Brush.TUNNEL) || plan.onRoute(x, y - k, 15)) {
                return;
            }
            brush.put(x, y - k, mat);
        }
    }

    private boolean clear(int x, int y, int dir, int length) {
        for (int k = 1; k <= length; k++) {
            if (!brush.air(x, y + dir * k)) {
                return false;
            }
        }
        return !brush.is(x, y + dir * length, Brush.ROOM);
    }

    /** A cone from a floor (dir -1) or a ceiling (dir 1), if enough space is left to pass below or above it. */
    private void spike(int x, int y, int dir, int length, float slope, int mat) {
        if (!clear(x, y, dir, length + 22)) {
            return;
        }
        float half = 1 + length * slope * 0.5f;
        float lean = rng.range(-0.12f, 0.12f);
        for (int k = -3; k <= length; k++) {
            float r = half * (1 - Math.max(0, k) / (length + 1f));
            // A little flare where it leaves the rock.
            r += k < 2 ? (2 - k) * 0.6f : 0;
            float cx = x + lean * k;
            for (int px = Math.round(cx - r); px <= Math.round(cx + r); px++) {
                // Only onto what is already there: no brim hanging in the air.
                if (brush.solid(px, y + dir * (k - 1))) {
                    grow(px, y + dir * k, mat);
                }
            }
        }
    }

    /** Puts solid material into free space, but not where the route needs it. */
    private void grow(int x, int y, int mat) {
        if (brush.air(x, y) && !plan.onRoute(x, y, 15) && !brush.is(x, y, Brush.TUNNEL | Brush.ROOM)) {
            brush.put(x, y, mat);
        }
    }

    /** A root or creeper that sways as it hangs. */
    private void strand(int x, int y, int length, int thick, int mat) {
        if (!clear(x, y, 1, length + 20)) {
            return;
        }
        float sway = rng.range(1, 3);
        float phase = rng.range(0, 6);
        int last = x;
        for (int k = 1; k <= length; k++) {
            int px = x + Math.round(sway * (float) (StrictMath.sin(phase + k * 0.16f) - StrictMath.sin(phase)));
            grow(px, y + k, mat);
            // No gaps where it leans.
            grow(last, y + k, mat);
            if (thick > 1 && k < length * 2 / 3) {
                grow(px + 1, y + k, mat);
            }
            last = px;
        }
        if (thick > 1) {
            grow(last - 1, y + length - 3, mat);
            grow(last - 2, y + length - 2, mat);
        }
    }

    private void crystals(int x, int y) {
        int n = rng.between(2, 4);
        for (int i = 0; i < n; i++) {
            float angle = rng.range(-0.8f, 0.8f);
            int length = rng.between(7, 20);
            float half = rng.range(1, 2.4f);
            if (!clear(x, y, -1, length + 18)) {
                return;
            }
            float dx = (float) StrictMath.sin(angle);
            float dy = -(float) StrictMath.cos(angle);
            for (float k = -3; k <= length; k += 0.5f) {
                float r = k > length - 2 * half ? (length - k) / 2 : half;
                for (float s = -r; s <= r; s += 0.5f) {
                    grow(Math.round(x + dx * k - dy * s), Math.round(y + dy * k + dx * s), Mat.QUARTZ);
                }
            }
        }
    }

    /** A dead wheel, sunk into the floor. */
    private void wheel(int x, int y) {
        int r = rng.between(9, 15);
        int cy = y - r / 2;
        if (!clear(x, y, -1, r * 2 + 18) || !clear(x - r, y, -1, 6) || !clear(x + r, y, -1, 6)) {
            return;
        }
        for (int dy = -r; dy <= r; dy++) {
            for (int dx = -r; dx <= r; dx++) {
                int d = dx * dx + dy * dy;
                boolean rim = d <= r * r && d > (r - 2) * (r - 2);
                boolean spoke = d <= r * r && (Math.abs(dx) < 1 || Math.abs(dy) < 1 || Math.abs(dx - dy) < 1 || Math.abs(dx + dy) < 1);
                boolean hub = d <= 6;
                if ((rim || spoke || hub) && !(dx > r / 2 && dy < -r / 3)) {
                    grow(x + dx, cy + dy, Mat.BUILT_METAL);
                }
            }
        }
    }

    /** A pipe that comes out of the ceiling, bends and breaks off. */
    private void pipe(int x, int y) {
        int length = rng.between(12, 34);
        if (!clear(x, y, 1, length + 30)) {
            return;
        }
        int dir = rng.chance(0.5f) ? 1 : -1;
        for (int k = -6; k <= length; k++) {
            for (int s = 0; s < 4; s++) {
                metal(x + s, y + k);
            }
            if (k % 14 == 8) {
                metal(x - 1, y + k);
                metal(x + 4, y + k);
            }
        }
        int along = rng.between(8, 40);
        for (int k = 0; k < along; k++) {
            for (int s = 0; s < 4; s++) {
                metal(x + (dir > 0 ? 3 + k : -k), y + length - s);
            }
        }
    }

    private void metal(int x, int y) {
        int mat = brush.mat(x, y);
        if (VeinGrower.host(mat) && !brush.is(x, y, Brush.ROOM)) {
            brush.put(x, y, Mat.BUILT_METAL);
        } else {
            grow(x, y, Mat.BUILT_METAL);
        }
    }

    /** What is left of a pit prop: a post and a beam. */
    private void post(int x, int y) {
        int high = 0;
        while (high < 90 && brush.air(x, y - high - 1)) {
            high++;
        }
        if (high < 30 || high > 80) {
            return;
        }
        for (int k = 1; k <= high; k++) {
            grow(x, y - k, Mat.ROOT);
            grow(x + 1, y - k, Mat.ROOT);
            grow(x + 2, y - k, Mat.ROOT);
        }
        for (int k = 1; k < 10; k++) {
            for (int side = -1; side <= 1; side += 2) {
                grow(x + 1 + side * k, y - high + 10 - k, Mat.ROOT);
                grow(x + 1 + side * k, y - high + 11 - k, Mat.ROOT);
            }
        }
        for (int k = -14; k <= 16; k++) {
            grow(x + k, y - high + 1, Mat.ROOT);
            grow(x + k, y - high + 2, Mat.ROOT);
        }
    }

    /** Grass, snow on the mountain, and pines on both sides of the base. */
    void surface() {
        CellWorld w = brush.world;
        for (int x = 1; x < w.w - 1; x++) {
            int y = rock.surface(x);
            if (brush.is(x, y - 4, Brush.SEALED) || Math.abs(x - Plan.SHAFT_X) < 24) {
                continue;
            }
            if (y < 262 + 14 * spots.at(x / 20f, 4.5f)) {
                for (int k = 1; k <= 3; k++) {
                    if (brush.air(x, y - k)) {
                        brush.put(x, y - k, Mat.SNOW);
                    }
                }
            } else if (spots.at(x / 25f, 9.5f) > -0.35f) {
                skin(x, y, 1, 3, Mat.MOSS);
            }
        }
        for (int x = 40; x < w.w - 40;) {
            boolean clearing = x > 730 && x < 1400;
            if (!clearing && spots.at(x / 90f, 77.7f) > -0.25f && rock.surface(x) > 250) {
                pine(x, rock.surface(x), rng.between(38, 84));
            }
            x += rng.between(16, 52);
        }
    }

    private void pine(int x, int ground, int high) {
        // Leave room to walk below the crown.
        for (int k = -4; k < high - 6; k++) {
            int half = k < high / 3 ? 1 : 0;
            for (int s = -half; s <= half; s++) {
                if (k < 0 || brush.air(x + s, ground - k)) {
                    brush.put(x + s, ground - k, Mat.ROOT);
                }
            }
        }
        int crown = high - 24;
        for (int k = 0; k < crown; k++) {
            // Tiers of branches, each wider at its lower edge.
            float up = k / (float) crown;
            int tier = 9;
            int within = k % tier;
            int half = Math.round((1 - up) * (4 + high * 0.13f) + 1 - within * 0.45f * (1 - up * 0.6f));
            for (int s = -half; s <= half; s++) {
                int px = x + s;
                int py = ground - 24 - k;
                if (brush.air(px, py) && !(within == 0 && rng.chance(0.4f))) {
                    brush.put(px, py, Mat.MOSS);
                }
            }
        }
    }
}
