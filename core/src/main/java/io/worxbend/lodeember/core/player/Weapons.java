package io.worxbend.lodeember.core.player;

import io.worxbend.lodeember.core.api.Cost;
import io.worxbend.lodeember.core.api.Unlock;
import io.worxbend.lodeember.core.util.Registry;

/** The table of game-design.md section 11. */
public final class Weapons {
    public static final Registry<WeaponDef> ALL = new Registry<>("weapon", WeaponDef::id);

    static {
        add("wpn.rivet_gun", "Rivet Gun", "Rivets stick in rock and spark gas", 9, 1, 6, 24, 1.1f, 260, 520, 4, 0, null);
        add("wpn.scattergun", "Scattergun", "Blows loose sand and liquid away", 8, 7, 1.5f, 6, 1.4f, 90, 480, 5, 0,
                forge(1, "60 Fe 30 Co"));
        add("wpn.mortar", "Blast Mortar", "Digs craters, sets off blastspar", 60, 1, 1, 4, 1.8f, 400, 260, 20, 18,
                forge(2, "100 Fe 40 Au 40 Bs"));
        add("wpn.flamer", "Cinder Sprayer", "Burning oil that flows, melts gold and ice", 5, 1, 10, 60, 1.6f, 80, 0, 0, 0,
                forge(2, "100 Fe 60 Co 30 Au"));
        add("wpn.cryo_lance", "Cryo Lance", "Freezes water and lava, quenches ember", 4, 1, 10, 60, 1.6f, 110, 0, 0, 0,
                forge(3, "120 Fe 60 Au 60 Rg"));
        add("wpn.arc_coil", "Arc Coil", "Runs through water, metal and iron", 20, 1, 3, 15, 1.5f, 120, 0, 0, 0,
                forge(4, "160 Fe 120 Au 40 Rg"));
    }

    private Weapons() {}

    private static void add(String id, String name, String about, float damage, int pellets, float rate, int magazine,
            float reload, int reach, float speed, float digEnergy, int blastRadius, Unlock unlock) {
        ALL.add(new WeaponDef(id, name, about, damage, pellets, rate, magazine, reload, reach, speed, digEnergy,
                blastRadius, unlock));
    }

    private static Unlock forge(int level, String cost) {
        return new Unlock("bld.forge", level, Cost.of(cost));
    }
}
