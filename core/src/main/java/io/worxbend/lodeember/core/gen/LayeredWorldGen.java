package io.worxbend.lodeember.core.gen;

import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.util.Rng;
import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleConsumer;

/**
 * The four layers under the base, made in the steps of engine.md 11: plan, large shapes, rock, route and rooms, links,
 * ore, pools, dressing, then a check of every guarantee with repairs. A world that cannot be repaired is thrown away
 * and made again from a changed seed.
 */
public final class LayeredWorldGen implements WorldGen {
    static final int GLOWCAPS = 14;
    private static final int ATTEMPTS = 5;
    private static final int REPAIR_ROUNDS = 10;

    @Override
    public Result generate(RunSpec spec, DoubleConsumer progress) {
        long start = System.nanoTime();
        List<String> report = new ArrayList<>();
        double[] shown = {0};
        DoubleConsumer steady = p -> {
            // A second attempt must not turn the bar back.
            if (p > shown[0]) {
                shown[0] = p;
                progress.accept(p);
            }
        };
        for (int attempt = 1; attempt <= ATTEMPTS; attempt++) {
            long seed = attempt == 1 ? spec.seed() : Rng.mix(spec.seed() + attempt * 0x9E3779B97F4A7C15L);
            try {
                Attempt made = new Attempt(spec, seed, report, steady);
                if (!made.problems.isEmpty()) {
                    report.add("attempt " + attempt + " failed: " + made.problems);
                    continue;
                }
                steady.accept(1);
                return new Result(made.world, new Surface(spec, List.copyOf(made.places)),
                        new Report(attempt, List.copyOf(report), System.nanoTime() - start));
            } catch (Plan.Failed e) {
                report.add("attempt " + attempt + ": " + e.getMessage());
            }
        }
        throw new IllegalStateException("No world for seed " + spec.seed() + ": " + report);
    }

    record Surface(RunSpec spec, List<Place> places) implements Layout {
        @Override
        public int baseX() {
            return Plan.BASE_X;
        }

        @Override
        public int groundY() {
            return Plan.GROUND;
        }

        @Override
        public int shaftX() {
            return Plan.SHAFT_X;
        }

        @Override
        public int tierAt(int x, int y) {
            return Biomes.at(y).tier();
        }

        @Override
        public Variants.Variant variant(int tier) {
            return Variants.of(spec, tier);
        }
    }

    /** One try at a world. */
    static final class Attempt {
        final CellWorld world;
        /** Promises that repairs could not keep. */
        final List<String> problems;
        final List<Place> places = new ArrayList<>();
        final Plan plan;
        private final Brush brush;
        private final Builder builder;
        private final List<String> report;
        private final Rng rng;

        Attempt(RunSpec spec, long seed, List<String> report, DoubleConsumer progress) {
            this.report = report;
            plan = new Plan(spec, seed);
            Caves caves = new Caves(plan, seed);
            progress.accept(0.2);
            Rock rock = new Rock(caves, plan, seed);
            world = new CellWorld(CellWorld.DEFAULT_W, CellWorld.DEFAULT_H);
            rock.fill(world);
            progress.accept(0.45);

            rng = Rng.of(seed, "gen.links");
            brush = new Brush(world);
            builder = new Builder(brush, plan, rock, seed);
            builder.carve(plan.route, 15, Brush.ROUTE);
            for (Room r : plan.rooms) {
                builder.build(r);
            }
            builder.base();
            builder.ledges(plan.route);
            Links links = new Links(brush, builder, rng);
            // Again and again, because mending a floor may close the way that had cut it.
            for (int round = 0; round < 5 && links.join(plan.rooms) > 0; round++) {
                plan.rooms.forEach(builder::mendFloor);
            }
            links.protect(plan);
            progress.accept(0.6);

            Veins veins = new Veins(brush, caves, plan, Rng.of(seed, "gen.veins"));
            veins.grow();
            Finish.crust(world, Biomes.TAR_HOLLOWS);
            if (Variants.of(spec, 1) == Variants.Variant.DUST) {
                Finish.crust(world, Biomes.ROOTLOAM);
            }
            new Pools(brush, Rng.of(seed, "gen.pools")).fill(plan);
            progress.accept(0.7);
            Dressing dressing = new Dressing(brush, plan, rock, seed);
            dressing.caves();
            dressing.surface();
            Finish.crumbs(world);
            Finish.isolate(world);
            progress.accept(0.8);

            Inspector found = repair(links, veins, spec);
            // Everything was placed at rest, so the world starts asleep.
            world.sleepAll();
            places(found, veins, Rng.of(seed, "gen.caps"));
            problems = found.problems(spec, places);
        }

        /** Mends what a check finds until nothing is left or the rounds are used up. The last check decides. */
        private Inspector repair(Links links, Veins veins, RunSpec spec) {
            int missing = Veins.needed(spec) - (Veins.needed(spec) == 0 ? 0 : Inspector.count(world, Veins.neededMat(spec), spec.tier()));
            if (missing > 0) {
                report.add(veins.topUp(Veins.neededMat(spec), spec.tier(), missing) + " more veins of the contract ore");
            }
            for (int tier = 1; tier <= 3; tier++) {
                List<Integer> lakes = Inspector.lakes(world, Mat.WATER, tier);
                for (int have = (int) lakes.stream().filter(n -> n >= Inspector.LAKE).count(); have < 2; have++) {
                    report.add("one more lake in layer " + tier);
                    lake(tier);
                }
            }
            Finish.settle(brush);
            // Again, for what came to rest beside embers.
            Finish.isolate(world);
            for (int round = 0;; round++) {
                Inspector found = new Inspector(world, plan);
                if (round == REPAIR_ROUNDS || !mend(found, links, round)) {
                    return found;
                }
                Finish.settle(brush);
                Finish.isolate(world);
            }
        }

        private boolean mend(Inspector found, Links links, int round) {
            boolean changed = false;
            for (int i : found.blockedRoute()) {
                float[] x = {plan.route.x()[i]};
                float[] y = {plan.route.y()[i]};
                builder.line(new Tube(x, y), 15, Biomes.at((int) y[0]).tier());
                brush.disc(x[0], y[0], 15, Mat.AIR);
                changed = true;
            }
            if (changed) {
                report.add("route cleared");
                return true;
            }
            // Lower every round: where one ledge finds no hold, another does.
            int fuel = 120 - 16 * (round % 5);
            int stuck = found.stuckAt(fuel);
            if (stuck >= 0) {
                int y = Math.round(plan.route.y()[stuck]);
                report.add("ledge at y " + y);
                brush.disc(plan.route.x()[stuck], y, 17, Mat.AIR);
                builder.ledge(Math.round(plan.route.x()[stuck]), y);
                return true;
            }
            for (Room r : plan.rooms) {
                if (!r.kind().mustReach()) {
                    continue;
                }
                boolean reaches = found.reaches(r);
                int at = reaches ? found.stuckAt(r, links.ways.getOrDefault(r, List.of()), fuel) : -2;
                if (at == -1) {
                    continue;
                }
                if (at >= 0 && round < REPAIR_ROUNDS / 2) {
                    report.add("ledge on the way from " + r.ref());
                    builder.ledge(found.grid.x(at), found.grid.y(at));
                    changed = true;
                } else {
                    report.add("tunnel to " + r.ref() + " at " + r.x() + ", " + r.y());
                    tunnel(found, links, r);
                    changed = true;
                }
            }
            if (changed) {
                plan.rooms.forEach(builder::mendFloor);
            }
            return changed;
        }

        /** Digs the shortest way from a room to where the way home is known, dry and with places to rest. */
        private void tunnel(Inspector found, Links links, Room r) {
            if (!tunnel(found, links, r, true)) {
                tunnel(found, links, r, false);
            }
        }

        /** @param spareOre go round every vein */
        private boolean tunnel(Inspector found, Links links, Room r, boolean spareOre) {
            WalkGrid grid = found.grid;
            int[] from = new int[grid.w * grid.h];
            java.util.Arrays.fill(from, -2);
            int[] queue = new int[from.length];
            int n = 0;
            int start = grid.node(r.kind() == Room.Kind.ARENA ? Builder.door(r).x() : r.x(),
                    r.kind() == Room.Kind.ARENA ? Builder.door(r).y() - 14 : r.y() - 20);
            queue[n++] = start;
            from[start] = -1;
            for (int k = 0; k < n; k++) {
                int at = queue[k];
                if (found.home[at] || brush.is(grid.x(at), grid.y(at), Brush.ROUTE)) {
                    List<Integer> path = new ArrayList<>();
                    for (int p = at; p >= 0; p = from[p]) {
                        path.addFirst(p);
                    }
                    Tube t = links.smooth(grid, path);
                    builder.line(t, 13, r.tier());
                    builder.carve(t, 13, Brush.TUNNEL);
                    builder.ledges(t);
                    // The tunnel may have cut the room's own floor.
                    builder.build(r);
                    return true;
                }
                for (int side = 0; side < 4; side++) {
                    int to = grid.neighbour(at, side);
                    boolean own = to >= 0 && r.contains(grid.x(to), grid.y(to), r.shell() + 8);
                    // Out through a side or the ceiling, not through the floor.
                    boolean floor = to >= 0 && Math.abs(grid.x(to) - r.x()) <= r.w() / 2 + Builder.FLOOR_MARGIN && grid.y(to) > r.y() - 12
                            && grid.y(to) < r.y() + 24;
                    if (to >= 0 && from[to] == -2 && !floor && !(spareOre && oreNear(grid.x(to), grid.y(to)))
                            && grid.y(to) > Links.TOP && (own || !brush.is(grid.x(to), grid.y(to), Brush.SEALED))) {
                        from[to] = at;
                        queue[n++] = to;
                    }
                }
            }
            return false;
        }

        private boolean oreNear(int x, int y) {
            for (int dy = -18; dy <= 18; dy += 6) {
                for (int dx = -18; dx <= 18; dx += 6) {
                    if (Materials.is(brush.mat(x + dx, y + dy), Materials.ORE)) {
                        return true;
                    }
                }
            }
            return false;
        }

        /** A walled basin where no natural one held enough water. */
        private void lake(int tier) {
            BiomeDef b = Biomes.BY_TIER.get(tier);
            for (int tries = 0; tries < 3000; tries++) {
                int w = rng.between(90, 130);
                int x = rng.between(60, world.w - 200);
                int y = rng.between(b.y0() + 80, b.y1() - 90);
                if (!usable(x - 10, y - 24, w + 20, 62)) {
                    continue;
                }
                for (int px = x - 6; px < x + w + 6; px++) {
                    float u = Math.abs(px + 0.5f - x - w / 2f) / (w / 2f);
                    int deep = u >= 1 ? 0 : Math.round(26 * (float) Math.sqrt(1 - u * u * u * u));
                    brush.rect(px, y, 1, deep + 6, Builder.wall(tier));
                    brush.rect(px, y + 1, 1, Math.max(0, deep - 1), Mat.WATER);
                    brush.rect(px, y - deep * 3 / 4, 1, deep * 3 / 4 + 1, Mat.AIR);
                }
                return;
            }
        }

        private boolean usable(int x, int y, int w, int h) {
            for (int yy = y; yy < y + h; yy += 3) {
                for (int xx = x; xx < x + w; xx += 3) {
                    if (brush.is(xx, yy, Brush.ROUTE | Brush.ROOM | Brush.SEALED | Brush.TUNNEL) || !brush.blocks(xx, yy)
                            || Materials.is(brush.mat(xx, yy), Materials.ORE)) {
                        return false;
                    }
                }
            }
            return true;
        }

        private void places(Inspector found, Veins veins, Rng caps) {
            for (Room r : plan.rooms) {
                Place.Type type = switch (r.kind()) {
                    case GATE -> Place.Type.GATE;
                    case CACHE -> Place.Type.CACHE;
                    case SHRINE -> Place.Type.SHRINE;
                    case CRUCIBLE -> Place.Type.CRUCIBLE;
                    case BOILER -> Place.Type.BOILER;
                    case ARENA -> Place.Type.BOSS_ARENA;
                    case POCKET -> Place.Type.WATER_POCKET;
                    case LAKE, DOME -> null;
                };
                if (type != null) {
                    places.add(new Place(type, r.ref(), r.tier(), r.x(), r.y(), r.w(), r.h()));
                }
                if (r.kind() == Room.Kind.ARENA) {
                    places.add(Builder.door(r));
                }
            }
            places.addAll(veins.places);
            for (int tier = 1; tier <= 4; tier++) {
                caps(found.grid, found.reached, tier, caps);
            }
        }

        /** Glow caps stand on dry, natural floors that can be walked to, spread over the whole layer. */
        private void caps(WalkGrid grid, boolean[] reached, int tier, Rng caps) {
            BiomeDef b = Biomes.BY_TIER.get(tier);
            List<int[]> done = new ArrayList<>();
            for (int tries = 0; tries < 60_000 && done.size() < GLOWCAPS; tries++) {
                int x = caps.between(40, world.w - 40);
                int y = caps.between(Math.max(b.y0() + 8, 520), b.y1() - 8);
                int node = grid.node(x, y);
                if (!reached[node] || !grid.stand[node]) {
                    continue;
                }
                int floor = grid.y(node) + 4;
                int cx = grid.x(node);
                while (floor < world.h && !brush.solid(cx, floor) && brush.mat(cx, floor) == Mat.AIR) {
                    floor++;
                }
                int space = 150 - tries / 500;
                int fy = floor;
                // Right below the node, not at the foot of a cliff beside it.
                boolean good = floor < grid.y(node) + 16 && (VeinGrower.host(brush.mat(cx, floor)) || brush.mat(cx, floor) == Mat.MOSS);
                for (int dy = 1; dy < 5; dy++) {
                    good &= brush.solid(cx, floor + dy) && brush.air(cx, floor - 2 * dy);
                }
                good &= reached[grid.openNode(cx, floor - 9)];
                for (int dx = -5; dx <= 5 && good; dx += 5) {
                    good = brush.air(cx + dx, floor - 5) && brush.blocks(cx + dx, floor + 5) && !brush.is(cx + dx, floor - 4, Brush.ROOM);
                }
                if (good && done.stream().allMatch(p -> Tube.dist(p[0] - cx, p[1] - fy) > space)) {
                    done.add(new int[] {cx, floor});
                    places.add(new Place(Place.Type.GLOWCAP, "prop.glowcap", tier, cx, floor, 10, 12));
                }
            }
        }
    }
}
