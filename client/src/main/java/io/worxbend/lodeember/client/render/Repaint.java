package io.worxbend.lodeember.client.render;

/**
 * Decides whether a picture has to be made anew. A fast screen asks more often than the world moves, and a menu for
 * minutes without any change; painting the same thing again would only burn power.
 */
final class Repaint {
    /** While nothing happens the picture is still made anew this often, in nanoseconds: a setting may have changed. */
    static final long REFRESH = 100_000_000;

    private boolean stale = true;
    private long last;

    /** Something visible has happened. */
    void changed() {
        stale = true;
    }

    /** Asked once per frame of the screen; true means that the caller paints now. */
    boolean due(long nanos) {
        if (!stale && nanos - last < REFRESH) {
            return false;
        }
        stale = false;
        last = nanos;
        return true;
    }
}
