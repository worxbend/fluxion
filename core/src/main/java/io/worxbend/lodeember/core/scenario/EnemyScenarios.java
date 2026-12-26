package io.worxbend.lodeember.core.scenario;

import io.worxbend.lodeember.core.api.Director;
import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.api.RunView;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.gen.Layout;
import io.worxbend.lodeember.core.gen.Place;
import io.worxbend.lodeember.core.gen.WorldGen;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.util.Registry;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;

/** Enemies, boss and director. Owned by the enemy workstream. */
final class EnemyScenarios {
    /** The room most scenes play in: its floor and left wall. */
    private static final int LEFT = 300;
    private static final int FLOOR = 560;

    private EnemyScenarios() {}

    static void register(Registry<Scenario> all) {
        all.add(stage("skitterlings", "Six skitterlings against the rivet gun", 1, Mat.STONE, List.of(),
                w -> hollow(w, LEFT, FLOOR - 120, 420, 120),
                run -> {
                    run.player().teleport(LEFT + 60, FLOOR);
                    for (int i = 0; i < 6; i++) {
                        run.swarm().spawn("enm.skitterling", LEFT + 250 + i * 14, FLOOR);
                    }
                }).withScript(EnemyScenarios::shootNearest));
        all.add(stage("climbers", "Skitterlings run over pillars, walls and the ceiling to a player on a ledge", 1, Mat.STONE,
                List.of(), w -> {
                    hollow(w, LEFT, FLOOR - 170, 420, 170);
                    for (int i = 0; i < 3; i++) {
                        fill(w, LEFT + 110 + i * 80, FLOOR - 70 - i * 20, 14, 70 + i * 20, Mat.STONE);
                    }
                    fill(w, LEFT, FLOOR - 90, 60, 8, Mat.STONE);
                    for (int x = 0; x < 420; x += 34) {
                        fill(w, LEFT + x, FLOOR - 170, 12, 6 + x % 5 * 3, Mat.STONE);
                    }
                }, run -> {
                    run.player().teleport(LEFT + 24, FLOOR - 90);
                    for (int i = 0; i < 9; i++) {
                        run.swarm().spawn("enm.skitterling", LEFT + 290 + i * 13, FLOOR);
                    }
                }).withScript(EnemyScenarios::stand));
        all.add(stage("borers", "Two borers dig in from the next cave", 1, Mat.LOAM, List.of(), w -> {
            hollow(w, LEFT, FLOOR - 80, 160, 80);
            hollow(w, LEFT + 230, FLOOR - 110, 120, 40);
            hollow(w, LEFT + 230, FLOOR - 30, 120, 40);
            fill(w, LEFT + 180, FLOOR - 60, 26, 30, Mat.IRON);
        }, run -> {
            run.player().teleport(LEFT + 90, FLOOR);
            run.swarm().spawn("enm.borer", LEFT + 270, FLOOR - 70);
            run.swarm().spawn("enm.borer", LEFT + 280, FLOOR + 10);
        }).withScript(EnemyScenarios::stand));
        all.add(stage("cinderticks", "Cinderticks go off in a room with moss, oil and coal", 1, Mat.STONE, List.of(), w -> {
            hollow(w, LEFT, FLOOR - 100, 420, 100);
            fill(w, LEFT + 120, FLOOR, 70, 6, Mat.OIL);
            fill(w, LEFT + 20, FLOOR - 1, 60, 1, Mat.MOSS);
            fill(w, LEFT + 230, FLOOR, 40, 14, Mat.COAL);
        }, run -> {
            run.player().teleport(LEFT + 60, FLOOR);
            for (int i = 0; i < 5; i++) {
                run.swarm().spawn("enm.cindertick", LEFT + 280 + i * 26, FLOOR);
            }
        }).withScript((t, run) -> t < 70 ? stand(t, run) : shootNearest(t, run)));
        all.add(stage("gasbags", "Three gasbags fill a dome with methane", 2, Mat.SANDSTONE, List.of(),
                w -> hollow(w, LEFT, FLOOR - 150, 400, 150), run -> {
                    run.player().teleport(LEFT + 200, FLOOR);
                    for (int i = 0; i < 3; i++) {
                        run.swarm().spawn("enm.gasbag", LEFT + 40 + i * 150, FLOOR - 60);
                    }
                }).withScript(EnemyScenarios::stand));
        all.add(stage("spitters", "Two spitters keep their distance and lob acid", 2, Mat.SANDSTONE, List.of(), w -> {
            hollow(w, LEFT, FLOOR - 150, 420, 150);
            fill(w, LEFT + 40, FLOOR - 16, 60, 16, Mat.SANDSTONE);
        }, run -> {
            run.player().teleport(LEFT + 70, FLOOR - 16);
            run.swarm().spawn("enm.spitter", LEFT + 330, FLOOR);
            run.swarm().spawn("enm.spitter", LEFT + 110, FLOOR);
        }).withScript(EnemyScenarios::stand));
        all.add(stage("rimeback", "A rimeback freezes its way over a lake", 3, Mat.STONE, List.of(), w -> {
            hollow(w, LEFT, FLOOR - 120, 420, 120);
            fill(w, LEFT + 110, FLOOR, 170, 30, Mat.WATER);
        }, run -> {
            run.player().teleport(LEFT + 60, FLOOR);
            run.swarm().spawn("enm.rimeback", LEFT + 340, FLOOR);
        }).withScript(EnemyScenarios::stand));
        all.add(stage("magmaws", "Magmaws swim a lava lake and leap out of it", 4, Mat.BASALT, List.of(), w -> {
            hollow(w, LEFT, FLOOR - 120, 420, 120);
            fill(w, LEFT + 110, FLOOR, 200, 34, Mat.LAVA);
        }, run -> {
            run.player().teleport(LEFT + 60, FLOOR);
            run.swarm().spawn("enm.magmaw", LEFT + 200, FLOOR + 20);
            run.swarm().spawn("enm.magmaw", LEFT + 270, FLOOR + 26);
        }).withScript(EnemyScenarios::stand));
        all.add(stage("lodeback", "A lodeback eats an iron vein and does not care", 1, Mat.STONE, List.of(), w -> {
            hollow(w, LEFT, FLOOR - 120, 420, 120);
            fill(w, LEFT + 300, FLOOR - 40, 60, 40, Mat.IRON);
        }, run -> {
            run.player().teleport(LEFT + 140, FLOOR);
            run.swarm().spawn("enm.lodeback", LEFT + 250, FLOOR);
        }).withScript((t, run) -> t < 900 ? stand(t, run) : shootNearest(t, run)));

        all.add(stage("glutton", "A glutton chews, notices the player, runs, pants and digs itself in", 1, Mat.STONE, List.of(), w -> {
            hollow(w, LEFT, FLOOR - 120, 560, 120);
            fill(w, LEFT + 300, FLOOR - 12, 40, 12, Mat.STONE);
        }, run -> {
            run.player().teleport(LEFT + 60, FLOOR);
            run.swarm().spawn("enm.glutton", LEFT + 190, FLOOR);
            run.swarm().spawn("enm.skitterling", LEFT + 240, FLOOR);
        }).withScript((t, run) -> t < 420 ? stand(t, run) : shootNearest(t, run)));

        Place arena = new Place(Place.Type.BOSS_ARENA, "msn.queen", 4, 520, 620, 380, 200);
        RunSpec queen = new RunSpec(1, "msn.queen", 4, "res.heartstone", 1, 1, false);
        all.add(stage("boss", "The Mother Furnace wakes as the player steps into her arena", 4, Mat.BASALT, List.of(arena),
                w -> arena(w, arena), run -> run.player().teleport(arena.x() - 120, arena.y())).withSpec(queen)
                .withScript(EnemyScenarios::dodge));
        all.add(stage("boss_quenched", "Water reaches the Mother Furnace", 4, Mat.BASALT, List.of(arena), w -> arena(w, arena), run -> {
            run.player().teleport(arena.x() - 120, arena.y());
            // Held up by nothing: it comes down on her in the first second.
            fill(run.world(), arena.x() + 20, arena.y() - 110, 100, 30, Mat.WATER);
        }).withSpec(queen).withScript(EnemyScenarios::dodge));

        all.add(Scenario.named("swarm", "The director at work in a full world, one layer down").withSetup(run -> {
            open(run, 1290, 900);
            run.director().mode(Director.Mode.CYCLE);
        }).withScript(EnemyScenarios::shootNearest));
        all.add(Scenario.named("siege", "Enemies come at the base from both sides and out of the shaft")
                .withSpec(new RunSpec(1, "msn.haul", 2, "res.gold", 45, 1, false))
                .withSetup(run -> run.director().mode(Director.Mode.SIEGE)).withScript(EnemyScenarios::shootNearest));
    }

    /** A scene of its own in solid rock, in the tier it needs. */
    private static Scenario stage(String name, String about, int tier, int rock, List<Place> places, Consumer<CellWorld> scene,
            Consumer<RunContext> setup) {
        return Scenario.named(name, about).withWorld(new Stage(new Arena(1024, 896, 192), tier, rock, places, scene))
                .withSpec(new RunSpec(1, "msn.haul", tier, "res.iron", 60, 1, false)).withSetup(setup);
    }

    private record Stage(Arena ground, int tier, int rock, List<Place> places, Consumer<CellWorld> scene)
            implements WorldGen, Layout {
        @Override
        public Result generate(RunSpec spec, DoubleConsumer progress) {
            CellWorld world = ground.generate(spec, progress).world();
            fill(world, 0, 260, world.w, world.h - 276, rock);
            scene.accept(world);
            world.sleepAll();
            return new Result(world, this, new Report(1, List.of(), 0));
        }

        @Override
        public int baseX() {
            return ground.baseX();
        }

        @Override
        public int groundY() {
            return ground.groundY();
        }

        @Override
        public int shaftX() {
            return ground.shaftX();
        }

        @Override
        public int tierAt(int x, int y) {
            return y < 260 ? 0 : tier;
        }
    }

    private static void arena(CellWorld world, Place a) {
        for (int y = a.y() - a.h(); y < a.y(); y++) {
            double up = (a.y() - y) / (double) a.h();
            int half = (int) (a.w() / 2 * Math.sqrt(Math.max(0, 1 - up * up)));
            hollow(world, a.x() - half, y, 2 * half, 1);
        }
        for (int side = -1; side <= 1; side += 2) {
            fill(world, a.x() + side * 80 - 6, a.y() - 60, 12, 60, Mat.BASALT);
            fill(world, a.x() + side * 145 - 6, a.y() - 40, 12, 40, Mat.BASALT);
            fill(world, a.x() + side * 112 - 14, a.y(), 28, 8, Mat.LAVA);
            fill(world, a.x() + side * 70 - 15, a.y() - a.h() - 26, 30, 17, Mat.ICE);
        }
        // The way in.
        hollow(world, a.x() - a.w() / 2 - 90, a.y() - 24, 110, 24);
    }

    /** A room around the player, for worlds where there is only rock at that spot. */
    private static void open(RunContext run, int x, int y) {
        hollow(run.world(), x - 60, y - 40, 120, 40);
        run.player().teleport(x, y);
    }

    private static void hollow(CellWorld world, int x, int y, int w, int h) {
        fill(world, x, y, w, h, Mat.AIR);
    }

    private static void fill(CellWorld world, int x, int y, int w, int h, int mat) {
        for (int yy = y; yy < y + h; yy++) {
            for (int xx = x; xx < x + w; xx++) {
                world.put(xx, yy, mat);
            }
        }
    }

    private static PlayerInput stand(long tick, RunView run) {
        Body b = run.player().body();
        return new PlayerInput(0, b.centerX() + 60, b.centerY());
    }

    private static PlayerInput shootNearest(long tick, RunView run) {
        Body b = run.player().body();
        Body best = null;
        float nearest = 250;
        for (EnemyView e : run.enemies()) {
            float dx = e.body().centerX() - b.centerX();
            float dy = e.body().centerY() - b.centerY();
            float d = (float) Math.sqrt(dx * dx + dy * dy);
            if (d < nearest) {
                nearest = d;
                best = e.body();
            }
        }
        return best == null ? stand(tick, run) : new PlayerInput(PlayerInput.FIRE, best.centerX(), best.centerY());
    }

    /** Hops about and keeps shooting. */
    private static PlayerInput dodge(long tick, RunView run) {
        PlayerInput aim = shootNearest(tick, run);
        int move = tick / 80 % 2 == 0 ? PlayerInput.LEFT : PlayerInput.RIGHT;
        int jump = tick % 100 < 35 ? PlayerInput.JUMP : 0;
        return new PlayerInput(aim.buttons() | move | jump, aim.aimX(), aim.aimY());
    }
}
