package io.worxbend.lodeember.core.cell;

/**
 * Bit layout of one packed cell. Air is always exactly 0.
 *
 * <pre>
 *  0- 7 material id      16-19 shade (random look, travels with the cell)   23    liquid flow direction
 *  8-15 aux, see below   20-21 visit stamp (tick & 3), 22 burning           24-31 material timer
 * </pre>
 *
 * Aux by kind: SOLID dig damage taken in 1/16 E; POWDER fall speed; LIQUID low nibble fall speed, high nibble rest
 * counter; GAS and FIRE life left. Methane does not fade and uses aux like a liquid.
 *
 * <p>Timer by material: molten gold until it sets, cryo and ichor until they are gone, blastspar 1 to 127 wet and 128 to
 * 255 lit, quenched ember while it still cools its neighbours. To light blastspar write {@link #FUSE_FULL}, to soak it {@link #WET_FULL}, and wake the cell.
 */
public final class Cell {
    public static final int MAT_MASK = 0xFF;
    public static final int AUX_SHIFT = 8;
    public static final int AUX_MASK = 0xFF00;
    public static final int SHADE_SHIFT = 16;
    public static final int SHADE_MASK = 0xF0000;
    public static final int STAMP_SHIFT = 20;
    public static final int STAMP_MASK = 3 << STAMP_SHIFT;
    public static final int BURNING = 1 << 22;
    public static final int DIR = 1 << 23;
    public static final int TIMER_SHIFT = 24;
    public static final int TIMER_MASK = 0xFF << TIMER_SHIFT;

    /** Timer of freshly soaked blastspar: inert for 10 s. */
    public static final int WET_FULL = 127;
    /** Timer of freshly lit blastspar: 0.6 s until it blows. */
    public static final int FUSE_FULL = 255;

    /** Timer of freshly quenched ember: how much cold it has left for the ember behind it. */
    public static final int QUENCH_FULL = 45;

    private Cell() {}

    public static int mat(int cell) {
        return cell & MAT_MASK;
    }

    public static int aux(int cell) {
        return cell >>> AUX_SHIFT & 0xFF;
    }

    public static int shade(int cell) {
        return cell >>> SHADE_SHIFT & 0xF;
    }

    public static int timer(int cell) {
        return cell >>> TIMER_SHIFT;
    }

    public static boolean burning(int cell) {
        return (cell & BURNING) != 0;
    }

    /** Soaked blastspar, which nothing sets off. */
    public static boolean wet(int cell) {
        return mat(cell) == Mat.BLASTSPAR && timer(cell) > 0 && timer(cell) <= WET_FULL;
    }

    /** Blastspar with a running fuse. */
    public static boolean lit(int cell) {
        return mat(cell) == Mat.BLASTSPAR && timer(cell) > WET_FULL;
    }

    /** A plain cell of this material with the given 4-bit shade. Air ignores the shade. */
    public static int of(int mat, int shade) {
        return mat == Mat.AIR ? 0 : mat | (shade & 0xF) << SHADE_SHIFT;
    }

    public static int withAux(int cell, int aux) {
        return cell & ~AUX_MASK | aux << AUX_SHIFT;
    }

    public static int withTimer(int cell, int timer) {
        return cell & ~TIMER_MASK | timer << TIMER_SHIFT;
    }
}
