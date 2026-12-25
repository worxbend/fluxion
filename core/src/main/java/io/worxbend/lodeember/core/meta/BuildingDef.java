package io.worxbend.lodeember.core.meta;

import io.worxbend.lodeember.core.api.Bonus;
import io.worxbend.lodeember.core.api.Cost;
import java.util.List;

/**
 * A base building.
 *
 * @param startLevel 0 if it has to be built, else 1
 * @param costs price of level 1, 2, ... ; {@link Cost#FREE} for a level it starts with
 * @param bonuses what each level grants; only the current level counts, levels do not stack
 */
public record BuildingDef(String id, String name, String about, int startLevel, List<Cost> costs, List<List<Bonus>> bonuses) {
    public int maxLevel() {
        return costs.size();
    }

    public Cost cost(int level) {
        return costs.get(level - 1);
    }

    public List<Bonus> bonuses(int level) {
        return level == 0 || bonuses.isEmpty() ? List.of() : bonuses.get(level - 1);
    }
}
