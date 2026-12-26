package io.worxbend.lodeember.core.gen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.GridCellSim;
import io.worxbend.lodeember.core.cell.Kind;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.cell.SimWindow;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@ResourceLock("big-world")
class WorldGenTest {
    private static WorldGen.Result make(long seed) {
        return new LayeredWorldGen().generate(RunSpec.first(seed), _ -> {});
    }

    @Test
    void sameSpecSameWorld() {
        WorldGen.Result one = make(7);
        WorldGen.Result two = make(7);
        assertEquals(one.world().hash(), two.world().hash());
        assertEquals(one.layout().places(), two.layout().places());
        assertTrue(one.world().hash() != make(8).world().hash());
    }

    @Test
    void baseShaftAndGatesAreWhereTheLayoutSays() {
        List<Double> told = new ArrayList<>();
        WorldGen.Result made = new LayeredWorldGen().generate(RunSpec.first(11), told::add);
        CellWorld w = made.world();
        Layout l = made.layout();
        for (int x = l.baseX() - 210; x < l.baseX() + 210; x++) {
            assertEquals(Mat.BEDROCK, w.mat(x, l.groundY()));
            for (int y = l.groundY() - 150; y < l.groundY(); y++) {
                assertEquals(Mat.AIR, w.mat(x, y));
            }
        }
        assertTrue(!l.inBase(l.shaftX(), l.groundY()), "the shaft opens beside the base");
        for (int x = l.baseX() + 210; x < l.shaftX() - 20; x++) {
            assertTrue(Materials.blocks(w.mat(x, l.groundY())) && !Materials.blocks(w.mat(x, l.groundY() - 5)), "level ground at " + x);
        }
        for (int y = l.groundY() - 30; y < l.groundY() + 100; y++) {
            for (int x = l.shaftX() - 13; x < l.shaftX() + 13; x++) {
                assertEquals(Mat.AIR, w.mat(x, y), "shaft at " + x + ", " + y);
            }
        }
        for (Place g : l.places(Place.Type.GATE)) {
            assertEquals(g.tier(), l.tierAt(g.x(), g.y()), g.ref());
        }
        assertEquals(0, w.awakeChunks(), "a new world is at rest");
        assertEquals(1, told.getLast());
        assertEquals(told.stream().sorted().toList(), told, "progress only grows");
    }

    /** One world per kind of contract; the slow test does the same for a hundred. */
    @ParameterizedTest
    @CsvSource({"13", "17", "8", "11"})
    void keepsEveryPromise(long seed) {
        check(SeedSweep.spec(seed));
    }

    /** @return true if the first attempt was good */
    private static boolean check(RunSpec spec) {
        String what = spec.toString();
        LayeredWorldGen.Attempt made;
        try {
            made = new LayeredWorldGen.Attempt(spec, spec.seed(), new ArrayList<>(), _ -> {});
        } catch (Plan.Failed e) {
            return false;
        }
        if (!made.problems.isEmpty()) {
            return false;
        }
        try {
            WorldChecks.all(spec, made.world, made.places);
            route(made);
        } catch (AssertionError e) {
            throw new AssertionError(what + ": " + e.getMessage(), e);
        }
        return true;
    }

    /** The way down and back up, on the cells themselves. */
    private static void route(LayeredWorldGen.Attempt made) {
        CellWorld w = made.world;
        Tube route = made.plan.route;
        assertEquals(1290, route.x()[0]);
        assertTrue(route.y()[route.size() - 1] >= 5950, "ends at the bottom");
        for (int i = 0; i < route.size(); i++) {
            int cx = Math.round(route.x()[i]);
            int cy = Math.round(route.y()[i]);
            int depth = 0;
            for (int dy = -10; dy <= 10; dy++) {
                for (int dx = -10; dx <= 10; dx++) {
                    int mat = w.mat(cx + dx, cy + dy);
                    assertTrue(dx * dx + dy * dy > 100 || !Materials.blocks(mat) && mat != Mat.LAVA && mat != Mat.ACID,
                            Materials.id(mat) + " on the route at " + (cx + dx) + ", " + (cy + dy));
                }
            }
            for (int y = cy - 70; y < cy + 70; y++) {
                depth = Materials.KIND[w.mat(cx, y)] == Kind.LIQUID ? depth + 1 : 0;
                assertTrue(depth <= 60 || Math.abs(y - cy) > 60, "deep liquid on the route at " + cx + ", " + y);
            }
        }
        // Everything that must be reached can be, and one can come back up with the starting jetpack.
        WalkGrid grid = new WalkGrid(w);
        boolean[] down = grid.reach(grid.node(1290, 380));
        WalkGrid.Climb up = grid.climb(grid.openNode(Math.round(route.x()[route.size() - 1]), 5950), null);
        assertTrue(up.gets(grid.openNode(1290, 380)), "the climb home");
        for (Place p : made.places) {
            if (p.type() == Place.Type.VEIN || p.type() == Place.Type.WATER_POCKET) {
                continue;
            }
            int at = grid.openNode(p.type() == Place.Type.CRUCIBLE ? p.x() + 44 : p.x(), p.y() - 9);
            assertTrue(down[at], p + " cannot be reached");
            if (p.type() != Place.Type.GLOWCAP) {
                assertTrue(grid.climb(at, null).gets(grid.openNode(1290, 380)), "no way home from " + p);
            }
            if (p.ref().endsWith("_b")) {
                assertTrue(Math.abs(made.plan.routeX(p.y()) - p.x()) >= 500, p + " is off the route");
            }
        }
    }

    /** Woken up as a whole, the real simulation finds nothing to do but let gas drift. */
    @Test
    void staysAsItIsWhenTheSimulationRuns() {
        CellWorld w = make(21).world();
        int[] before = w.cells.clone();
        w.wake(0, 0, w.w - 1, w.h - 1);
        try (GridCellSim sim = new GridCellSim(w, 1)) {
            for (int i = 0; i < 40; i++) {
                sim.step(SimWindow.all(w), List.of());
            }
        }
        int changed = 0;
        for (int i = 0; i < before.length; i++) {
            int a = before[i] & Cell.MAT_MASK;
            int b = w.cells[i] & Cell.MAT_MASK;
            if (a != b && !drifts(a) && !drifts(b)) {
                changed++;
            }
        }
        assertTrue(changed < 100, changed + " cells moved or reacted");
    }

    private static boolean drifts(int mat) {
        return Materials.KIND[mat] == Kind.EMPTY || Materials.KIND[mat] == Kind.GAS;
    }

    /** Every contract in turn. A new start is allowed for at most 2 of 100 seeds, and generate() must hide it. */
    @Test
    @Tag("slow")
    @Timeout(1800)
    void hundredSeedsKeepEveryPromise() {
        List<Long> restarted = new ArrayList<>();
        List<String> broken = new ArrayList<>();
        for (long seed = 1000; seed < 1100; seed++) {
            try {
                if (!check(SeedSweep.spec(seed))) {
                    restarted.add(seed);
                }
            } catch (AssertionError e) {
                // All of them at once: a run takes minutes.
                broken.add(e.getMessage());
            }
        }
        assertTrue(broken.isEmpty(), String.join("\n", broken));
        assertTrue(restarted.size() <= 2, "new starts for " + restarted);
        for (long seed : restarted) {
            RunSpec spec = SeedSweep.spec(seed);
            WorldGen.Result made = new LayeredWorldGen().generate(spec, _ -> {});
            assertTrue(made.report().attempts() > 1);
            WorldChecks.all(spec, made.world(), made.layout().places());
        }
    }

    /** Rooms alone, without the rock around them, so it is quick. */
    @Test
    void theFirstExpeditionHasAChestNearItsFirstGate() {
        int near = 0;
        int plans = 0;
        for (long seed = 1; plans < 20; seed++) {
            Plan plan;
            try {
                plan = new Plan(RunSpec.first(seed), seed);
            } catch (Plan.Failed e) {
                continue;
            }
            plans++;
            Room gate = plan.rooms.stream().filter(r -> r.ref().equals("gate.t1_a")).findFirst().orElseThrow();
            List<Room> chests = plan.rooms.stream().filter(r -> r.kind() == Room.Kind.CACHE && r.tier() == 1).toList();
            assertEquals(3, chests.size());
            near += chests.stream().anyMatch(r -> r.distance(gate) <= Plan.CHEST_NEAR) ? 1 : 0;
        }
        assertTrue(near >= 18, near + " of 20");
    }
}
