package io.worxbend.lodeember.core.enemy;

import io.worxbend.lodeember.core.api.Command;
import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.api.TargetGroup;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.gen.Layout;
import io.worxbend.lodeember.core.gen.Place;
import io.worxbend.lodeember.core.gen.WorldGen;
import io.worxbend.lodeember.core.meta.Resources;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.run.Expedition;
import io.worxbend.lodeember.core.scenario.Arena;
import io.worxbend.lodeember.core.scenario.Scenario;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleConsumer;

/** A run in solid rock with one room, 440 x 140 cells, and a player who stands still at its left end. */
final class Cave implements AutoCloseable {
    static final int LEFT = 300;
    static final int RIGHT = 740;
    static final int FLOOR = 560;
    static final int TOP = 420;

    final Expedition run;
    final Swarm swarm;
    final SwarmDirector director;
    final CellWorld world;

    private record Rock(Arena ground, int tier, int mat, List<Place> places) implements WorldGen, Layout {
        @Override
        public Result generate(RunSpec spec, DoubleConsumer progress) {
            CellWorld w = ground.generate(spec, progress).world();
            fill(w, 0, 260, w.w, w.h - 276, mat);
            fill(w, LEFT, TOP, RIGHT - LEFT, FLOOR - TOP, Mat.AIR);
            w.sleepAll();
            return new Result(w, this, new Report(1, List.of(), 0));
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

    Cave() {
        this(1, Mat.STONE, 1, List.of());
    }

    Cave(int tier, int mat) {
        this(tier, mat, 1, List.of());
    }

    Cave(int tier, int mat, int hazard, List<Place> places) {
        this(new RunSpec(1, "msn.haul", tier, "res.iron", 60, hazard, false), mat, places);
    }

    Cave(RunSpec spec, int mat, List<Place> places) {
        // The first glutton of a player pays glimmer of its own, which is not the subject here.
        run = Scenario.named("cave", "").withProfile(Profile.fresh(1).withRecord("seen.enm.glutton", 1)).withWorld(new Rock(new Arena(1024, 896, 192), spec.tier(), mat, places)).withSpec(spec).start(7);
        swarm = (Swarm) run.swarm();
        director = (SwarmDirector) run.director();
        world = run.world();
        run.player().teleport(LEFT + 40, FLOOR);
    }

    static void fill(CellWorld w, int x, int y, int width, int height, int mat) {
        for (int yy = y; yy < y + height; yy++) {
            for (int xx = x; xx < x + width; xx++) {
                w.put(xx, yy, mat);
            }
        }
    }

    void fill(int x, int y, int width, int height, int mat) {
        fill(world, x, y, width, height, mat);
    }

    int count(int mat) {
        int n = 0;
        for (int y = 260; y < world.h - 16; y++) {
            for (int x = 0; x < world.w; x++) {
                n += world.mat(x, y) == mat ? 1 : 0;
            }
        }
        return n;
    }

    Enemy spawn(String type, int x, int footY) {
        Enemy e = swarm.enemy(swarm.spawn(type, x, footY));
        if (e == null) {
            throw new AssertionError("No room for " + type + " at " + x + "," + footY);
        }
        return e;
    }

    Body prey() {
        return run.player().body();
    }

    void tick() {
        // Glimmer may bring a level, and the run waits for its card.
        while (run.paused()) {
            run.command(new Command.SkipCards());
        }
        run.tick(new PlayerInput(0, prey().centerX() + 60, prey().centerY()));
    }

    void ticks(int n) {
        for (int i = 0; i < n; i++) {
            tick();
        }
    }

    /** The same with a player nothing can happen to. */
    void safeTicks(int n) {
        for (int i = 0; i < n; i++) {
            run.player().heal(1000);
            run.player().shield(1);
            tick();
        }
    }

    /** Ticks until something is true, at most n times. False if it never was. */
    boolean until(int n, BooleanSupplier done) {
        for (int i = 0; i < n; i++) {
            if (done.getAsBoolean()) {
                return true;
            }
            tick();
        }
        return done.getAsBoolean();
    }

    /** Hurts without any push. */
    void hit(Enemy e, float amount, Damage.Kind kind) {
        swarm.damage(e.id(), Damage.of(amount, kind, TargetGroup.PLAYER));
    }

    /** Everything dropped so far, on the ground or picked up. */
    int units() {
        int held = Resources.ALL.all().stream().mapToInt(r -> run.bag().count(r.id())).sum();
        return held + run.nuggets().stream().mapToInt(n -> n.units()).sum();
    }

    int kills(String type) {
        int[] n = {0};
        run.drain(ev -> n[0] += ev instanceof GameEvent.EnemyKilled k && k.type().equals(type) ? 1 : 0);
        return n[0];
    }

    @Override
    public void close() {
        run.close();
    }
}
