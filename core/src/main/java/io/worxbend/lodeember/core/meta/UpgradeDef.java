package io.worxbend.lodeember.core.meta;

import io.worxbend.lodeember.core.api.Bonus;
import java.util.List;

/**
 * An in-run level-up card.
 *
 * @param bonuses per rank; empty when the effect is a rule that some system reads with {@code Stats.rank}
 * @param needs when it may be offered at all, so that nobody is dealt a card that does nothing
 */
public record UpgradeDef(String id, String name, String about, Rarity rarity, int ranks, List<Bonus> bonuses, Needs needs) {
    public enum Rarity {
        COMMON(60), RARE(30), EPIC(10);

        public final int weight;

        Rarity(int weight) {
            this.weight = weight;
        }
    }

    /**
     * What a card builds on.
     *
     * @param items weapons and tools, one of which has to be equipped; empty if it needs none
     * @param buildings one of which has to stand at {@code buildingLevel}; empty if it needs none
     * @param runLevel in-run level from which it is offered
     */
    public record Needs(List<String> items, List<String> buildings, int buildingLevel, int runLevel) {
        public static final Needs NOTHING = new Needs(List.of(), List.of(), 0, 1);

        public static Needs anyOf(String... items) {
            return new Needs(List.of(items), List.of(), 0, 1);
        }

        public static Needs built(String... buildings) {
            return new Needs(List.of(), List.of(buildings), 1, 1);
        }

        public Needs fromLevel(int level) {
            return new Needs(items, buildings, buildingLevel, level);
        }

        public boolean met(Profile profile, int level) {
            return level >= runLevel && (items.isEmpty() || items.stream().anyMatch(profile.loadout()::containsValue))
                    && (buildings.isEmpty() || buildings.stream().anyMatch(b -> profile.level(b) >= buildingLevel));
        }
    }

    public UpgradeDef(String id, String name, String about, Rarity rarity, int ranks, List<Bonus> bonuses) {
        this(id, name, about, rarity, ranks, bonuses, Needs.NOTHING);
    }

    /** The weapon or tool this card belongs to alone, or null. */
    public String gear() {
        return needs.items().size() == 1 ? needs.items().getFirst() : null;
    }
}
