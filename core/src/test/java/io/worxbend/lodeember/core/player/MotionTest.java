package io.worxbend.lodeember.core.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.cell.Mat;
import org.junit.jupiter.api.Test;

/** The movement numbers of game-design.md 2.1, measured on the running game. */
class MotionTest {
    private static final int RIGHT = PlayerInput.RIGHT;
    private static final int JUMP = PlayerInput.JUMP;

    @Test
    void reachesFullSpeedInATenthOfASecondAndStopsAsFast() {
        try (Stage s = new Stage()) {
            s.hold(RIGHT).ticks(1);
            assertTrue(s.body().vx > 0, "input acts on the next tick");
            s.ticks(6);
            assertEquals(92, s.body().vx, 0.5f);
            float x = s.body().x;
            s.ticks(60);
            assertEquals(92, s.body().x - x, 1.5f);
            s.hold(0).ticks(6);
            assertEquals(0, s.body().vx, 0.01f);
        }
    }

    @Test
    void iceIsSlippery() {
        try (Stage s = new Stage()) {
            s.fill(100, Stage.FLOOR, 400, Stage.FLOOR + 4, Mat.ICE).hold(RIGHT).ticks(30);
            s.hold(0).ticks(6);
            assertTrue(s.body().vx > 50, "still sliding at " + s.body().vx);
            s.ticks(20);
            assertEquals(0, s.body().vx, 0.01f);
        }
    }

    /** Height of a jump whose key is held for some ticks. */
    private static float jump(int held) {
        try (Stage s = new Stage()) {
            float top = Stage.FLOOR;
            for (int i = 0; i < 50; i++) {
                s.hold(i < held ? JUMP : 0).ticks(1);
                top = Math.min(top, s.body().footY());
            }
            return Stage.FLOOR - top;
        }
    }

    @Test
    void jumpsTwentySixPixelsAndLessWhenReleasedEarly() {
        assertEquals(26, jump(18), 1);
        float hop = jump(3);
        assertTrue(hop > 8 && hop < 16, "short hop of " + hop);
    }

    @Test
    void aJumpStillCountsJustAfterTheEdge() {
        for (int late : new int[] {4, 9}) {
            try (Stage s = new Stage()) {
                s.fill(100, 260, 160, 264, Mat.STONE);
                s.run.player().teleport(150, 260);
                s.ticks(2).hold(RIGHT);
                while (s.body().onGround || s.body().footY() < 259) {
                    s.ticks(1);
                }
                s.ticks(late - 1).hold(RIGHT | JUMP).ticks(1);
                assertEquals(late < 6, s.body().vy < -140, late + " ticks after the edge");
            }
        }
    }

    @Test
    void aJumpPressedJustBeforeLandingIsRemembered() {
        try (Stage s = new Stage()) {
            // An empty tank, so that the key means jump and nothing else.
            s.hold(JUMP).ticks(20).hold(0).ticks(1).hold(JUMP).ticks(110);
            assertEquals(0, s.run.player().fuel(), 0.01f);
            s.hold(0);
            while (Stage.FLOOR - s.body().footY() > 12 || s.body().vy < 0) {
                s.ticks(1);
            }
            s.hold(JUMP).ticks(1);
            assertFalse(s.body().onGround);
            s.ticks(6);
            assertTrue(s.body().vy < 0, "jumped again on touching down");
        }
    }

    @Test
    void aTapOfTheJetJustAboveTheGroundIsNotAJump() {
        try (Stage s = new Stage()) {
            s.run.player().teleport(150, Stage.FLOOR - 3);
            s.hold(JUMP).ticks(1).hold(0).ticks(12);
            assertEquals(0, s.cues("sfx.jump"));
            assertTrue(s.body().onGround);
        }
    }

    @Test
    void aFullTankClimbsAbout190() {
        try (Stage s = new Stage()) {
            // From rest in mid-air, without the help of a jump.
            s.run.player().teleport(150, 290);
            float from = s.body().footY();
            s.hold(JUMP);
            float top = from;
            float fastest = 0;
            for (int i = 0; i < 130; i++) {
                s.ticks(1);
                top = Math.min(top, s.body().footY());
                fastest = Math.min(fastest, s.body().vy);
            }
            assertEquals(190, from - top, 15);
            assertEquals(-125, fastest, 1);
            assertEquals(1, s.cues("sfx.jet_empty"));
        }
    }

    @Test
    void holdingTheKeyStartsTheJetAtTheTopOfTheJump() {
        try (Stage s = new Stage()) {
            s.hold(JUMP).ticks(15);
            assertEquals(1, s.run.player().fuel(), 0.001f);
            s.ticks(15);
            assertEquals("fly", s.run.player().anim());
            assertTrue(s.body().vy < 0);
        }
    }

    @Test
    void fuelComesBackAfterAPauseFastOnTheGround() {
        try (Stage s = new Stage()) {
            s.hold(JUMP).ticks(60).hold(0);
            float fuel = s.run.player().fuel();
            s.ticks(14);
            assertEquals(fuel, s.run.player().fuel(), 0.001f, "quarter of a second of nothing");
            while (!s.body().onGround) {
                s.ticks(1);
            }
            fuel = s.run.player().fuel();
            s.ticks(12);
            assertEquals(Math.min(1, fuel + 0.2f), s.run.player().fuel(), 0.02f);
            s.ticks(90);
            assertEquals(1, s.run.player().fuel());
        }
    }

    @Test
    void neverFallsFasterThan280AndLandsUnhurt() {
        try (Stage s = new Stage()) {
            s.run.player().teleport(150, 40);
            float fastest = 0;
            for (int i = 0; i < 120; i++) {
                s.ticks(1);
                fastest = Math.max(fastest, s.body().vy);
            }
            assertEquals(280, fastest, 0.01f);
            assertTrue(s.body().onGround);
            assertEquals(100, s.run.player().health());
            assertEquals(1, s.cues("sfx.land"));
        }
    }

    @Test
    void waterCarriesAndSlows() {
        try (Stage s = new Stage()) {
            s.fill(96, 200, 100, 320, Mat.STONE).fill(296, 200, 300, 320, Mat.STONE).fill(100, 210, 296, 320, Mat.WATER);
            s.run.player().teleport(150, 240);
            s.ticks(40);
            assertTrue(s.body().vy > 0 && s.body().vy <= 168.1f, "sinks at " + s.body().vy);
            s.hold(RIGHT).ticks(60);
            assertEquals(92 * 0.6f, s.body().vx, 1);
        }
    }

    @Test
    void rockThatFormsAroundThePlayerLetsHimGo() {
        try (Stage s = new Stage()) {
            // Beside open space: moved out.
            s.fill(140, 290, 156, 320, Mat.BASALT).ticks(1);
            assertTrue(s.run.terrain().isFree((int) s.body().x, (int) s.body().y, 8, 16));
            int left = s.count(Mat.BASALT);
            assertEquals(16 * 30, left, "no rock lost");
            // Deep inside: the rock gives way, and nothing is mined.
            s.events.clear();
            s.run.player().teleport(150, 270);
            s.fill(100, 200, 220, 320, Mat.BASALT).ticks(1);
            assertTrue(s.run.terrain().isFree((int) s.body().x, (int) s.body().y, 8, 16));
            assertEquals(0, s.dug(Mat.BASALT));
            assertEquals(100, s.run.player().health());
        }
    }

    @Test
    void metalThatClosesInPushesBackToTheLastFreePlace() {
        try (Stage s = new Stage()) {
            float x = s.body().x;
            s.fill(100, 240, 220, 320, Mat.BUILT_METAL).ticks(1);
            assertEquals(x, s.body().x, 0.01f);
            assertEquals(120 * 80, s.count(Mat.BUILT_METAL), "metal stays");
        }
    }

    @Test
    void downDropsThroughPlatforms() {
        try (Stage s = new Stage()) {
            s.fill(130, 280, 180, 282, Mat.PLATFORM);
            s.run.player().teleport(150, 280);
            s.ticks(20);
            assertEquals(280, s.body().footY());
            s.hold(PlayerInput.DOWN).ticks(40);
            assertEquals(Stage.FLOOR, s.body().footY());
        }
    }

    @Test
    void aPoseHoldsStill() {
        try (Stage s = new Stage()) {
            float x = s.body().x;
            for (int i = 0; i < 20; i++) {
                s.run.player().pose("crank");
                s.hold(RIGHT | JUMP | PlayerInput.DRILL).ticks(1);
            }
            assertEquals(x, s.body().x);
            assertEquals("crank", s.run.player().anim());
            s.hold(RIGHT).ticks(5);
            assertTrue(s.body().x > x);
        }
    }
}
