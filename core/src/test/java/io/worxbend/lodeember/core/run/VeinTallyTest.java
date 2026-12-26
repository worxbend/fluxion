package io.worxbend.lodeember.core.run;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.Loot.Method;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.cell.CellEvents;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.gen.Layout;
import io.worxbend.lodeember.core.gen.Place;
import io.worxbend.lodeember.core.gen.WorldGen;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.phys.Yield;
import io.worxbend.lodeember.core.scenario.Arena;
import io.worxbend.lodeember.core.scenario.Scenario;
import java.util.List;
import java.util.function.DoubleConsumer;
import org.junit.jupiter.api.Test;

class VeinTallyTest {
    private static final int X = 560;
    private static final int TOP = 340;
    private static final int W = 40;
    private static final int H = 20;

    /** The arena with one or two veins of 40 x 20 cells in its floor. */
    private record Mine(Arena arena, int mat, int veins) implements WorldGen, Layout {
        @Override
        public Result generate(RunSpec spec, DoubleConsumer progress) {
            CellWorld world = arena.generate(spec, progress).world();
            for (int v = 0; v < veins; v++) {
                for (int y = TOP; y < TOP + H; y++) {
                    for (int x = X; x < X + W; x++) {
                        world.put(x + v * W, y, mat);
                    }
                }
            }
            world.sleepAll();
            return new Result(world, this, new Report(1, List.of(), 0));
        }

        @Override
        public List<Place> places() {
            String ref = Materials.id(mat);
            Place one = new Place(Place.Type.VEIN, ref, 1, X + W / 2, TOP + H, W, H);
            return veins == 1 ? List.of(one) : List.of(one, new Place(Place.Type.VEIN, ref, 1, X + W + W / 2, TOP + H, W, H));
        }

        @Override
        public int baseX() {
            return arena.baseX();
        }

        @Override
        public int groundY() {
            return arena.groundY();
        }

        @Override
        public int shaftX() {
            return arena.shaftX();
        }

        @Override
        public int tierAt(int x, int y) {
            return arena.tierAt(x, y);
        }
    }

    private static Expedition start(int mat, int veins) {
        Expedition run = Scenario.named("test", "").withWorld(new Mine(new Arena(), mat, veins)).withProfile(Profile.fresh(1))
                .withSpec(RunSpec.first(1)).start(1);
        RunRules.idle(run, 5);
        return run;
    }

    /** Takes away what lies in these columns; the player gets it or not. */
    private static void take(Expedition run, int from, int to, boolean won) {
        Yield y = new Yield();
        for (int yy = TOP; yy < TOP + H; yy++) {
            for (int x = from; x < to; x++) {
                y.cells[run.world().mat(x, yy)]++;
                run.world().put(x, yy, Mat.AIR);
            }
        }
        if (won) {
            run.loot().mined(y, Method.DRILLED, from + 1, TOP + 5);
        }
    }

    private static long done(Expedition run) {
        return RunRules.events(run).stream().filter(e -> e instanceof GameEvent.Cue c && c.id().equals("vfx.vein_done")).count();
    }

    @Test
    void anEmptiedVeinPaysOnce() {
        try (Expedition run = start(Mat.IRON, 1)) {
            take(run, X, X + 30, true);
            RunRules.idle(run, 40);
            assertEquals(0, done(run), "a quarter is left");
            take(run, X + 30, X + 38, true);
            RunRules.idle(run, 20);
            assertEquals(1, done(run));
            assertEquals(1, run.veins().cleared());
            take(run, X + 38, X + 40, true);
            RunRules.idle(run, 40);
            assertEquals(0, done(run));
        }
    }

    @Test
    void itPaysTwoAndTheTier() {
        try (Expedition run = start(Mat.IRON, 1)) {
            // 760 cells are 47 units, which bring 11 glimmer of their own.
            Yield none = new Yield();
            take(run, X, X + 38, false);
            none.cells[Mat.IRON] = 1;
            for (int i = 0; i < 760; i++) {
                run.veins().mined(none, X + 38, TOP + 3);
            }
            run.tick(PlayerInput.NONE);
            int before = run.nuggets().stream().filter(n -> n.resourceId().equals("res.glimmer")).mapToInt(n -> n.units()).sum();
            RunRules.idle(run, 15);
            int after = run.nuggets().stream().filter(n -> n.resourceId().equals("res.glimmer")).mapToInt(n -> n.units()).sum();
            assertEquals(3, after - before);
        }
    }

    @Test
    void aBurntOrEatenOnePaysNothing() {
        try (Expedition run = start(Mat.IRON, 1)) {
            take(run, X, X + 25, false);
            take(run, X + 25, X + 40, true);
            RunRules.idle(run, 40);
            assertEquals(0, done(run));
        }
    }

    @Test
    void meltingGoldIsWorkToo() {
        try (Expedition run = start(Mat.GOLD, 1)) {
            for (int y = TOP; y < TOP + H; y++) {
                for (int x = X; x < X + W; x++) {
                    run.world().put(x, y, Mat.AIR);
                    run.events().emit(new GameEvent.Reaction(CellEvents.Type.ORE_MELTED, x, y, Mat.GOLD));
                }
            }
            RunRules.idle(run, 20);
            assertEquals(1, done(run));
        }
    }

    @Test
    void veinsSideBySideAreCountedApart() {
        try (Expedition run = start(Mat.IRON, 2)) {
            take(run, X, X + W, true);
            RunRules.idle(run, 40);
            assertEquals(1, done(run));
            take(run, X + W, X + 2 * W, true);
            RunRules.idle(run, 40);
            assertEquals(1, done(run));
            assertEquals(2, run.veins().cleared());
        }
    }
}
