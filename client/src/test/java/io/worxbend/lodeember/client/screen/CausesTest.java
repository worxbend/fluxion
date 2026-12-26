package io.worxbend.lodeember.client.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.client.gfx.PixelFont;
import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.enemy.EnemyTypes;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CausesTest {
    @Test
    void everythingThatHurtsHasWords() {
        // The glutton hurts nobody.
        EnemyTypes.ALL.all().stream().filter(e -> !e.id().equals("enm.glutton")).forEach(e -> assertTrue(Causes.known(e.id()), e.id()));
        for (int m = 1; m < Materials.count(); m++) {
            if (Materials.TOUCH_DAMAGE[m] > 0) {
                assertTrue(Causes.known(Materials.id(m)), Materials.id(m));
            }
        }
        for (String id : new String[] {"self", "fx.burning", "cave_in", "mat.water", "mat.methane", "mat.blastspar", "mat.smoke"}) {
            assertTrue(Causes.known(id), id);
        }
        assertEquals("Buried alive", Causes.of(Materials.id(Mat.SAND)).death());
        assertFalse(Causes.of("enm.from_the_future").counter().isBlank());
        assertFalse(Causes.of(null).counter().isBlank());
    }

    @Test
    void deathsAreNamed() {
        assertEquals("Killed by a skitterling swarm", Causes.death("enm.skitterling", "mortar"));
        assertEquals("Killed by your own mortar", Causes.death("self", "mortar"));
        assertEquals("Killed by your own weapon", Causes.death("self", null));
        assertEquals("skitterlings 64, fire 22", Causes.most(Map.of("enm.skitterling", 64, "mat.fire", 22, "mat.acid", 3), 2));
    }

    @Test
    void adviceIsWhatTheHandbookSaysAndFitsTheSummary() {
        for (Causes.Cause c : Causes.CREATURES) {
            assertTrue(HandbookScreen.Page.CREATURES.entries.stream().anyMatch(e -> e.text().contains(c.counter())), c.id());
            assertTrue(PixelFont.wrap(c.counter(), 138).size() <= 3, c.counter());
        }
        for (Causes.Cause c : Causes.HAZARDS) {
            assertTrue(PixelFont.wrap(c.counter(), 138).size() <= 3, c.counter());
            assertTrue(PixelFont.wrap(c.death(), 138).size() <= 2, c.death());
        }
    }

    @Test
    void arcsShowOnlyWhatHasADirectionAndNeverMoreThanThree() {
        Dangers d = new Dangers();
        d.hurt(new GameEvent.PlayerHurt(5, Damage.Kind.FIRE, "fx.burning", Float.NaN, Float.NaN));
        assertEquals(0, d.arcs());
        for (int i = 0; i < 5; i++) {
            d.hurt(new GameEvent.PlayerHurt(5, Damage.Kind.MELEE, "enm.skitterling", i * 100, 0));
        }
        assertEquals(Dangers.MOST, d.arcs());
        for (int i = 0; i < Dangers.LIFE; i++) {
            d.tick();
        }
        assertEquals(0, d.arcs());
    }

    @Test
    void fewerFlashesMeansNoSuddenArc() {
        assertTrue(Dangers.strength(20, 0, false) > 0.9f);
        float last = 0;
        for (int age = 0; age <= Dangers.LIFE; age++) {
            float now = Dangers.strength(20, age, true);
            assertTrue(Math.abs(now - last) < 0.15f, "jumps at " + age);
            last = now;
        }
        assertTrue(Dangers.strength(20, 5, false) > Dangers.strength(4, 5, false));
    }
}
