package io.worxbend.lodeember.client.app;

/** Timing and counting that picture and sound of a reward share, so that they stay together. */
public final class Rewards {
    /** Coins, numbers and ticks of a banking are over after this many ticks at the latest. */
    private static final int LONGEST = 80;

    private Rewards() {}

    /** How long banking this many units is counted up. */
    public static int bankTicks(int units) {
        return units <= 0 ? 0 : Math.min(LONGEST, 24 + units / 2);
    }

    /** Units picked up one after the other, without a longer pause. */
    public static final class Haul {
        public static final int PAUSE = 60;
        private static final int[] STEPS = {10, 25, 50, 100};

        private int units;
        private int age = PAUSE;

        public void tick() {
            age++;
        }

        /** Returns which step this pickup reached, from 1, or 0. */
        public int add(int more) {
            int before = age < PAUSE ? units : 0;
            units = before + more;
            age = 0;
            int reached = 0;
            for (int i = 0; i < STEPS.length; i++) {
                reached = before < STEPS[i] && units >= STEPS[i] ? i + 1 : reached;
            }
            return reached;
        }

        public int units() {
            return units;
        }
    }
}
