package io.worxbend.lodeember.core.scenario;

import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.util.Registry;

/** Movement, weapons, tools and structures. Owned by the player workstream. */
final class PlayerScenarios {
    private PlayerScenarios() {}

    static void register(Registry<Scenario> all) {
        all.add(Scenario.named("descend", "Walk to the shaft, drop in and drill sideways").withScript((_, run) -> {
            Body b = run.player().body();
            boolean below = b.y > run.layout().groundY() + 90;
            int buttons = below ? PlayerInput.DRILL | PlayerInput.RIGHT
                    : b.centerX() < run.layout().shaftX() ? PlayerInput.RIGHT : 0;
            return new PlayerInput(buttons, b.centerX() + 40, b.centerY() + (below ? 4 : 0));
        }));
        all.add(Scenario.named("jetpack", "Hop and fly in an empty hall").withWorld(new Arena()).withScript((t, run) -> {
            Body b = run.player().body();
            int buttons = PlayerInput.RIGHT | (t % 90 > 10 ? PlayerInput.JUMP : 0);
            return new PlayerInput(buttons, b.centerX() + 60, b.centerY() - 20);
        }));
    }
}
