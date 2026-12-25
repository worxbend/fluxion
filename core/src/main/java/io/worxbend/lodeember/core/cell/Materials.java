package io.worxbend.lodeember.core.cell;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.NoSuchElementException;

/** Material properties as primitive tables indexed by {@link Mat} id. Filled once; treat every array as read-only. */
public final class Materials {
    /** Not eaten by acid. */
    public static final int ACID_PROOF = 1;
    /** Never melts or burns. */
    public static final int HEAT_PROOF = 1 << 1;
    /** Melts and ignites what it touches. */
    public static final int HOT = 1 << 2;
    /** Freezes and quenches what it touches. */
    public static final int COLD = 1 << 3;
    /** Carries the arc coil's current. */
    public static final int CONDUCTS = 1 << 4;
    /** Blocks bodies only when they move down onto it. */
    public static final int ONE_WAY = 1 << 5;
    /** Counts as ore for yield, glints and vein guard. */
    public static final int ORE = 1 << 6;
    /** Low friction underfoot. */
    public static final int SLIPPERY = 1 << 7;
    /** Uses up the player's air when it covers the head. */
    public static final int CHOKES = 1 << 8;
    /** Removed by nothing: no dig, blast, acid or tide. */
    public static final int INDESTRUCTIBLE = 1 << 9;

    public static final Kind[] KIND = new Kind[Mat.MAX];
    /** Heavier sinks through lighter among powders, liquids and gases. */
    public static final int[] DENSITY = new int[Mat.MAX];
    /** Dig cost in 1/16 E. 0 = cannot be dug (liquids, gases, bedrock). */
    public static final int[] DIG_E16 = new int[Mat.MAX];
    /** Powder: chance out of 256 per tick to roll down a diagonal. */
    public static final int[] SLIDE = new int[Mat.MAX];
    /** Liquid: cells it may run sideways per tick. */
    public static final int[] SPREAD = new int[Mat.MAX];
    /** Chance out of 256 per contact to catch fire. 0 = does not burn. */
    public static final int[] FLAMMABLE = new int[Mat.MAX];
    /** While burning: chance out of 1024 per tick to be consumed. */
    public static final int[] BURNOUT = new int[Mat.MAX];
    public static final int[] FLAGS = new int[Mat.MAX];
    /** Damage per second to a body in contact, before resistances. */
    public static final float[] TOUCH_DAMAGE = new float[Mat.MAX];

    /** What a broken cell leaves when it flies off as rubble: gravel, sand or snow, or air for what just crumbles. */
    public static final int[] RUBBLE = new int[Mat.MAX];

    // For the simulation: the same facts in the shape its loops want.
    static final byte PHASE_SOLID = 1;
    static final byte PHASE_POWDER = 2;
    static final byte PHASE_LIQUID = 3;
    static final byte PHASE_GAS = 4;
    static final byte PHASE_FIRE = 5;
    /** Ordinal of {@link #KIND}, but methane counts as a liquid that falls upwards. */
    static final byte[] PHASE = new byte[Mat.MAX];
    /** A mover takes the place of anything lighter than its density: air below gases below liquids; the rest never yields. */
    static final int[] WEIGHT = new int[Mat.MAX];
    /** Aux and timer bits of a new cell. */
    static final int[] FRESH = new int[Mat.MAX];
    /** Full timer of liquids that do not last, 0 for all others. */
    static final int[] LASTS = new int[Mat.MAX];
    /** The timer goes down once in this many ticks on average. A power of two. */
    static final int[] LASTS_EVERY = new int[Mat.MAX];

    private static final String[] ID = new String[Mat.MAX];
    private static final Map<String, Integer> BY_ID = new HashMap<>();
    private static int count;

    static {
        Arrays.fill(KIND, Kind.EMPTY);

        def(Mat.AIR, "mat.air", Kind.EMPTY);

        solid(Mat.LOAM, "mat.loam", 1f);
        solid(Mat.CLAY, "mat.clay", 1.5f);
        powder(Mat.SAND, "mat.sand", 0.5f, 150, 255);
        powder(Mat.GRAVEL, "mat.gravel", 0.8f, 180, 90);
        solid(Mat.STONE, "mat.stone", 3f);
        solid(Mat.SANDSTONE, "mat.sandstone", 2f);
        solid(Mat.BASALT, "mat.basalt", 5f);
        solid(Mat.QUARTZ, "mat.quartz", 6f, ACID_PROOF | HEAT_PROOF);
        solid(Mat.OBSIDIAN, "mat.obsidian", 9f, ACID_PROOF);
        solid(Mat.ROOT, "mat.root", 2f);
        burns(Mat.ROOT, 30, 6);
        solid(Mat.MOSS, "mat.moss", 0.5f);
        burns(Mat.MOSS, 120, 34);
        powder(Mat.SNOW, "mat.snow", 0.3f, 70, 60);
        FLAGS[Mat.SNOW] |= COLD;
        solid(Mat.ICE, "mat.ice", 1.5f, SLIPPERY | COLD);
        powder(Mat.ASH, "mat.ash", 0.2f, 60, 200);

        liquid(Mat.WATER, "mat.water", 100, 8, COLD | CONDUCTS);
        liquid(Mat.OIL, "mat.oil", 80, 5, 0);
        burns(Mat.OIL, 90, 9);
        liquid(Mat.ACID, "mat.acid", 110, 6, 0);
        TOUCH_DAMAGE[Mat.ACID] = 10;
        liquid(Mat.LAVA, "mat.lava", 220, 1, HOT);
        TOUCH_DAMAGE[Mat.LAVA] = 40;
        liquid(Mat.CRYO, "mat.cryo", 95, 6, COLD);
        liquid(Mat.MOLTEN_GOLD, "mat.molten_gold", 240, 3, HOT);
        TOUCH_DAMAGE[Mat.MOLTEN_GOLD] = 20;
        liquid(Mat.ICHOR, "mat.ichor", 105, 3, 0);

        gas(Mat.STEAM, "mat.steam", 1, 0);
        TOUCH_DAMAGE[Mat.STEAM] = 4;
        gas(Mat.SMOKE, "mat.smoke", 3, CHOKES);
        gas(Mat.METHANE, "mat.methane", 2, CHOKES);
        def(Mat.FIRE, "mat.fire", Kind.FIRE);
        FLAGS[Mat.FIRE] = HOT;
        DENSITY[Mat.FIRE] = 1;

        solid(Mat.IRON, "mat.iron", 6f, ORE | CONDUCTS);
        solid(Mat.COAL, "mat.coal", 4f, ORE);
        burns(Mat.COAL, 24, 2);
        solid(Mat.GOLD, "mat.gold", 8f, ORE);
        solid(Mat.BLASTSPAR, "mat.blastspar", 4f, ORE);
        solid(Mat.RIMEGLASS, "mat.rimeglass", 5f, ORE | COLD);
        solid(Mat.EMBER, "mat.ember", 12f, ORE | HOT | HEAT_PROOF);
        solid(Mat.EMBER_QUENCHED, "mat.ember_quenched", 6f, ORE | HEAT_PROOF);
        solid(Mat.BUILT_METAL, "mat.built_metal", 12f, ACID_PROOF | HEAT_PROOF | CONDUCTS);
        solid(Mat.BEDROCK, "mat.bedrock", 0f, ACID_PROOF | HEAT_PROOF | INDESTRUCTIBLE);
        solid(Mat.PLATFORM, "mat.platform", 1f, ONE_WAY);

        for (int m : new int[] {Mat.STONE, Mat.BASALT, Mat.CLAY, Mat.QUARTZ, Mat.OBSIDIAN}) {
            RUBBLE[m] = Mat.GRAVEL;
        }
        RUBBLE[Mat.SANDSTONE] = Mat.SAND;
        RUBBLE[Mat.ICE] = Mat.SNOW;

        for (int m = 0; m < Mat.MAX; m++) {
            PHASE[m] = (byte) KIND[m].ordinal();
            WEIGHT[m] = switch (KIND[m]) {
                case EMPTY -> -1;
                case GAS, FIRE -> 0;
                case LIQUID -> DENSITY[m];
                case SOLID, POWDER -> Integer.MAX_VALUE;
            };
        }
        PHASE[Mat.METHANE] = PHASE_LIQUID;
        SPREAD[Mat.METHANE] = 2;
        FRESH[Mat.STEAM] = 200 << Cell.AUX_SHIFT;
        FRESH[Mat.SMOKE] = 180 << Cell.AUX_SHIFT;
        FRESH[Mat.FIRE] = 30 << Cell.AUX_SHIFT;
        lasts(Mat.MOLTEN_GOLD, 90, 8);
        lasts(Mat.CRYO, 45, 8);
        lasts(Mat.ICHOR, 75, 16);
    }

    /** On average {@code timer * every} ticks. */
    private static void lasts(int mat, int timer, int every) {
        LASTS[mat] = timer;
        LASTS_EVERY[mat] = every;
        FRESH[mat] = timer << Cell.TIMER_SHIFT;
    }

    private Materials() {}

    private static void def(int mat, String id, Kind kind) {
        KIND[mat] = kind;
        ID[mat] = id;
        if (BY_ID.putIfAbsent(id, mat) != null) {
            throw new IllegalStateException("Duplicate material " + id);
        }
        count = Math.max(count, mat + 1);
    }

    private static void solid(int mat, String id, float digEnergy, int flags) {
        def(mat, id, Kind.SOLID);
        DENSITY[mat] = 1000;
        DIG_E16[mat] = Math.round(digEnergy * 16);
        FLAGS[mat] = flags;
    }

    private static void solid(int mat, String id, float digEnergy) {
        solid(mat, id, digEnergy, 0);
    }

    private static void powder(int mat, String id, float digEnergy, int density, int slide) {
        def(mat, id, Kind.POWDER);
        DENSITY[mat] = density;
        DIG_E16[mat] = Math.round(digEnergy * 16);
        SLIDE[mat] = slide;
        FLAGS[mat] = CHOKES;
    }

    private static void liquid(int mat, String id, int density, int spread, int flags) {
        def(mat, id, Kind.LIQUID);
        DENSITY[mat] = density;
        SPREAD[mat] = spread;
        FLAGS[mat] = flags | CHOKES;
    }

    private static void gas(int mat, String id, int density, int flags) {
        def(mat, id, Kind.GAS);
        DENSITY[mat] = density;
        FLAGS[mat] = flags;
    }

    private static void burns(int mat, int flammable, int burnout) {
        FLAMMABLE[mat] = flammable;
        BURNOUT[mat] = burnout;
    }

    /** One more than the highest defined id. */
    public static int count() {
        return count;
    }

    public static String id(int mat) {
        return ID[mat];
    }

    /** Throws for an unknown id. */
    public static int byId(String id) {
        Integer mat = BY_ID.get(id);
        if (mat == null) {
            throw new NoSuchElementException("Unknown material: " + id);
        }
        return mat;
    }

    public static boolean is(int mat, int flag) {
        return (FLAGS[mat] & flag) != 0;
    }

    /** Solid or powder: what bodies stand on and rays stop at. One-way floors count. */
    public static boolean blocks(int mat) {
        Kind k = KIND[mat];
        return k == Kind.SOLID || k == Kind.POWDER;
    }
}
