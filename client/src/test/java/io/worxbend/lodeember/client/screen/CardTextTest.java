package io.worxbend.lodeember.client.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.client.gfx.PixelFont;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.meta.UpgradeDef;
import io.worxbend.lodeember.core.meta.Upgrades;
import io.worxbend.lodeember.core.run.StatSheet;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The numbers on the cards are those of the run. */
class CardTextTest {
    /** Text width of a card with large text. */
    private static final int NARROW = 97 - 6;

    private static List<CardText.Change> of(String card, StatSheet stats) {
        return CardText.changes(Upgrades.ALL.get(card), stats);
    }

    @Test
    void cardsShowTheValueNowAndAfterwards() {
        StatSheet stats = new StatSheet(Profile.fresh(1).withBuildings(Map.of("bld.forge", 2)));
        assertEquals(List.of(new CardText.Change("Weapon damage", "+10% > +25%")), of("up.hot_loads", stats));
        assertEquals(List.of(new CardText.Change("Health", "100 > 120")), of("up.thick_hide", stats));
        assertEquals("Heals 20 at once", CardText.rule(Upgrades.ALL.get("up.thick_hide")));
        stats.addRank("up.hot_loads");
        assertEquals("+25% > +40%", of("up.hot_loads", stats).getFirst().values());
        assertEquals("50% > 85%", of("up.clean_break", stats).getFirst().values());
        assertTrue(of("up.conductor", stats).isEmpty());
    }

    @Test
    void everyCardSaysSomethingAndFitsTheNarrowestCard() {
        StatSheet stats = new StatSheet(Profile.fresh(1).withBuildings(Map.of("bld.workshop", 5)));
        for (UpgradeDef u : Upgrades.ALL.all()) {
            List<CardText.Change> changes = CardText.changes(u, stats);
            String rule = CardText.rule(u);
            assertTrue(!changes.isEmpty() || rule != null && !rule.isBlank(), u.id());
            assertTrue(PixelFont.width(u.name()) <= NARROW, u.name());
            int lines = 0;
            for (CardText.Change c : changes) {
                assertTrue(PixelFont.width(c.name()) <= NARROW && PixelFont.width(c.values()) <= NARROW, u.id() + " " + c);
                lines += 2;
            }
            lines += rule == null ? 0 : PixelFont.wrap(rule, NARROW - 4).size();
            assertTrue(lines <= 6, u.id() + " needs " + lines + " lines");
        }
    }

    @Test
    void relatedCardsAreThoseThatAddUp() {
        assertTrue(CardText.related(Upgrades.ALL.get("up.diamond_bit"), Upgrades.ALL.get("up.wide_bore")));
        assertTrue(CardText.related(Upgrades.ALL.get("up.conductor"), Upgrades.ALL.get("up.conductor")));
        assertFalse(CardText.related(Upgrades.ALL.get("up.conductor"), Upgrades.ALL.get("up.big_tank")));
    }
}
