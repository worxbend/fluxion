package io.worxbend.lodeember.core.scenario;

import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.util.Registry;

/** Scenes for materials and physics. Owned by the simulation workstream. */
final class CellScenarios {
    private CellScenarios() {}

    static void register(Registry<Scenario> all) {
        all.add(Scenario.named("sandbox", "Sand and water pour into two basins").withWorld(new Arena())
                .withSetup(CellScenarios::basins));
    }

    private static void basins(RunContext run) {
        for (int x = 340; x <= 480; x++) {
            for (int y = 240; y < 320; y++) {
                boolean wall = x < 346 || x > 474;
                if (wall) {
                    run.world().put(x, y, Mat.STONE);
                } else if (y < 262) {
                    run.world().put(x, y - 60, Mat.WATER);
                }
            }
        }
        for (int x = 560; x < 620; x++) {
            for (int y = 160; y < 230; y++) {
                run.world().put(x, y, Mat.SAND);
            }
        }
    }
}
