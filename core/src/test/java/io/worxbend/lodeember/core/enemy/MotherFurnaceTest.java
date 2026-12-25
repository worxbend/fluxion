package io.worxbend.lodeember.core.enemy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.gen.Place;
import java.util.List;
import org.junit.jupiter.api.Test;

/** game-design.md 8.2. */
class MotherFurnaceTest {
    private static final Place ARENA = new Place(Place.Type.BOSS_ARENA, "", 4, 540, Cave.FLOOR, 380, 140);

    /** The room is wider than the arena, so there is a way in from the left. */
    private static Cave cave() {
        Cave c = new Cave(4, Mat.BASALT, 1, List.of(ARENA));
        c.run.player().teleport(320, Cave.FLOOR);
        return c;
    }

    private static MotherFurnace wake(Cave c) {
        c.run.player().teleport(400, Cave.FLOOR);
        c.safeTicks(2);
        return boss(c);
    }

    private static MotherFurnace boss(Cave c) {
        return c.swarm.living().stream().map(v -> c.swarm.enemy(v.id())).filter(e -> e instanceof MotherFurnace)
                .map(e -> (MotherFurnace) e).findFirst().orElse(null);
    }

    /** Down to a share of her health, whatever her plates say. */
    private static void bring(MotherFurnace m, float share) {
        m.health = m.maxHealth * share;
    }

    @Test
    void she_wakes_when_the_player_steps_in_and_the_door_shuts() {
        try (Cave c = cave()) {
            c.safeTicks(60);
            assertEquals(null, boss(c));
            assertTrue(c.run.terrain().isFree(352, 440, 8, 100));
            MotherFurnace m = wake(c);
            assertNotNull(m);
            assertEquals(6000, m.health);
            assertFalse(c.run.terrain().isFree(352, 440, 8, 100), "sealed");
            c.safeTicks(60);
            assertEquals(1, c.swarm.living().size());
        }
    }

    @Test
    void water_cracks_her_plates_for_eight_seconds_and_not_again_for_twelve() {
        try (Cave c = cave()) {
            MotherFurnace m = wake(c);
            c.hit(m, 100, Damage.Kind.BULLET);
            assertEquals(35, m.maxHealth - m.health, 0.1f, "hot plates");
            pour(c, m);
            assertTrue(c.until(120, () -> m.variant() == 1));
            float then = m.health;
            c.hit(m, 100, Damage.Kind.BULLET);
            assertEquals(150, then - m.health, 0.1f, "cracked");
            int[] cracked = {0};
            for (int i = 0; i < 600; i++) {
                c.safeTicks(1);
                cracked[0] += m.variant() == 1 ? 1 : 0;
            }
            assertEquals(480, cracked[0], 15);
            pour(c, m);
            c.safeTicks(120);
            assertEquals(0, m.variant() & 1, "immune for a while");
        }
    }

    private static void pour(Cave c, Enemy m) {
        c.fill((int) m.body.x + 10, (int) m.body.y - 12, 44, 10, Mat.WATER);
    }

    @Test
    void three_seconds_of_cryo_lance_do_the_same() {
        try (Cave c = cave()) {
            MotherFurnace m = wake(c);
            for (int i = 0; i < 29; i++) {
                c.hit(m, 1, Damage.Kind.COLD);
            }
            assertEquals(0, m.variant());
            c.hit(m, 1, Damage.Kind.COLD);
            c.hit(m, 1, Damage.Kind.COLD);
            assertEquals(1, m.variant());
        }
    }

    @Test
    void without_water_she_still_has_to_vent() {
        try (Cave c = cave()) {
            MotherFurnace m = wake(c);
            int venting = 0;
            for (int i = 0; i < 32 * 60; i++) {
                c.safeTicks(1);
                venting += m.variant() == 2 ? 1 : 0;
            }
            assertEquals(300, venting, 15);
        }
    }

    @Test
    void the_phases_bring_new_attacks() {
        try (Cave c = cave()) {
            MotherFurnace m = wake(c);
            int[] seen = new int[4];
            c.safeTicks(600);
            assertEquals(1, m.phase());
            assertEquals(1, c.swarm.living().size(), "no brood yet");
            bring(m, 0.6f);
            for (int i = 0; i < 900; i++) {
                c.safeTicks(1);
                seen[0] += m.anim().equals("inhale") ? 1 : 0;
                seen[1] += m.anim().equals("cone") ? 1 : 0;
                seen[2] = Math.max(seen[2], c.swarm.living().size() - 1);
            }
            assertEquals(2, m.phase());
            assertTrue(seen[0] >= 100 && seen[1] >= 50, "bellows");
            assertTrue(seen[2] >= 4, "brood of " + seen[2]);
            int lava = c.count(Mat.LAVA);
            bring(m, 0.29f);
            for (int i = 0; i < 900; i++) {
                c.safeTicks(1);
                seen[3] += m.anim().equals("charge") ? 1 : 0;
            }
            assertEquals(3, m.phase());
            assertTrue(seen[3] > 30, "charge");
            assertTrue(c.count(Mat.LAVA) > lava + 2000, "the lava rises");
        }
    }

    @Test
    void she_stays_in_her_arena_and_heals_when_left_alone() {
        try (Cave c = cave()) {
            MotherFurnace m = wake(c);
            c.safeTicks(900);
            c.fill(900, 540, 60, 20, Mat.AIR);
            bring(m, 0.5f);
            m.body.placeFeet(450, Cave.FLOOR);
            c.fill(960, 540, 40, 20, Mat.AIR);
            c.run.player().teleport(980, Cave.FLOOR);
            c.safeTicks(600);
            assertTrue(m.health > m.maxHealth * 0.55f, "healed to " + m.health);
            assertTrue(m.body.centerX() > 350 && m.body.centerX() < 730);
        }
    }

    @Test
    void she_dies_slowly_and_leaves_the_heartstone() {
        try (Cave c = cave()) {
            MotherFurnace m = wake(c);
            c.safeTicks(30);
            c.hit(m, 100_000, Damage.Kind.BULLET);
            assertFalse(m.gone);
            c.safeTicks(60);
            assertEquals("die", m.anim());
            assertEquals(0, c.kills("boss.mother_furnace"));
            int rock = c.count(Mat.BASALT);
            c.safeTicks(60);
            assertTrue(m.slain);
            assertEquals(1, c.kills("boss.mother_furnace"));
            assertTrue(c.count(Mat.BASALT) > rock + 500, "turned to basalt");
            assertTrue(c.units() >= 41, "a heartstone and 40 ember: " + c.units());
            c.safeTicks(120);
            assertEquals(null, boss(c), "for good");
        }
    }
}
