package io.worxbend.lodeember.client.render;

import io.worxbend.lodeember.client.app.Settings;
import io.worxbend.lodeember.client.sprite.TileNoise;

/** Shake and hit-stop, art-audio.md section 7. */
final class Impact {
    private static final float MOST_PX = 6;
    private static final float CALM_PER_TICK = 1.6f / 60;
    /** At most this many frozen ticks in any {@link #WINDOW}. */
    private static final int MOST_HELD = 6;
    private static final int WINDOW = 30;

    private final Settings settings;
    private float trauma;
    private int hold;
    /** One bit per recent tick, set where time stood still. */
    private int recent;
    private boolean unlimited;
    private int beat;

    Impact(Settings settings) {
        this.settings = settings;
    }

    void shake(float amount) {
        trauma = Math.min(1, trauma + amount);
    }

    /** Keeps the shake at this level while something goes on, such as drilling. */
    void rumble(float level) {
        trauma = Math.max(trauma, level);
    }

    void stop(int ticks) {
        if (!settings.reduceMotion) {
            hold = Math.max(hold, ticks);
        }
    }

    /** The boss's death may freeze longer than anything else. */
    void stopForBoss(int ticks) {
        if (!settings.reduceMotion) {
            hold = ticks;
            unlimited = true;
        }
    }

    /** Asked once per tick. Counts the freeze down. */
    boolean holds() {
        boolean now = hold > 0 && (unlimited || Integer.bitCount(recent & (1 << WINDOW) - 1) < MOST_HELD);
        recent = recent << 1 | (now ? 1 : 0);
        if (now) {
            hold--;
            calm();
        } else {
            hold = 0;
            unlimited = false;
        }
        return now;
    }

    void calm() {
        beat++;
        trauma = Math.max(0, trauma - CALM_PER_TICK);
    }

    int offsetX() {
        return offset(41);
    }

    int offsetY() {
        return offset(43);
    }

    private int offset(int seed) {
        return Math.round(trauma * trauma * MOST_PX * settings.shake * (TileNoise.at(beat, seed, 1) * 2 - 1));
    }
}
