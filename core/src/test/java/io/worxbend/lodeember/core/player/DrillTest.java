package io.worxbend.lodeember.core.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.Status;
import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.HeatZone;
import io.worxbend.lodeember.core.cell.Mat;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class DrillTest {
    private static final int DRILL = PlayerInput.DRILL;

    /** Walks and drills into a wall and returns the px won per second once under way. */
    private static float pace(int mat) {
        try (Stage s = new Stage()) {
            s.fill(170, 200, 500, 320, mat).hold(DRILL | PlayerInput.RIGHT).ticks(120);
            float x = s.body().x;
            s.ticks(180);
            assertTrue(s.body().footY() > Stage.FLOOR - 6, "stays level, foot at " + s.body().footY());
            return (s.body().x - x) / 3;
        }
    }

    @Test
    void tunnelsAdvanceAtTheSpeedOfTheDesign() {
        assertEquals(69, pace(Mat.LOAM), 5);
        // Rubble has to be cleared too, so stone and basalt are a little slower than their dig cost alone.
        assertEquals(23, pace(Mat.STONE), 3.5f);
        assertEquals(14, pace(Mat.BASALT), 2);
    }

    @Test
    void digsDownwardsAndUpwards() {
        try (Stage s = new Stage()) {
            s.fill(100, 320, 200, 420, Mat.LOAM).aim(0, 60).hold(DRILL).ticks(60);
            assertTrue(s.body().footY() > Stage.FLOOR + 40, "sank to " + s.body().footY());
        }
        try (Stage s = new Stage()) {
            s.fill(100, 200, 200, 300, Mat.LOAM).aim(0, -60).hold(DRILL | PlayerInput.JUMP).ticks(90);
            assertTrue(s.body().footY() < Stage.FLOOR - 40, "rose to " + s.body().footY());
        }
    }

    @Test
    void aimedUpOrLevelItLeavesTheGroundUnderTheFeet() {
        for (int[] aim : new int[][] {{0, -60}, {0, -12}, {40, -40}, {60, 0}, {-60, -5}}) {
            try (Stage s = new Stage()) {
                s.aim(aim[0], aim[1]).hold(DRILL).ticks(120);
                assertEquals(Stage.FLOOR, s.body().footY(), "aim " + aim[0] + " " + aim[1]);
            }
        }
    }

    @Test
    void leavesTheBuildersWorkAlone() {
        try (Stage s = new Stage()) {
            s.fill(165, 300, 170, 320, Mat.BUILT_METAL).fill(120, 300, 145, 302, Mat.PLATFORM).hold(DRILL).ticks(60);
            s.aim(-60, 0).ticks(60);
            assertEquals(100, s.count(Mat.BUILT_METAL));
            assertEquals(50, s.count(Mat.PLATFORM));
        }
    }

    @Test
    void hurtsWhatStandsInTheBit() {
        try (Stage s = new Stage()) {
            s.run.swarm().spawn("enm.rimeback", 172, Stage.FLOOR);
            EnemyView e = s.run.enemies().getFirst();
            s.hold(DRILL).ticks(60);
            float lost = (1 - e.health01()) * 110;
            assertTrue(lost > 5 && lost < 40, "25 a second, before armour: " + lost);
        }
    }

    private static Stage spar() {
        Stage s = new Stage();
        // Thick enough to outlast the drill.
        s.fill(158, 240, 300, 320, Mat.BLASTSPAR);
        s.fill(158, 330, 159, 331, Mat.STONE);
        return s;
    }

    private static int lit(Stage s) {
        int n = 0;
        for (int y = 200; y < 330; y++) {
            for (int x = 100; x < 320; x++) {
                int c = s.run.world().get(x, y);
                n += Cell.mat(c) == Mat.BLASTSPAR && Cell.timer(c) >= Drill.FUSE ? 1 : 0;
            }
        }
        return n;
    }

    @Test
    void dryBlastsparIsLitAfterAPointTwoSeconds() {
        try (Stage s = spar()) {
            s.hold(DRILL | PlayerInput.RIGHT).ticks(69);
            assertEquals(0, lit(s));
            assertTrue(s.run.player().drillHeat() > 0.9f);
            s.ticks(4);
            assertEquals(1, s.cues("sfx.blastspar_fizz"));
        }
    }

    @Test
    void pulsingKeepsItCool() {
        try (Stage s = spar()) {
            for (int i = 0; i < 8; i++) {
                s.hold(DRILL | PlayerInput.RIGHT).ticks(40).hold(PlayerInput.RIGHT).ticks(20);
            }
            assertEquals(0, s.cues("sfx.blastspar_fizz"));
            assertTrue(s.dug(Mat.BLASTSPAR) > 500, "dug " + s.dug(Mat.BLASTSPAR));
        }
    }

    @Test
    void wetBlastsparIsSafe() {
        try (Stage s = spar()) {
            s.hold(DRILL | PlayerInput.RIGHT);
            for (int i = 0; i < 100; i++) {
                for (int y = 240; y < 320; y++) {
                    for (int x = 158; x < 300; x++) {
                        int c = s.run.world().get(x, y);
                        if (Cell.mat(c) == Mat.BLASTSPAR) {
                            s.run.world().set(x, y, Cell.withTimer(c, 100));
                        }
                    }
                }
                s.ticks(1);
            }
            assertEquals(0, s.cues("sfx.blastspar_fizz"));
        }
    }

    @Test
    void dryEmberSpillsLavaAndQuenchedDoesNot() {
        for (int mat : new int[] {Mat.EMBER, Mat.EMBER_QUENCHED}) {
            try (Stage s = new Stage()) {
                s.fill(164, 290, 200, 320, mat).hold(DRILL).ticks(40);
                int cells = s.dug(mat);
                assertTrue(cells >= 40, "dug " + cells);
                int flying = 0;
                for (int i = 0; i < s.run.debris().count(); i++) {
                    flying += Cell.mat(s.run.debris().cell(i)) == Mat.LAVA ? 1 : 0;
                }
                int lava = s.count(Mat.LAVA) + flying;
                assertEquals(mat == Mat.EMBER, lava > 0, "lava " + lava);
                assertTrue(lava <= cells / 8 * 4);
            }
        }
    }

    @Test
    void rimeglassBurstsWithCold() {
        try (Stage s = new Stage()) {
            List<HeatZone> zones = new ArrayList<>();
            Prospector p = new Prospector(Stage.recordingHeat(s.run, zones));
            p.teleport(400, Stage.FLOOR);
            s.fill(412, 290, 440, 320, Mat.RIMEGLASS);
            int before = s.count(Mat.RIMEGLASS);
            for (int i = 0; i < 20; i++) {
                p.tick(new PlayerInput(DRILL, 470, p.body().centerY()));
            }
            int dug = before - s.count(Mat.RIMEGLASS);
            assertEquals(dug / 16, zones.size());
            assertTrue(zones.size() > 1 && zones.stream().allMatch(z -> z.cold() && z.radius() == 10));
            assertTrue((p.status() & Status.CHILLED) != 0);
        }
    }
}
