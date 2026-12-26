package io.worxbend.lodeember.core.build;

import io.worxbend.lodeember.core.api.Cost;
import io.worxbend.lodeember.core.util.Registry;

/** The table of game-design.md section 12.2. */
public final class StructureTypes {
    public static final Registry<StructureDef> ALL = new Registry<>("structure", StructureDef::id);

    static {
        add("str.platform", "Platform", "One-way floor", "1 Fe", 24, 2, 40, 80, 0);
        add("str.bulwark", "Bulwark", "Blocks enemies, lava and water", "4 Fe", 8, 24, 200, 30, 1);
        add("str.turret", "Rivet Turret", "Shoots what it can see", "12 Fe 4 Co", 12, 12, 100, 4, 1);
        add("str.smelter", "Smelter", "Heats all around it for 90 s", "10 Fe 6 Co", 16, 12, 100, 3, 2);
        add("str.bore_rig", "Bore Rig", "Mines ore nearby. Loud", "20 Fe 8 Co", 16, 16, 150, 2, 3);
        add("str.relay_gate", "Relay Gate", "A gate of your own", "30 Fe 10 Au 10 Rg", 24, 24, 200, 1, 4);
    }

    /** Built by the Ramparts for the siege, never by the player, so not in {@link #ALL}. Health and damage come from Stats. */
    public static final StructureDef RAMPART_TURRET = new StructureDef("str.rampart_turret", "Rampart Turret",
            "Guards the pad", Cost.FREE, 12, 12, 100, 4, 0);
    public static final StructureDef RAMPART_WALL = new StructureDef("str.rampart_wall", "Rampart Wall",
            "Guards the pad", Cost.FREE, 14, 40, 200, 2, 0);

    private StructureTypes() {}

    private static void add(String id, String name, String about, String cost, int w, int h, int health, int limit,
            int draftingLevel) {
        ALL.add(new StructureDef(id, name, about, Cost.of(cost), w, h, health, limit, draftingLevel));
    }
}
