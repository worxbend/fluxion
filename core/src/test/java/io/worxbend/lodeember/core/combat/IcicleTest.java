package io.worxbend.lodeember.core.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.Projectiles;
import io.worxbend.lodeember.core.api.TargetGroup;
import io.worxbend.lodeember.core.api.Team;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.phys.Blast;
import io.worxbend.lodeember.core.player.Stage;
import org.junit.jupiter.api.Test;

class IcicleTest {
    /** A ceiling of ice with one icicle over the player and one far off. */
    private static Stage cave() {
        Stage s = new Stage();
        s.fill(60, 200, 500, 210, Mat.ICE);
        for (int x : new int[] {150, 400}) {
            s.fill(x - 2, 210, x + 3, 222, Mat.ICE).fill(x - 1, 222, x + 2, 230, Mat.ICE).fill(x, 230, x + 1, 236, Mat.ICE);
        }
        return s;
    }

    @Test
    void aShotIcicleFallsAndHurtsWhoeverIsBelow() {
        try (Stage s = cave()) {
            int ice = s.count(Mat.ICE);
            s.run.projectiles().fire(new Projectiles.Spec("shot.test", 0, 1, 60, 1, Damage.Kind.BULLET, 0, 0, false, 4, 0,
                    0, Mat.AIR, 0), Team.FRIENDLY, TargetGroup.PLAYER, 120, 218, 500, 0);
            s.ticks(6);
            assertEquals(ice - 90, s.count(Mat.ICE), "all of it and nothing of the ceiling");
            s.ticks(60);
            assertEquals(85, s.run.player().health(), 0.01f);
            assertTrue(s.count(Mat.SNOW) > 10, "shatters to snow");
        }
    }

    @Test
    void anExplosionShakesTheNearOneLoose() {
        try (Stage s = cave()) {
            s.run.player().teleport(300, Stage.FLOOR);
            s.run.blast(new Blast(165, 250, 14, 0, 0, TargetGroup.NONE, false));
            s.run.tick(PlayerInput.NONE);
            assertEquals(0, s.count(Mat.ICE, 140, 211, 160, 240));
            assertTrue(s.count(Mat.ICE, 390, 211, 410, 240) > 80);
        }
    }

    @Test
    void anIcicleCutOffAtTheRootFallsToo() {
        try (Stage s = cave()) {
            s.run.player().teleport(300, Stage.FLOOR);
            s.fill(140, 200, 162, 214, Mat.AIR);
            s.run.blast(new Blast(165, 250, 14, 0, 0, TargetGroup.NONE, false));
            s.run.tick(PlayerInput.NONE);
            assertEquals(0, s.count(Mat.ICE, 140, 211, 160, 240));
        }
    }
}
