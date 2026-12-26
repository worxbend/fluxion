package io.worxbend.lodeember.core.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.api.TargetGroup;
import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.meta.SaveStores;
import io.worxbend.lodeember.core.run.Expedition;
import io.worxbend.lodeember.core.run.RunSetup;
import io.worxbend.lodeember.core.scenario.Arena;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Every wound has a name and, if it can have one, a direction. */
class CauseTest {
    private static List<GameEvent.PlayerHurt> wounds(Stage s) {
        return s.events.stream().filter(GameEvent.PlayerHurt.class::isInstance).map(GameEvent.PlayerHurt.class::cast).toList();
    }

    private static double sum(Stage s) {
        return wounds(s).stream().mapToDouble(GameEvent.PlayerHurt::amount).sum();
    }

    /** Leaves the player with this much health, and nothing on record. */
    private static void weaken(Stage s, float health) {
        s.run.targets().damage(TargetGroup.PLAYER, Damage.of(s.run.player().health() - health, Damage.Kind.MELEE, TargetGroup.NONE));
        s.ticks(50);
        s.events.clear();
    }

    private static void untilDead(Stage s, int ticks) {
        for (int i = 0; i < ticks && !s.run.player().dead(); i++) {
            s.ticks(1);
        }
        assertTrue(s.run.player().dead(), "still alive with " + s.run.player().health());
        s.ticks(2);
        assertEquals(RunPhase.FAILED, s.run.phase());
    }

    @Test
    void aDeathInLavaIsToldToTheLastPoint() {
        try (Stage s = new Stage()) {
            for (int i = 0; i < 1200 && !s.run.player().dead(); i++) {
                s.fill(140, 300, 160, 320, Mat.LAVA).ticks(1);
            }
            untilDead(s, 1);
            assertEquals("mat.lava", s.run.summary().killedBy());
            assertEquals(100, sum(s), 0.05);
            assertTrue(s.run.summary().hurtBy().get("mat.lava") > 50, s.run.summary().hurtBy().toString());
            assertTrue(s.events.stream().toList().indexOf(wounds(s).getLast())
                    < s.events.indexOf(s.events.stream().filter(GameEvent.PlayerDied.class::isInstance).findFirst().orElseThrow()));
        }
    }

    @Test
    void theShieldCountsAsLostToo() {
        try (Stage s = new Stage().rank("up.rock_shield")) {
            s.fill(150, 300, 200, 320, Mat.LOAM).hold(PlayerInput.DRILL).ticks(200).hold(0);
            float shield = s.run.player().barrier();
            assertTrue(shield >= 2, "shield " + shield);
            s.events.clear();
            float health = s.run.player().health();
            s.run.targets().damage(TargetGroup.PLAYER, Damage.of(1000, Damage.Kind.MELEE, TargetGroup.NONE));
            s.ticks(1);
            assertEquals(health + shield, sum(s), 0.05);
        }
    }

    @Test
    void aSkitterlingIsNamedAndPointedAt() {
        try (Stage s = new Stage()) {
            weaken(s, 5);
            assertTrue(s.run.swarm().spawn("enm.skitterling", 190, Stage.FLOOR) != TargetGroup.NONE);
            untilDead(s, 900);
            assertEquals("enm.skitterling", s.run.summary().killedBy());
            GameEvent.PlayerHurt last = wounds(s).getLast();
            assertEquals("enm.skitterling", last.by());
            assertTrue(Math.abs(last.x() - s.body().centerX()) < 60 && Math.abs(last.y() - s.body().centerY()) < 60);
        }
    }

    @Test
    void aBurstCindertickIsStillKnown() {
        try (Stage s = new Stage()) {
            weaken(s, 3);
            int id = s.run.swarm().spawn("enm.cindertick", 170, Stage.FLOOR);
            untilDead(s, 900);
            assertEquals("enm.cindertick", s.run.summary().killedBy());
            assertTrue(s.run.enemies().stream().noneMatch(e -> e.id() == id), "it is gone");
            assertEquals("enm.cindertick", s.run.swarm().typeOf(id));
            assertNull(s.run.swarm().typeOf(id + 1));
        }
    }

    @Test
    void theOwnSatchelIsTheOwnFault() {
        try (Stage s = new Stage()) {
            s.run.player().equip(2, "tool.satchel");
            weaken(s, 2);
            s.aim(0, 60).hold(PlayerInput.UTILITY).ticks(2).hold(0).ticks(30).hold(PlayerInput.UTILITY).ticks(2).hold(0);
            untilDead(s, 60);
            assertEquals("self", s.run.summary().killedBy());
        }
    }

    @Test
    void waterFallingRockAndGasAreNamed() {
        try (Stage s = new Stage()) {
            s.fill(130, 270, 134, 320, Mat.STONE).fill(166, 270, 170, 320, Mat.STONE).fill(134, 280, 166, 320, Mat.WATER);
            s.ticks(10 * 60);
            assertEquals("mat.water", wounds(s).getLast().by());
            assertTrue(Float.isNaN(wounds(s).getLast().x()));
        }
        try (Stage s = new Stage()) {
            for (int c = 0; c < 40; c++) {
                s.run.world().set(146 + c % 8, 306 + c / 8, Cell.withAux(Mat.GRAVEL, 12));
            }
            s.ticks(2);
            assertEquals("cave_in", wounds(s).getLast().by());
            assertTrue(wounds(s).getLast().y() < s.body().y);
        }
        try (Stage s = new Stage()) {
            s.fill(130, 285, 134, 320, Mat.STONE).fill(166, 285, 170, 320, Mat.STONE).fill(130, 281, 170, 285, Mat.STONE)
                    .fill(134, 285, 166, 300, Mat.METHANE);
            s.run.world().put(135, 299, Mat.FIRE);
            s.ticks(60);
            assertTrue(wounds(s).stream().anyMatch(h -> "mat.methane".equals(h.by())), wounds(s).toString());
        }
    }

    @Test
    void lessDamageIsPartOfTheRunAndRepeats() {
        long[] plain = {play(1), play(1)};
        long[] eased = {play(0.5f), play(0.5f)};
        assertEquals(plain[0], plain[1]);
        assertEquals(eased[0], eased[1]);
        assertNotEquals(plain[0], eased[0]);
        try (Expedition whole = start(null); Expedition half = start(0.5f)) {
            whole.targets().damage(TargetGroup.PLAYER, Damage.of(20, Damage.Kind.MELEE, TargetGroup.NONE));
            half.targets().damage(TargetGroup.PLAYER, Damage.of(20, Damage.Kind.MELEE, TargetGroup.NONE));
            assertEquals(80, whole.player().health(), 0.01f);
            assertEquals(90, half.player().health(), 0.01f);
        }
    }

    private static Expedition start(Float damageTaken) {
        Profile p = Profile.fresh(1);
        RunSpec spec = RunSpec.first(1);
        return Expedition.start(damageTaken == null ? new RunSetup(spec, p, SaveStores.memory(p), new Arena())
                : new RunSetup(spec, p, SaveStores.memory(p), new Arena(), damageTaken), _ -> { });
    }

    private static long play(float damageTaken) {
        try (Expedition run = start(damageTaken)) {
            run.player().teleport(Stage.HOME, Stage.FLOOR);
            for (int i = 0; i < 300; i++) {
                if (i == 20) {
                    run.swarm().spawn("enm.skitterling", 190, Stage.FLOOR);
                    run.world().put(150, 310, Mat.LAVA);
                }
                run.tick(new PlayerInput(0, 200, 310));
            }
            return run.hash();
        }
    }

    @Test
    void theLivingWereNotKilled() {
        try (Stage s = new Stage()) {
            s.ticks(1);
            assertNull(s.run.summary().killedBy());
            assertEquals(Map.of(), s.run.summary().hurtBy());
        }
    }
}
