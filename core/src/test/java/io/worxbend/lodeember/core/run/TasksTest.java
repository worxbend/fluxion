package io.worxbend.lodeember.core.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.Command;
import io.worxbend.lodeember.core.api.CommissionView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.gen.Layout;
import io.worxbend.lodeember.core.gen.Place;
import io.worxbend.lodeember.core.gen.WorldGen;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.meta.TaskTypes;
import io.worxbend.lodeember.core.scenario.Arena;
import io.worxbend.lodeember.core.scenario.Scenario;
import io.worxbend.lodeember.core.scenario.Scenarios;
import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleConsumer;
import org.junit.jupiter.api.Test;

/** Short tasks: always one or two, never too many, and the same for the same seed. */
class TasksTest {
    private static Expedition start(long seed, boolean first) {
        RunSpec spec = first ? RunSpec.first(seed) : new RunSpec(seed, "msn.haul", 2, "res.gold", 60, 1, false);
        Expedition run = Scenario.named("test", "").withWorld(new Arena()).withProfile(Profile.fresh(1)).withSpec(spec).start(seed);
        RunRules.idle(run, 1);
        RunRules.stand(run, 260);
        return run;
    }

    /** Does whatever is asked for. Returns what came up, in order. */
    private static List<String> work(Expedition run, int seconds) {
        List<String> seen = new ArrayList<>();
        List<String> before = List.of();
        for (int i = 0; i < seconds * 60; i++) {
            run.player().heal(100);
            run.command(new Command.SkipCards());
            RunRules.idle(run, 1);
            List<CommissionView> now = run.tasks();
            for (CommissionView t : now) {
                if (!t.finished()) {
                    help(run, t);
                }
            }
            List<String> ids = now.stream().map(CommissionView::id).toList();
            for (String id : ids) {
                if (!before.contains(id)) {
                    seen.add(id);
                }
            }
            assertTrue(ids.size() <= TaskTypes.AT_ONCE);
            assertEquals(ids.size(), ids.stream().distinct().count());
            before = ids;
        }
        return seen;
    }

    private static void help(Expedition run, CommissionView t) {
        float x = run.player().body().centerX();
        float y = run.player().body().centerY();
        switch (t.id()) {
            case "task.ore", "task.coal" -> run.events().emit(new GameEvent.PickedUp("res.coal", 5, x, y));
            case "task.kills" -> run.events().emit(new GameEvent.EnemyKilled("enm.skitterling", 0, x + 90, y));
            case "task.depth" -> run.player().teleport((int) x, run.layout().groundY() + 120);
            case "task.blast" -> run.events().emit(new GameEvent.Exploded((int) x + 300, (int) y, 4));
            case "task.cache" -> run.events().cue("sfx.cache_open", x, y);
            case "task.vein" -> run.events().cue("vfx.vein_done", x, y);
            default -> { }
        }
    }

    @Test
    void theSeedAloneDecidesWhatComesAndSixAreEnough() {
        List<List<String>> all = new ArrayList<>();
        for (long seed : new long[] {1, 1, 2, 3}) {
            try (Expedition run = start(seed, false)) {
                List<String> seen = work(run, 120);
                assertTrue(seen.size() <= TaskTypes.MOST, seen.toString());
                assertTrue(seen.size() >= 2, seen.toString());
                for (int i = 1; i < seen.size(); i++) {
                    assertNotEquals(seen.get(i - 1), seen.get(i));
                }
                assertTrue(run.marks().get("tasks") <= TaskTypes.MOST);
                all.add(seen);
            }
        }
        assertEquals(all.get(0), all.get(1));
        assertFalse(all.get(0).equals(all.get(2)) && all.get(0).equals(all.get(3)), "not always the same");
    }

    @Test
    void oneThatIsDonePaysOnceShowsForASecondAndMakesRoom() {
        try (Expedition run = start(1, false)) {
            for (int i = 0; i < 90; i++) {
                RunRules.idle(run, 1);
            }
            assertEquals(2, run.tasks().size());
            CommissionView t = run.tasks().stream().filter(v -> !v.id().equals("task.unhurt")).findFirst().orElseThrow();
            RunRules.events(run);
            for (int i = 0; i < 40 && run.marks().get("tasks") == 0; i++) {
                help(run, t);
                RunRules.idle(run, 1);
            }
            assertEquals(1, run.marks().get("tasks"));
            assertTrue(run.tasks().stream().anyMatch(v -> v.id().equals(t.id()) && v.finished() && v.done() == v.target()));
            assertEquals(1, RunRules.events(run).stream().filter(e -> e instanceof GameEvent.Cue c && c.id().equals("sfx.task_done")).count());
            assertEquals(5, TaskTypes.pay(2));
            for (int i = 0; i < 62; i++) {
                run.command(new Command.SkipCards());
                RunRules.idle(run, 1);
            }
            assertTrue(run.tasks().stream().noneMatch(v -> v.id().equals(t.id())));
        }
    }

    @Test
    void newcomersGetOneAtATimeAndOnlyOnceTheirOreIsSafe() {
        try (Expedition run = start(1, true)) {
            RunRules.idle(run, 180);
            assertEquals(RunPhase.OBJECTIVE, run.phase());
            assertTrue(run.tasks().isEmpty());
            run.events().emit(new GameEvent.Banked(3));
            RunRules.idle(run, 61);
            assertEquals(1, run.tasks().size());
        }
    }

    @Test
    void onceTheDeepIsAwakeOnlyFightsAreAskedFor() {
        try (Expedition run = start(1, false)) {
            RunRules.idle(run, 70);
            assertEquals(2, run.tasks().size());
            run.loot().stow("res.gold", 60);
            for (int i = 0; i < 700; i++) {
                run.player().heal(100);
                run.command(new Command.SkipCards());
                RunRules.idle(run, 1);
                if (i > 62) {
                    assertTrue(run.tasks().stream().allMatch(t -> TaskTypes.ALL.get(t.id()).fight()), run.tasks().toString());
                }
            }
            assertEquals(RunPhase.SURGE, run.phase());
            assertFalse(run.tasks().isEmpty());
        }
    }

    /** An arena that says it lies as deep as one likes. */
    private static final class Sinking implements WorldGen, Layout {
        private final Arena arena = new Arena();
        private int tier = 1;

        @Override
        public Result generate(RunSpec spec, DoubleConsumer progress) {
            Result made = arena.generate(spec, progress);
            return new Result(made.world(), this, made.report());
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
            return tier;
        }

        @Override
        public List<Place> places() {
            return List.of();
        }
    }

    @Test
    void coalIsNotAskedForFarBelowTheCoal() {
        Sinking world = new Sinking();
        RunSpec spec = new RunSpec(1, "msn.haul", 4, "res.gold", 60, 1, false);
        boolean seen = false;
        for (long seed = 1; seed < 20 && !seen; seed++) {
            world.tier = 1;
            try (Expedition run = Scenario.named("test", "").withWorld(world).withProfile(Profile.fresh(1)).withSpec(spec).start(seed)) {
                RunRules.idle(run, 1);
                RunRules.stand(run, 260);
                RunRules.idle(run, 90);
                if (run.tasks().stream().noneMatch(t -> t.id().equals("task.coal"))) {
                    continue;
                }
                seen = true;
                world.tier = 3;
                RunRules.idle(run, 61);
                assertTrue(run.tasks().stream().anyMatch(t -> t.id().equals("task.coal")), "a layer deeper it is still on the way");
                world.tier = 4;
                RunRules.idle(run, 61);
                assertTrue(run.tasks().stream().noneMatch(t -> t.id().equals("task.coal")));
            }
        }
        assertTrue(seen);
    }

    @Test
    void whatIsCalledOffDoesNotUseUpTheSix() {
        Sinking world = new Sinking();
        RunSpec spec = new RunSpec(1, "msn.haul", 4, "res.gold", 60, 1, false);
        int off = 0;
        for (long seed = 1; seed < 40 && off == 0; seed++) {
            world.tier = 1;
            try (Expedition run = Scenario.named("test", "").withWorld(world).withProfile(Profile.fresh(1)).withSpec(spec).start(seed)) {
                RunRules.idle(run, 1);
                RunRules.stand(run, 260);
                RunRules.idle(run, 90);
                if (run.tasks().stream().noneMatch(t -> t.id().equals("task.coal"))) {
                    continue;
                }
                world.tier = 4;
                RunRules.idle(run, 61);
                off++;
                world.tier = 1;
                List<String> seen = work(run, 240);
                // Those that were there already are seen as new by work().
                assertEquals(TaskTypes.MOST, seen.size(), seen.toString());
                assertEquals(TaskTypes.MOST, run.marks().get("tasks"));
            }
        }
        assertEquals(1, off);
    }

    @Test
    void theBoilersNeedTheirCoalThemselves() {
        for (long seed = 1; seed < 25; seed++) {
            try (Expedition run = Scenarios.all().get("boilers").start(seed)) {
                for (int i = 0; i < 90; i++) {
                    run.command(new Command.SkipCards());
                    RunRules.idle(run, 1);
                }
                assertEquals(2, run.tasks().size());
                assertTrue(run.tasks().stream().noneMatch(t -> t.id().equals("task.coal")));
            }
        }
    }
}
