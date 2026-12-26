package io.worxbend.lodeember.core.meta;

import io.worxbend.lodeember.core.api.Cost;
import java.util.Map;
import java.util.TreeMap;

/** The one rule for buying a building level, for the base during a run and for the summary after it. */
public final class Purchases {
    private static final String HEARTH = "bld.hearth";
    /** From this Hearth level on contracts may be taken at a higher Hazard. */
    private static final int HAZARD_FROM = 3;

    private Purchases() {}

    /** The profile with the next level of a building paid and built, or null if that is refused. */
    public static Profile building(Profile p, String id) {
        if (!open(p, id)) {
            return null;
        }
        int next = p.level(id) + 1;
        Cost cost = Buildings.ALL.get(id).cost(next);
        if (!cost.coveredBy(p.bank())) {
            return null;
        }
        Map<String, Integer> levels = new TreeMap<>(p.buildings());
        levels.put(id, next);
        Profile grown = paid(p, cost).withBuildings(levels);
        return id.equals(HEARTH) && next >= HAZARD_FROM ? grown.withHazard(2) : grown;
    }

    /** True if nothing but ore can be missing for the next level: there is one, and the Hearth or the Seals allow it. */
    public static boolean open(Profile p, String id) {
        if (!Buildings.ALL.has(id)) {
            return false;
        }
        int next = p.level(id) + 1;
        return next <= Buildings.ALL.get(id).maxLevel()
                && (id.equals(HEARTH) ? p.seals() >= Buildings.HEARTH_SEALS.get(next) : next <= p.level(HEARTH));
    }

    /** The profile after paying. The caller has checked that the bank covers it. */
    public static Profile paid(Profile p, Cost cost) {
        Map<String, Integer> rest = new TreeMap<>(p.bank());
        cost.units().forEach((ore, n) -> rest.merge(ore, -n, Integer::sum));
        rest.values().removeIf(n -> n == 0);
        return p.withBank(rest);
    }
}
