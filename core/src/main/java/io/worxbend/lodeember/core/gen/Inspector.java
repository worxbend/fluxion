package io.worxbend.lodeember.core.gen;

import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Kind;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

/** Step 10: checks the finished grid against the guarantees of game-design.md 5 and engine.md 11. Changes nothing. */
final class Inspector {
    /** Half of the 20 px the route must be wide. */
    static final int ROUTE_HALF = 10;
    static final int LAKE = 1500;

    private final CellWorld world;
    private final Plan plan;
    final WalkGrid grid;
    /** Nodes reached from the shaft mouth without digging. */
    final boolean[] reached;
    /** The climb from the bottom of the route. */
    private final WalkGrid.Climb climb;
    /** The open sky over the shaft, and resting places from which a climb to it has been found. */
    final boolean[] home;

    Inspector(CellWorld world, Plan plan) {
        this.world = world;
        this.plan = plan;
        grid = new WalkGrid(world);
        reached = grid.reach(grid.node(Plan.SHAFT_X, Plan.GROUND - 12));
        home = new boolean[reached.length];
        home[sky()] = true;
        climb = grid.climb(grid.openNode(Math.round(plan.route.x()[plan.route.size() - 1]), Plan.ROUTE_END), home);
        remember(climb);
    }

    private int sky() {
        return grid.openNode(Plan.SHAFT_X, Plan.GROUND + 8);
    }

    /** Every place to rest on a way home is a way home too. */
    private void remember(WalkGrid.Climb found) {
        boolean[] seen = new boolean[home.length];
        for (int at = found.end(); at >= 0 && !seen[at]; at = found.parent()[at]) {
            seen[at] = true;
            home[at] |= grid.stand[at];
        }
    }

    boolean reaches(Room r) {
        return reached[grid.entry(r)];
    }

    /** Can one get from here to the main way up without a climb longer than a tank? */
    boolean returns(Room r) {
        return stuckAt(r, List.of(), 0) == -1;
    }

    /**
     * Where on its way out a climb from a room needs a rest.
     *
     * @param fuel climb to use up at most before the rest
     * @return a node, -1 if the climb gets out, -2 if it does not start
     */
    int stuckAt(Room r, List<Integer> way, int fuel) {
        WalkGrid.Climb out = grid.climb(grid.entry(r), home);
        if (out.end() >= 0) {
            remember(out);
            return -1;
        }
        // Along the way to the route, then up the route, to where it stops.
        List<Integer> all = new ArrayList<>(way);
        if (!way.isEmpty()) {
            for (int i = plan.routeIndex(grid.y(way.getLast())); i >= 0; i -= 2) {
                all.add(grid.node(plan.route.x()[i], plan.route.y()[i]));
            }
        }
        int best = -2;
        int missing = 0;
        for (int node : all) {
            missing = out.gets(node) ? 0 : missing + 1;
            if (missing > 4) {
                break;
            }
            if (out.cost()[node] <= fuel) {
                best = node;
            }
        }
        return best;
    }

    /** Route point where the climb from the bottom needs a rest; -1 if one can climb out of the mountain. */
    int stuckAt(int fuel) {
        if (climb.end() >= 0) {
            return -1;
        }
        int best = plan.route.size() - 1;
        for (int i = plan.route.size() - 1; i >= 0; i--) {
            if (climb.cost()[grid.node(plan.route.x()[i], plan.route.y()[i])] <= fuel) {
                best = i;
            }
        }
        return best;
    }

    /** Route points whose surroundings are not free. */
    List<Integer> blockedRoute() {
        List<Integer> bad = new ArrayList<>();
        for (int i = 0; i < plan.route.size(); i++) {
            if (!routeFree(Math.round(plan.route.x()[i]), Math.round(plan.route.y()[i]))) {
                bad.add(i);
            }
        }
        return bad;
    }

    private boolean routeFree(int cx, int cy) {
        for (int dy = -ROUTE_HALF; dy <= ROUTE_HALF; dy++) {
            for (int dx = -ROUTE_HALF; dx <= ROUTE_HALF; dx++) {
                int mat = world.mat(cx + dx, cy + dy);
                if (dx * dx + dy * dy <= ROUTE_HALF * ROUTE_HALF && (Materials.blocks(mat) || mat == Mat.LAVA || mat == Mat.ACID)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Deepest liquid the route passes through, in px from its surface to the ground. */
    int deepestWade() {
        int worst = 0;
        for (int i = 0; i < plan.route.size(); i++) {
            int x = Math.round(plan.route.x()[i]);
            int y = Math.round(plan.route.y()[i]);
            if (Materials.KIND[world.mat(x, y)] == Kind.LIQUID) {
                int top = y;
                int bottom = y;
                while (Materials.KIND[world.mat(x, top - 1)] == Kind.LIQUID) {
                    top--;
                }
                while (Materials.KIND[world.mat(x, bottom + 1)] == Kind.LIQUID) {
                    bottom++;
                }
                worst = Math.max(worst, bottom - top + 1);
            }
        }
        return worst;
    }

    /** Cells of a material in the rows of a layer. */
    static int count(CellWorld world, int mat, int tier) {
        BiomeDef b = Biomes.BY_TIER.get(tier);
        return IntStream.range(b.y0(), b.y1()).parallel().map(y -> {
            int row = world.idx(0, y);
            int n = 0;
            for (int i = row; i < row + world.w; i++) {
                if ((world.cells[i] & Cell.MAT_MASK) == mat) {
                    n++;
                }
            }
            return n;
        }).sum();
    }

    /** Sizes of the connected bodies of a liquid in a layer, largest first. */
    static List<Integer> lakes(CellWorld world, int mat, int tier) {
        BiomeDef b = Biomes.BY_TIER.get(tier);
        int w = world.w;
        java.util.BitSet seen = new java.util.BitSet(w * (b.y1() - b.y0()));
        List<Integer> sizes = new ArrayList<>();
        int[] stack = new int[4096];
        for (int y = b.y0(); y < b.y1(); y++) {
            for (int x = 0; x < w; x++) {
                int key = (y - b.y0()) * w + x;
                if (world.mat(x, y) != mat || seen.get(key)) {
                    continue;
                }
                int n = 0;
                int size = 0;
                stack[n++] = key;
                seen.set(key);
                while (n > 0) {
                    int at = stack[--n];
                    size++;
                    if (n + 4 > stack.length) {
                        stack = java.util.Arrays.copyOf(stack, 2 * stack.length);
                    }
                    for (int side = 0; side < 4; side++) {
                        int nx = at % w + (side == 0 ? 1 : side == 1 ? -1 : 0);
                        int ny = at / w + (side == 2 ? 1 : side == 3 ? -1 : 0);
                        int to = ny * w + nx;
                        if (nx >= 0 && nx < w && ny >= 0 && ny < b.y1() - b.y0() && !seen.get(to) && world.mat(nx, ny + b.y0()) == mat) {
                            seen.set(to);
                            stack[n++] = to;
                        }
                    }
                }
                sizes.add(size);
            }
        }
        sizes.sort(java.util.Comparator.reverseOrder());
        return sizes;
    }

    /** Is most of a vein still there? */
    private boolean holds(Place vein) {
        int mat = Materials.byId(vein.ref());
        int n = 0;
        for (int y = vein.y() - vein.h(); y < vein.y(); y++) {
            for (int x = vein.x() - vein.w() / 2 - 1; x <= vein.x() + vein.w() / 2 + 1; x++) {
                n += world.mat(x, y) == mat ? 1 : 0;
            }
        }
        // The smallest vein has 216 cells.
        return n >= 185;
    }

    /** Everything wrong with this world, in words; empty if it keeps every promise. */
    List<String> problems(RunSpec spec, List<Place> places) {
        List<String> bad = new ArrayList<>();
        int blocked = blockedRoute().size();
        if (blocked > 0) {
            bad.add("route blocked at " + blocked + " points");
        }
        if (deepestWade() > 60) {
            bad.add("route under " + deepestWade() + " px of liquid");
        }
        if (!reached[grid.node(plan.route.x()[plan.route.size() - 1], Plan.ROUTE_END)]) {
            bad.add("bottom not reachable");
        }
        int stuck = stuckAt(WalkGrid.CLIMB);
        if (stuck >= 0) {
            bad.add("cannot climb past y " + Math.round(plan.route.y()[stuck]));
        }
        for (Room r : plan.rooms) {
            if (r.kind().mustReach()) {
                if (!reaches(r)) {
                    bad.add(r.ref() + " not reachable");
                } else if (!returns(r)) {
                    bad.add("no way back from " + r.ref());
                }
            }
        }
        for (int tier = 1; tier <= 3; tier++) {
            List<Integer> lakes = lakes(world, Mat.WATER, tier);
            if (lakes.size() < 2 || lakes.get(1) < LAKE) {
                bad.add("fewer than two lakes in layer " + tier);
            }
        }
        if (Veins.needed(spec) > 0 && count(world, Veins.neededMat(spec), spec.tier()) < Veins.needed(spec)) {
            bad.add("not enough ore for the contract");
        }
        for (Place p : places) {
            if (p.type() == Place.Type.VEIN && !holds(p)) {
                bad.add("a vein of " + p.ref() + " was cut away");
            }
        }
        for (int mat : new int[] {Mat.IRON, Mat.COAL}) {
            if (places.stream().noneMatch(p -> p.type() == Place.Type.VEIN && p.ref().equals(Materials.id(mat))
                    && Tube.dist(p.x() - Plan.SHAFT_X, p.y() - p.h() / 2f - Plan.GROUND) <= 250)) {
                bad.add("no " + Materials.id(mat) + " near the shaft");
            }
        }
        for (int tier = 1; tier <= 4; tier++) {
            int t = tier;
            if (places.stream().filter(p -> p.type() == Place.Type.GLOWCAP && p.tier() == t).count() != LayeredWorldGen.GLOWCAPS) {
                bad.add("glow caps missing in layer " + tier);
            }
        }
        return bad;
    }
}
