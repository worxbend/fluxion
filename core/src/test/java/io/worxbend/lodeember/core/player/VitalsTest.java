package io.worxbend.lodeember.core.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.api.Status;
import io.worxbend.lodeember.core.api.TargetGroup;
import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.phys.Blast;
import java.util.Map;
import org.junit.jupiter.api.Test;

class VitalsTest {
    private static void hit(Stage s, float amount, Damage.Kind kind, int status) {
        s.run.targets().damage(TargetGroup.PLAYER, new Damage(amount, kind, TargetGroup.NONE, 0, 0, status, 0));
    }

    /** A head under water: a sealed tank around the player. */
    private static Stage drowning(Stage s) {
        s.fill(130, 270, 134, 320, Mat.STONE).fill(166, 270, 170, 320, Mat.STONE).fill(134, 280, 166, 320, Mat.WATER);
        return s;
    }

    @Test
    void hitsLeaveAMomentOfPeace() {
        try (Stage s = new Stage()) {
            hit(s, 10, Damage.Kind.MELEE, 0);
            hit(s, 10, Damage.Kind.MELEE, 0);
            assertEquals(90, s.run.player().health());
            s.ticks(1);
            assertEquals("hurt", s.run.player().anim());
            s.ticks(45);
            hit(s, 10, Damage.Kind.MELEE, 0);
            assertEquals(80, s.run.player().health());
        }
    }

    @Test
    void aChillWithoutABlowIsNoHit() {
        try (Stage s = new Stage()) {
            hit(s, 10, Damage.Kind.MELEE, 0);
            hit(s, 0, Damage.Kind.COLD, Status.CHILLED);
            assertTrue((s.run.player().status() & Status.CHILLED) != 0, "gets through the pause after a hit");
            s.ticks(46);
            hit(s, 0, Damage.Kind.COLD, Status.CHILLED);
            hit(s, 10, Damage.Kind.MELEE, 0);
            assertEquals(80, s.run.player().health(), "and starts no pause of its own");
        }
    }

    @Test
    void airLastsEightSecondsThenDrowns() {
        try (Stage s = drowning(new Stage())) {
            s.ticks(7 * 60);
            assertEquals(100, s.run.player().health());
            assertTrue(s.run.player().air() > 0.05f && s.run.player().air() < 0.2f, "air " + s.run.player().air());
            s.ticks(60 + 120);
            assertEquals(100 - 16, s.run.player().health(), 1.5f);
            assertTrue(s.events.stream().anyMatch(e -> e instanceof GameEvent.PlayerHurt h && h.kind() == Damage.Kind.DROWNING));
            assertTrue(s.cues("sfx.drown_tick") >= 2);
            s.run.player().teleport(300, Stage.FLOOR);
            s.ticks(95);
            assertEquals(1, s.run.player().air(), 0.01f);
        }
    }

    @Test
    void ironLungsDoubleTheAirAndFilterSmoke() {
        try (Stage s = new Stage().rank("up.iron_lungs").ticks(95)) {
            drowning(s).ticks(15 * 60);
            assertEquals(100, s.run.player().health());
        }
        for (boolean lungs : new boolean[] {true, false}) {
            try (Stage s = new Stage()) {
                if (lungs) {
                    s.rank("up.iron_lungs");
                }
                for (int i = 0; i < 60; i++) {
                    s.fill(140, 295, 160, 320, i % 2 == 1 ? Mat.SMOKE : Mat.STEAM).ticks(1);
                }
                assertEquals(lungs, s.run.player().health() == 100, "steam");
                assertEquals(lungs, s.run.player().air() == 1, "smoke");
            }
        }
    }

    @Test
    void lavaHurtsAtOnceAndAsbestosHelps() {
        float plain = lava(new Stage());
        float woven = lava(new Stage().rank("up.fireproof"));
        assertEquals(28 / 2f, plain, 3);
        assertEquals(plain * 0.6f, woven, 1);
    }

    @Test
    void theMedbayAndCardsProtectFromHeatButNobodyIsFireproof() {
        float plain = lava(new Stage());
        Map<String, Integer> best = Map.of("bld.medbay", 5);
        // Shares of what an unprotected player loses; the Medbay also adds health, so losses are counted, not health.
        assertEquals(plain * 0.5f, lava(new Stage(RunSpec.first(1), best)), 1);
        assertEquals(plain * 0.2f, lava(new Stage(RunSpec.first(1), best).rank("up.fireproof").rank("up.fireproof")), 1);
    }

    @Test
    void aFireOnThePlayerBurnsDown() {
        try (Stage s = new Stage()) {
            float[] lost = new float[2];
            for (int half = 0; half < 2; half++) {
                float before = s.run.player().health();
                for (int i = 0; i < 180; i++) {
                    if (i % 60 == 0) {
                        s.run.player().shield(0);
                        hit(s, 0, Damage.Kind.FIRE, Status.BURNING);
                    }
                    s.ticks(1);
                }
                lost[half] = before - s.run.player().health();
            }
            assertEquals(10.8f, lost[0], 0.5f);
            assertEquals(lost[0] * 0.4f, lost[1], 0.5f, "it never stops hurting, but it hurts less");
        }
    }

    private static float lava(Stage s) {
        try (s) {
            float full = s.run.player().health();
            for (int i = 0; i < 30; i++) {
                s.fill(146, 316, 154, 320, Mat.LAVA).ticks(1);
            }
            assertTrue((s.run.player().status() & Status.BURNING) != 0);
            assertTrue(s.events.stream().filter(e -> e instanceof GameEvent.PlayerHurt h && "mat.lava".equals(h.by())).count() <= 2, "each cause is reported twice a second at most");
            return full - s.run.player().health();
        }
    }

    @Test
    void aCollapseHitsOnce() {
        try (Stage s = new Stage()) {
            for (int i = 0; i < 20; i++) {
                for (int c = 0; c < 40; c++) {
                    s.run.world().set(146 + c % 8, 306 + c / 8, Cell.withAux(Mat.GRAVEL, 12));
                }
                s.ticks(1);
            }
            assertEquals(80, s.run.player().health(), 0.01f);
        }
    }

    @Test
    void emberHeartHitsHarderAndKeepsBurningFromKilling() {
        try (Stage s = new Stage().rank("up.ember_heart")) {
            hit(s, 80, Damage.Kind.MELEE, 0);
            for (int i = 0; i < 300; i++) {
                if (i % 60 == 0) {
                    s.run.player().shield(0);
                    hit(s, 0, Damage.Kind.FIRE, Status.BURNING);
                }
                s.ticks(1);
            }
            assertEquals(15, s.run.player().health(), 0.2f);
            assertTrue((s.run.player().status() & Status.BURNING) != 0);
            s.hold(PlayerInput.FIRE).ticks(1);
            assertEquals(9 * 1.4f, s.run.projectiles().spec(0).damage(), 0.01f);
        }
    }

    @Test
    void medbayRevivesOnce() {
        try (Stage s = new Stage(RunSpec.first(1), Map.of("bld.hearth", 3, "bld.medbay", 3))) {
            hit(s, 1000, Damage.Kind.MELEE, 0);
            assertFalse(s.run.player().dead());
            assertEquals(0.4f * 135, s.run.player().health(), 0.01f);
            hit(s, 1000, Damage.Kind.MELEE, 0);
            assertFalse(s.run.player().dead(), "a moment of grace");
            s.ticks(125);
            hit(s, 1000, Damage.Kind.MELEE, 0);
            assertTrue(s.run.player().dead());
            s.ticks(1);
            assertTrue(s.events.stream().anyMatch(e -> e instanceof GameEvent.PlayerDied));
        }
    }

    @Test
    void oneBlastNeverTakesMoreThanAThird() {
        try (Stage s = new Stage()) {
            s.run.player().blast(new Blast((int) s.body().centerX(), (int) s.body().centerY(), 20, 0, 500, TargetGroup.FIRST_ENEMY, false));
            assertEquals(70, s.run.player().health(), 0.01f);
        }
    }

    @Test
    void healthComesBackHalfWayWhenLeftAlone() {
        try (Stage s = new Stage()) {
            hit(s, 80, Damage.Kind.MELEE, 0);
            s.ticks(230);
            assertEquals(20, s.run.player().health(), 0.01f, "not at once");
            s.ticks(130);
            assertEquals(28, s.run.player().health(), 1);
            s.ticks(900);
            assertEquals(50, s.run.player().health(), 0.01f, "and no further than half");
        }
    }

    @Test
    void ownExplosionsHurtLessAndPushAway() {
        try (Stage own = new Stage(); Stage foreign = new Stage()) {
            int x = (int) own.body().centerX() - 10;
            int y = (int) own.body().centerY();
            own.run.player().blast(new Blast(x, y, 20, 0, 30, TargetGroup.PLAYER, false));
            foreign.run.player().blast(new Blast(x, y, 20, 0, 30, TargetGroup.FIRST_ENEMY, false));
            assertEquals(0.4f, (100 - own.run.player().health()) / (100 - foreign.run.player().health()), 0.01f);
            assertTrue(own.body().vx > 40);
        }
    }

    @Test
    void diggingBuildsAShieldThatTakesTheHit() {
        try (Stage s = new Stage().rank("up.rock_shield")) {
            s.fill(100, 324, 200, 420, Mat.LOAM).fill(100, 320, 200, 324, Mat.LOAM).aim(0, 60).hold(PlayerInput.DRILL).ticks(90);
            int points = s.dug(Mat.LOAM) / 200;
            assertTrue(points >= 4, "dug " + s.dug(Mat.LOAM));
            assertEquals(points, s.run.player().barrier(), 0.01f);
            hit(s, points + 5, Damage.Kind.MELEE, 0);
            assertEquals(95, s.run.player().health(), 0.01f);
            assertEquals(0, s.run.player().barrier());
        }
    }

    @Test
    void waterPutsTheFireOut() {
        try (Stage s = new Stage()) {
            hit(s, 1, Damage.Kind.FIRE, Status.BURNING);
            s.ticks(2);
            assertTrue((s.run.player().status() & Status.BURNING) != 0);
            drowning(s).ticks(2);
            assertEquals(Status.WET, s.run.player().status());
        }
    }
}
