package io.worxbend.lodeember.core.enemy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.cell.Mat;
import org.junit.jupiter.api.Test;

class NavTest {
    /** Is a point connected to the player for those who move like this? */
    private static boolean reaches(Cave c, Nav.Mode mode, int x, int y) {
        Nav.Field f = field(c, mode);
        return f.reaches(f.at(x, y));
    }

    private static Nav.Field field(Cave c, Nav.Mode mode) {
        Nav nav = new Nav(c.world, c.run.layout());
        nav.tick(c.prey().centerX(), c.prey().centerY(), false);
        return nav.field(mode);
    }

    @Test
    void a_wall_stops_all_but_the_borer() {
        try (Cave c = new Cave()) {
            assertTrue(reaches(c, Nav.Mode.WALK, 700, 555));
            c.fill(500, 400, 20, 200, Mat.STONE);
            for (Nav.Mode m : new Nav.Mode[] {Nav.Mode.OPEN, Nav.Mode.FLY, Nav.Mode.CLIMB, Nav.Mode.WALK, Nav.Mode.HEAVY}) {
                assertFalse(reaches(c, m, 700, 555), m.name());
            }
            assertTrue(reaches(c, Nav.Mode.BORE, 700, 555));
            c.fill(500, 100, 20, 780, Mat.QUARTZ);
            assertFalse(reaches(c, Nav.Mode.BORE, 700, 555), "quartz");
        }
    }

    @Test
    void climbers_get_onto_a_high_ledge_and_walkers_do_not() {
        try (Cave c = new Cave()) {
            c.fill(Cave.LEFT, 480, 90, 8, Mat.STONE);
            c.run.player().teleport(Cave.LEFT + 40, 480);
            assertTrue(reaches(c, Nav.Mode.CLIMB, 700, 555));
            assertFalse(reaches(c, Nav.Mode.WALK, 700, 555));
            assertTrue(reaches(c, Nav.Mode.FLY, 600, 500));
        }
    }

    @Test
    void wide_bodies_need_wide_ways() {
        try (Cave c = new Cave()) {
            c.fill(500, 400, 40, 150, Mat.STONE);
            assertTrue(reaches(c, Nav.Mode.WALK, 700, 555), "a gap of 10 cells is enough for small ones");
            assertFalse(reaches(c, Nav.Mode.HEAVY, 700, 552));
        }
    }

    @Test
    void nobody_plans_through_lava_but_the_magmaw() {
        try (Cave c = new Cave(4, Mat.BASALT)) {
            c.fill(480, Cave.FLOOR, 60, 30, Mat.LAVA);
            c.fill(480, Cave.TOP, 60, 130, Mat.OBSIDIAN);
            c.fill(480, 550, 60, 10, Mat.LAVA);
            assertFalse(reaches(c, Nav.Mode.WALK, 700, 555));
            assertTrue(reaches(c, Nav.Mode.MAGMA, 700, 555));
        }
    }

    @Test
    void every_step_of_a_path_leads_closer() {
        try (Cave c = new Cave()) {
            for (int i = 0; i < 4; i++) {
                c.fill(400 + i * 70, 500 - i * 20, 14, 60 + i * 20, Mat.STONE);
            }
            Nav.Field f = field(c, Nav.Mode.CLIMB);
            int n = f.at(720, 555);
            int steps = 0;
            assertTrue(f.reaches(n));
            for (int next = f.next(n, 340, 550); next >= 0; next = f.next(n, 340, 550)) {
                assertEquals(f.dist[n] - 1, f.dist[next]);
                n = next;
                steps++;
            }
            assertEquals(0, f.dist[n]);
            assertTrue(steps > 48, "over the pillars, not through them");
        }
    }

    @Test
    void a_lure_draws_those_who_are_closer_to_it() {
        try (Cave c = new Cave()) {
            Nav nav = new Nav(c.world, c.run.layout());
            nav.lure(720, 550, 6);
            nav.tick(c.prey().centerX(), c.prey().centerY(), false);
            Nav.Field f = nav.field(Nav.Mode.WALK);
            assertEquals(6, f.dist[f.at(720, 550)]);
            assertTrue(f.next(f.at(690, 555), 340, 550) % Nav.W > f.at(690, 555) % Nav.W);
            assertTrue(f.next(f.at(450, 555), 340, 550) % Nav.W < f.at(450, 555) % Nav.W);
        }
    }
}
