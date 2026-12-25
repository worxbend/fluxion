package io.worxbend.lodeember.core.gen;

import io.worxbend.lodeember.core.cell.Mat;

/** Step 5: floors, plinths, closed rooms and everything else about a room that must be exact. */
final class Builder {
    /** Free height kept above the arena floor by the sill of its door: the rising lava stays below it. */
    static final int DOOR_SILL = 66;
    static final int DOOR_HEIGHT = 30;

    /** Tunnels keep this far from the ends of a room's floor, so that they do not run into a plinth. */
    static final int FLOOR_MARGIN = 24;

    private static final int SHAFT_END = 500;

    private final Brush brush;
    private final Plan plan;
    private final Rock rock;
    private final Noise rough;

    Builder(Brush brush, Plan plan, Rock rock, long seed) {
        this.plan = plan;
        this.brush = brush;
        this.rock = rock;
        rough = new Noise(seed ^ 0xB111D);
    }

    /** The plain wall material of a layer. */
    static int wall(int tier) {
        return tier == 4 ? Mat.BASALT : Mat.STONE;
    }

    void base() {
        int left = Plan.BASE_X - Plan.BASE_HALF;
        brush.rect(left, Plan.GROUND - 220, 2 * Plan.BASE_HALF, 220, Mat.AIR);
        brush.rect(left, Plan.GROUND, 2 * Plan.BASE_HALF, 12, Mat.BEDROCK);
        brush.flag(left - 8, 0, 2 * Plan.BASE_HALF + 16, Plan.GROUND + 40, Brush.SEALED | Brush.ROOM);
    }

    void build(Room r) {
        switch (r.kind()) {
            case GATE -> gate(r);
            case CACHE, SHRINE, CRUCIBLE, BOILER -> hall(r);
            case POCKET -> pocket(r);
            case ARENA -> arena(r);
            case LAKE, DOME -> { }
        }
        if (r.kind() == Room.Kind.LAKE) {
            // No tunnel through the bottom of a lake.
            brush.flag(r.left() - 12, r.y() - r.h() / 2, r.w() + 24, r.h() / 2 + r.shell(), Brush.SEALED);
        } else if (r.kind() == Room.Kind.DOME) {
            brush.flag(r.left() - 12, r.top() - r.shell(), r.w() + 24, r.h() / 2 + r.shell(), Brush.SEALED);
        } else {
            brush.flag(r.left() - 4, r.top() - 4, r.w() + 8, r.h() + 10, Brush.ROOM);
            // Tunnels leave through a side or the ceiling, never through the floor.
            brush.flag(r.left() - FLOOR_MARGIN, r.y(), r.w() + 2 * FLOOR_MARGIN, 18, Brush.SEALED);
            // And they come in high enough to clear the edge of the floor.
            brush.flag(r.left() - FLOOR_MARGIN, r.y() - 12, FLOOR_MARGIN, 12, Brush.SEALED);
            brush.flag(r.right(), r.y() - 12, FLOOR_MARGIN, 12, Brush.SEALED);
        }
        if (r.kind().sealed()) {
            int m = r.shell();
            brush.flag(r.left() - m, r.top() - m, r.w() + 2 * m, r.h() + 2 * m, Brush.WALL | Brush.ROOM);
            brush.flag(r.left() - m - 8, r.top() - m - 8, r.w() + 2 * m + 16, r.h() + 2 * m + 16, Brush.SEALED);
        }
    }

    private void gate(Room r) {
        brush.rect(r.left(), r.top(), r.w(), r.h(), Mat.AIR);
        for (int k = 0; k < r.w(); k++) {
            // A rough vault instead of a square corner, and uneven walls.
            float u = (k + 0.5f) / r.w() * 2 - 1;
            int up = Math.round(13 * (float) Math.sqrt(1 - u * u) + 3 * rough.at(k / 7f, r.x()));
            brush.rect(r.left() + k, r.top() - up, 1, Math.max(0, up), Mat.AIR);
            int in = Math.round(3 + 3 * rough.at(k / 9f, r.y()));
            brush.rect(r.left() - in, r.top() + k, r.w() + 2 * in, 1, Mat.AIR);
        }
        brush.rect(r.left(), r.y(), r.w(), 6, Mat.BEDROCK);
        brush.rect(r.left() - 6, r.y(), 6, 6, wall(r.tier()));
        brush.rect(r.right(), r.y(), 6, 6, wall(r.tier()));
        if (r.ref().endsWith("_a")) {
            // Open towards the route that passes 66 px beside it.
            int x = r.side() > 0 ? r.right() : r.left() - 28;
            brush.rect(x, r.y() - 34, 28, 34, Mat.AIR);
            brush.rect(r.side() > 0 ? x : x + 12, r.y(), 16, 6, wall(r.tier()));
        }
    }

    /** Closes what a tunnel took from a room's floor. */
    void mendFloor(Room r) {
        if (r.kind() == Room.Kind.LAKE || r.kind() == Room.Kind.DOME) {
            return;
        }
        for (int y = r.y(); y < r.y() + 5; y++) {
            for (int x = r.left(); x < r.right(); x++) {
                if (brush.air(x, y)) {
                    brush.put(x, y, wall(r.tier()));
                }
            }
        }
    }

    /** A flat floor with rubble-shaped underside. The ceiling is whatever the caves made of it. */
    private void hall(Room r) {
        int wall = wall(r.tier());
        for (int x = r.left(); x < r.right(); x++) {
            int thick = 9 + Math.round(4 * rough.at(x / 9f, r.y()));
            brush.rect(x, r.y(), 1, thick, wall);
            // The lower half is never narrower than planned.
            float u = Math.abs(x - r.x()) / (r.w() / 2f);
            int high = Math.round(r.h() * 0.8f * (float) Math.sqrt(Math.sqrt(1 - u * u * u * u)));
            brush.rect(x, r.y() - high, 1, high, Mat.AIR);
        }
        switch (r.kind()) {
            case CRUCIBLE -> {
                brush.rect(r.x() - Place.CRUCIBLE_W / 2, r.y() - Place.CRUCIBLE_H, Place.CRUCIBLE_W, Place.CRUCIBLE_H, Mat.BUILT_METAL);
                brush.rect(r.x() - Place.CRUCIBLE_W / 2 + Place.CRUCIBLE_WALL, r.y() - Place.CRUCIBLE_H,
                        Place.CRUCIBLE_W - 2 * Place.CRUCIBLE_WALL, Place.CRUCIBLE_H - Place.CRUCIBLE_WALL, Mat.AIR);
                brush.rect(r.x() - 34, r.y(), 68, 5, Mat.BUILT_METAL);
            }
            case BOILER -> brush.rect(r.x() - 22, r.y(), 44, 4, Mat.BUILT_METAL);
            case SHRINE -> {
                // Broken quartz pillars around a low altar.
                brush.rect(r.x() - 16, r.y(), 32, 4, Mat.QUARTZ);
                for (int side = -1; side <= 1; side += 2) {
                    int px = r.x() + side * 30 - 3;
                    brush.rect(px, r.y() - (side < 0 ? 26 : 15), 6, side < 0 ? 26 : 15, Mat.QUARTZ);
                    brush.rect(px - 2, r.y() - 3, 10, 3, Mat.QUARTZ);
                }
            }
            default -> { }
        }
    }

    /** Water behind a closed wall. */
    private void pocket(Room r) {
        int wall = r.tier() == 4 ? Mat.OBSIDIAN : r.tier() == 1 ? Mat.CLAY : Mat.STONE;
        for (int y = r.top() - r.shell(); y < r.y() + r.shell(); y++) {
            for (int x = r.left() - r.shell(); x < r.right() + r.shell(); x++) {
                float u = Math.abs(x + 0.5f - r.x()) / (r.w() / 2f);
                float v = Math.abs(y + 0.5f - r.y() + r.h() / 2f) / (r.h() / 2f);
                float d = (u * u * u * u + v * v * v * v - 1) * 7 + 1.5f * rough.at(x / 8f, y / 8f);
                if (d < 0) {
                    brush.put(x, y, y >= r.y() - r.h() * 7 / 10 ? r.fill() : Mat.AIR);
                } else if (d < 7) {
                    brush.put(x, y, wall);
                } else if (!brush.blocks(x, y)) {
                    brush.put(x, y, rock.host(r.tier(), x, y, 9));
                }
            }
        }
    }

    private static float arch(Room r, int x) {
        float u = (x + 0.5f - r.x()) / (r.w() / 2f);
        // 84 px of straight wall, then a dome.
        return Math.abs(u) >= 1 ? 0 : 84 + (r.h() - 84) * (float) Math.sqrt(1 - u * u);
    }

    private void arena(Room r) {
        int m = r.shell();
        for (int x = r.left() - m; x < r.right() + m; x++) {
            float high = arch(r, x);
            for (int y = r.top() - m; y < r.y() + m; y++) {
                if (high > 0 && y >= r.y() - high && y < r.y()) {
                    brush.put(x, y, Mat.AIR);
                } else {
                    boolean lining = y >= r.y() - high - 5 && y < r.y() + 6 && x >= r.left() - 5 && x < r.right() + 5;
                    brush.put(x, y, lining ? Mat.OBSIDIAN : Mat.BASALT);
                }
            }
        }
        for (int dx : new int[] {-150, -76, 76, 150}) {
            int high = Math.abs(dx) > 100 ? 92 : 116;
            for (int y = r.y() - high; y < r.y(); y++) {
                // Wider at the foot and at the head.
                int half = 7 + Math.max(0, 5 - (y - r.y() + high) / 3) + Math.max(0, (y - r.y() + 14) / 4);
                brush.rect(r.x() + dx - half, y, 2 * half, 1, Mat.BASALT);
            }
        }
        for (int dx : new int[] {-113, 0, 113}) {
            for (int y = 0; y < 11; y++) {
                int half = 26 - y * y / 6;
                brush.rect(r.x() + dx - half - 2, r.y() + y, 2 * half + 4, 3, Mat.OBSIDIAN);
                brush.rect(r.x() + dx - half, r.y() + y, 2 * half, 1, Mat.LAVA);
            }
        }
        // Six blocks of 34 x 15 ice, just above the ceiling: melt them or shoot them down.
        for (int i = 0; i < 6; i++) {
            int x = r.x() - 135 + i * 54;
            int y = r.y() - Math.round(Math.max(arch(r, x - 17), arch(r, x + 17))) - 9 - 15;
            brush.rect(x - 17, y, 34, 15, Mat.ICE);
        }
        int from = r.side() > 0 ? r.right() : r.left() - m - 30;
        int sill = r.y() - DOOR_SILL;
        brush.rect(from, sill, m + 30, 8, Mat.BASALT);
        brush.rect(from, sill - DOOR_HEIGHT, m + 30, DOOR_HEIGHT, Mat.AIR);
    }

    /** The middle of the arena's doorway, on its sill. */
    static Place door(Room r) {
        int x = r.side() > 0 ? r.right() + r.shell() / 2 : r.left() - r.shell() / 2;
        return new Place(Place.Type.ARENA_DOOR, r.ref(), r.tier(), x, r.y() - DOOR_SILL, r.shell(), DOOR_HEIGHT);
    }

    /** Clears a passage with rough walls, at least {@code r} px to each side. */
    void carve(Tube t, float r, int flag) {
        for (int i = 0; i < t.size(); i++) {
            float x = t.x()[i];
            float y = t.y()[i];
            float wide = r + 2 + 2.5f * rough.at(i / 5f, r);
            hollow(x, y, wide);
            brush.flag(Math.round(x - r), Math.round(y - r), Math.round(2 * r), Math.round(2 * r), flag);
        }
    }

    /** Clears a disc, but not the wall of a closed room. */
    private void hollow(float cx, float cy, float r) {
        for (int y = (int) Math.floor(cy - r); y <= cy + r; y++) {
            for (int x = (int) Math.floor(cx - r); x <= cx + r; x++) {
                if ((x - cx) * (x - cx) + (y - cy) * (y - cy) <= r * r && !brush.is(x, y, Brush.WALL)) {
                    brush.put(x, y, Mat.AIR);
                }
            }
        }
    }

    /** Rock all along a tunnel where it meets liquid or loose material. */
    void line(Tube t, float r, int tier) {
        for (int i = 0; i < t.size(); i++) {
            int cx = Math.round(t.x()[i]);
            int cy = Math.round(t.y()[i]);
            int m = Math.round(r) + 9;
            for (int y = cy - m; y <= cy + m; y++) {
                for (int x = cx - m; x <= cx + m; x++) {
                    int mat = brush.mat(x, y);
                    if (mat != Mat.AIR && !brush.solid(x, y) && (x - cx) * (x - cx) + (y - cy) * (y - cy) <= m * m) {
                        brush.put(x, y, wall(tier));
                    }
                }
            }
        }
    }

    /** Resting places on a climb: a shelf in the wall, or a pillar where the walls are far, before a tank
     * runs out. Flying sideways costs three quarters of climbing. */
    void ledges(Tube t) {
        float climb = 0;
        boolean down = t.y()[t.size() - 1] < t.y()[0];
        for (int k = t.size() - 1; k >= 0; k--) {
            int i = down ? t.size() - 1 - k : k;
            int x = Math.round(t.x()[i]);
            int y = Math.round(t.y()[i]);
            int next = down ? i + 1 : i - 1;
            if (floorNear(x, y)) {
                climb = 0;
            } else if (next >= 0 && next < t.size()) {
                climb += Math.max(0, y - t.y()[next]) + 0.75f * Math.abs(x - t.x()[next]);
            }
            // The shaft itself stays smooth, so the last rest is right below it.
            if (y > SHAFT_END && (climb > 100 || climb > 8 && y < SHAFT_END + 10)) {
                ledge(x, y);
                climb = 0;
            }
        }
    }

    private boolean floorNear(int x, int y) {
        for (int dx = -10; dx <= 10; dx += 5) {
            for (int dy = 9; dy <= 22; dy++) {
                if (brush.blocks(x + dx, y + dy)) {
                    return true;
                }
            }
        }
        return false;
    }

    void ledge(int x, int y) {
        int wall = wall(Biomes.at(y).tier());
        int left = wallDistance(x, y, -1);
        int right = wallDistance(x, y, 1);
        int side = left < right || left == right && (y & 1) == 0 ? -1 : 1;
        int gap = Math.min(left, right);
        if (gap > 44) {
            // Far from the walls: a pillar from the floor below, if it can stand clear of the way.
            for (int s = 0; s < 2; s++, side = -side) {
                int foot = foot(x + side * 25, y + 10);
                if (foot > 0) {
                    pillar(x + side * 25, y + 10, foot, wall);
                    return;
                }
            }
        }
        shelf(x, y, side, Math.max(gap, 14), wall);
    }

    /** First solid row below a point, or 0 if the route or a room comes first or it is too deep. */
    private int foot(int x, int y) {
        for (int dy = 4; dy < 340; dy++) {
            if (brush.solid(x, y + dy)) {
                return y + dy;
            }
            if (brush.is(x, y + dy, Brush.ROOM | Brush.TUNNEL) || plan.onRoute(x, y + dy, 26)) {
                return 0;
            }
        }
        return 0;
    }

    private void pillar(int cx, int top, int foot, int wall) {
        for (int y = top; y < foot + 8; y++) {
            int dy = y - top;
            int half = 9 + Math.round(2 * rough.at(3, y / 11f)) - Math.min(3, dy / 6) + dy / 40 + Math.max(0, (14 - foot + y) / 3);
            for (int dx = -half; dx <= half; dx++) {
                support(cx + dx, y, wall);
            }
        }
    }

    /** A niche with a floor; where the wall is further off, the floor reaches out from it and is thicker there. */
    private void shelf(int x, int y, int side, int gap, int wall) {
        int end = Math.min(gap, 200);
        for (int k = 0; k < end + 16; k++) {
            int px = x + side * k;
            boolean niche = k < end + 11 && k >= end - 14;
            for (int dy = -14; dy < 10 && niche; dy++) {
                if (!brush.is(px, y + dy, Brush.ROOM | Brush.SEALED)) {
                    brush.put(px, y + dy, Mat.AIR);
                }
            }
            int thick = Math.min(end > 44 ? 16 : 8, 3 + (k - 14) / 3) + Math.round(rough.at(k / 5f, y));
            for (int dy = 10; dy < 10 + thick && k >= 14; dy++) {
                support(px, y + dy, wall);
            }
        }
    }

    private void support(int x, int y, int mat) {
        if (!brush.solid(x, y) && !brush.is(x, y, Brush.ROOM | Brush.TUNNEL) && !plan.onRoute(x, y, 12)) {
            brush.put(x, y, mat);
        }
    }

    private int wallDistance(int x, int y, int side) {
        int k = 0;
        while (k < 200 && !brush.blocks(x + side * k, y)) {
            k++;
        }
        return k;
    }
}
