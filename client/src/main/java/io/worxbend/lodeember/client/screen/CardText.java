package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.core.api.Bonus;
import io.worxbend.lodeember.core.api.Stat;
import io.worxbend.lodeember.core.api.Stats;
import io.worxbend.lodeember.core.meta.UpgradeDef;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** What a card says: the numbers now and after taking it, or its rule. */
final class CardText {
    /** @param name of the number, for example "Health" @param values "100 > 120" */
    record Change(String name, String values) {}

    private static final Map<Stat, String> NAMES = Map.ofEntries(
            Map.entry(Stat.MAX_HEALTH, "Health"), Map.entry(Stat.WALK_SPEED, "Walk speed"), Map.entry(Stat.AIR_ACCEL, "Air control"),
            Map.entry(Stat.JET_FUEL, "Jetpack"), Map.entry(Stat.AIR_SECONDS, "Air"), Map.entry(Stat.DRILL_POWER, "Drill power"),
            Map.entry(Stat.DRILL_RADIUS, "Drill radius"), Map.entry(Stat.WEAPON_DAMAGE, "Weapon damage"), Map.entry(Stat.FIRE_RATE, "Fire rate"),
            Map.entry(Stat.RELOAD_TIME, "Reload time"), Map.entry(Stat.MAGAZINE, "Magazine"), Map.entry(Stat.BAG, "Bag"),
            Map.entry(Stat.PICKUP_RADIUS, "Pickup reach"), Map.entry(Stat.FIRE_TAKEN, "Heat damage"), Map.entry(Stat.BLAST_RADIUS, "Blast radius"),
            Map.entry(Stat.SELF_BLAST, "Own blasts hurt"), Map.entry(Stat.ORE_YIELD, "Ore yield"), Map.entry(Stat.BLASTED_ORE, "Blasted ore"),
            Map.entry(Stat.BLASTED_SPAR, "Blastspar"), Map.entry(Stat.IGNITE_CHANCE, "Ignites"), Map.entry(Stat.CHILL_CHANCE, "Chills 1 s"),
            Map.entry(Stat.STRUCTURE_HEALTH, "Machine health"), Map.entry(Stat.STRUCTURE_SPEED, "Machine speed"));

    /** The rest of a card that has numbers and a rule. */
    private static final Map<String, String> ALSO = Map.of("up.thick_hide", "Heals 20 at once", "up.iron_lungs", "Smoke and steam do nothing");

    private CardText() {}

    /** One line per number a card changes, by the rules of the run; none for a card that is a rule. */
    static List<Change> changes(UpgradeDef card, Stats now) {
        Stats then = now.with(card.id());
        List<Change> all = new ArrayList<>();
        for (Bonus b : card.bonuses()) {
            all.add(new Change(NAMES.getOrDefault(b.stat(), Texts.stat(b.stat())),
                    value(b.stat(), now.get(b.stat())) + " > " + value(b.stat(), then.get(b.stat()))));
        }
        return all;
    }

    /** The sentence below the numbers, or null. */
    static String rule(UpgradeDef card) {
        return card.bonuses().isEmpty() ? card.about() : ALSO.get(card.id());
    }

    /** Factors as the percentage they add, shares as a percentage, all others as they are. */
    static String value(Stat stat, float x) {
        return switch (stat) {
            case WEAPON_DAMAGE, FIRE_RATE, RELOAD_TIME, MAGAZINE, FIRE_TAKEN, BLAST_RADIUS, ORE_YIELD, STRUCTURE_HEALTH, STRUCTURE_SPEED -> {
                int percent = Math.round((x - 1) * 100);
                yield (percent > 0 ? "+" : "") + percent + "%";
            }
            case SELF_BLAST, BLASTED_ORE, BLASTED_SPAR, IGNITE_CHANCE, CHILL_CHANCE -> Math.round(x * 100) + "%";
            case WALK_SPEED, AIR_ACCEL, DRILL_POWER, BAG, MAX_HEALTH -> Integer.toString(Math.round(x));
            case JET_FUEL, AIR_SECONDS -> Texts.number(x) + " s";
            default -> Texts.number(x);
        };
    }

    /** Do two cards build on each other: the same one, the same number, or the same gear? */
    static boolean related(UpgradeDef a, UpgradeDef b) {
        return a.id().equals(b.id()) || a.gear() != null && a.gear().equals(b.gear())
                || a.bonuses().stream().map(Bonus::stat).collect(Collectors.toSet()).stream()
                .anyMatch(s -> b.bonuses().stream().anyMatch(o -> o.stat() == s));
    }
}
