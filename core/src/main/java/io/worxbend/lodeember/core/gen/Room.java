package io.worxbend.lodeember.core.gen;

/**
 * A planned space.
 *
 * @param x centre @param y floor level (deepest row + 1) @param w inner width @param h inner height
 * @param shell rock kept around it, and distance kept to other rooms
 * @param side -1 or 1 where the shape has a direction, else 0
 * @param fill liquid or gas it holds, 0 for none
 */
record Room(Kind kind, String ref, int tier, int x, int y, int w, int h, int shell, int side, int fill) {
    enum Kind {
        GATE, CACHE, SHRINE, CRUCIBLE, BOILER, ARENA, POCKET, LAKE, DOME;

        /** Closed all round: no tunnel may cut into it. */
        boolean sealed() {
            return this == POCKET || this == ARENA;
        }

        /** The player must be able to get there without digging. */
        boolean mustReach() {
            return this != POCKET && this != LAKE && this != DOME;
        }
    }

    int left() {
        return x - w / 2;
    }

    int right() {
        return left() + w;
    }

    int top() {
        return y - h;
    }

    boolean near(int x0, int y0, int x1, int y1, int margin) {
        return x0 < right() + margin && x1 > left() - margin && y0 < y + margin && y1 > top() - margin;
    }

    boolean contains(float px, float py, int margin) {
        return px >= left() - margin && px < right() + margin && py >= top() - margin && py < y + margin;
    }

    float distance(Room o) {
        return Tube.dist(x - o.x, y - o.y);
    }
}
