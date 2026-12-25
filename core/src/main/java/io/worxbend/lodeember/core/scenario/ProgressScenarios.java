package io.worxbend.lodeember.core.scenario;

import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.util.Registry;
import java.util.Map;

/** Base, contracts, gates, level-ups and the finale. Owned by the progression workstream. */
final class ProgressScenarios {
    private ProgressScenarios() {}

    static void register(Registry<Scenario> all) {
        all.add(Scenario.named("base_max", "The base with every building at level 5")
                .withProfile(Profile.fresh(1).withBuildings(Map.of("bld.hearth", 5, "bld.vault", 5, "bld.forge", 5,
                        "bld.workshop", 5, "bld.medbay", 5, "bld.gatehouse", 5, "bld.drafting", 5, "bld.ramparts", 5))));
    }
}
