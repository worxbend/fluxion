package io.worxbend.lodeember.core.scenario;

import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.util.Registry;
import java.util.List;

/** Enemies, boss and director. Owned by the enemy workstream. */
final class EnemyScenarios {
    private EnemyScenarios() {}

    static void register(Registry<Scenario> all) {
        all.add(Scenario.named("skitterlings", "Six skitterlings against the rivet gun").withWorld(new Arena())
                .withSetup(run -> {
                    for (int i = 0; i < 6; i++) {
                        run.swarm().spawn("enm.skitterling", 660 + i * 14, run.layout().groundY());
                    }
                })
                .withScript((_, run) -> {
                    List<? extends EnemyView> living = run.enemies();
                    Body b = run.player().body();
                    if (living.isEmpty()) {
                        return new PlayerInput(0, b.centerX() + 60, b.centerY());
                    }
                    Body e = living.getFirst().body();
                    return new PlayerInput(PlayerInput.FIRE, e.centerX(), e.centerY());
                }));
    }
}
