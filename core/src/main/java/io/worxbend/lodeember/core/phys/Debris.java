package io.worxbend.lodeember.core.phys;

/**
 * Free-flying pixels. Material pixels turn back into cells where they land; sparks only fade. Sparks are dropped first
 * when it gets crowded, and ore is never lost.
 */
public interface Debris {
    /** Takes a cell out of the grid and throws it, speeds in px/s. */
    void eject(int x, int y, float vx, float vy);

    /**
     * Adds a new pixel that becomes a cell on landing: blood, drips, sprayed liquid.
     *
     * @param cell a plain material id for a fresh cell, or a packed cell such as {@code Mat.OIL | Cell.BURNING}
     */
    void spray(int cell, float x, float y, float vx, float vy);

    /** For looks only. {@code rgba} is 0xRRGGBBAA. */
    void spark(int rgba, float x, float y, float vx, float vy, int lifeTicks);

    void tick(float dt);

    int count();

    float x(int i);

    float y(int i);

    /** Packed cell it carries, or 0 for a spark. */
    int cell(int i);

    /** Colour of a spark. */
    int rgba(int i);
}
