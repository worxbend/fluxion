package io.worxbend.lodeember.core.scenario;

import io.worxbend.lodeember.core.util.Registry;

/** All headless scenarios. Each area of the game has its own file. */
public final class Scenarios {
    private Scenarios() {}

    /** Plays any contract, clumsily: for tools that need a whole expedition and have nobody to play it. */
    public static Scenario.Script miner() {
        return new Miner();
    }

    public static Registry<Scenario> all() {
        Registry<Scenario> all = new Registry<>("scenario", Scenario::name);
        CellScenarios.register(all);
        WorldScenarios.register(all);
        PlayerScenarios.register(all);
        EnemyScenarios.register(all);
        ProgressScenarios.register(all);
        PlayScenarios.register(all);
        return all;
    }
}
