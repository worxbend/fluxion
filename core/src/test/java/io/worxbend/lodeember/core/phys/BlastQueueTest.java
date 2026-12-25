package io.worxbend.lodeember.core.phys;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.meta.SaveStores;
import io.worxbend.lodeember.core.run.Expedition;
import io.worxbend.lodeember.core.run.RunSetup;
import io.worxbend.lodeember.core.scenario.Arena;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Explosions in a whole run: they come out of the cell simulation, so both have to work together. */
class BlastQueueTest {
    private static Expedition arena() {
        Profile p = Profile.fresh(1);
        return Expedition.start(new RunSetup(RunSpec.first(1), p, SaveStores.memory(p), new Arena()), _ -> {});
    }

    private static void fill(Expedition run, int x0, int y0, int x1, int y1, int mat) {
        for (int y = y0; y < y1; y++) {
            for (int x = x0; x < x1; x++) {
                run.world().put(x, y, mat);
            }
        }
    }

    private static int count(Expedition run, int mat) {
        int n = 0;
        for (int c : run.world().cells) {
            n += Cell.mat(c) == mat ? 1 : 0;
        }
        return n;
    }

    private static List<GameEvent.Exploded> play(Expedition run, int ticks) {
        List<GameEvent.Exploded> blasts = new ArrayList<>();
        for (int i = 0; i < ticks; i++) {
            run.tick(PlayerInput.NONE);
            run.drain(e -> {
                if (e instanceof GameEvent.Exploded x) {
                    blasts.add(x);
                }
            });
        }
        return blasts;
    }

    @Test
    void oneSparkBlowsUpAWholeVein() {
        try (Expedition run = arena()) {
            fill(run, 100, 380, 120, 400, Mat.BLASTSPAR);
            run.world().set(100, 380, Cell.withTimer(Mat.BLASTSPAR, Cell.FUSE_FULL));
            assertEquals(List.of(), play(run, 30));
            List<GameEvent.Exploded> blasts = play(run, 100);
            assertEquals(1, blasts.size(), "one explosion, no echoes: " + blasts);
            assertEquals(28, blasts.getFirst().radius());
            assertEquals(110, blasts.getFirst().x(), 1);
            assertEquals(390, blasts.getFirst().y(), 1);
            assertEquals(0, count(run, Mat.BLASTSPAR));
            assertTrue(run.world().mat(110, 390 + 25) != Mat.STONE);
        }
    }

    @Test
    void explosionsRollFromVeinToVein() {
        try (Expedition run = arena()) {
            for (int i = 0; i < 6; i++) {
                fill(run, 60 + i * 18, 380, 70 + i * 18, 390, Mat.BLASTSPAR);
            }
            run.world().set(60, 380, Cell.withTimer(Mat.BLASTSPAR, Cell.FUSE_FULL));
            List<GameEvent.Exploded> blasts = play(run, 45);
            assertTrue(blasts.size() < 3, "not all at once: " + blasts.size());
            blasts.addAll(play(run, 300));
            assertEquals(6, blasts.size(), blasts.toString());
            assertEquals(0, count(run, Mat.BLASTSPAR));
        }
    }

    @Test
    void wetBlastsparStaysOutOfIt() {
        try (Expedition run = arena()) {
            fill(run, 100, 380, 120, 400, Mat.BLASTSPAR);
            for (int y = 380; y < 400; y++) {
                for (int x = 110; x < 120; x++) {
                    run.world().set(x, y, Cell.withTimer(Mat.BLASTSPAR, Cell.WET_FULL));
                }
            }
            run.world().set(100, 380, Cell.withTimer(Mat.BLASTSPAR, Cell.FUSE_FULL));
            List<GameEvent.Exploded> blasts = play(run, 60);
            int radius = blasts.getFirst().radius();
            assertTrue(radius >= 14 && radius <= 21, "at most 200 dry cells, and the wet keeps spreading: " + radius);
        }
    }

    @Test
    void atMostSixPerTick() {
        try (Expedition run = arena()) {
            for (int i = 0; i < 20; i++) {
                run.blast(new Blast(50 + i * 20, 100, 5, 1, 0, 0, false));
            }
            assertEquals(6, play(run, 1).size());
            assertEquals(14, play(run, 3).size());
        }
    }

    @Test
    void aGasPocketExplodesAndAWispOnlyBurns() {
        try (Expedition run = arena()) {
            fill(run, 90, 340, 130, 370, Mat.AIR);
            fill(run, 90, 340, 130, 350, Mat.METHANE);
            run.world().put(110, 350, Mat.FIRE);
            List<GameEvent.Exploded> blasts = play(run, 60);
            assertTrue(!blasts.isEmpty());
            assertEquals(24, blasts.getFirst().radius(), 2);
            assertEquals(0, count(run, Mat.METHANE));
        }
        try (Expedition run = arena()) {
            fill(run, 90, 340, 130, 370, Mat.AIR);
            fill(run, 100, 340, 105, 342, Mat.METHANE);
            run.world().put(102, 342, Mat.FIRE);
            assertEquals(List.of(), play(run, 60));
        }
    }

    @Test
    void blastedRimeglassBridgesALavaLake() {
        try (Expedition run = arena()) {
            fill(run, 60, 340, 180, 400, Mat.AIR);
            fill(run, 60, 370, 180, 400, Mat.LAVA);
            fill(run, 110, 322, 130, 340, Mat.RIMEGLASS);
            run.blast(new Blast(120, 338, 18, 20, 0, 0, false));
            play(run, 60);
            int bridged = 0;
            for (int x = 60; x < 180; x++) {
                for (int y = 366; y < 380; y++) {
                    if (run.world().mat(x, y) == Mat.OBSIDIAN) {
                        bridged++;
                        break;
                    }
                }
            }
            assertTrue(bridged > 80, "columns with a crust: " + bridged);
        }
    }
}
