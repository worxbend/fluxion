package io.worxbend.lodeember.core.scenario;

import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.api.RunView;
import io.worxbend.lodeember.core.gen.LayeredWorldGen;
import io.worxbend.lodeember.core.gen.WorldGen;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.meta.SaveStores;
import io.worxbend.lodeember.core.run.Expedition;
import io.worxbend.lodeember.core.run.RunSetup;
import java.util.function.Consumer;

/**
 * A named, repeatable situation for captures and tests. Runs headless in tests and with {@code --scenario} in the
 * desktop app. Build one from {@link #named} and the {@code with} methods.
 *
 * @param setup changes the run before the first tick: carve rooms, spawn enemies, move the player
 * @param script the input of each tick
 * @param screen client screen to open instead of play, for example {@code title}; null means play
 */
public record Scenario(String name, String about, RunSpec spec, Profile profile, WorldGen gen, Consumer<RunContext> setup,
        Script script, String screen) {
    /** Input for a tick, from what the run looks like. Must not use anything else, so that runs repeat. */
    public interface Script {
        PlayerInput input(long tick, RunView run);
    }

    /** The first expedition in a full world, nobody touching the controls. */
    public static Scenario named(String name, String about) {
        return new Scenario(name, about, RunSpec.first(1), Profile.fresh(1), new LayeredWorldGen(), _ -> {},
                (_, run) -> new PlayerInput(0, run.player().body().centerX() + 60, run.player().body().centerY()), null);
    }

    public Scenario withSpec(RunSpec newSpec) {
        return new Scenario(name, about, newSpec, profile, gen, setup, script, screen);
    }

    public Scenario withProfile(Profile newProfile) {
        return new Scenario(name, about, spec, newProfile, gen, setup, script, screen);
    }

    public Scenario withWorld(WorldGen newGen) {
        return new Scenario(name, about, spec, profile, newGen, setup, script, screen);
    }

    public Scenario withSetup(Consumer<RunContext> newSetup) {
        return new Scenario(name, about, spec, profile, gen, newSetup, script, screen);
    }

    public Scenario withScript(Script newScript) {
        return new Scenario(name, about, spec, profile, gen, setup, newScript, screen);
    }

    public Scenario withScreen(String newScreen) {
        return new Scenario(name, about, spec, profile, gen, setup, script, newScreen);
    }

    /** Builds the run with a seed of its own. Nothing is written to disk. */
    public Expedition start(long seed) {
        Expedition run = Expedition.start(new RunSetup(spec.withSeed(seed), profile, SaveStores.memory(profile), gen), _ -> {});
        setup.accept(run);
        return run;
    }
}
