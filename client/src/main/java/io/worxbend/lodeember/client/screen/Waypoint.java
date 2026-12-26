package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.core.phys.Body;

/** The one place the player has marked on the map, until it is reached. The game itself knows nothing of it. */
final class Waypoint {
    /** World px from the middle of the player at which it has done its work. */
    static final int REACHED = 40;

    private boolean set;
    private int x;
    private int y;

    boolean isSet() {
        return set;
    }

    int x() {
        return x;
    }

    int y() {
        return y;
    }

    /** Marks a place, or takes the mark away if it is there already. @param near how close counts as there, in world px */
    void toggle(int worldX, int worldY, int near) {
        set = !set || Math.hypot(worldX - x, worldY - y) > near;
        x = worldX;
        y = worldY;
    }

    void tick(Body player) {
        if (set && Math.hypot(player.centerX() - x, player.centerY() - y) <= REACHED) {
            set = false;
        }
    }
}
