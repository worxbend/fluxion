package io.worxbend.lodeember.core.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.Projectiles;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.api.TargetGroup;
import io.worxbend.lodeember.core.api.Team;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.meta.SaveStores;
import io.worxbend.lodeember.core.run.Expedition;
import io.worxbend.lodeember.core.run.RunSetup;
import io.worxbend.lodeember.core.scenario.Arena;
import org.junit.jupiter.api.Test;

class ProjectileSystemTest {
    private static Expedition arena() {
        Profile p = Profile.fresh(1);
        return Expedition.start(new RunSetup(RunSpec.first(1), p, SaveStores.memory(p), new Arena()), _ -> {});
    }

    private static Projectiles.Spec shot(boolean sticks, int blastRadius) {
        return new Projectiles.Spec("shot.test", 0, 1, 600, 5, Damage.Kind.CRUSH, 0, 0, sticks, 0, blastRadius, 40, Mat.AIR, 0);
    }

    @Test
    void aSatchelSticksUntilItsOwnerDetonatesIt() {
        try (Expedition run = arena()) {
            int floor = run.layout().groundY();
            run.projectiles().fire(shot(true, 10), Team.FRIENDLY, TargetGroup.PLAYER, 200.5f, floor - 20, 0, 200);
            for (int i = 0; i < 60; i++) {
                run.tick(PlayerInput.NONE);
            }
            assertEquals(1, run.projectiles().count());
            assertEquals(floor - 1, (int) run.projectiles().y(0));
            assertEquals(0, run.projectiles().detonate(TargetGroup.FIRST_ENEMY), "somebody else's");
            assertEquals(1, run.projectiles().detonate(TargetGroup.PLAYER));
            assertEquals(0, run.projectiles().count());
            run.tick(PlayerInput.NONE);
            assertTrue(run.world().mat(200, floor + 3) != Mat.STONE, "left a crater");
        }
    }

    @Test
    void neutralShotsHitBothSidesAndFriendlyOnesSpareThePlayer() {
        for (Team team : Team.values()) {
            try (Expedition run = arena()) {
                float x = run.player().body().centerX();
                float y = run.player().body().centerY();
                int enemy = run.swarm().spawn("enm.gasbag", 100, run.layout().groundY());
                assertTrue(enemy != TargetGroup.NONE);
                run.projectiles().fire(shot(false, 0), team, TargetGroup.NONE, x - 30, y, 600, 0);
                run.projectiles().fire(shot(false, 0), team, TargetGroup.NONE, 70, run.layout().groundY() - 8, 600, 0);
                for (int i = 0; i < 10; i++) {
                    run.tick(PlayerInput.NONE);
                }
                assertEquals(team != Team.FRIENDLY, run.player().health() < 100, "player, " + team);
                assertEquals(team != Team.HOSTILE, run.enemies().getFirst().health01() < 1, "enemy, " + team);
            }
        }
    }
}
