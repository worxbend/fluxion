package io.worxbend.lodeember.core.meta;

import io.worxbend.lodeember.core.api.Cost;
import io.worxbend.lodeember.core.api.FeatView;
import io.worxbend.lodeember.core.util.Registry;
import java.util.List;
import java.util.function.ToIntFunction;

/** What a prospector can look back on, each earned once and kept for ever: game-design.md section 20. */
public final class Feats {
    public enum Grade { BRONZE, SILVER, GOLD }

    /**
     * @param about one sentence
     * @param clue what is said of a secret one until it is earned, else null
     * @param measure what is counted: {@code sum.*} over all expeditions, {@code top.*} the best of any one, or a word
     *     that {@link #done} knows
     */
    public record Feat(String id, String group, String name, String about, int target, Grade grade, String measure, String clue) {
        public boolean secret() {
            return clue != null;
        }
    }

    /** In the order of the list. */
    public static final Registry<Feat> ALL = new Registry<>("feat", Feat::id);

    /** Records that add up over all expeditions, and those that keep the best one. */
    public static final String SUM = "sum.";
    public static final String TOP = "top.";
    /** Layers stood in, tiers won in and ores banked, each followed by which. */
    public static final String LAYER = TOP + "layer.";
    public static final String TIER = SUM + "won.";
    public static final String ORE = SUM + "ore.";

    /** A building counts as finished from here on, or at its highest level. */
    private static final int BUILT = 3;
    private static final int TIERS = 4;

    static {
        String group = "First steps";
        add("dig", group, "Breaking ground", "Dig 200 cells of rock", 200, Grade.BRONZE, "sum.cells");
        add("bank", group, "Money in the Vault", "Bank 40 units", 40, Grade.BRONZE, "sum.banked");
        add("gate", group, "Let there be light", "Bring power to a gate", 1, Grade.BRONZE, "sum.gates");
        add("building", group, "Home improvement", "Buy a building level", 1, Grade.BRONZE, "levels");
        add("win", group, "Signed and sealed", "Complete a contract", 1, Grade.BRONZE, "wins");
        add("level", group, "Growing into it", "Reach level 5 in one expedition", 5, Grade.BRONZE, "top.level");
        group = "Miner";
        add("cells", group, "Mole", "Dig 100,000 cells in all", 100_000, Grade.SILVER, "sum.cells");
        add("hoard", group, "Mountain mover", "Bank 2,000 units in all", 2000, Grade.SILVER, "sum.banked");
        add("full_bag", group, "Not one pebble more", "Bank a full bag", 1, Grade.BRONZE, "sum.full_bags");
        add("veins", group, "Clean sweep", "Clear 5 veins in one expedition", 5, Grade.SILVER, "top.veins");
        add("ores", group, "The whole collection", "Bank all six ores", 6, Grade.GOLD, "ores");
        add("melt", group, "Liquid assets", "Melt 200 units of gold in all", 200, Grade.SILVER, "melted");
        group = "Fighter";
        add("hundred", group, "Hundred", "Kill 100 in one expedition", 100, Grade.BRONZE, "top.kills");
        add("exterminator", group, "Exterminator", "Kill 2,500 in all", 2500, Grade.GOLD, "sum.kills");
        add("lodebacks", group, "Big game", "Kill 10 lodebacks in all", 10, Grade.SILVER, "sum.lodebacks");
        add("chain", group, "On a roll", "Kill 20 in a row", 20, Grade.SILVER, "top.chain");
        add("multi", group, "Five at a stroke", "Kill 5 at once", 5, Grade.SILVER, "top.multi");
        add("burnt", group, "Well done", "Kill 40 burning enemies in all", 40, Grade.BRONZE, "sum.burnt");
        add("clean", group, "Hardly a scratch", "Complete a contract and lose no more than 40 health", 1, Grade.SILVER, "sum.clean");
        group = "Builder";
        add("structures", group, "Master builder", "Set up 30 structures in all", 30, Grade.SILVER, "sum.built");
        add("turrets", group, "Crossfire", "Have 4 of your turrets standing at once", 4, Grade.SILVER, "top.turrets");
        add("hearth_3", group, "Warm home", "Raise the Hearth to level 3", 3, Grade.SILVER, "hearth");
        add("hearth_5", group, "Heart of the mountain", "Raise the Hearth to level 5", 5, Grade.GOLD, "hearth");
        add("base", group, "Nothing left to patch", "Raise every building to level 3", buildings(), Grade.GOLD, "base");
        group = "Explorer";
        add("layers", group, "All the way down", "Set foot in all four layers", 4, Grade.SILVER, "layers");
        add("gates", group, "Lamplighter", "Bring power to 5 gates in one expedition", 5, Grade.SILVER, "top.gates");
        add("chests", group, "Finders keepers", "Open 15 caches in all", 15, Grade.SILVER, "sum.chests");
        add("shrines", group, "Pilgrim", "Use 5 shrines in all", 5, Grade.SILVER, "sum.shrines");
        add("cards", group, "Full hand", "Pick 10 cards in one expedition", 10, Grade.SILVER, "top.cards");
        group = "Master";
        add("tiers", group, "Four floors", "Complete a contract in every tier", TIERS, Grade.GOLD, "tiers");
        add("hazard", group, "Danger money", "Complete a contract at Hazard 3", 1, Grade.GOLD, "sum.hazard_3");
        add("queen", group, "The fire is out", "Kill the Mother Furnace", 1, Grade.GOLD, "sum.queens");
        add("shifts", group, "Overtime", "Work 5 overtime shifts in one expedition", 5, Grade.GOLD, "top.shifts");
        group = "Secret";
        secret("close", group, "By a hair", "Board the Ascender with less than 5 health", Grade.GOLD, "sum.close",
                "The Ascender takes anybody who can still stand");
        secret("pacifist", group, "Not a shot", "Complete a contract without firing a weapon", Grade.GOLD, "sum.no_shots",
                "A drill, some walls and steady nerves");
    }

    private Feats() {}

    private static void add(String id, String group, String name, String about, int target, Grade grade, String measure) {
        ALL.add(new Feat("feat." + id, group, name, about, target, grade, measure, null));
    }

    private static void secret(String id, String group, String name, String about, Grade grade, String measure, String clue) {
        ALL.add(new Feat("feat." + id, group, name, about, 1, grade, measure, clue));
    }

    private static int buildings() {
        return (int) Buildings.ALL.all().stream().filter(b -> b.maxLevel() > 1).count();
    }

    public static boolean earned(Profile p, Feat f) {
        return p.records().containsKey(f.id());
    }

    /** What it pays into the Vault. */
    public static Cost pay(Feat f, Profile p) {
        return switch (f.grade()) {
            case BRONZE -> Cost.of("20 Fe 10 Co");
            case SILVER -> Cost.of("40 Fe 20 Co");
            case GOLD -> Cost.of(p.level("bld.hearth") >= 3 ? "60 Fe 20 Au" : "60 Fe");
        };
    }

    /**
     * How far it is, not capped.
     *
     * @param records looks a record up, 0 if there is none; a run adds what it has counted so far
     */
    public static int done(Feat f, Profile p, ToIntFunction<String> records) {
        return switch (f.measure()) {
            case "levels" -> Buildings.ALL.all().stream().mapToInt(b -> p.level(b.id()) - b.startLevel()).sum();
            case "wins" -> p.extractions();
            case "hearth" -> p.level("bld.hearth");
            case "base" -> (int) Buildings.ALL.all().stream().filter(b -> b.maxLevel() > 1 && p.level(b.id()) >= Math.min(BUILT, b.maxLevel())).count();
            case "melted" -> records.applyAsInt("sum.gold_cells") / Resources.CELLS_PER_UNIT;
            case "ores" -> (int) Resources.ALL.all().stream().filter(r -> r.ore() != 0 && records.applyAsInt(ORE + r.id()) > 0).count();
            case "layers" -> numbered(LAYER, records);
            case "tiers" -> numbered(TIER, records);
            default -> records.applyAsInt(f.measure());
        };
    }

    private static int numbered(String prefix, ToIntFunction<String> records) {
        int n = 0;
        for (int tier = 1; tier <= TIERS; tier++) {
            n += records.applyAsInt(prefix + tier) > 0 ? 1 : 0;
        }
        return n;
    }

    /** All of them as they stand between expeditions. */
    public static List<FeatView> all(Profile p) {
        return ALL.all().stream().map(f -> {
            boolean earned = earned(p, f);
            int done = earned ? f.target() : Math.min(f.target(), done(f, p, key -> p.records().getOrDefault(key, 0)));
            return new FeatView(f.id(), done, done, f.target(), earned, false);
        }).toList();
    }
}
