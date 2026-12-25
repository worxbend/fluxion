package io.worxbend.lodeember.core.scenario;

import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.gen.Place;
import io.worxbend.lodeember.core.util.Registry;

/** Views of the generated world. Owned by the world workstream. */
final class WorldScenarios {
    private WorldScenarios() {}

    static void register(Registry<Scenario> all) {
        all.add(Scenario.named("surface", "The base on a fresh world"));
        for (int tier = 1; tier <= 4; tier++) {
            String gate = "gate.t" + tier + "_a";
            all.add(Scenario.named("tier" + tier, "At the first gate of layer " + tier).withSetup(run -> {
                Place p = run.layout().places(Place.Type.GATE).stream().filter(g -> g.ref().equals(gate)).findFirst().orElseThrow();
                run.player().teleport(p.x(), p.y());
                if (run.world().mat(p.x(), p.y()) != Mat.BEDROCK) {
                    throw new IllegalStateException("No plinth under " + gate);
                }
            }));
        }
    }
}
