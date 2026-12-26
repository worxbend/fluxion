package io.worxbend.lodeember.core.meta;

import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.util.Registry;

/** What can be different about a contract, game-design.md section 7. World generation, the director and the gates read it. */
public final class Conditions {
    public static final String GASSY = "cond.gassy";
    public static final String FLOODED = "cond.flooded";
    public static final String RICH = "cond.rich";
    public static final String QUIET = "cond.quiet";
    public static final String BROKEN_GATES = "cond.broken_gates";
    public static final String HUNTED = "cond.hunted";

    /**
     * @param about one sentence for the card
     * @param pay factor on what the contract pays, not on its side job
     * @param budget factor on the points of the director
     */
    public record Condition(String id, String name, String about, float pay, float budget, int minTier, int maxTier) {
        public boolean fits(int tier) {
            return tier >= minTier && tier <= maxTier;
        }
    }

    public static final Registry<Condition> ALL = new Registry<>("condition", Condition::id);

    static {
        ALL.add(new Condition(GASSY, "Gassy", "Three more pockets of methane", 1.25f, 1, 1, 2));
        ALL.add(new Condition(FLOODED, "Flooded", "Three more lakes in the way", 1.15f, 1, 1, 3));
        ALL.add(new Condition(RICH, "Rich veins", "Veins hold 40% more, and more comes to guard them", 1, 1.2f, 1, 4));
        ALL.add(new Condition(QUIET, "Quiet mountain", "Fewer enemies, no side job, less pay", 0.8f, 0.75f, 1, 4));
        ALL.add(new Condition(BROKEN_GATES, "Broken network", "Crank every gate. In the surge one layer at a time",
                1.4f, 1, 1, 4));
        ALL.add(new Condition(HUNTED, "Hunted", "Lodebacks come early and often", 1.25f, 1, 1, 4));
    }

    /** More ore in the veins of the layer. */
    public static final float RICH_VEINS = 1.4f;
    /** More domes of methane or lakes of water. */
    public static final int MORE_ROOMS = 3;

    private Conditions() {}

    public static boolean is(RunSpec spec, String condition) {
        return condition.equals(spec.condition());
    }

    /** The condition of a contract, or null. */
    public static Condition of(RunSpec spec) {
        return spec.condition() == null ? null : ALL.get(spec.condition());
    }

    public static float pay(RunSpec spec) {
        Condition c = of(spec);
        return c == null ? 1 : c.pay();
    }

    public static float budget(RunSpec spec) {
        Condition c = of(spec);
        return c == null ? 1 : c.budget();
    }
}
