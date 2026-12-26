package io.worxbend.lodeember.core.cell;

import static io.worxbend.lodeember.core.cell.Materials.FLAMMABLE;

/**
 * What a moving, burning or timed cell does to a neighbour. One int per pair, indexed {@code self << 7 | neighbour}:
 *
 * <pre>
 *  0- 7 what self becomes      16-23 chance out of 256 per tick, 0 = no reaction
 *  8-15 what the neighbour becomes   24-31 event type + 1, 0 = none
 * </pre>
 *
 * Material ids stop at 127, so the codes from 128 on stand for something other than "turns into".
 */
final class Reactions {
    /** Stays as it is. */
    static final int KEEP = 0x80;
    /** Gone every other time. */
    static final int HALF = 0x81;
    /** Starts to burn. */
    static final int IGNITE = 0x82;
    /** Blastspar only: soaked, unless it is wet or lit already. */
    static final int WET = 0x83;
    /** Blastspar only: lit, unless it is wet or lit already. */
    static final int FUSE = 0x84;

    static final int[] TABLE = new int[Mat.MAX << 7];
    /** Materials with at least one reaction of their own. */
    static final boolean[] ACTS = new boolean[Mat.MAX];

    static {
        rule(Mat.LAVA, Mat.WATER, 120, Mat.BASALT, Mat.STEAM, CellEvents.Type.SIZZLE);
        rule(Mat.LAVA, Mat.SAND, 2, KEEP, Mat.QUARTZ, null);
        hot(Mat.LAVA, 60, 20, 40, KEEP);

        rule(Mat.CRYO, Mat.WATER, 200, Mat.AIR, Mat.ICE, null);
        rule(Mat.CRYO, Mat.LAVA, 200, Mat.AIR, Mat.OBSIDIAN, null);
        rule(Mat.CRYO, Mat.FIRE, 200, KEEP, Mat.AIR, null);
        rule(Mat.CRYO, Mat.EMBER, 100, Mat.STEAM, Mat.EMBER_QUENCHED, CellEvents.Type.QUENCHED);

        rule(Mat.WATER, Mat.EMBER, 100, Mat.STEAM, Mat.EMBER_QUENCHED, CellEvents.Type.QUENCHED);
        rule(Mat.WATER, Mat.BLASTSPAR, 40, KEEP, WET, null);

        for (int m = 1; m < Materials.count(); m++) {
            if (Materials.blocks(m) && !Materials.is(m, Materials.ACID_PROOF)) {
                // Soft rock goes at 30, the hardest at 8.
                rule(Mat.ACID, m, 32 - Materials.DIG_E16[m] / 8, HALF, Mat.AIR, null);
            }
        }

        // On what it cannot eat it dries up within seconds: spat acid would turn the bedrock of the base into a lake.
        rule(Mat.ACID, Mat.BEDROCK, 3, Mat.AIR, KEEP, null);
        rule(Mat.ACID, Mat.BUILT_METAL, 3, Mat.AIR, KEEP, null);

        rule(Mat.FIRE, Mat.WATER, 255, Mat.STEAM, KEEP, null);
        rule(Mat.FIRE, Mat.SAND, 60, Mat.AIR, KEEP, null);
        hot(Mat.FIRE, 40, 20, 30, Mat.AIR);

        rule(Mat.MOLTEN_GOLD, Mat.WATER, 200, Mat.GOLD, Mat.STEAM, CellEvents.Type.ORE_SET);
        rule(Mat.MOLTEN_GOLD, Mat.CRYO, 200, Mat.GOLD, Mat.STEAM, CellEvents.Type.ORE_SET);
        hot(Mat.MOLTEN_GOLD, 40, 0, 30, KEEP);

        // Ember is a resting solid and never acts, so what drifts against it has to.
        rule(Mat.OIL, Mat.EMBER, 30, IGNITE, KEEP, null);
        rule(Mat.METHANE, Mat.EMBER, 255, Mat.FIRE, KEEP, CellEvents.Type.GAS_IGNITED);
    }

    private Reactions() {}

    /** What every flame and hot liquid does. {@code spent} is what self becomes when it melts something cold. */
    private static void hot(int self, int melt, int gold, int fuse, int spent) {
        rule(self, Mat.ICE, melt, spent, Mat.WATER, null);
        rule(self, Mat.SNOW, melt, spent, Mat.WATER, null);
        rule(self, Mat.RIMEGLASS, melt, spent, Mat.WATER, CellEvents.Type.ORE_BURNT);
        rule(self, Mat.METHANE, 255, KEEP, Mat.FIRE, CellEvents.Type.GAS_IGNITED);
        rule(self, Mat.BLASTSPAR, fuse, KEEP, FUSE, CellEvents.Type.FUSE_LIT);
        if (gold > 0) {
            rule(self, Mat.GOLD, gold, KEEP, Mat.MOLTEN_GOLD, CellEvents.Type.ORE_MELTED);
        }
        for (int m = 1; m < Materials.count(); m++) {
            if (FLAMMABLE[m] > 0) {
                rule(self, m, FLAMMABLE[m], KEEP, IGNITE, null);
            }
        }
    }

    private static void rule(int self, int neighbour, int chance, int selfBecomes, int neighbourBecomes, CellEvents.Type event) {
        Kind k = Materials.KIND[self];
        if (k == Kind.SOLID || k == Kind.EMPTY) {
            throw new IllegalStateException(Materials.id(self) + " rests and cannot act");
        }
        if (chance < 1 || chance > 255 || Materials.id(neighbour) == null || !known(selfBecomes) || !known(neighbourBecomes)) {
            throw new IllegalStateException("Bad reaction of " + Materials.id(self) + " with " + neighbour);
        }
        int at = self << 7 | neighbour;
        if (TABLE[at] != 0) {
            throw new IllegalStateException("Two reactions of " + Materials.id(self) + " with " + Materials.id(neighbour));
        }
        TABLE[at] = (event == null ? 0 : event.ordinal() + 1) << 24 | chance << 16 | neighbourBecomes << 8 | selfBecomes;
        ACTS[self] = true;
    }

    private static boolean known(int result) {
        return result >= KEEP ? result <= FUSE : Materials.id(result) != null;
    }
}
