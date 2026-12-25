package io.worxbend.lodeember.core.scenario;

import io.worxbend.lodeember.core.util.Registry;

/** All headless scenarios. Each workstream adds to its own file; this one does not change. */
public final class Scenarios {
    private Scenarios() {}

    public static Registry<Scenario> all() {
        Registry<Scenario> all = new Registry<>("scenario", Scenario::name);
        CellScenarios.register(all);
        WorldScenarios.register(all);
        PlayerScenarios.register(all);
        EnemyScenarios.register(all);
        ProgressScenarios.register(all);
        return all;
    }
}
