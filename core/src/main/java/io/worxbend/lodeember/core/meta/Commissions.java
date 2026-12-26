package io.worxbend.lodeember.core.meta;

import io.worxbend.lodeember.core.api.Cost;
import io.worxbend.lodeember.core.util.Registry;
import java.util.List;

/** Small goals of the guild besides the contracts, each done once: game-design.md section 19. */
public final class Commissions {
    /**
     * @param about one sentence
     * @param target how many of it
     * @param hearth not asked for below this level of the Hearth
     */
    public record Commission(String id, String name, String about, int target, int hearth) {}

    /** Asked for in this order. */
    public static final Registry<Commission> ALL = new Registry<>("commission", Commission::id);

    /** Active at a time. */
    public static final int ACTIVE = 3;
    /** One more reroll per expedition from this many on. */
    public static final int REROLL_AFTER = 4;
    /** A free card at the start of every expedition from this many on. */
    public static final int CARD_AFTER = 8;

    /** Records of contracts won under a condition start with this and end with the id of the condition. */
    public static final String WON_UNDER = "won.";
    private static final String BEST = "best.";
    private static final String PREFIX = "com.";

    static {
        add("com.home", "Heavy load", "Bring 250 units home in one expedition", 250, 1);
        add("com.side_job", "The extra mile", "Complete a contract with its side job done", 1, 1);
        add("com.caches", "A nose for chests", "Open 3 caches in one expedition", 3, 1);
        add("com.shrine", "Old faith", "Use a shrine", 1, 1);
        add("com.unhurt", "Steady hands", "Complete a contract without falling below 25% health", 1, 1);
        add("com.melt_gold", "Clean pour", "Melt 40 units of gold in one expedition", 40, 2);
        add("com.blast", "One good bang", "Kill 8 enemies with one explosion", 8, 1);
        add("com.fire", "Slow roast", "Kill 40 burning enemies in one expedition", 40, 1);
        add("com.quick", "Six minutes", "Complete a contract in less than 6 minutes", 1, 1);
        add("com.on_foot", "On foot", "Complete a contract of tier 2 or more without gate or recall", 1, 2);
        add("com.conditions", "All weathers", "Complete contracts under 3 different conditions", 3, 1);
        add("com.quench", "Three cold baths", "Quench the Mother Furnace 3 times in one fight", 3, 4);
    }

    private Commissions() {}

    private static void add(String id, String name, String about, int target, int hearth) {
        ALL.add(new Commission(id, name, about, target, hearth));
    }

    /** The first unfinished ones that this Hearth allows. */
    public static List<Commission> active(Profile p) {
        return ALL.all().stream().filter(c -> !finished(p, c) && p.level("bld.hearth") >= c.hearth()).limit(ACTIVE).toList();
    }

    public static boolean finished(Profile p, Commission c) {
        return p.records().containsKey(c.id());
    }

    /** How many are done. */
    public static int finished(Profile p) {
        return (int) p.records().keySet().stream().filter(k -> k.startsWith(PREFIX)).count();
    }

    /** What each of them pays into the Vault. */
    public static Cost pay(Profile p) {
        return Cost.of(p.level("bld.hearth") >= 3 ? "60 Fe 30 Co 30 Au" : "60 Fe 30 Co");
    }

    /** Different conditions a contract has been won under. */
    public static int conditions(Profile p) {
        return (int) p.records().keySet().stream().filter(k -> k.startsWith(WON_UNDER)).count();
    }

    /** The record that holds the best time of a contract in seconds. */
    public static String best(String contract, int tier, int hazard) {
        return BEST + contract + "." + tier + "." + hazard;
    }
}
