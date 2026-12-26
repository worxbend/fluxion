package io.worxbend.lodeember.core.run;

import io.worxbend.lodeember.core.api.BagView;
import io.worxbend.lodeember.core.api.Cost;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.Loot;
import io.worxbend.lodeember.core.api.Nugget;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.Stat;
import io.worxbend.lodeember.core.cell.CellEvents;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.meta.ResourceDef;
import io.worxbend.lodeember.core.meta.Resources;
import io.worxbend.lodeember.core.phys.Yield;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Yield rules, nuggets, the bag and paying. */
final class LootSystem implements Loot, BagView {
    static final String GLIMMER = "res.glimmer";
    /** Remainders are kept in thousandths of a cell, so percentages lose nothing. */
    private static final int UNIT = 1000 * Resources.CELLS_PER_UNIT;
    private static final int UNITS_PER_GLIMMER = 4;
    private static final float BAG_FULL_EVERY = 6;

    private final Expedition run;
    private final NuggetField nuggets;
    private final Map<String, Integer> bag = new TreeMap<>();
    /** Thousandths of a cell not yet worth a whole unit, by resource id. */
    private final Map<String, Integer> remainder = new TreeMap<>();
    private final Map<Method, Integer> won = new EnumMap<>(Method.class);
    private long lost;
    private int towardsGlimmer;
    private int towardsHealing;
    private float bagFullWait;

    LootSystem(Expedition run) {
        this.run = run;
        nuggets = new NuggetField(run);
        run.events().on(GameEvent.EnemyKilled.class, k -> {
            if (k.cost() > 0) {
                nuggets.drop(GLIMMER, k.cost(), k.x(), k.y());
            }
        });
        run.events().on(GameEvent.Reaction.class, r -> {
            boolean gone = r.type() == CellEvents.Type.ORE_BURNT
                    || r.type() == CellEvents.Type.ORE_MELTED && r.mat() == Mat.RIMEGLASS;
            if (gone) {
                lost += 1000;
            }
        });
    }

    @Override
    public void tick() {
        bagFullWait = Math.max(0, bagFullWait - RunContext.DT);
        nuggets.tick(run.phase(), this::pickUp);
    }

    /** With 0 units: is there room for one? Else takes what fits. */
    private int pickUp(String id, int units, float x, float y) {
        if (id.equals(GLIMMER)) {
            if (units > 0) {
                run.levels().gain(units);
                run.events().emit(new GameEvent.PickedUp(id, units, x, y));
                run.events().cue("sfx.glimmer", x, y);
            }
            return Math.max(1, units);
        }
        int room = room(id);
        if (room == 0) {
            if (bagFullWait == 0) {
                bagFullWait = BAG_FULL_EVERY;
                run.notice("msg.bag_full");
                run.events().cue("sfx.bag_full", x, y);
            }
            return 0;
        }
        if (units == 0) {
            return 1;
        }
        int fits = put(id, units);
        run.events().emit(new GameEvent.PickedUp(id, fits, x, y));
        run.events().cue("sfx.pickup", x, y);
        return fits;
    }

    private int room(String id) {
        int weight = Resources.ALL.get(id).weight();
        return weight == 0 ? Integer.MAX_VALUE : Math.max(0, capacity() - used()) / weight;
    }

    private int put(String id, int units) {
        int fits = Math.min(units, room(id));
        if (fits > 0) {
            bag.merge(id, fits, Integer::sum);
        }
        return fits;
    }

    @Override
    public void mined(Yield yield, Method method, float x, float y) {
        run.veins().mined(yield, x, y);
        float bonus = run.stats().get(Stat.ORE_YIELD);
        for (int m = 0; m < yield.cells.length; m++) {
            int cells = yield.cells[m];
            ResourceDef r = cells == 0 ? null : m == Mat.MOLTEN_GOLD ? Resources.ofOre(Mat.GOLD) : Resources.ofOre(m);
            if (r != null) {
                float share = share(m, method);
                lost += Math.round(1000 * cells * Math.max(0, 1 - share));
                int units = collect(r.id(), Math.round(1000 * cells * share * bonus));
                if (units > 0) {
                    nuggets.drop(r.id(), units, x, y);
                    count(method, units, x, y);
                }
            }
        }
    }

    /** The table of game-design.md section 4. */
    private float share(int mat, Method method) {
        if (mat == Mat.MOLTEN_GOLD) {
            return 2;
        }
        if (method == Method.BLASTED) {
            return switch (mat) {
                case Mat.RIMEGLASS -> 1;
                case Mat.BLASTSPAR -> run.stats().get(Stat.BLASTED_SPAR);
                default -> run.stats().get(Stat.BLASTED_ORE);
            };
        }
        return mat == Mat.EMBER && method != Method.RIG ? 0.4f : 1;
    }

    /** Adds thousandths of cells to what is left over and returns the whole units they make. */
    private int collect(String id, int thousandths) {
        int sum = remainder.getOrDefault(id, 0) + thousandths;
        remainder.put(id, sum % UNIT);
        return sum / UNIT;
    }

    /** Books units that were won, and what comes with them: glimmer and {@code up.blood_iron}. */
    private void count(Method method, int units, float x, float y) {
        won.merge(method, units, Integer::sum);
        towardsGlimmer += units;
        if (towardsGlimmer >= UNITS_PER_GLIMMER) {
            nuggets.drop(GLIMMER, towardsGlimmer / UNITS_PER_GLIMMER, x, y);
            towardsGlimmer %= UNITS_PER_GLIMMER;
        }
        if (method != Method.RIG && run.stats().rank("up.blood_iron") > 0) {
            towardsHealing += units;
            if (towardsHealing >= 10) {
                run.player().heal(2 * (towardsHealing / 10));
                towardsHealing %= 10;
            }
        }
    }

    @Override
    public void wasted(Yield yield) {
        for (int m = 0; m < yield.cells.length; m++) {
            if (yield.cells[m] > 0 && Materials.is(m, Materials.ORE)) {
                lost += 1000L * yield.cells[m];
            }
        }
    }

    @Override
    public void drop(String resourceId, int units, float x, float y) {
        if (units > 0) {
            nuggets.drop(resourceId, units, x, y);
        }
    }

    @Override
    public int stow(String resourceId, int units) {
        int fits = put(resourceId, units);
        if (fits > 0) {
            float x = run.player().body().centerX();
            float y = run.player().body().centerY();
            count(Method.MELTED, fits, x, y);
            // The yield bonus comes on top of what was asked for, so the caller's books still balance.
            int more = put(resourceId, collect(resourceId, Math.round(UNIT * fits * (run.stats().get(Stat.ORE_YIELD) - 1))));
            run.events().emit(new GameEvent.PickedUp(resourceId, fits + more, x, y));
        }
        return fits;
    }

    /** Units of a resource in the bag that become something else: a sealed crate, gold for the crucible, coal. */
    void take(String resourceId, int units) {
        bag.merge(resourceId, -units, Integer::sum);
        bag.values().removeIf(n -> n <= 0);
    }

    /** Empties the bag and says what was in it. */
    Map<String, Integer> empty() {
        Map<String, Integer> all = new TreeMap<>(bag);
        bag.clear();
        return all;
    }

    /** The price of an emergency recall. */
    void lose(float share) {
        bag.replaceAll((_, n) -> n - (int) (n * share + 0.5f));
        bag.values().removeIf(n -> n <= 0);
    }

    @Override
    public boolean canPay(Cost cost) {
        boolean home = run.atBase();
        return cost.units().entrySet().stream()
                .allMatch(e -> count(e.getKey()) + (home ? run.profile().banked(e.getKey()) : 0) >= e.getValue());
    }

    @Override
    public boolean pay(Cost cost) {
        if (!canPay(cost)) {
            return false;
        }
        Map<String, Integer> rest = new LinkedHashMap<>();
        cost.units().forEach((id, n) -> {
            int carried = Math.min(n, count(id));
            if (carried > 0) {
                take(id, carried);
            }
            if (n > carried) {
                rest.put(id, n - carried);
            }
        });
        if (!rest.isEmpty()) {
            run.bank().commit(run.bank().minus(new Cost(rest)));
        }
        return true;
    }

    /** Units still lying in the world. */
    int lying(String resourceId) {
        return nuggets.lying(resourceId);
    }

    Map<String, Integer> wonByMethod() {
        Map<String, Integer> named = new LinkedHashMap<>();
        won.forEach((method, n) -> named.put(method.name(), n));
        return named;
    }

    int unitsLost() {
        return (int) (lost / UNIT);
    }

    @Override
    public BagView bag() {
        return this;
    }

    @Override
    public List<Nugget> nuggets() {
        return nuggets.all();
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
        return Math.round(run.stats().get(Stat.BAG));
    }

    /** What the public view does not show but decides the future. */
    int hiddenState() {
        return 31 * (31 * remainder.hashCode() + towardsGlimmer) + towardsHealing;
    }
}
