package io.worxbend.lodeember.client.render;

import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.scenario.Arena;
import io.worxbend.lodeember.core.scenario.Scenario;
import io.worxbend.lodeember.core.util.Registry;

/** Scenes made to judge the picture. Owned by the rendering workstream. */
public final class RenderScenarios {
    private RenderScenarios() {}

    public static void register(Registry<Scenario> all) {
        all.add(Scenario.named("materials", "A swatch of every material that stays put").withWorld(new Arena()).withSetup(run -> {
            int at = 0;
            for (int m = 1; m < Materials.count(); m++) {
                int x0 = 312 + at % 12 * 34;
                int y0 = 172 + at / 12 * 44;
                at++;
                for (int y = 0; y < 30; y++) {
                    for (int x = 0; x < 28; x++) {
                        boolean box = x < 2 || x > 25 || y > 27 || y < 2;
                        run.world().put(x0 + x, y0 + y, box ? Mat.BUILT_METAL : m);
                    }
                }
            }
        }));
    }
}
