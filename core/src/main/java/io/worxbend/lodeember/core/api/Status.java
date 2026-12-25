package io.worxbend.lodeember.core.api;

/** Bits of a status mask, in the order of game-design.md 2.3. */
public final class Status {
    public static final int BURNING = 1;
    public static final int OILED = 1 << 1;
    public static final int WET = 1 << 2;
    public static final int CHILLED = 1 << 3;
    public static final int CORRODED = 1 << 4;
    /** Enemies only. */
    public static final int FROZEN = 1 << 5;

    private Status() {}
}
