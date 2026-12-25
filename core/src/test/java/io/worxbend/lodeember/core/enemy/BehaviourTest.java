package io.worxbend.lodeember.core.enemy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.Status;
import io.worxbend.lodeember.core.api.TargetGroup;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.meta.Resources;
import org.junit.jupiter.api.Test;

/** What makes each type its own: game-design.md 8.1. */
class BehaviourTest {
    // ---- skitterling

    @Test
    void skitterling_runs_over_walls_to_a_ledge_and_bites() {
        try (Cave c = new Cave()) {
            c.fill(Cave.LEFT, 470, 60, 8, Mat.STONE);
            c.fill(430, 470, 14, 90, Mat.STONE);
            c.run.player().teleport(Cave.LEFT + 30, 470);
            Enemy e = c.spawn("enm.skitterling", 700, Cave.FLOOR);
            boolean[] climbed = {false};
            assertTrue(c.until(1200, () -> {
                climbed[0] |= e.upX() != 0;
                return c.run.player().health() < 100;
            }));
            assertTrue(climbed[0]);
        }
    }

    @Test
    void skitterling_chews_through_loam_but_not_through_stone() {
        for (int wall : new int[] {Mat.LOAM, Mat.STONE}) {
            try (Cave c = new Cave()) {
                c.fill(420, Cave.TOP, 14, Cave.FLOOR - Cave.TOP, wall);
                Enemy e = c.spawn("enm.skitterling", 450, Cave.FLOOR);
                boolean[] chewed = {false};
                c.until(340, () -> {
                    chewed[0] |= e.anim().equals("chew");
                    return e.body.centerX() < 420;
                });
                assertEquals(wall == Mat.LOAM, chewed[0]);
                assertEquals(wall == Mat.LOAM, e.body.centerX() < 420);
            }
        }
    }

    // ---- borer

    @Test
    void borer_digs_a_tunnel_shakes_and_lunges() {
        try (Cave c = new Cave(1, Mat.LOAM)) {
            c.fill(420, Cave.TOP, 80, Cave.FLOOR - Cave.TOP, Mat.LOAM);
            Enemy e = c.spawn("enm.borer", 540, Cave.FLOOR);
            int[] shaking = {0};
            assertTrue(c.until(900, () -> {
                shaking[0] += e.anim().equals("telegraph") ? 1 : 0;
                return c.run.player().health() < 100;
            }));
            assertTrue(shaking[0] >= 40, "0.7 s of warning");
            assertTrue(c.count(Mat.GRAVEL) > 0);
            assertTrue(c.run.terrain().isFree(450, Cave.FLOOR - 10, 10, 8), "the tunnel stays open");
        }
    }

    @Test
    void quartz_stops_a_borer() {
        try (Cave c = new Cave()) {
            c.fill(440, 270, 10, 610, Mat.QUARTZ);
            int before = c.count(Mat.QUARTZ);
            Enemy e = c.spawn("enm.borer", 500, Cave.FLOOR);
            c.until(330, () -> e.underway());
            assertTrue(e.body.x >= 450);
            assertEquals(before, c.count(Mat.QUARTZ));
        }
    }

    // ---- cindertick

    @Test
    void cindertick_burns_down_its_fuse_and_goes_off() {
        try (Cave c = new Cave()) {
            Enemy e = c.spawn("enm.cindertick", 460, Cave.FLOOR);
            int[] fuse = {0};
            assertTrue(c.until(400, () -> {
                fuse[0] += e.anim().equals("fuse") ? 1 : 0;
                return e.gone;
            }));
            c.ticks(3);
            assertTrue(fuse[0] >= 28, "half a second to get away: " + fuse[0]);
            assertTrue(c.run.player().health() < 100);
            assertTrue(c.count(Mat.FIRE) > 0);
        }
    }

    @Test
    void a_wet_cindertick_is_a_dud() {
        try (Cave c = new Cave()) {
            Enemy e = c.spawn("enm.cindertick", 460, Cave.FLOOR);
            c.swarm.damage(e.id(), new Damage(0, Damage.Kind.COLD, TargetGroup.PLAYER, 0, 0, Status.WET, 60));
            c.ticks(300);
            assertFalse(e.gone);
            assertEquals("dud", e.anim());
            c.hit(e, 100, Damage.Kind.BULLET);
            c.ticks(3);
            assertTrue(e.slain);
            assertEquals(100, c.run.player().health());
            assertEquals(0, c.count(Mat.FIRE));
        }
    }

    // ---- gasbag

    @Test
    void gasbag_hovers_above_and_leaks() {
        try (Cave c = new Cave(1, Mat.SANDSTONE)) {
            Enemy e = c.spawn("enm.gasbag", 460, 500);
            c.ticks(420);
            assertEquals(c.prey().centerX(), e.body.centerX(), 25);
            assertEquals(c.prey().y - 50, e.body.centerY(), 20);
            assertTrue(c.count(Mat.METHANE) > 40, "methane: " + c.count(Mat.METHANE));
        }
    }

    @Test
    void a_shot_gasbag_pops_and_a_lit_one_explodes() {
        for (Damage.Kind kind : new Damage.Kind[] {Damage.Kind.BULLET, Damage.Kind.FIRE}) {
            try (Cave c = new Cave(1, Mat.LOAM)) {
                Enemy e = c.spawn("enm.gasbag", 640, 500);
                int rock = c.count(Mat.LOAM);
                e.body.placeFeet(640, Cave.TOP + 18);
                c.hit(e, kind == Damage.Kind.FIRE ? 1 : 100, kind);
                assertTrue(c.until(60, () -> e.gone));
                c.ticks(5);
                assertEquals(kind == Damage.Kind.FIRE, c.count(Mat.LOAM) < rock - 50, kind.name());
            }
        }
    }

    // ---- spitter

    @Test
    void spitter_keeps_its_distance_and_spits() {
        try (Cave c = new Cave(2, Mat.STONE)) {
            Enemy e = c.spawn("enm.spitter", 400, Cave.FLOOR);
            int[] spat = {0};
            for (int i = 0; i < 600; i++) {
                c.safeTicks(1);
                spat[0] += e.anim().equals("spit") && e.animTick() == 1 ? 1 : 0;
                if (i > 200) {
                    float d = e.distance(c.prey().centerX(), c.prey().centerY());
                    assertTrue(d > 75 && d < 175, "distance " + d);
                }
            }
            assertTrue(spat[0] >= 3 && spat[0] <= 5, "every 2.2 s: " + spat[0]);
        }
    }

    @Test
    void a_lobbed_shot_lands_where_it_should() {
        for (float dx : new float[] {-150, -60, 90, 160}) {
            float g = 312;
            float[] v = Spitter.lob(dx, 20, 235, g);
            float t = dx / v[0];
            assertEquals(20, v[1] * t + g * t * t / 2, 1.5f, "dx " + dx);
        }
    }

    // ---- rimeback

    @Test
    void rimeback_is_armoured_in_front_until_it_is_heated() {
        try (Cave c = new Cave(3, Mat.STONE)) {
            Enemy e = c.spawn("enm.rimeback", 500, Cave.FLOOR);
            float full = e.health;
            c.hit(e, 20, Damage.Kind.BULLET);
            assertEquals(6, full - e.health, 0.01f, "from the front");
            c.run.player().teleport(700, Cave.FLOOR);
            float then = e.health;
            c.hit(e, 20, Damage.Kind.BULLET);
            assertEquals(20, then - e.health, 0.01f, "from behind");
            c.run.player().teleport(340, Cave.FLOOR);
            c.hit(e, 1, Damage.Kind.FIRE);
            then = e.health;
            c.hit(e, 20, Damage.Kind.BULLET);
            assertEquals(20, then - e.health, 0.01f, "thawed");
            assertEquals(1, e.variant());
            assertTrue(c.until(420, () -> e.variant() == 0), "freezes again");
        }
    }

    @Test
    void rimeback_walks_over_a_lake() {
        try (Cave c = new Cave(3, Mat.STONE)) {
            c.fill(420, Cave.FLOOR, 140, 30, Mat.WATER);
            Enemy e = c.spawn("enm.rimeback", 620, Cave.FLOOR);
            boolean[] sank = {false};
            assertTrue(c.until(900, () -> {
                sank[0] |= e.body.footY() > Cave.FLOOR + 14;
                return e.anim().equals("slam");
            }));
            assertFalse(sank[0]);
            assertTrue(c.count(Mat.ICE) > 300);
        }
    }

    // ---- magmaw

    @Test
    void magmaw_leaps_out_of_lava_and_hardens_in_water() {
        try (Cave c = new Cave(4, Mat.BASALT)) {
            c.fill(420, Cave.FLOOR, 200, 34, Mat.LAVA);
            Enemy e = c.spawn("enm.magmaw", 560, Cave.FLOOR + 22);
            float full = e.health;
            assertTrue(c.until(500, () -> e.anim().equals("leap")));
            assertTrue(c.until(300, () -> c.run.player().health() < 100));
            assertEquals(full, e.health, "at home in it");
            c.hit(e, 10, Damage.Kind.COLD);
            assertEquals(1, e.variant());
            float then = e.health;
            c.hit(e, 10, Damage.Kind.BULLET);
            assertEquals(20, then - e.health, 0.01f);
            assertTrue(c.until(300, () -> e.variant() == 0));
        }
    }

    @Test
    void magmaw_melts_through_basalt_only() {
        for (int wall : new int[] {Mat.BASALT, Mat.STONE}) {
            try (Cave c = new Cave(4, Mat.OBSIDIAN)) {
                c.fill(440, Cave.TOP, 20, Cave.FLOOR - Cave.TOP, wall);
                Enemy e = c.spawn("enm.magmaw", 500, Cave.FLOOR);
                c.until(340, () -> e.body.centerX() < 440 || e.underway());
                assertEquals(wall == Mat.BASALT, e.body.centerX() < 440);
            }
        }
    }

    // ---- lodeback

    @Test
    void lodeback_eats_a_vein_and_ignores_the_player() {
        try (Cave c = new Cave()) {
            c.fill(600, 520, 40, 40, Mat.IRON);
            Lodeback e = (Lodeback) c.spawn("enm.lodeback", 540, Cave.FLOOR);
            float full = e.health;
            c.ticks(720);
            assertTrue(e.load() > 350, "eaten " + e.load());
            assertEquals(full + e.load() / 4, e.health, 0.01f);
            assertTrue(c.count(Mat.IRON) <= 1600 - e.load());
            assertEquals(100, c.run.player().health());
            int units = e.load() / Resources.CELLS_PER_UNIT;
            c.hit(e, 10_000, Damage.Kind.BULLET);
            int dropped = c.units();
            assertTrue(dropped >= units + 10, dropped + " of " + units + " and 10");
        }
    }

    @Test
    void a_shot_lodeback_charges() {
        try (Cave c = new Cave()) {
            Enemy e = c.spawn("enm.lodeback", 450, Cave.FLOOR);
            c.ticks(20);
            assertEquals("walk", e.anim());
            c.hit(e, 5, Damage.Kind.BULLET);
            assertTrue(c.until(240, () -> e.anim().equals("charge")));
            assertTrue(c.until(240, () -> c.run.player().health() < 100));
        }
    }
}
