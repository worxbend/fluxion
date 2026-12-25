package io.worxbend.lodeember.core.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.Command;
import io.worxbend.lodeember.core.api.GateView;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.gen.Place;
import io.worxbend.lodeember.core.scenario.Scenario;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;

/** The haul contract in a full generated world. The player is carried between places; the way there is not tested. */
@ResourceLock("big-world")
class MountainRunTest {
    private static void step(Expedition run, PlayerInput in) {
        run.tick(in);
        run.player().heal(100);
        // This one is about places and phases, not about the fight.
        run.player().shield(1);
        while (!run.offer().isEmpty()) {
            run.command(new Command.PickCard(0));
        }
    }

    private static void idle(Expedition run, int ticks) {
        for (int i = 0; i < ticks; i++) {
            step(run, PlayerInput.NONE);
        }
    }

    @Test
    void realVeinsRealGateAndTheTideOverTheWholeWidth() {
        try (Expedition run = Scenario.named("mountain", "").withSpec(new RunSpec(4, "msn.haul", 1, "res.iron", 60, 1, false)).start(4)) {
            List<Place> veins = run.layout().places(Place.Type.VEIN).stream()
                    .filter(v -> v.tier() == 1 && v.ref().equals("mat.iron")).toList();
            for (Place v : veins) {
                if (run.phase() == RunPhase.SURGE) {
                    break;
                }
                run.player().teleport(v.x(), v.y());
                for (int t = 0; t < 500 && run.phase() != RunPhase.SURGE; t++) {
                    float turn = t * 0.05f;
                    float x = run.player().body().centerX() + 60 * (float) StrictMath.cos(turn);
                    float y = run.player().body().centerY() + 60 * (float) StrictMath.sin(turn);
                    step(run, new PlayerInput(PlayerInput.DRILL, x, y));
                }
            }
            assertEquals(RunPhase.SURGE, run.phase(), "60 iron from the veins of the first layer, got " + run.mission().done());
            GateView gate = run.gates().stream().filter(g -> g.id().equals("gate.t1_a")).findFirst().orElseThrow();
            int start = run.tideY();
            run.player().teleport(gate.x(), gate.y());
            idle(run, 21 * 60);
            run.command(new Command.Teleport("gate.base"));
            idle(run, 100);
            assertTrue(run.atBase());
            idle(run, 80 * 60);
            assertEquals(640, run.tideY());
            int lava = 0;
            for (int x = 0; x < run.world().w; x++) {
                lava += run.world().mat(x, start) == Mat.LAVA ? 1 : 0;
                assertNotEquals(Mat.AIR, run.world().mat(x, start), "open at x " + x);
            }
            assertTrue(lava > 100, "all of it, got " + lava);
            assertTrue(run.gates().stream().skip(1).noneMatch(g -> g.powered() && g.y() > run.tideY()), "gates under the lava are dead");
            run.player().teleport(run.layout().baseX() + Base.ASCENDER, run.layout().groundY());
            idle(run, 1);
            step(run, new PlayerInput(PlayerInput.INTERACT, 0, 0));
            idle(run, 76 * 60);
            step(run, new PlayerInput(PlayerInput.INTERACT, 0, 0));
            assertEquals(RunPhase.EXTRACTED, run.phase());
            assertEquals(1, run.profile().seals());
        }
    }
}
