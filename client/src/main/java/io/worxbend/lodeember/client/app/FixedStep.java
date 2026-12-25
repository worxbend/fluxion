package io.worxbend.lodeember.client.app;

/** Turns uneven frame times into 60 Hz ticks. After a long stall the game slows down instead of catching up. */
public final class FixedStep {
    public static final int MAX_TICKS = 4;
    private static final double TICK = 1 / 60.0;

    private double owed;

    /** Ticks to run for a frame of this many seconds. */
    public int advance(double seconds) {
        owed += seconds;
        // Half a millisecond of slack keeps a 60 Hz display at one tick per frame.
        int ticks = (int) ((owed + 0.0005) / TICK);
        if (ticks > MAX_TICKS) {
            owed = 0;
            return MAX_TICKS;
        }
        owed -= ticks * TICK;
        return ticks;
    }
}
