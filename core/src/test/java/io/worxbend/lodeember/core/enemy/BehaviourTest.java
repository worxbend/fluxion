package io.worxbend.lodeember.core.enemy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.Director;
import io.worxbend.lodeember.core.api.GameEvent;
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

    private static int lava(Cave c) {
        int n = 0;
        for (int y = 0; y < c.world.h; y++) {
            for (int x = 0; x < c.world.w; x++) {
                n += c.world.mat(x, y) == Mat.LAVA ? 1 : 0;
            }
        }
        return n;
    }

    @Test
    void magmaw_leaves_lava_in_a_cave_but_none_on_the_floor_of_the_base() {
        for (boolean home : new boolean[] {false, true}) {
            try (Cave c = new Cave(4, Mat.OBSIDIAN)) {
                int x = home ? c.run.layout().baseX() : 560;
                int y = home ? c.run.layout().groundY() : Cave.FLOOR;
                assertEquals(home, c.run.layout().inBase(x, y));
                c.run.player().teleport(x + 100, y);
                int[] steam = {0};
                c.run.events().on(GameEvent.Cue.class, e -> steam[0] += e.id().equals("vfx.steam") ? 1 : 0);
                if (home) {
                    // Only in a siege may it come here at all.
                    c.director.mode(Director.Mode.SIEGE);
                }
                Enemy e = c.spawn("enm.magmaw", x, y);
                int most = 0;
                for (int i = 0; i < 60; i++) {
                    c.safeTicks(1);
                    most = Math.max(most, lava(c));
                }
                assertEquals(!home, most > 0, "drips");
                c.hit(e, 100_000, Damage.Kind.BULLET);
                for (int i = 0; i < 60; i++) {
                    c.safeTicks(1);
                    most = Math.max(most, lava(c));
                }
                assertEquals(!home, most > 5, "lava at most " + most + (home ? " at home" : ""));
                assertEquals(home ? 1 : 0, steam[0]);
            }
        }
    }

    // ---- glutton

    private static int lying(Cave c, String id) {
        return c.run.bag().count(id) + c.run.nuggets().stream().filter(n -> n.resourceId().equals(id)).mapToInt(n -> n.units()).sum();
    }

    @Test
    void glutton_never_hurts_calls_once_and_leaves_after_28_seconds() {
        try (Cave c = new Cave()) {
            int[] called = {0};
            c.run.events().on(GameEvent.Notice.class, e -> called[0] += e.id().equals("msg.joy.glutton") ? 1 : 0);
            c.run.events().on(GameEvent.PlayerHurt.class, e -> {
                throw new AssertionError("hurt by " + e.by());
            });
            // Room to run in, so that it is not cornered before its time.
            c.fill(60, Cave.FLOOR - 40, 240, 40, Mat.AIR);
            c.fill(740, Cave.FLOOR - 40, 240, 40, Mat.AIR);
            c.tick();
            c.director.mode(Director.Mode.OFF);
            Enemy e = c.spawn("enm.glutton", 480, Cave.FLOOR);
            java.util.Set<String> seen = new java.util.HashSet<>();
            int ticks = 0;
            int to = 1;
            float far = 0;
            while (!e.gone) {
                assertTrue(++ticks < 31 * 60, "still here");
                c.tick();
                seen.add(e.anim());
                far = Math.max(far, e.body.centerX() - 480);
                // It is driven back and forth.
                float x = e.body.centerX();
                to = x > 900 ? -1 : x < 140 ? 1 : to;
                if (e.anim().equals("run")) {
                    c.run.player().teleport((int) Math.clamp(x - 150 * to, 80, 960), Cave.FLOOR);
                }
            }
            assertEquals(28 + 0.8f, ticks / 60f, 0.3f);
            assertTrue(e.left && !e.slain);
            assertTrue(far > 200, "ran " + far);
            assertEquals(java.util.Set.of("chew", "run", "pant"), seen);
            assertEquals(1, called[0]);
            assertEquals(0, c.swarm.living().size());
            // Six seconds of chewing, then a unit every 1.5 s, and nothing else.
            assertEquals(spilt(22), c.units(), 1, "what it lost on its way");
        }
    }

    @Test
    void glutton_digs_itself_into_the_ground_and_not_into_the_air() {
        try (Cave c = new Cave()) {
            Enemy e = c.spawn("enm.glutton", Cave.RIGHT - 12, Cave.FLOOR);
            c.run.player().teleport(Cave.RIGHT - 60, Cave.FLOOR);
            assertTrue(c.until(5 * 60, e::goingUnder));
            assertTrue(e.body.onGround, "at " + e.body.footY() + ", the floor is at " + Cave.FLOOR);
        }
    }

    @Test
    void glutton_beside_the_player_does_no_harm() {
        try (Cave c = new Cave()) {
            c.run.events().on(GameEvent.PlayerHurt.class, e -> {
                throw new AssertionError("hurt by " + e.by());
            });
            Enemy e = c.spawn("enm.glutton", 600, Cave.FLOOR);
            for (int i = 0; i < 300 && !e.gone; i++) {
                c.run.player().teleport((int) e.body.centerX(), Cave.FLOOR);
                c.tick();
            }
        }
    }

    @Test
    void glutton_in_a_corner_digs_itself_in_early() {
        try (Cave c = new Cave()) {
            Enemy e = c.spawn("enm.glutton", Cave.RIGHT - 12, Cave.FLOOR);
            c.run.player().teleport(Cave.RIGHT - 60, Cave.FLOOR);
            assertTrue(c.until(5 * 60, () -> e.gone));
            assertTrue(e.left);
        }
    }

    /** @return ore and glimmer in all, after three small hits and a last one */
    private static int[] robbed(int tier, boolean burning, String ore) {
        try (Cave c = new Cave(tier, Mat.STONE)) {
            Enemy e = c.spawn("enm.glutton", 600, Cave.FLOOR);
            for (int i = 0; i < 3; i++) {
                c.hit(e, 10, Damage.Kind.BULLET);
            }
            assertEquals(4, lying(c, ore), "two for each 15 damage of 30");
            if (burning) {
                e.effects.apply(Status.BURNING);
            }
            c.hit(e, 100_000, Damage.Kind.BULLET);
            assertTrue(e.slain);
            int shaken = Glutton.SHAKE_UNITS * (int) (e.maxHealth / Glutton.SHAKE_DAMAGE);
            int gold = 0;
            for (int i = 0; i < c.run.debris().count(); i++) {
                gold += io.worxbend.lodeember.core.cell.Cell.mat(c.run.debris().cell(i)) == Mat.MOLTEN_GOLD ? 1 : 0;
            }
            return new int[] {lying(c, ore) - shaken, lying(c, "res.glimmer"), gold};
        }
    }

    @Test
    void glutton_pays_what_is_written() {
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[] {18, 15, 0}, robbed(1, false, "res.iron"));
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[] {9, 30, 0}, robbed(1, true, "res.iron"));
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[] {9, 30, 60}, robbed(2, true, "res.gold"));
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[] {12, 15, 0}, robbed(4, false, "res.ember"));
    }

    private static int spilt(float seconds) {
        return Math.min(Glutton.hoard(1), (int) (seconds / Glutton.SPILL_EVERY));
    }

    @Test
    void glutton_loses_ore_on_the_run_and_holds_that_much_less() {
        try (Cave c = new Cave()) {
            c.fill(740, Cave.FLOOR - 40, 240, 40, Mat.AIR);
            Enemy e = c.spawn("enm.glutton", 480, Cave.FLOOR);
            c.run.player().teleport(440, Cave.FLOOR);
            c.ticks(4 * 60);
            assertEquals("run", e.anim().equals("pant") ? "run" : e.anim());
            assertEquals(2, lying(c, "res.iron"), "two in four seconds");
            c.hit(e, 100_000, Damage.Kind.BULLET);
            int shaken = Glutton.SHAKE_UNITS * (int) (e.maxHealth / Glutton.SHAKE_DAMAGE);
            assertEquals(18, lying(c, "res.iron") - shaken, "the same in all");
        }
    }
}
