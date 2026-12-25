package io.worxbend.lodeember.core.meta;

import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.util.Registry;

/** Bankable resources, game-design.md section 6. Glimmer and Seals are plain counters, not listed here. */
public final class Resources {
    /** Ore cells in one unit. */
    public static final int CELLS_PER_UNIT = 16;

    public static final Registry<ResourceDef> ALL = new Registry<>("resource", ResourceDef::id);

    static {
        ALL.add(new ResourceDef("res.iron", "Iron", Mat.IRON, 1));
        ALL.add(new ResourceDef("res.coal", "Coal", Mat.COAL, 1));
        ALL.add(new ResourceDef("res.gold", "Gold", Mat.GOLD, 1));
        ALL.add(new ResourceDef("res.blastspar", "Blastspar", Mat.BLASTSPAR, 1));
        ALL.add(new ResourceDef("res.rimeglass", "Rimeglass", Mat.RIMEGLASS, 1));
        ALL.add(new ResourceDef("res.ember", "Ember", Mat.EMBER, 2));
        ALL.add(new ResourceDef("res.heartstone", "Heartstone", 0, 0));
    }

    private Resources() {}

    /** The resource an ore material gives, or null. Quenched ember gives ember. */
    public static ResourceDef ofOre(int mat) {
        int ore = mat == Mat.EMBER_QUENCHED ? Mat.EMBER : mat;
        for (ResourceDef r : ALL.all()) {
            if (r.ore() != 0 && r.ore() == ore) {
                return r;
            }
        }
        return null;
    }
}
