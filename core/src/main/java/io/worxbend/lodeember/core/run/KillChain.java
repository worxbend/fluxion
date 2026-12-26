package io.worxbend.lodeember.core.run;

import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.PlayerInput;

/**
 * Kills close upon one another. Every so many in a row pay glimmer where the last one fell, but only while the player has
 * a hand in it: whoever stands idle behind turrets gets nothing. A chain that runs out ends without a word.
 *
 * <p>Tells the client by {@code vfx.chain}, strength the kills so far, and by {@code vfx.multi} for several kills at
 * once, strength how many.
 */
final class KillChain {
    /** Ticks after a kill in which the next one still counts, and in which the player must have used a tool. */
    static final int GAP = 150;
    private static final int[] STEPS = {5, 10, 20, 35, 50};
    /** What a step pays is its place in the list, and beyond the list this much every {@link #MORE_EVERY}. */
    private static final int MORE = 3;
    private static final int MORE_EVERY = 25;
    /** Kills within this many ticks count as at once. */
    private static final int AT_ONCE = 6;
    private static final int MULTI = 3;
    private static final int HANDS = PlayerInput.FIRE | PlayerInput.DRILL | PlayerInput.UTILITY;

    private final Expedition run;
    private int count;
    /** The longest chain so far, up to the last kill the player had a hand in. */
    private int best;
    private long last;
    private long lastWork = -GAP - 1;
    /** Kills that may belong to one blow: how many, since when, and the sum of their places. */
    private int together;
    private long since;
    private long lastTogether;
    private float sumX;
    private float sumY;

    KillChain(Expedition run) {
        this.run = run;
        run.events().on(GameEvent.EnemyKilled.class, this::killed);
    }

    private void killed(GameEvent.EnemyKilled k) {
        long now = run.tick();
        count = count > 0 && now - last <= GAP ? count + 1 : 1;
        last = now;
        boolean working = working();
        if (working) {
            best = Math.max(best, count);
        }
        if (pay(count) > 0 && working) {
            run.loot().drop(LootSystem.GLIMMER, pay(count), k.x(), k.y());
            run.events().emit(new GameEvent.Cue("vfx.chain", k.x(), k.y(), count));
        }
        if (together == 0) {
            since = now;
            sumX = 0;
            sumY = 0;
        }
        together++;
        lastTogether = now;
        sumX += k.x();
        sumY += k.y();
    }

    /** Glimmer for the nth kill in a row, 0 for most. */
    static int pay(int n) {
        for (int i = 0; i < STEPS.length; i++) {
            if (n == STEPS[i]) {
                return i + 1;
            }
        }
        int beyond = n - STEPS[STEPS.length - 1];
        return beyond > 0 && beyond % MORE_EVERY == 0 ? MORE : 0;
    }

    private boolean working() {
        return (run.input().buttons() & HANDS) != 0 || run.tick() - lastWork <= GAP;
    }

    void tick() {
        long now = run.tick();
        if ((run.input().buttons() & HANDS) != 0) {
            lastWork = now;
        }
        if (count > 0 && now - last > GAP) {
            count = 0;
        }
        // Told as soon as the dying stops, so that the picture comes with the blow.
        if (together > 0 && (now - since >= AT_ONCE - 1 || together >= MULTI && lastTogether < now)) {
            if (together >= MULTI) {
                run.events().emit(new GameEvent.Cue("vfx.multi", sumX / together, sumY / together, together));
            }
            together = 0;
        }
    }

    int count() {
        return count;
    }

    int best() {
        return best;
    }

    float left01() {
        return count == 0 ? 0 : Math.clamp(1 - (run.tick() - last) / (float) GAP, 0, 1);
    }

    int hiddenState() {
        int h = count;
        for (long n : new long[] {best, last, lastWork, together, since, lastTogether}) {
            h = h * 31 + Long.hashCode(n);
        }
        return h;
    }
}
