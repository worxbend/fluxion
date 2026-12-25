package io.worxbend.lodeember.core.scenario;

import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.TargetGroup;
import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.phys.Blast;
import io.worxbend.lodeember.core.util.Registry;
import io.worxbend.lodeember.core.util.Rng;
import java.util.function.Consumer;

/**
 * Scenes for materials and physics. Owned by the simulation workstream. The player stands at 512, 320 on stone; the view
 * is about x 272 to 752 and y 177 to 447.
 */
final class CellScenarios {
    private CellScenarios() {}

    static void register(Registry<Scenario> all) {
        add(all, "sandbox", "Sand and water pour into two basins", CellScenarios::basins);
        add(all, "reactions", "Eight pits: lava and water, cryo and lava, water on ember, acid, oil fire, wet spar, snow, steam",
                CellScenarios::pits);
        add(all, "goldpour", "A burning coal vein melts gold, which runs into a pit and sets", CellScenarios::furnace);
        add(all, "chain", "One lit vein of blastspar sets off the next ones, gas included", CellScenarios::chain);
        add(all, "mossfuse", "Fire runs along moss into a coal vein", CellScenarios::fuse);
        add(all, "rimebridge", "Blasted rimeglass freezes a lava lake", CellScenarios::bridge);
        add(all, "lakebreak", "The wall of a lake is blown open above an ember vein", CellScenarios::lake);
        add(all, "craters", "The same satchel blast in stone, sandstone, sand, water and behind metal", CellScenarios::craters);
        all.add(Scenario.named("cellstorm", "The whole window full of loose material: the worst load for the simulation")
                .withWorld(new Arena(1024, 768, 384)).withSetup(CellScenarios::storm));
    }

    private static void add(Registry<Scenario> all, String name, String about, Consumer<RunContext> setup) {
        all.add(Scenario.named(name, about).withWorld(new Arena()).withSetup(setup));
    }

    /** Upper bounds exclusive. */
    private static void fill(RunContext run, int x0, int y0, int x1, int y1, int mat) {
        for (int y = y0; y < y1; y++) {
            for (int x = x0; x < x1; x++) {
                run.world().put(x, y, mat);
            }
        }
    }

    private static void light(RunContext run, int x, int y) {
        run.world().set(x, y, run.world().get(x, y) | Cell.BURNING);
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
        fill(run, 560, 160, 620, 230, Mat.SAND);
    }

    private static void pits(RunContext run) {
        int[][] pairs = {{Mat.LAVA, Mat.WATER}, {Mat.LAVA, Mat.CRYO}, {Mat.EMBER, Mat.WATER}, {Mat.SANDSTONE, Mat.ACID},
                {Mat.WATER, Mat.OIL}, {Mat.BLASTSPAR, Mat.WATER}, {Mat.SNOW, Mat.LAVA}, {Mat.OIL, Mat.STEAM}};
        for (int i = 0; i < pairs.length; i++) {
            int x = 284 + i * 58;
            fill(run, x, 340, x + 48, 420, Mat.AIR);
            fill(run, x, 390, x + 48, 420, pairs[i][0]);
            fill(run, x + 8, 345, x + 40, 370, pairs[i][1]);
        }
        for (int x = 524; x < 540; x++) {
            run.world().set(x, 345, Mat.OIL | Cell.BURNING);
        }
    }

    private static void furnace(RunContext run) {
        fill(run, 380, 350, 640, 380, Mat.AIR);
        fill(run, 520, 380, 600, 425, Mat.AIR);
        fill(run, 390, 362, 520, 380, Mat.COAL);
        fill(run, 480, 354, 516, 362, Mat.GOLD);
        // A lip on the far side, and a slope for the gold to run down.
        for (int x = 390; x < 520; x++) {
            fill(run, x, 380 - (520 - x) / 12, x + 1, 381, Mat.STONE);
        }
        for (int x = 400; x < 520; x += 6) {
            light(run, x, 362);
        }
    }

    private static void chain(RunContext run) {
        for (int i = 0; i < 11; i++) {
            blob(run, 300 + i * 27, 376 + i % 2 * 10, 9 + i % 3, Mat.BLASTSPAR);
        }
        fill(run, 580, 350, 700, 400, Mat.AIR);
        fill(run, 580, 350, 700, 362, Mat.METHANE);
        run.world().set(296, 376, Cell.withTimer(Mat.BLASTSPAR, Cell.FUSE_FULL));
    }

    private static void blob(RunContext run, int cx, int cy, int r, int mat) {
        for (int dy = -r; dy <= r; dy++) {
            for (int dx = -r; dx <= r; dx++) {
                if (dx * dx + dy * dy <= r * r) {
                    run.world().put(cx + dx, cy + dy, mat);
                }
            }
        }
    }

    private static void fuse(RunContext run) {
        fill(run, 290, 340, 740, 380, Mat.AIR);
        fill(run, 290, 377, 560, 380, Mat.MOSS);
        fill(run, 560, 370, 580, 380, Mat.MOSS);
        blob(run, 588, 390, 16, Mat.COAL);
        light(run, 290, 377);
        light(run, 290, 378);
    }

    private static void bridge(RunContext run) {
        fill(run, 400, 345, 640, 420, Mat.AIR);
        fill(run, 400, 390, 640, 420, Mat.LAVA);
        blob(run, 520, 344, 11, Mat.RIMEGLASS);
        run.blast(new Blast(520, 352, 18, 20, 0, TargetGroup.NONE, false));
    }

    private static void lake(RunContext run) {
        fill(run, 300, 335, 480, 375, Mat.WATER);
        fill(run, 490, 350, 720, 420, Mat.AIR);
        fill(run, 560, 400, 640, 420, Mat.EMBER);
        run.blast(new Blast(486, 368, 14, 40, 0, TargetGroup.NONE, false));
    }

    private static void craters(RunContext run) {
        int[] rock = {Mat.STONE, Mat.SANDSTONE, Mat.SAND, Mat.WATER, Mat.OBSIDIAN, Mat.LOAM};
        for (int i = 0; i < rock.length; i++) {
            int x = 280 + i * 78;
            fill(run, x, 340, x + 72, 430, rock[i]);
            if (rock[i] == Mat.LOAM) {
                fill(run, x + 20, 400, x + 52, 404, Mat.BUILT_METAL);
            }
            run.blast(new Blast(x + 36, 382, 26, i == 5 ? 8 : 40, 0, TargetGroup.NONE, true));
        }
    }

    private static void storm(RunContext run) {
        CellWorld w = run.world();
        Rng rng = run.rng("cellstorm");
        for (int y = 0; y < w.h; y++) {
            for (int x = 0; x < w.w; x++) {
                int m = 1 + rng.below(Materials.count() - 1);
                boolean loose = !Materials.blocks(m) || m == Mat.SAND || m == Mat.GRAVEL || m == Mat.COAL;
                w.put(x, y, loose && rng.below(2) == 0 ? m : Mat.AIR);
            }
        }
        fill(run, 480, 340, 544, 384, Mat.AIR);
    }
}
