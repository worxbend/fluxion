package io.worxbend.lodeember.core.enemy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.Director;
import io.worxbend.lodeember.core.api.Status;
import io.worxbend.lodeember.core.api.TargetGroup;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.gen.Place;
import java.util.List;
import org.junit.jupiter.api.Test;

/** What all enemies have in common. */
class SwarmTest {
    @Test
    void health_and_damage_grow_with_tier_and_hazard() {
        try (Cave a = new Cave(1, Mat.STONE); Cave b = new Cave(4, Mat.STONE, 3, List.of())) {
            assertEquals(45, a.spawn("enm.borer", 600, Cave.FLOOR).health, 0.01f);
            Enemy e = b.spawn("enm.borer", 600, Cave.FLOOR);
            assertEquals(45 * 1.35f * 1.6f, e.health, 0.01f);
            assertEquals(1.25f, e.power);
        }
    }

    @Test
    void never_more_than_sixty_live_except_the_boss() {
        try (Cave c = new Cave()) {
            for (int i = 0; i < Swarm.LIMIT; i++) {
                c.spawn("enm.skitterling", 400 + i * 5, Cave.FLOOR);
            }
            assertEquals(TargetGroup.NONE, c.swarm.spawn("enm.skitterling", 380, Cave.FLOOR));
            assertNull(c.swarm.arrive("enm.skitterling", 1));
            c.spawn("boss.mother_furnace", 600, Cave.FLOOR);
            assertEquals(61, c.swarm.living().size());
        }
    }

    @Test
    void nothing_appears_inside_rock() {
        try (Cave c = new Cave()) {
            assertEquals(TargetGroup.NONE, c.swarm.spawn("enm.borer", 200, 500));
        }
    }

    @Test
    void frozen_enemies_stand_and_take_more() {
        try (Cave c = new Cave()) {
            Enemy e = c.spawn("enm.borer", 600, Cave.FLOOR);
            c.swarm.damage(e.id(), new Damage(0, Damage.Kind.COLD, TargetGroup.PLAYER, 0, 0, Status.FROZEN, 2));
            float x = e.body.x;
            c.ticks(60);
            assertEquals(x, e.body.x, 0.5f);
            float then = e.health;
            c.hit(e, 10, Damage.Kind.BULLET);
            assertEquals(15, then - e.health, 0.01f);
        }
    }

    @Test
    void arcs_hurt_wet_enemies_more() {
        try (Cave c = new Cave()) {
            Enemy e = c.spawn("enm.borer", 600, Cave.FLOOR);
            c.swarm.damage(e.id(), new Damage(0, Damage.Kind.COLD, TargetGroup.PLAYER, 0, 0, Status.WET, 2));
            c.hit(e, 10, Damage.Kind.ARC);
            assertEquals(30, e.health, 0.01f);
        }
    }

    @Test
    void falling_rock_crushes_and_sand_does_not_hold_for_ever() {
        try (Cave c = new Cave()) {
            Enemy e = c.spawn("enm.spitter", 440, Cave.FLOOR);
            float full = e.health;
            c.fill(425, Cave.FLOOR - 60, 30, 40, Mat.SAND);
            c.safeTicks(120);
            assertTrue(e.gone || e.health <= full - 20, "health " + e.health + " of " + full);
            c.safeTicks(240);
            assertTrue(e.gone || c.run.terrain().isFree((int) e.body.x, (int) e.body.y, e.body.w, e.body.h) || e.underway());
        }
    }

    @Test
    void repel_pushes_away() {
        try (Cave c = new Cave()) {
            Enemy e = c.spawn("enm.skitterling", 420, Cave.FLOOR);
            c.swarm.repel(400, Cave.FLOOR, 60);
            c.ticks(8);
            assertTrue(e.body.centerX() > 432);
        }
    }

    @Test
    void who_has_no_way_burrows_and_comes_out_closer() {
        try (Cave c = new Cave(1, Mat.STONE)) {
            c.fill(780, 520, 60, 40, Mat.AIR);
            Enemy e = c.spawn("enm.cindertick", 800, Cave.FLOOR);
            assertTrue(c.until(8 * 60, () -> e.goingUnder()), "gives up after 6 s");
            assertTrue(c.until(120, () -> !e.underway()));
            assertTrue(e.gone || e.body.centerX() < Cave.RIGHT);
            assertTrue(e.distance(c.prey().centerX(), c.prey().centerY()) >= Burrows.MIN_DISTANCE - 5);
        }
    }

    @Test
    void who_is_too_far_away_is_dropped_and_paid_back() {
        try (Cave c = new Cave()) {
            c.director.mode(Director.Mode.OFF);
            Enemy e = c.spawn("enm.spitter", 700, Cave.FLOOR);
            e.paid = 4;
            c.fill(980, 540, 30, 20, Mat.AIR);
            e.body.placeFeet(995, 560);
            c.run.player().teleport(Cave.LEFT + 20, Cave.FLOOR);
            c.swarm.takeRefund();
            c.fill(280, 540, 20, 20, Mat.AIR);
            c.run.player().teleport(285, Cave.FLOOR);
            c.swarm.tick();
            assertTrue(e.gone && !e.slain);
            assertEquals(4, c.swarm.takeRefund());
            assertEquals(0, c.swarm.takeRefund());
            assertEquals(0, c.kills("enm.spitter"));
        }
    }

    @Test
    void nobody_enters_the_base_before_the_siege() {
        for (boolean siege : new boolean[] {false, true}) {
            try (Cave c = new Cave()) {
                c.run.player().teleport(512, 192);
                Enemy e = c.spawn("enm.skitterling", 800, 192);
                boolean[] inside = {false};
                for (int i = 0; i < 420; i++) {
                    c.director.mode(siege ? Director.Mode.SIEGE : Director.Mode.OFF);
                    c.safeTicks(1);
                    inside[0] |= c.run.layout().inBase(e.body.centerX(), e.body.footY());
                }
                assertEquals(siege, inside[0]);
            }
        }
    }

    @Test
    void a_shrine_has_its_lodeback() {
        Place shrine = new Place(Place.Type.SHRINE, "", 1, 600, Cave.FLOOR, 60, 40);
        try (Cave c = new Cave(1, Mat.STONE, 1, List.of(shrine))) {
            c.ticks(40);
            assertEquals(1, c.swarm.living().size());
            Enemy e = c.swarm.enemy(c.swarm.living().getFirst().id());
            assertEquals("enm.lodeback", e.type());
            c.ticks(600);
            assertEquals(600, e.body.centerX(), 60, "stays at its post");
            c.hit(e, 10_000, Damage.Kind.BULLET);
            c.ticks(60);
            assertTrue(c.swarm.living().isEmpty(), "only one");
        }
    }

    @Test
    void places_are_hidden_or_at_a_distance() {
        try (Cave c = new Cave()) {
            c.fill(60, 440, 240, 100, Mat.AIR);
            c.fill(740, 440, 240, 100, Mat.AIR);
            c.run.player().teleport(520, Cave.FLOOR);
            c.ticks(1);
            for (EnemyDef def : EnemyTypes.ALL.all()) {
                if (def.id().startsWith("boss")) {
                    continue;
                }
                int came = 0;
                for (int i = 0; i < 80; i++) {
                    Enemy e = c.swarm.arrive(def.id(), 1);
                    if (e == null) {
                        // Not every search succeeds; the director then tries again.
                        continue;
                    }
                    came++;
                    float dx = Math.abs(e.body.centerX() - c.prey().centerX());
                    float dy = Math.abs(e.body.centerY() - c.prey().centerY());
                    assertTrue(dx * dx + dy * dy >= 139 * 139, def.id());
                    boolean hidden = dx > Burrows.VIEW_X + 20 || dy > Burrows.VIEW_Y + 20;
                    assertTrue(hidden || e.underway(), def.id() + " pops up in plain sight at " + dx + "," + dy);
                    assertTrue(c.run.terrain().isFree((int) e.body.x, (int) e.body.y, e.body.w, e.body.h));
                    e.gone = true;
                    c.swarm.damage(e.id(), Damage.of(0, Damage.Kind.BULLET, TargetGroup.NONE));
                }
                assertTrue(came > 40, def.id() + " found a place only " + came + " times of 80");
            }
        }
    }
}
