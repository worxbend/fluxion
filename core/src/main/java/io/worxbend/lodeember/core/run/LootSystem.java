package io.worxbend.lodeember.core.run;

import io.worxbend.lodeember.core.api.BagView;
import io.worxbend.lodeember.core.api.Cost;
import io.worxbend.lodeember.core.api.Loot;
import io.worxbend.lodeember.core.api.Nugget;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.Stat;
import io.worxbend.lodeember.core.meta.ResourceDef;
import io.worxbend.lodeember.core.meta.Resources;
import io.worxbend.lodeember.core.phys.Yield;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Baseline loot: broken ore goes straight into the bag at 100%.
 *
 * <p>Still to do (progression workstream): nuggets, yield rules by method, glimmer, banking and paying from the bank.
 */
final class LootSystem implements Loot, BagView {
    private final RunContext ctx;
    private final Map<String, Integer> bag = new TreeMap<>();
    /** Ore cells not yet worth a whole unit, by resource id. */
    private final Map<String, Integer> remainder = new TreeMap<>();

    LootSystem(RunContext ctx) {
        this.ctx = ctx;
    }

    @Override
    public void tick() {}

    @Override
    public void mined(Yield yield, Method method, float x, float y) {
        for (int m = 0; m < yield.cells.length; m++) {
            ResourceDef r = yield.cells[m] == 0 ? null : Resources.ofOre(m);
            if (r != null) {
                int cells = remainder.getOrDefault(r.id(), 0) + yield.cells[m];
                remainder.put(r.id(), cells % Resources.CELLS_PER_UNIT);
                stow(r.id(), cells / Resources.CELLS_PER_UNIT);
            }
        }
    }

    @Override
    public void wasted(Yield yield) {}

    @Override
    public void drop(String resourceId, int units, float x, float y) {
        stow(resourceId, units);
    }

    @Override
    public int stow(String resourceId, int units) {
        int weight = Resources.ALL.get(resourceId).weight();
        int room = weight == 0 ? units : Math.max(0, capacity() - used()) / weight;
        int fits = Math.min(units, room);
        if (fits > 0) {
            bag.merge(resourceId, fits, Integer::sum);
        }
        return fits;
    }

    @Override
    public boolean canPay(Cost cost) {
        return cost.coveredBy(bag);
    }

    @Override
    public boolean pay(Cost cost) {
        if (!canPay(cost)) {
            return false;
        }
        cost.units().forEach((id, n) -> bag.merge(id, -n, Integer::sum));
        bag.values().removeIf(n -> n == 0);
        return true;
    }

    @Override
    public BagView bag() {
        return this;
    }

    @Override
    public List<Nugget> nuggets() {
        return List.of();
    }

    @Override
    public int count(String resourceId) {
        return bag.getOrDefault(resourceId, 0);
    }

    @Override
    public Map<String, Integer> contents() {
        Map<String, Integer> sorted = new LinkedHashMap<>();
        bag.entrySet().stream()
                .sorted(Map.Entry.comparingByValue(Comparator.reverseOrder()))
                .forEach(e -> sorted.put(e.getKey(), e.getValue()));
        return sorted;
    }

    @Override
    public int used() {
        int n = 0;
        for (Map.Entry<String, Integer> e : bag.entrySet()) {
            n += e.getValue() * Resources.ALL.get(e.getKey()).weight();
        }
        return n;
    }

    @Override
    public int capacity() {
        return Math.round(ctx.stats().get(Stat.BAG));
    }
}
