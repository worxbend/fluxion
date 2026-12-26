package io.worxbend.lodeember.core.scenario;

import io.worxbend.lodeember.core.api.Command;
import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.Prop;
import io.worxbend.lodeember.core.api.Run;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.api.RunView;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.gen.Layout;
import io.worxbend.lodeember.core.gen.Place;
import io.worxbend.lodeember.core.gen.WorldGen;
import io.worxbend.lodeember.core.meta.Conditions;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.util.Registry;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleConsumer;

/** Base, contracts, gates, level-ups and the finale. Owned by the progression workstream. */
final class ProgressScenarios {
    /** Little enough for one bag, so that a scene gets to its point. */
    private static final RunSpec SHORT = new RunSpec(1, "msn.haul", 1, "res.iron", 60, 1, true);

    private ProgressScenarios() {}

    static void register(Registry<Scenario> all) {
        all.add(Scenario.named("base_max", "The base with every building at level 5")
                .withProfile(Profile.fresh(1).withBuildings(Map.of("bld.hearth", 5, "bld.vault", 5, "bld.forge", 5,
                        "bld.workshop", 5, "bld.medbay", 5, "bld.gatehouse", 5, "bld.drafting", 5, "bld.ramparts", 5))));
        all.add(Scenario.named("haul", "A whole haul contract: mine, wake the Deep, climb out, hold the base, leave")
                .withWorld(new Yard()).withSpec(SHORT).withSetup(ProgressScenarios::pickFirstCard).withScript(ProgressScenarios::haul));
        all.add(Scenario.named("crank", "Cranking the first gate").withSetup(run -> {
            Place gate = run.layout().places(Place.Type.GATE).getFirst();
            run.player().teleport(gate.x(), gate.y());
        }));
        all.add(Scenario.named("first_chest", "The first expedition, beside its first chest").withSpec(RunSpec.first(1)).withSetup(run -> {
            Place gate = run.layout().places(Place.Type.GATE).stream().filter(g -> g.ref().equals("gate.t1_a")).findFirst().orElseThrow();
            Place chest = run.layout().places(Place.Type.CACHE).stream()
                    .min(Comparator.comparingInt(c -> Math.abs(c.x() - gate.x()) + Math.abs(c.y() - gate.y()))).orElseThrow();
            run.player().teleport(chest.x() - 16, chest.y());
        }));
        all.add(Scenario.named("tide", "The ember tide climbs the gallery of the yard").withWorld(new Yard()).withSpec(SHORT)
                .withSetup(run -> {
                    pickFirstCard(run);
                    run.player().teleport(Yard.GATE_X, Yard.FLOOR);
                    run.loot().stow("res.iron", 60);
                }));
        all.add(Scenario.named("broken_gates", "A gate that takes no fuel, only cranking").withWorld(new Yard())
                .withSpec(SHORT.withCondition(Conditions.BROKEN_GATES)).withSetup(run -> {
                    run.player().teleport(Yard.GATE_X, Yard.FLOOR);
                    run.loot().stow("res.coal", 30);
                }));
        all.add(Scenario.named("finale", "The Ascender charges and the base is under attack").withSpec(SHORT).withSetup(run -> {
            pickFirstCard(run);
            run.loot().stow("res.iron", 60);
        }).withScript((_, run) -> stand(run)));
        all.add(Scenario.named("overtime", "After the siege the bell is rung, again and again")
                .withSpec(new RunSpec(3, "msn.haul", 2, "res.iron", 60, 1, false))
                .withProfile(Profile.fresh(1).withBuildings(Map.of("bld.hearth", 3, "bld.workshop", 2, "bld.medbay", 2, "bld.ramparts", 2)))
                .withSetup(run -> {
                    pickFirstCard(run);
                    run.events().on(GameEvent.Cue.class, c -> {
                        if (c.id().equals("vfx.shift_done") && c.strength() % 2 == 0) {
                            ((Run) run).command(new Command.PickCard(0));
                        }
                    });
                    run.loot().stow("res.iron", 60);
                }).withScript(ProgressScenarios::overtime));
        all.add(Scenario.named("cards", "A level-up: three cards to choose from").withWorld(new Arena())
                .withSetup(run -> run.loot().drop("res.glimmer", 14, run.layout().baseX(), run.layout().groundY() - 20)));
        all.add(Scenario.named("nuggets", "Loot falls, floats on water and flies to the player").withWorld(new Yard())
                .withSetup(ProgressScenarios::spill));
        all.add(Scenario.named("boilers", "Cold Boilers: feed, light and defend the first one").withWorld(new Yard())
                .withSpec(new RunSpec(1, "msn.boilers", 1, "res.coal", 3, 1, false))
                .withSetup(run -> {
                    pickFirstCard(run);
                    run.player().teleport(Yard.GATE_X - 90, Yard.FLOOR);
                    run.loot().stow("res.coal", 24);
                })
                .withScript((t, run) -> new PlayerInput(pulse(t) | fire(run), aimX(run), aimY(run))));
        all.add(Scenario.named("crucible", "The Pour: molten gold runs into the vessel").withWorld(new Yard())
                .withSpec(new RunSpec(1, "msn.crucible", 2, "res.gold", 900, 1, false))
                .withSetup(run -> {
                    pickFirstCard(run);
                    run.player().teleport(Yard.POUR_X - 60, Yard.FLOOR);
                    run.loot().stow("res.gold", 60);
                    for (int x = Yard.POUR_X - 14; x < Yard.POUR_X + 14; x++) {
                        for (int y = Yard.FLOOR - 60; y < Yard.FLOOR - 40; y++) {
                            run.world().put(x, y, Mat.MOLTEN_GOLD);
                        }
                    }
                }));
    }

    /** Scripts give input only, and a run waits for ever for its card. */
    private static void pickFirstCard(RunContext run) {
        // Heard for every hand, also for one that the siege held back.
        run.events().on(GameEvent.Cue.class, c -> {
            if (c.id().equals("sfx.level_up")) {
                ((Run) run).command(new Command.PickCard(0));
            }
        });
        // The rare hand of a lodeback comes without that sound.
        run.events().on(GameEvent.Notice.class, n -> {
            if (n.id().equals("msg.joy.lodeback")) {
                ((Run) run).command(new Command.PickCard(0));
            }
        });
    }

    private static void spill(RunContext run) {
        int x = Yard.GATE_X - 40;
        run.player().teleport(Yard.GATE_X, Yard.FLOOR);
        for (int i = 0; i < 60; i++) {
            for (int y = 0; y < 14; y++) {
                run.world().put(x - i, Yard.FLOOR + y, Mat.WATER);
            }
        }
        for (String id : List.of("res.iron", "res.coal", "res.gold", "res.ember")) {
            run.loot().drop(id, 12, x - 30, Yard.FLOOR - 40);
        }
    }

    private static int pulse(long tick) {
        return tick % 20 < 2 ? PlayerInput.INTERACT : 0;
    }

    private static PlayerInput stand(RunView run) {
        return new PlayerInput(fire(run), aimX(run), aimY(run));
    }

    private static EnemyView nearest(RunView run) {
        Body b = run.player().body();
        EnemyView best = null;
        float least = 200;
        for (EnemyView e : run.enemies()) {
            float d = Math.abs(e.body().centerX() - b.centerX()) + Math.abs(e.body().centerY() - b.centerY());
            if (d < least) {
                least = d;
                best = e;
            }
        }
        return best;
    }

    private static int fire(RunView run) {
        return nearest(run) == null ? 0 : PlayerInput.FIRE;
    }

    private static float aimX(RunView run) {
        EnemyView e = nearest(run);
        return e == null ? run.player().body().centerX() + 60 : e.body().centerX();
    }

    private static float aimY(RunView run) {
        EnemyView e = nearest(run);
        return e == null ? run.player().body().centerY() : e.body().centerY();
    }

    /** Plays the yard from the first step to the Ascender. Works from what it sees alone, so runs repeat. */
    static PlayerInput haul(long tick, RunView run) {
        Body b = run.player().body();
        float x = b.centerX();
        float foot = b.footY();
        boolean below = foot > run.layout().groundY() + 6;
        if (run.phase() == RunPhase.DEPLOY || run.phase() == RunPhase.BRIEF || run.phase() == RunPhase.OBJECTIVE) {
            if (!below) {
                return walk(run, run.layout().shaftX());
            }
            if (foot < Yard.FLOOR - 30) {
                // Down the shaft, off each ledge to its open side.
                float away = b.onGround ? (x < run.layout().shaftX() ? 12 : -12) : 0;
                return walk(run, run.layout().shaftX() + away);
            }
            // Mostly level, now and then a little up and down, so no rough edge is left to hang on.
            int tilt = tick % 60 < 40 ? 0 : tick % 60 < 50 ? -14 : 6;
            return new PlayerInput(PlayerInput.LEFT | PlayerInput.DRILL, x - 60, b.centerY() + tilt);
        }
        if (below) {
            if (foot > Yard.FLOOR - 40 && Math.abs(x - run.layout().shaftX()) > 8) {
                PlayerInput back = walk(run, run.layout().shaftX());
                return new PlayerInput(back.buttons() | PlayerInput.DRILL, back.aimX(), back.aimY() + (tick % 60 < 40 ? 0 : -14));
            }
            return climb(run);
        }
        Prop focus = run.focus();
        boolean there = focus != null && focus.type().equals("prop.ascender")
                && Math.abs(x - focus.x()) < 12;
        int buttons = run.phase() == RunPhase.SURGE || run.siegeLeft() == 0 ? pulse(tick) : 0;
        if (there) {
            return new PlayerInput(buttons | fire(run), aimX(run), aimY(run));
        }
        int ascender = run.props().stream().filter(p -> p.type().equals("prop.ascender")).findFirst().orElseThrow().x();
        return walk(run, ascender);
    }

    /** Fights beside the Ascender while something runs, else goes to the bell. */
    private static PlayerInput overtime(long tick, RunView run) {
        Prop bell = run.props().stream().filter(p -> p.type().equals("prop.bell") && p.prompt() != null).findFirst().orElse(null);
        float goal = bell == null ? run.layout().baseX() + 150 : bell.x();
        if (Math.abs(run.player().body().centerX() - goal) > 5) {
            PlayerInput way = walk(run, goal);
            // Over a turret that stands in the way.
            int hop = Math.abs(run.player().body().vx) < 5 && tick % 40 < 20 ? PlayerInput.JUMP : 0;
            return new PlayerInput(way.buttons() | hop | fire(run), aimX(run), aimY(run));
        }
        return new PlayerInput((bell == null ? 0 : pulse(tick)) | fire(run), aimX(run), aimY(run));
    }

    private static PlayerInput walk(RunView run, float goal) {
        float dx = goal - run.player().body().centerX();
        int buttons = dx > 3 ? PlayerInput.RIGHT : dx < -3 ? PlayerInput.LEFT : 0;
        return new PlayerInput(buttons, run.player().body().centerX() + (dx < 0 ? -60 : 60), run.player().body().centerY());
    }

    /** From ledge to ledge: past the next one on its open side, then onto it, and rest until the tank is full. */
    private static PlayerInput climb(RunView run) {
        Body b = run.player().body();
        int shaft = run.layout().shaftX();
        if (b.onGround && run.player().fuel() < 0.97f) {
            return new PlayerInput(0, b.centerX() + 60, b.centerY());
        }
        int next = run.layout().groundY() - 4;
        int side = 1;
        for (int i = 0; i < Yard.LEDGES.length; i++) {
            if (Yard.LEDGES[i] < b.footY() - 2) {
                next = Yard.LEDGES[i];
                side = Yard.ledgeSide(i);
            }
        }
        // The ledge just reached is close below and the tank half empty: glide over it.
        for (int i = 0; i < Yard.LEDGES.length; i++) {
            float over = Yard.LEDGES[i] - b.footY();
            if (!b.onGround && run.player().fuel() < 0.7f && over >= 0 && over < 40) {
                PlayerInput land = walk(run, shaft + 8 * Yard.ledgeSide(i));
                int hover = over < 4 ? PlayerInput.JUMP : 0;
                return new PlayerInput(land.buttons() | hover, land.aimX(), land.aimY());
            }
        }
        boolean top = next < Yard.LEDGES[0];
        PlayerInput steer = walk(run, top && b.footY() < run.layout().groundY() + 2 ? shaft - 40 : shaft - 8 * side);
        return new PlayerInput(steer.buttons() | PlayerInput.JUMP, steer.aimX(), steer.aimY());
    }

    /**
     * A little mountain for whole runs: the base, a shaft with ledges beside it, and at its foot a gallery with a gate on
     * one side and a fat iron vein in the rock on the other. Places for the other contracts stand in the gallery.
     */
    record Yard() implements WorldGen, Layout {
        static final int GROUND = 320;
        static final int FLOOR = 680;
        static final int SHAFT = 778;
        static final int GATE_X = 930;
        static final int POUR_X = 1080;
        /** From the top down. */
        static final int[] LEDGES = {440, 560};

        /** -1 for a ledge on the left wall. */
        static int ledgeSide(int i) {
            return i % 2 == 0 ? 1 : -1;
        }

        @Override
        public Result generate(RunSpec spec, DoubleConsumer progress) {
            CellWorld w = new CellWorld(1216, 1024);
            fill(w, 0, GROUND, w.w, w.h - GROUND, Mat.STONE);
            fill(w, SHAFT - 13, GROUND, 26, FLOOR - GROUND, Mat.AIR);
            for (int i = 0; i < LEDGES.length; i++) {
                fill(w, ledgeSide(i) < 0 ? SHAFT - 13 : SHAFT + 3, LEDGES[i], 10, 3, Mat.BASALT);
            }
            fill(w, SHAFT, FLOOR - 64, 400, 64, Mat.AIR);
            fill(w, 630, FLOOR - 40, 100, 44, Mat.IRON);
            fill(w, GATE_X - 32, FLOOR, 64, 6, Mat.BEDROCK);
            fill(w, baseX() - 210, GROUND, 420, 12, Mat.BEDROCK);
            if (spec.contractId().equals("msn.crucible")) {
                fill(w, POUR_X - 24, FLOOR - 36, 48, 36, Mat.BUILT_METAL);
                fill(w, POUR_X - 21, FLOOR - 36, 42, 33, Mat.AIR);
            }
            w.sleepAll();
            return new Result(w, this, new Report(1, List.of(), 0));
        }

        private static void fill(CellWorld world, int x, int y, int w, int h, int mat) {
            for (int yy = y; yy < y + h; yy++) {
                for (int xx = x; xx < x + w; xx++) {
                    world.put(xx, yy, mat);
                }
            }
        }

        @Override
        public int baseX() {
            return 512;
        }

        @Override
        public int groundY() {
            return GROUND;
        }

        @Override
        public int shaftX() {
            return SHAFT;
        }

        @Override
        public int tierAt(int x, int y) {
            return y < GROUND ? 0 : 1;
        }

        @Override
        public List<Place> places() {
            return List.of(new Place(Place.Type.GATE, "gate.t1_a", 1, GATE_X, FLOOR, 64, 64),
                    new Place(Place.Type.VEIN, "mat.iron", 1, 680, FLOOR - 20, 100, 44),
                    new Place(Place.Type.CRUCIBLE, null, 1, POUR_X, FLOOR, 160, 64),
                    new Place(Place.Type.BOILER, null, 1, GATE_X - 90, FLOOR, 40, 40),
                    new Place(Place.Type.BOILER, null, 1, GATE_X + 90, FLOOR, 40, 40),
                    new Place(Place.Type.BOILER, null, 1, GATE_X + 180, FLOOR, 40, 40),
                    new Place(Place.Type.CACHE, null, 1, SHAFT + 14, FLOOR, 20, 14),
                    new Place(Place.Type.SHRINE, null, 1, 1160, FLOOR, 24, 32),
                    new Place(Place.Type.GLOWCAP, null, 1, SHAFT + 26, FLOOR, 12, 10));
        }
    }
}
