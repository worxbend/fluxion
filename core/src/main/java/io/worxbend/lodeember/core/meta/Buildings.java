package io.worxbend.lodeember.core.meta;

import io.worxbend.lodeember.core.api.Bonus;
import io.worxbend.lodeember.core.api.Cost;
import io.worxbend.lodeember.core.api.Stat;
import io.worxbend.lodeember.core.util.Registry;
import java.util.ArrayList;
import java.util.List;

/** The tables of game-design.md section 9. */
public final class Buildings {
    public static final Registry<BuildingDef> ALL = new Registry<>("building", BuildingDef::id);

    /** Seals earned in total that each Hearth level asks for, by level. */
    public static final List<Integer> HEARTH_SEALS = List.of(0, 0, 2, 6, 12, 22);

    static {
        add("bld.hearth", "Hearth", "Base level. Opens deeper contracts",
                costs("start", "120 Fe 60 Co", "240 Fe 100 Co 80 Au 60 Bs", "360 Fe 120 Co 160 Au 100 Bs 120 Rg",
                        "480 Fe 140 Co 240 Au 120 Bs 180 Rg 160 Em 1 Hs"),
                levels(set(Stat.REROLLS, 1, 1, 2, 2, 3)));
        add("bld.vault", "Vault", "Banks loot. Bigger bag",
                costs("start", "80 Fe 30 Co", "130 Fe 50 Au", "180 Fe 80 Au 50 Rg", "240 Fe 120 Au 60 Em"),
                levels(set(Stat.BAG, 100, 140, 180, 220, 260), set(Stat.PICKUP_RADIUS, 28, 32, 36, 40, 48)));
        add("bld.forge", "Forge", "Weapon damage and recipes",
                costs("start", "90 Fe 50 Co", "150 Fe 50 Co 50 Au 40 Bs", "200 Fe 80 Au 50 Bs 60 Rg",
                        "260 Fe 120 Au 80 Rg 80 Em"),
                levels(percent(Stat.WEAPON_DAMAGE, 0, 0.10f, 0.20f, 0.35f, 0.50f)));
        add("bld.workshop", "Workshop", "Drill power and tool recipes",
                costs("start", "90 Fe 40 Co", "150 Fe 50 Au 40 Bs", "200 Fe 80 Au 60 Rg", "260 Fe 110 Au 70 Rg 70 Em"),
                levels(set(Stat.DRILL_POWER, 1100, 1450, 1850, 2350, 3000)));
        add("bld.medbay", "Medbay", "Health and healing",
                costs("40 Fe 20 Co", "70 Fe 40 Co", "120 Fe 40 Au 30 Bs", "160 Fe 60 Au 50 Rg", "210 Fe 90 Au 50 Em"),
                levels(set(Stat.MAX_HEALTH, 110, 120, 135, 150, 170), set(Stat.BASE_HEAL, 10, 15, 20, 30, 40),
                        set(Stat.REVIVES, 0, 0, 1, 1, 1), percent(Stat.FIRE_TAKEN, 0, -0.15f, -0.30f, -0.40f, -0.50f)));
        add("bld.gatehouse", "Gatehouse", "Cheaper, faster gates",
                costs("start", "70 Fe 50 Co", "120 Fe 50 Au 30 Bs", "170 Fe 80 Au 50 Rg", "220 Fe 110 Au 60 Em"),
                levels(set(Stat.GATE_FUEL, 20, 16, 12, 8, 4), set(Stat.GATE_CRANK, 20, 18, 15, 12, 9),
                        set(Stat.RECALL_LOSS, 0.5f, 0.5f, 0.5f, 0.25f, 0.25f)));
        add("bld.drafting", "Drafting Hall", "Unlocks structures",
                costs("30 Fe 10 Co", "70 Fe 40 Co", "120 Fe 40 Au 30 Bs", "160 Fe 60 Au 50 Rg", "210 Fe 90 Au 60 Em"),
                levels(percent(Stat.STRUCTURE_COST, 0, 0, -0.10f, -0.20f, -0.30f)));
        add("bld.ramparts", "Ramparts", "Siege turrets and walls",
                costs("50 Fe 20 Co", "80 Fe 40 Co", "130 Fe 40 Au 40 Bs", "180 Fe 70 Au 50 Rg", "240 Fe 100 Au 60 Em"),
                levels(set(Stat.RAMPART_TURRETS, 1, 2, 3, 4, 4), set(Stat.RAMPART_TURRET_DAMAGE, 1, 1, 1.3f, 1.6f, 2.2f),
                        set(Stat.RAMPART_HEALTH, 200, 300, 450, 650, 900)));
        add("bld.ascender", "Ascender", "The way out", costs("start"), List.of());
    }

    private Buildings() {}

    private static void add(String id, String name, String about, List<Cost> costs, List<List<Bonus>> bonuses) {
        ALL.add(new BuildingDef(id, name, about, costs.getFirst() == Cost.FREE ? 1 : 0, costs, bonuses));
    }

    private static List<Cost> costs(String... byLevel) {
        List<Cost> costs = new ArrayList<>();
        for (String c : byLevel) {
            costs.add(c.equals("start") ? Cost.FREE : Cost.of(c));
        }
        return List.copyOf(costs);
    }

    private static Bonus[] set(Stat stat, float... byLevel) {
        return row(stat, Bonus.Op.SET, byLevel);
    }

    private static Bonus[] percent(Stat stat, float... byLevel) {
        return row(stat, Bonus.Op.PERCENT, byLevel);
    }

    private static Bonus[] row(Stat stat, Bonus.Op op, float... byLevel) {
        Bonus[] row = new Bonus[byLevel.length];
        for (int i = 0; i < row.length; i++) {
            row[i] = new Bonus(stat, op, byLevel[i]);
        }
        return row;
    }

    /** Turns one row per stat into one list per level. */
    private static List<List<Bonus>> levels(Bonus[]... rows) {
        List<List<Bonus>> levels = new ArrayList<>();
        for (int level = 0; level < rows[0].length; level++) {
            List<Bonus> all = new ArrayList<>();
            for (Bonus[] row : rows) {
                all.add(row[level]);
            }
            levels.add(List.copyOf(all));
        }
        return List.copyOf(levels);
    }
}
