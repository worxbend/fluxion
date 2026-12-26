package io.worxbend.lodeember.core.player;

import io.worxbend.lodeember.core.api.Command;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.cell.HeatZone;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.meta.SaveStores;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.run.Expedition;
import io.worxbend.lodeember.core.run.RunSetup;
import io.worxbend.lodeember.core.run.StatSheet;
import io.worxbend.lodeember.core.scenario.Arena;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** A run in a small empty arena for tests: the player stands outside the base on a flat stone floor. */
public final class Stage implements AutoCloseable {
    public static final int HOME = 150;
    public static final int FLOOR = 320;

    public final Expedition run;
    /** The same run as core systems see it, by its contract. */
    public final RunContext ctx;
    public final List<GameEvent> events = new ArrayList<>();
    private int buttons;
    private float aimDx = 60;
    private float aimDy;

    public Stage() {
        this(RunSpec.first(1), Map.of());
    }

    public Stage(RunSpec spec, Map<String, Integer> buildings) {
        Profile p = Profile.fresh(1).withBuildings(buildings);
        run = Expedition.start(new RunSetup(spec, p, SaveStores.memory(p), new Arena()), _ -> {});
        ctx = run;
        run.player().teleport(HOME, FLOOR);
        ticks(3);
        events.clear();
    }

    public Body body() {
        return run.player().body();
    }

    public Stage hold(int newButtons) {
        buttons = newButtons;
        return this;
    }

    /** Aim relative to the player's middle. */
    public Stage aim(float dx, float dy) {
        aimDx = dx;
        aimDy = dy;
        return this;
    }

    public Stage ticks(int n) {
        for (int i = 0; i < n; i++) {
            // Ore and kills bring levels, and the run waits for its card.
            while (run.paused()) {
                run.command(new Command.SkipCards());
            }
            run.tick(new PlayerInput(buttons, body().centerX() + aimDx, body().centerY() + aimDy));
            run.drain(events::add);
        }
        return this;
    }

    public Stage rank(String upgrade) {
        ((StatSheet) run.stats()).addRank(upgrade);
        return this;
    }

    /** Fills a box, right and bottom exclusive. */
    public Stage fill(int x0, int y0, int x1, int y1, int mat) {
        for (int y = y0; y < y1; y++) {
            for (int x = x0; x < x1; x++) {
                run.world().put(x, y, mat);
            }
        }
        return this;
    }

    public int count(int mat) {
        int n = 0;
        for (int y = 0; y < run.world().h; y++) {
            for (int x = 0; x < run.world().w; x++) {
                n += run.world().mat(x, y) == mat ? 1 : 0;
            }
        }
        return n;
    }

    public int count(int mat, int x0, int y0, int x1, int y1) {
        int n = 0;
        for (int y = y0; y < y1; y++) {
            for (int x = x0; x < x1; x++) {
                n += run.world().mat(x, y) == mat ? 1 : 0;
            }
        }
        return n;
    }

    public int dug(int mat) {
        return events.stream().mapToInt(e -> e instanceof GameEvent.Dug d && d.mat() == mat ? d.cells() : 0).sum();
    }

    public long cues(String id) {
        return events.stream().filter(e -> e instanceof GameEvent.Cue c && c.id().equals(id)).count();
    }

    public long beams(String id) {
        return events.stream().filter(e -> e instanceof GameEvent.Beam b && b.id().equals(id)).count();
    }

    /** The same run with another contract, which the arena has no place for. */
    public static RunContext withSpec(RunContext run, RunSpec spec) {
        return replacing(run, "spec", _ -> spec);
    }

    /** The same run, but writing down the heat zones asked for instead of passing them on. */
    public static RunContext recordingHeat(RunContext run, List<HeatZone> zones) {
        return replacing(run, "heat", args -> {
            zones.add((HeatZone) args[0]);
            return null;
        });
    }

    private static RunContext replacing(RunContext run, String name, Function<Object[], Object> instead) {
        return (RunContext) Proxy.newProxyInstance(Stage.class.getClassLoader(), new Class<?>[] {RunContext.class},
                (_, method, args) -> {
                    if (method.getName().equals(name)) {
                        return instead.apply(args);
                    }
                    try {
                        return method.invoke(run, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
    }

    /** A cell that is certainly open. */
    public boolean open(int x, int y) {
        return run.world().mat(x, y) == Mat.AIR;
    }

    @Override
    public void close() {
        run.close();
    }
}
