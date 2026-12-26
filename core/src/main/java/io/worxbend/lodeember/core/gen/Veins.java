package io.worxbend.lodeember.core.gen;

import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.gen.Variants.Variant;
import io.worxbend.lodeember.core.meta.Conditions;
import io.worxbend.lodeember.core.meta.Resources;
import io.worxbend.lodeember.core.util.Rng;
import java.util.ArrayList;
import java.util.List;

/** Step 6: ore. What the mission and the first minutes need goes in first, then the counts of the biome table. */
final class Veins {
    private static final int SPACING = 74;
    /** Extra coal in the Blackdamp Works, as far as there is room. */
    private static final int MORE_COAL = 7;

    private final Brush brush;
    private final Caves caves;
    private final Plan plan;
    private final Rng rng;
    final List<Place> places = new ArrayList<>();

    Veins(Brush brush, Caves caves, Plan plan, Rng rng) {
        this.brush = brush;
        this.caves = caves;
        this.plan = plan;
        this.rng = rng;
    }

    void grow() {
        for (int tier = 1; tier <= 4; tier++) {
            BiomeDef b = Biomes.BY_TIER.get(tier);
            for (BiomeDef.Vein vein : b.veins()) {
                boolean more = vein.mat() == Mat.COAL && Variants.of(plan.spec, tier) == Variant.BLACKDAMP;
                int left = vein.count() + (more ? MORE_COAL : 0);
                if (tier == 1) {
                    // One of each within sight of the shaft.
                    left -= near(vein, tier, Plan.SHAFT_X, Plan.GROUND, 90, 235, 466, 1);
                }
                if (vein.mat() == Mat.GOLD) {
                    for (Room r : plan.rooms(Room.Kind.CRUCIBLE)) {
                        left -= r.tier() == tier ? near(vein, tier, r.x(), r.y(), 130, 270, 0, 2) : 0;
                    }
                }
                if (vein.mat() == Mat.EMBER) {
                    // Right below the closed lakes, for those who break the wall instead of carrying water.
                    for (Room r : plan.rooms(Room.Kind.POCKET)) {
                        if (r.ref().equals("mat.water")) {
                            int below = r.y() + r.shell();
                            left -= near(vein, tier, r.x(), below + 24, 0, 60, below + 14, 1);
                        }
                    }
                }
                for (int tries = 0; left > 0 && tries < 4000; tries++) {
                    int x = rng.between(70, CellWorld.DEFAULT_W - 70);
                    int y = rng.between(Math.max(b.y0() + 40, 500), b.y1() - 40);
                    float d = caves.at(x, y);
                    // Most veins show in a cave wall; the rest are deep in the rock.
                    boolean shows = d > 3 && d < 15;
                    if ((shows || d > 15 && rng.chance(0.12f)) && one(vein.mat(), Math.round(size(vein) * more(tier)), tier, x, y, SPACING - tries / 100)) {
                        left--;
                    }
                }
                if (left > (more ? MORE_COAL : 0)) {
                    throw new Plan.Failed(Materials.id(vein.mat()) + " in " + b.id());
                }
            }
        }
    }

    /** Extra veins until a layer holds {@code cells} of an ore. Returns how many it took. */
    int topUp(int mat, int tier, int cells) {
        BiomeDef b = Biomes.BY_TIER.get(tier);
        int added = 0;
        for (int tries = 0; cells > 0 && tries < 3000; tries++) {
            int at = rng.between(plan.routeIndex(b.y0() + 60), plan.routeIndex(b.y1() - 60));
            int x = Math.round(plan.route.x()[at]) + (rng.chance(0.5f) ? 1 : -1) * rng.between(40, 260);
            int y = Math.round(plan.route.y()[at]);
            if (one(mat, 400, tier, x, y, 40)) {
                cells -= 400;
                added++;
            }
        }
        return added;
    }

    private float more(int tier) {
        return tier == plan.spec.tier() && Conditions.is(plan.spec, Conditions.RICH) ? Conditions.RICH_VEINS : 1;
    }

    private int size(BiomeDef.Vein vein) {
        return Math.round(vein.cells() * rng.range(0.72f, 1.28f));
    }

    private int near(BiomeDef.Vein vein, int tier, int cx, int cy, int from, int to, int minY, int wanted) {
        int placed = 0;
        for (int tries = 0; placed < wanted && tries < 1500; tries++) {
            int x = cx + rng.between(-to, to);
            int y = cy + rng.between(-to, to);
            float d = Tube.dist(x - cx, y - cy);
            if (d >= from && d <= to && y >= minY && Biomes.at(y).tier() == tier
                    && one(vein.mat(), Math.round(vein.cells() * more(tier)), tier, x, y, tries < 700 ? 60 : 36)) {
                placed++;
            }
        }
        if (placed < wanted) {
            // The vein below a closed lake is an extra; the others are promised.
            if (vein.mat() != Mat.EMBER) {
                throw new Plan.Failed(Materials.id(vein.mat()) + " near " + cx + ", " + cy);
            }
        }
        return placed;
    }

    /** Places a whole vein or nothing. */
    private boolean one(int mat, int cells, int tier, int x, int y, int spacing) {
        if (brush.is(x, y, Brush.ROOM | Brush.SEALED) || !VeinGrower.host(brush.mat(x, y))) {
            return false;
        }
        for (Place p : places) {
            if (Tube.dist(p.x() - x, p.y() - p.h() / 2f - y) < spacing) {
                return false;
            }
        }
        int[] found = VeinGrower.select(brush.world, x, y, mat, cells, rng);
        if (found.length < cells) {
            return false;
        }
        int x0 = 99999;
        int x1 = 0;
        int y0 = 99999;
        int y1 = 0;
        for (int at : found) {
            int px = at & 0xFFFF;
            int py = at >>> 16;
            if (brush.is(px, py, Brush.SEALED) || Biomes.at(py).tier() != tier) {
                return false;
            }
            x0 = Math.min(x0, px);
            x1 = Math.max(x1, px);
            y0 = Math.min(y0, py);
            y1 = Math.max(y1, py);
        }
        for (int at : found) {
            brush.world.cells[brush.world.idx(at & 0xFFFF, at >>> 16)] = Cell.of(mat, rng.below(16));
        }
        if (mat == Mat.GOLD) {
            quartz(found);
        }
        places.add(new Place(Place.Type.VEIN, Materials.id(mat), tier, x0 + x1 + 1 >> 1, y1 + 1, x1 - x0 + 1, y1 - y0 + 1));
        return true;
    }

    /** Gold lies in a shell of quartz, thicker here and thinner there. */
    private void quartz(int[] vein) {
        for (int k = 0; k < vein.length; k += 3) {
            int px = vein[k] & 0xFFFF;
            int py = vein[k] >>> 16;
            int r = 2 + (int) (Rng.mix((long) (py >> 3) << 20 ^ px >> 3) >>> 62);
            for (int dy = -r; dy <= r; dy++) {
                for (int dx = -r; dx <= r; dx++) {
                    if (dx * dx + dy * dy <= r * r + 1 && VeinGrower.host(brush.mat(px + dx, py + dy))) {
                        brush.put(px + dx, py + dy, Mat.QUARTZ);
                    }
                }
            }
        }
    }

    /** What the contract needs in cells of ore, more than its quota on purpose. */
    static int needed(RunSpec spec) {
        return switch (spec.contractId()) {
            case "msn.haul" -> 3 * Resources.CELLS_PER_UNIT * spec.target();
            case "msn.crucible" -> (int) Math.ceil(2.5 * spec.target());
            default -> 0;
        };
    }

    static int neededMat(RunSpec spec) {
        return spec.contractId().equals("msn.crucible") ? Mat.GOLD : Resources.ALL.get(spec.resourceId()).ore();
    }
}
