package io.worxbend.lodeember.core.player;

import io.worxbend.lodeember.core.api.Cost;
import io.worxbend.lodeember.core.api.Unlock;
import io.worxbend.lodeember.core.util.Registry;

/** The table of game-design.md section 12.1. */
public final class Tools {
    public static final Registry<ToolDef> ALL = new Registry<>("tool", ToolDef::id);

    static {
        ALL.add(new ToolDef("tool.drill", "Drill", "Digs. Needs no fuel", 28, null));
        ALL.add(new ToolDef("tool.fabricator", "Fabricator", "Builds structures from carried ore", 64, null));
        ALL.add(new ToolDef("tool.satchel", "Satchel Charge", "Sticks. Press again to detonate", 40,
                new Unlock("bld.workshop", 1, Cost.of("50 Fe 30 Co"))));
        ALL.add(new ToolDef("tool.siphon", "Siphon", "Carries one liquid. Bags molten gold", 48,
                new Unlock("bld.workshop", 2, Cost.of("80 Fe 40 Co 20 Au"))));
    }

    private Tools() {}
}
