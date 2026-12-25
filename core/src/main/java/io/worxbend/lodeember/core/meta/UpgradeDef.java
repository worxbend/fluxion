package io.worxbend.lodeember.core.meta;

import io.worxbend.lodeember.core.api.Bonus;
import java.util.List;

/**
 * An in-run level-up card.
 *
 * @param bonuses per rank; empty when the effect is a rule that some system reads with {@code Stats.rank}
 */
public record UpgradeDef(String id, String name, String about, Rarity rarity, int ranks, List<Bonus> bonuses) {
    public enum Rarity {
        COMMON(60), RARE(30), EPIC(10);

        public final int weight;

        Rarity(int weight) {
            this.weight = weight;
        }
    }
}
