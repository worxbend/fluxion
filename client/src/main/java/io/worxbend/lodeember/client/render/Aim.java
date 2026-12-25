package io.worxbend.lodeember.client.render;

import io.worxbend.lodeember.core.api.PlayerView;

/** Where the held tool points. */
final class Aim {
    /** Px below the middle of the body at which arms hold a weapon. */
    static final float SHOULDER = 2;
    private static final int STEPS = 32;

    private Aim() {}

    static float angle(PlayerView p) {
        return (float) Math.atan2(p.aimY() - p.body().centerY() - SHOULDER, p.aimX() - p.body().centerX());
    }

    /** To the nearest of 32 directions, so that rotated pixels do not crawl. */
    static float stepped(float angle) {
        double step = 2 * Math.PI / STEPS;
        return (float) (Math.rint(angle / step) * step);
    }
}
