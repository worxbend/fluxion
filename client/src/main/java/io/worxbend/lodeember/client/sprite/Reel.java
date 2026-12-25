package io.worxbend.lodeember.client.sprite;

import java.util.List;

/** The frames of one animation. */
record Reel(List<Raster> frames, int ticks, boolean loop) {
    int frameAt(long tick) {
        long n = Math.max(0, tick) / ticks;
        return (int) (loop ? n % frames.size() : Math.min(n, frames.size() - 1));
    }
}
