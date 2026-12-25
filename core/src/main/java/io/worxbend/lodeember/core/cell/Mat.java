package io.worxbend.lodeember.core.cell;

/**
 * Material ids as stored in the grid. Append only: never renumber, never reuse. The string id (for example
 * {@code mat.sand}) lives in {@link Materials} and is what logs, tests and saves use.
 */
public final class Mat {
    public static final int AIR = 0;
    public static final int LOAM = 1;
    public static final int CLAY = 2;
    public static final int SAND = 3;
    public static final int GRAVEL = 4;
    public static final int STONE = 5;
    public static final int SANDSTONE = 6;
    public static final int BASALT = 7;
    public static final int QUARTZ = 8;
    public static final int OBSIDIAN = 9;
    public static final int ROOT = 10;
    public static final int MOSS = 11;
    public static final int SNOW = 12;
    public static final int ICE = 13;
    public static final int ASH = 14;
    public static final int WATER = 15;
    public static final int OIL = 16;
    public static final int ACID = 17;
    public static final int LAVA = 18;
    public static final int CRYO = 19;
    public static final int MOLTEN_GOLD = 20;
    public static final int ICHOR = 21;
    public static final int STEAM = 22;
    public static final int SMOKE = 23;
    public static final int METHANE = 24;
    public static final int FIRE = 25;
    public static final int IRON = 26;
    public static final int COAL = 27;
    public static final int GOLD = 28;
    public static final int BLASTSPAR = 29;
    public static final int RIMEGLASS = 30;
    public static final int EMBER = 31;
    public static final int EMBER_QUENCHED = 32;
    public static final int BUILT_METAL = 33;
    public static final int BEDROCK = 34;
    /** Cells of {@code str.platform}: a one-way floor. */
    public static final int PLATFORM = 35;

    /** Array size for per-material tables. Ids stay below this. */
    public static final int MAX = 128;

    private Mat() {}
}
