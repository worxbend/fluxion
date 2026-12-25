package io.worxbend.lodeember.core.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.run.Expedition;
import io.worxbend.lodeember.core.scenario.Scenario;
import io.worxbend.lodeember.core.scenario.Scenarios;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The scenes of this workstream run, repeat, and every weapon leaves its mark on the ground. */
class PlayerScenesTest {
    private static final List<String> WEAPONS = List.of("rivet_gun", "scattergun", "mortar", "flamer", "cryo_lance", "arc_coil");

    private static Expedition play(String name, int ticks) {
        Scenario s = Scenarios.all().get(name);
        Expedition run = s.start(1);
        for (int i = 0; i < ticks; i++) {
            run.tick(s.script().input(run.tick(), run));
        }
        return run;
    }

    @Test
    void scenesRepeatExactly() {
        for (String name : List.of("rivet_gun", "scattergun", "mortar", "flamer", "cryo_lance", "arc_coil", "icicles",
                "drill_ores", "satchel", "siphon", "structures", "ramparts")) {
            try (Expedition a = play(name, 150); Expedition b = play(name, 150)) {
                assertEquals(a.hash(), b.hash(), name);
            }
        }
    }

    @Test
    void everyWeaponChangesTheGround() {
        for (String name : WEAPONS) {
            try (Expedition before = play(name, 0); Expedition after = play(name, 120)) {
                int changed = 0;
                for (int y = 200; y < 360; y++) {
                    for (int x = 60; x < 460; x++) {
                        changed += before.world().mat(x, y) != after.world().mat(x, y) ? 1 : 0;
                    }
                }
                assertTrue(changed > 20, name + " changed " + changed);
            }
        }
    }

    @Test
    void theLanceCarriesItsOwnerOverALake() {
        try (Expedition run = play("cryo_lance", 260)) {
            assertTrue(run.player().body().x > 250, "at " + run.player().body().x);
            assertEquals(Mat.LAVA, run.world().mat(345, 345));
        }
    }
}
